'use strict';

const fs = require('fs');
const path = require('path');

function getStorePath(baseRoot) {
  const authDir = path.join(path.resolve(baseRoot), '.auth');
  fs.mkdirSync(authDir, { recursive: true, mode: 0o700 });
  return path.join(authDir, 'store.json');
}

function emptyStore() {
  return { version: 1, users: [], sessions: [] };
}

class AuthStore {
  constructor(baseRoot) {
    this.baseRoot = path.resolve(baseRoot);
    this.filePath = getStorePath(this.baseRoot);
    this.data = this._load();
  }

  _load() {
    if (!fs.existsSync(this.filePath)) {
      return emptyStore();
    }
    try {
      const raw = fs.readFileSync(this.filePath, 'utf8');
      const parsed = JSON.parse(raw);
      return {
        version: 1,
        users: Array.isArray(parsed.users) ? parsed.users : [],
        sessions: Array.isArray(parsed.sessions) ? parsed.sessions : [],
      };
    } catch {
      return emptyStore();
    }
  }

  _save() {
    const tmp = `${this.filePath}.${process.pid}.${Date.now()}.tmp`;
    fs.writeFileSync(tmp, JSON.stringify(this.data, null, 2), { encoding: 'utf8', mode: 0o600 });
    fs.renameSync(tmp, this.filePath);
  }

  countUsers() {
    return this.data.users.length;
  }

  listUsers() {
    return this.data.users.map((u) => ({ ...u }));
  }

  findUserById(id) {
    return this.data.users.find((u) => u.id === id) || null;
  }

  findUserByLogin(identifier) {
    const needle = String(identifier || '').trim().toLowerCase();
    if (!needle) return null;
    return (
      this.data.users.find(
        (u) => u.username.toLowerCase() === needle || u.email.toLowerCase() === needle
      ) || null
    );
  }

  insertUser(user) {
    this.data.users.push(user);
    this._save();
    return user;
  }

  updateUser(id, patch) {
    const idx = this.data.users.findIndex((u) => u.id === id);
    if (idx < 0) return null;
    this.data.users[idx] = { ...this.data.users[idx], ...patch, updatedAt: Date.now() };
    this._save();
    return this.data.users[idx];
  }

  insertSession(session) {
    this.data.sessions.push(session);
    this._pruneExpired();
    this._save();
    return session;
  }

  findSessionByTokenHash(tokenHash) {
    const now = Date.now();
    const s = this.data.sessions.find((item) => item.tokenHash === tokenHash && !item.revoked);
    if (!s) return null;
    if (s.expiresAt <= now) {
      s.revoked = true;
      this._save();
      return null;
    }
    return s;
  }

  touchSession(sessionId, newExpiresAt) {
    const s = this.data.sessions.find((item) => item.id === sessionId);
    if (!s) return null;
    s.lastSeenAt = Date.now();
    if (newExpiresAt) s.expiresAt = newExpiresAt;
    this._save();
    return s;
  }

  revokeSession(sessionId) {
    const s = this.data.sessions.find((item) => item.id === sessionId);
    if (!s) return false;
    s.revoked = true;
    this._save();
    return true;
  }

  revokeUserSessions(userId, exceptSessionId = null) {
    let count = 0;
    for (const s of this.data.sessions) {
      if (s.userId === userId && !s.revoked && s.id !== exceptSessionId) {
        s.revoked = true;
        count++;
      }
    }
    if (count > 0) this._save();
    return count;
  }

  countActiveUserSessions(userId) {
    const now = Date.now();
    return this.data.sessions.filter(
      (s) => s.userId === userId && !s.revoked && s.expiresAt > now
    ).length;
  }

  _pruneExpired() {
    const cutoff = Date.now() - 24 * 60 * 60 * 1000;
    this.data.sessions = this.data.sessions.filter(
      (s) => !s.revoked || s.lastSeenAt > cutoff
    );
  }
}

module.exports = { AuthStore };
