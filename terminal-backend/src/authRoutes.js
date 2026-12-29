'use strict';

const crypto = require('crypto');
const express = require('express');
const {
  hashPassword,
  verifyPassword,
  generateSessionToken,
  hashSessionToken,
  sessionExpiryMs,
  sanitizeUserForClient,
  extractRequestToken,
  setSessionCookie,
  clearSessionCookie,
  validateUsername,
  validateEmail,
  validatePassword,
} = require('./auth');
const { provisionLinuxUser, resolveShellPath, setLinuxSudoAccess } = require('./linuxUsers');

function createAuthMiddleware(authStore) {
  return function requireSession(req, res, next) {
    const token = extractRequestToken(req);
    if (!token) {
      return res.status(401).json({ error: 'Autenticação necessária. Faça login.' });
    }
    const tokenHash = hashSessionToken(token);
    const session = authStore.findSessionByTokenHash(tokenHash);
    if (!session) {
      return res.status(401).json({ error: 'Sessão inválida ou expirada. Faça login novamente.' });
    }
    const user = authStore.findUserById(session.userId);
    if (!user || user.disabled) {
      return res.status(403).json({ error: 'Conta desativada ou não encontrada.' });
    }
    req.authSession = session;
    req.authUser = user;
    return next();
  };
}

function requireAdmin(req, res, next) {
  if (!req.authUser || req.authUser.role !== 'admin') {
    return res.status(403).json({ error: 'Permissão de administrador necessária.' });
  }
  return next();
}

