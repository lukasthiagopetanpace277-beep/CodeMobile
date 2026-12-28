'use strict';

const crypto = require('crypto');
const fs = require('fs');
const path = require('path');

const SAFE_ID_REGEX = /^[a-zA-Z0-9_-]{1,64}$/;

function getConfiguredToken() {
  return (process.env.TERMINAL_AUTH_TOKEN || '').trim();
}

function timingSafeMatch(provided, expected) {
  if (typeof provided !== 'string' || typeof expected !== 'string' || !expected) {
    return false;
  }
  const a = Buffer.from(provided, 'utf8');
  const b = Buffer.from(expected, 'utf8');
  if (a.length !== b.length) {
    // Still execute timingSafeEqual with equal-length buffers
    crypto.timingSafeEqual(b, b);
    return false;
  }
  return crypto.timingSafeEqual(a, b);
}

function extractBearerToken(req) {
  const authHeader = req.headers && req.headers.authorization;
  if (typeof authHeader === 'string' && authHeader.startsWith('Bearer ')) {
    return authHeader.slice(7).trim();
  }
  return '';
}

function verifyTokenValue(token) {
  const expected = getConfiguredToken();
  if (!expected) {
    return { ok: false, status: 503, error: 'TERMINAL_AUTH_TOKEN não configurado no servidor.' };
  }
  if (!timingSafeMatch(token, expected)) {
    return { ok: false, status: 401, error: 'Token de autenticação inválido ou ausente.' };
  }
  return { ok: true };
}

function requireAuthMiddleware(req, res, next) {
  const token = extractBearerToken(req);
  const check = verifyTokenValue(token);
  if (!check.ok) {
    return res.status(check.status).json({ error: check.error });
  }
  return next();
}

function sanitizeId(raw, fallback) {
  if (typeof raw !== 'string') return fallback;
  const trimmed = raw.trim();
  if (!SAFE_ID_REGEX.test(trimmed)) return null;
  return trimmed;
}

function getWorkspacesRoot() {
  const root = process.env.WORKSPACES_ROOT || path.resolve(process.cwd(), 'data', 'workspaces');
  return path.resolve(root);
}

function ensureProjectDir(userId, projectId, baseRoot = getWorkspacesRoot()) {
  const safeUser = sanitizeId(userId, null);
  const safeProject = sanitizeId(projectId, null);
  if (!safeUser || !safeProject) {
    throw new Error('Identificador de usuário ou projeto inválido.');
  }

  const resolvedRoot = path.resolve(baseRoot);
  const userDir = path.resolve(resolvedRoot, safeUser);
  const projectDir = path.resolve(userDir, safeProject);

  if (!userDir.startsWith(resolvedRoot + path.sep) || !projectDir.startsWith(userDir + path.sep)) {
    throw new Error('Acesso fora do diretório autorizado.');
  }

  fs.mkdirSync(projectDir, { recursive: true });
  return { userId: safeUser, projectId: safeProject, projectDir };
}

function resolveInsideProject(projectDir, relativePath) {
  const root = path.resolve(projectDir);
  const cleaned = typeof relativePath === 'string'
    ? relativePath.replace(/\\/g, '/').trim().replace(/^\/+/, '')
    : '';
  const candidate = path.resolve(root, cleaned || '.');

  if (candidate !== root && !candidate.startsWith(root + path.sep)) {
    return null;
  }

  // Guard against symlink escapes if target or parent exists
  const checkPath = fs.existsSync(candidate) ? candidate : findNearestExistingParent(candidate, root);
  if (checkPath) {
    const realRoot = fs.realpathSync(root);
    const realTarget = fs.realpathSync(checkPath);
    if (realTarget !== realRoot && !realTarget.startsWith(realRoot + path.sep)) {
      return null;
    }
  }
  return candidate;
}

function findNearestExistingParent(targetPath, stopRoot) {
  let cur = path.dirname(targetPath);
  while (cur.startsWith(stopRoot) && cur !== path.dirname(cur)) {
    if (fs.existsSync(cur)) return cur;
    cur = path.dirname(cur);
  }
  return fs.existsSync(stopRoot) ? stopRoot : null;
}

function isOriginAllowed(origin) {
  if (!origin) return true; // Native mobile clients send no Origin header
  const allowedRaw = (process.env.ALLOWED_ORIGINS || '').trim();
  if (!allowedRaw) return false;
  const allowlist = allowedRaw.split(',').map((s) => s.trim()).filter(Boolean);
  return allowlist.includes(origin);
}

module.exports = {
  getConfiguredToken,
  timingSafeMatch,
  extractBearerToken,
  verifyTokenValue,
  requireAuthMiddleware,
  sanitizeId,
  getWorkspacesRoot,
  ensureProjectDir,
  resolveInsideProject,
  isOriginAllowed,
};
