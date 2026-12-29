'use strict';

const crypto = require('crypto');

const SESSION_TTL_SHORT_MS = Number(process.env.SESSION_TTL_SHORT_MS || 24 * 60 * 60 * 1000); // 24h
const SESSION_TTL_LONG_MS = Number(process.env.SESSION_TTL_LONG_MS || 30 * 24 * 60 * 60 * 1000); // 30d
const SESSION_COOKIE_NAME = 'cm_session';

const SCRYPT_PARAMS = { N: 16384, r: 8, p: 1, keyLen: 64 };

function hashPassword(plainPassword) {
  const salt = crypto.randomBytes(16).toString('hex');
  const derived = crypto.scryptSync(plainPassword, salt, SCRYPT_PARAMS.keyLen, {
    N: SCRYPT_PARAMS.N,
    r: SCRYPT_PARAMS.r,
    p: SCRYPT_PARAMS.p,
  });
  return `scrypt$${SCRYPT_PARAMS.N}$${SCRYPT_PARAMS.r}$${SCRYPT_PARAMS.p}$${salt}$${derived.toString('hex')}`;
}

function verifyPassword(plainPassword, storedHash) {
  if (typeof plainPassword !== 'string' || typeof storedHash !== 'string') return false;
  const parts = storedHash.split('$');
  if (parts.length !== 6 || parts[0] !== 'scrypt') return false;
  const N = Number(parts[1]);
  const r = Number(parts[2]);
  const p = Number(parts[3]);
  const salt = parts[4];
  const expectedHex = parts[5];
  if (!N || !r || !p || !salt || !expectedHex) return false;

  try {
    const expected = Buffer.from(expectedHex, 'hex');
    const derived = crypto.scryptSync(plainPassword, salt, expected.length, { N, r, p });
    return derived.length === expected.length && crypto.timingSafeEqual(derived, expected);
  } catch {
    return false;
  }
}

function generateSessionToken() {
  return crypto.randomBytes(32).toString('base64url');
}

function hashSessionToken(token) {
  return crypto.createHash('sha256').update(String(token || ''), 'utf8').digest('hex');
}

function sessionExpiryMs(rememberMe) {
  return Date.now() + (rememberMe ? SESSION_TTL_LONG_MS : SESSION_TTL_SHORT_MS);
}

function sanitizeUserForClient(user, activeTerminalCount = 0) {
  return {
    id: user.id,
    username: user.username,
    email: user.email,
    displayName: user.displayName,
    role: user.role,
    linuxUsername: user.linuxUsername,
    homeDir: user.homeDir,
    shell: user.shell || '/bin/bash',
    osProvisioned: Boolean(user.osProvisioned),
    uid: typeof user.uid === 'number' ? user.uid : null,
    gid: typeof user.gid === 'number' ? user.gid : null,
    disabled: Boolean(user.disabled),
    activeTerminalCount,
    createdAt: user.createdAt,
  };
}

function parseCookies(cookieHeader) {
  const out = {};
  if (typeof cookieHeader !== 'string' || !cookieHeader) return out;
  for (const part of cookieHeader.split(';')) {
    const idx = part.indexOf('=');
    if (idx <= 0) continue;
    const k = part.slice(0, idx).trim();
    const v = part.slice(idx + 1).trim();
    out[k] = decodeURIComponent(v);
  }
  return out;
}

function extractRequestToken(req) {
  const auth = req.headers && req.headers.authorization;
  if (typeof auth === 'string' && auth.startsWith('Bearer ')) {
    const token = auth.slice(7).trim();
    if (token) return token;
  }
  const cookies = parseCookies(req.headers && req.headers.cookie);
  if (cookies[SESSION_COOKIE_NAME]) {
    return cookies[SESSION_COOKIE_NAME];
  }
  return '';
}

function setSessionCookie(res, token, rememberMe) {
  const maxAgeSec = Math.floor((rememberMe ? SESSION_TTL_LONG_MS : SESSION_TTL_SHORT_MS) / 1000);
  res.setHeader(
    'Set-Cookie',
    `${SESSION_COOKIE_NAME}=${encodeURIComponent(token)}; Path=/; HttpOnly; Secure; SameSite=None; Partitioned; Max-Age=${maxAgeSec}`
  );
}

function clearSessionCookie(res) {
  res.setHeader(
    'Set-Cookie',
    `${SESSION_COOKIE_NAME}=; Path=/; HttpOnly; Secure; SameSite=None; Partitioned; Max-Age=0`
  );
}

function validateUsername(raw) {
  const clean = String(raw || '').trim().toLowerCase();
  if (!/^[a-z][a-z0-9_.-]{2,24}$/.test(clean)) {
    return { ok: false, error: 'Usuário deve ter 3–25 caracteres (letras minúsculas, números, _, . ou -).' };
  }
  return { ok: true, value: clean };
}

function validateEmail(raw) {
  const clean = String(raw || '').trim().toLowerCase();
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(clean) || clean.length > 120) {
    return { ok: false, error: 'Informe um e-mail válido.' };
  }
  return { ok: true, value: clean };
}

function validatePassword(raw) {
  if (typeof raw !== 'string' || raw.length < 8) {
    return { ok: false, error: 'A senha deve ter pelo menos 8 caracteres.' };
  }
  if (raw.length > 128) {
    return { ok: false, error: 'A senha excede o limite de 128 caracteres.' };
  }
  if (/[\\r\\n\\0]/.test(raw)) {
    return { ok: false, error: 'A senha não pode conter quebras de linha ou caracteres nulos.' };
  }
  return { ok: true };
}

module.exports = {
  SESSION_COOKIE_NAME,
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
};