function createAuthRouter({ authStore, ptyManager, workspacesRootProvider }) {
  const router = express.Router();
  const requireSession = createAuthMiddleware(authStore);

  // Check if first-run admin bootstrap is needed
  router.get('/bootstrap-status', (_req, res) => {
    res.json({
      needsSetup: authStore.countUsers() === 0,
      registrationEnabled: process.env.ALLOW_PUBLIC_REGISTRATION !== 'false',
    });
  });

  // Register account (first account automatically becomes admin)
  router.post('/register', (req, res) => {
    const { username, email, password, displayName, rememberMe = true, shell } = req.body || {};

    const isFirstUser = authStore.countUsers() === 0;
    if (!isFirstUser && process.env.ALLOW_PUBLIC_REGISTRATION === 'false') {
      return res.status(403).json({ error: 'Cadastro público desativado neste servidor.' });
    }

    const uCheck = validateUsername(username);
    if (!uCheck.ok) return res.status(400).json({ error: uCheck.error });

    const eCheck = validateEmail(email);
    if (!eCheck.ok) return res.status(400).json({ error: eCheck.error });

    const pCheck = validatePassword(password);
    if (!pCheck.ok) return res.status(400).json({ error: pCheck.error });

    if (authStore.findUserByLogin(uCheck.value) || authStore.findUserByLogin(eCheck.value)) {
      return res.status(409).json({ error: 'Usuário ou e-mail já está em uso.' });
    }

    const linuxIdentity = provisionLinuxUser(
      uCheck.value,
      workspacesRootProvider(),
      shell || '/bin/bash',
      { password, sudo: isFirstUser }
    );

    const user = authStore.insertUser({
      id: crypto.randomUUID(),
      username: uCheck.value,
      email: eCheck.value,
      displayName: String(displayName || uCheck.value).trim().slice(0, 60) || uCheck.value,
      passwordHash: hashPassword(password),
      role: isFirstUser ? 'admin' : 'user',
      linuxUsername: linuxIdentity.linuxUsername,
      homeDir: linuxIdentity.homeDir,
      shell: linuxIdentity.shell,
      uid: linuxIdentity.uid,
      gid: linuxIdentity.gid,
      osProvisioned: linuxIdentity.osProvisioned,
      linuxPasswordHash: linuxIdentity.linuxPasswordHash,
      disabled: false,
      createdAt: Date.now(),
      updatedAt: Date.now(),
    });

    const rawToken = generateSessionToken();
    const expiresAt = sessionExpiryMs(Boolean(rememberMe));
    const session = authStore.insertSession({
      id: crypto.randomUUID(),
      tokenHash: hashSessionToken(rawToken),
      userId: user.id,
      rememberMe: Boolean(rememberMe),
      createdAt: Date.now(),
      lastSeenAt: Date.now(),
      expiresAt,
      revoked: false,
    });

    setSessionCookie(res, rawToken, Boolean(rememberMe));
    return res.status(201).json({
      token: rawToken,
      sessionId: session.id,
      expiresAt,
      user: sanitizeUserForClient(user, ptyManager.countUserSessions(user.id)),
    });
  });

  // Login by username or email
  router.post('/login', (req, res) => {
    const { identifier, username, email, password, rememberMe = true } = req.body || {};
    const loginId = identifier || username || email || '';
    if (!loginId || typeof password !== 'string') {
      return res.status(400).json({ error: 'Informe usuário/e-mail e senha.' });
    }

    const user = authStore.findUserByLogin(loginId);
    if (!user || !verifyPassword(password, user.passwordHash)) {
      return res.status(401).json({ error: 'Credenciais inválidas.' });
    }
    if (user.disabled) {
      return res.status(403).json({ error: 'Esta conta está desativada pelo administrador.' });
    }

    // Ensure Linux identity/home dir exists on persistent volume after container restarts
    const linuxIdentity = provisionLinuxUser(user.username, workspacesRootProvider(), user.shell, { password, sudo: user.role === 'admin' });
    const updatedUser = authStore.updateUser(user.id, {
      homeDir: linuxIdentity.homeDir,
      uid: linuxIdentity.uid,
      gid: linuxIdentity.gid,
      osProvisioned: linuxIdentity.osProvisioned,
      linuxPasswordHash: linuxIdentity.linuxPasswordHash || user.linuxPasswordHash || null,
    });

    const rawToken = generateSessionToken();
    const expiresAt = sessionExpiryMs(Boolean(rememberMe));
    const session = authStore.insertSession({
      id: crypto.randomUUID(),
      tokenHash: hashSessionToken(rawToken),
      userId: updatedUser.id,
      rememberMe: Boolean(rememberMe),
      createdAt: Date.now(),
      lastSeenAt: Date.now(),
      expiresAt,
      revoked: false,
    });

    setSessionCookie(res, rawToken, Boolean(rememberMe));
    return res.json({
      token: rawToken,
      sessionId: session.id,
      expiresAt,
      user: sanitizeUserForClient(updatedUser, ptyManager.countUserSessions(updatedUser.id)),
    });
  });

  // Logout: revoke session AND terminate all PTY processes bound to that session
  router.post('/logout', requireSession, (req, res) => {
    const session = req.authSession;
    authStore.revokeSession(session.id);
    ptyManager.closeSessionsByAuthSession(session.id);
    clearSessionCookie(res);
    return res.json({ ok: true });
  });

  // Renew session expiration
  router.post('/refresh', requireSession, (req, res) => {
    const nextExpiry = sessionExpiryMs(Boolean(req.authSession.rememberMe));
    authStore.touchSession(req.authSession.id, nextExpiry);
    return res.json({
      ok: true,
      expiresAt: nextExpiry,
      user: sanitizeUserForClient(req.authUser, ptyManager.countUserSessions(req.authUser.id)),
    });
  });

  // Current authenticated user profile
  router.get('/me', requireSession, (req, res) => {
    return res.json({
      user: sanitizeUserForClient(req.authUser, ptyManager.countUserSessions(req.authUser.id)),
      session: {
        id: req.authSession.id,
        expiresAt: req.authSession.expiresAt,
        rememberMe: req.authSession.rememberMe,
      },
    });
  });

  // Update own profile (displayName & preferred shell only — NEVER role/linuxUsername)
  router.patch('/me', requireSession, (req, res) => {
    const { displayName, shell } = req.body || {};
    const patch = {};
    if (typeof displayName === 'string' && displayName.trim()) {
      patch.displayName = displayName.trim().slice(0, 60);
    }
    if (typeof shell === 'string' && (shell.includes('bash') || shell.includes('zsh'))) {
      patch.shell = resolveShellPath(shell);
    }
    const updated = authStore.updateUser(req.authUser.id, patch);
    return res.json({
      user: sanitizeUserForClient(updated, ptyManager.countUserSessions(updated.id)),
    });
  });

  // Change own password (verifies current password + revokes other sessions)
  router.post('/me/password', requireSession, (req, res) => {
    const { currentPassword, newPassword } = req.body || {};
    if (!verifyPassword(currentPassword, req.authUser.passwordHash)) {
      return res.status(401).json({ error: 'Senha atual incorreta.' });
    }
    const pCheck = validatePassword(newPassword);
    if (!pCheck.ok) return res.status(400).json({ error: pCheck.error });

    let provisionedIdentity;
    try {
      provisionedIdentity = provisionLinuxUser(req.authUser.username, workspacesRootProvider(), req.authUser.shell, {
        password: newPassword,
        sudo: req.authUser.role === 'admin',
      });
    } catch (err) {
      return res.status(500).json({ error: err.message || 'Não foi possível atualizar a senha Linux.' });
    }
    authStore.updateUser(req.authUser.id, {
      passwordHash: hashPassword(newPassword),
      linuxPasswordHash: provisionedIdentity.linuxPasswordHash,
    });
    authStore.revokeUserSessions(req.authUser.id, req.authSession.id);
    return res.json({ ok: true });
  });

  // --- Admin Routes ---
  router.get('/admin/users', requireSession, requireAdmin, (_req, res) => {
    const users = authStore.listUsers().map((u) => ({
      ...sanitizeUserForClient(u, ptyManager.countUserSessions(u.id)),
      activeLoginSessions: authStore.countActiveUserSessions(u.id),
    }));
    return res.json({ users });
  });

  router.patch('/admin/users/:id', requireSession, requireAdmin, (req, res) => {
    const target = authStore.findUserById(req.params.id);
    if (!target) return res.status(404).json({ error: 'Usuário não encontrado.' });

    const { role, disabled } = req.body || {};
    const patch = {};
    if (role === 'admin' || role === 'user') {
      if (target.id === req.authUser.id && role !== 'admin') {
        return res.status(400).json({ error: 'Não é possível remover seu próprio acesso admin.' });
      }
      patch.role = role;
    }
    if (typeof disabled === 'boolean') {
      if (target.id === req.authUser.id && disabled) {
        return res.status(400).json({ error: 'Não é possível desativar sua própria conta.' });
      }
      patch.disabled = disabled;
    }

    if (patch.role && patch.role !== target.role && target.osProvisioned) {
      try {
        setLinuxSudoAccess(target.linuxUsername, patch.role === 'admin');
      } catch (err) {
        return res.status(500).json({ error: err.message || 'Não foi possível atualizar permissões Linux.' });
      }
    }
    const updated = authStore.updateUser(target.id, patch);
    if (updated.disabled) {
      authStore.revokeUserSessions(updated.id);
      ptyManager.closeSessionsByUser(updated.id);
    }
    return res.json({
      user: sanitizeUserForClient(updated, ptyManager.countUserSessions(updated.id)),
    });
  });

  router.delete('/admin/users/:id/sessions', requireSession, requireAdmin, (req, res) => {
    const target = authStore.findUserById(req.params.id);
    if (!target) return res.status(404).json({ error: 'Usuário não encontrado.' });
    const revoked = authStore.revokeUserSessions(target.id);
    const killed = ptyManager.closeSessionsByUser(target.id);
    return res.json({ ok: true, revokedSessions: revoked, closedTerminals: killed });
  });

  return { router, requireSession };
}

module.exports = { createAuthRouter, createAuthMiddleware, requireAdmin };
