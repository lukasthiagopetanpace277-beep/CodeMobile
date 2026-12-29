'use strict';

const crypto = require('crypto');
const pty = require('node-pty');
const { resolveShellPath } = require('./linuxUsers');

const MAX_SESSIONS_PER_USER = Number(process.env.MAX_SESSIONS_PER_USER || 4);
const MAX_TOTAL_SESSIONS = Number(process.env.MAX_TOTAL_SESSIONS || 32);
const SESSION_IDLE_TIMEOUT_MS = Number(process.env.SESSION_IDLE_TIMEOUT_MS || 30 * 60 * 1000);
const SCROLLBACK_LIMIT_CHARS = 32 * 1024;

class PtyManager {
  constructor() {
    this.sessions = new Map();
    this.reaper = setInterval(() => this.cleanupIdleSessions(), 60 * 1000);
    if (typeof this.reaper.unref === 'function') this.reaper.unref();
  }

  countUserSessions(userId) {
    let count = 0;
    for (const s of this.sessions.values()) {
      if (s.userId === userId) count++;
    }
    return count;
  }

  /**
   * Spawns a real Linux PTY strictly bound to the server-authenticated user identity.
   * When osProvisioned uid/gid exist and host runs privileged spawner, node-pty drops
   * child process privileges to that exact individual Linux user account.
   */
  createSession({ authUser, authSessionId, cols = 80, rows = 24, onData, onExit, target = 'host', sshConfig = null }) {
    if (!authUser || !authUser.id || !authUser.homeDir) {
      throw new Error('Identidade autenticada inválida.');
    }
    if (this.sessions.size >= MAX_TOTAL_SESSIONS) {
      throw new Error('Limite global de sessões simultâneas atingido.');
    }
    if (this.countUserSessions(authUser.id) >= MAX_SESSIONS_PER_USER) {
      throw new Error(`Limite de ${MAX_SESSIONS_PER_USER} sessões por usuário atingido.`);
    }

    const sessionId = crypto.randomUUID();
    const safeCols = clampInt(cols, 20, 240, 80);
    const safeRows = clampInt(rows, 5, 100, 24);
    if (target !== 'host' && target !== 'qemu') throw new Error('Destino de terminal inválido.');
    if (target === 'qemu' && (!sshConfig || sshConfig.host !== '127.0.0.1' || !Number.isInteger(sshConfig.port) || sshConfig.port < 1 || sshConfig.port > 65535 || typeof sshConfig.privateKey !== 'string')) {
      throw new Error('Configuração SSH da VM inválida.');
    }
    const shell = target === 'qemu' ? 'ssh' : resolveShellPath(authUser.shell || '/bin/bash');
    const commandArgs = target === 'qemu' ? [
      '-tt', '-e', 'none',
      '-F', '/dev/null',
      '-i', sshConfig.privateKey,
      '-p', String(sshConfig.port),
      '-o', 'BatchMode=yes',
      '-o', 'IdentitiesOnly=yes',
      '-o', 'StrictHostKeyChecking=no',
      '-o', 'UserKnownHostsFile=/dev/null',
      '-o', 'PermitLocalCommand=no',
      '-o', 'ProxyCommand=none',
      '-o', 'ProxyJump=none',
      '-o', 'ClearAllForwardings=yes',
      '-o', 'ConnectTimeout=10',
      '-o', 'ServerAliveInterval=20',
      '-o', 'ServerAliveCountMax=3',
      'ubuntu@127.0.0.1'
    ] : ['-l'];

    // Clean environment with zero backend secrets leaked
    const cleanEnv = {
      HOME: authUser.homeDir,
      PWD: authUser.homeDir,
      USER: authUser.linuxUsername,
      LOGNAME: authUser.linuxUsername,
      SHELL: shell,
      TERM: 'xterm-256color',
      COLORTERM: 'truecolor',
      LANG: 'C.UTF-8',
      PATH: '/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin',
    };

    const spawnOpts = {
      name: 'xterm-256color',
      cols: safeCols,
      rows: safeRows,
      cwd: authUser.homeDir,
      env: cleanEnv,
    };

    // Drop privileges to the exact individual Linux OS UID/GID when provisioned
    const runningAsRoot = typeof process.getuid === 'function' && process.getuid() === 0;
    if (target === 'host' && runningAsRoot && (typeof authUser.uid !== 'number' || typeof authUser.gid !== 'number')) {
      throw new Error('Conta Linux ainda não está provisionada com UID/GID próprios. Entre novamente na conta.');
    }
    if (target === 'host' && runningAsRoot && typeof authUser.uid === 'number' && typeof authUser.gid === 'number') {
      spawnOpts.uid = authUser.uid;
      spawnOpts.gid = authUser.gid;
    }

    const ptyProcess = pty.spawn(shell, commandArgs, spawnOpts);

    const session = {
      id: sessionId,
      userId: authUser.id,
      authSessionId,
      linuxUsername: authUser.linuxUsername,
      cwd: authUser.homeDir,
      shell: target === 'qemu' ? 'SSH Ubuntu VM' : shell,
      target,
      pty: ptyProcess,
      cols: safeCols,
      rows: safeRows,
      scrollback: '',
      listeners: new Set(),
      createdAt: Date.now(),
      lastActivity: Date.now(),
      closed: false,
    };

    if (onData) session.listeners.add({ onData, onExit });

    ptyProcess.onData((chunk) => {
      session.lastActivity = Date.now();
      session.scrollback += chunk;
      if (session.scrollback.length > SCROLLBACK_LIMIT_CHARS) {
        session.scrollback = session.scrollback.slice(-SCROLLBACK_LIMIT_CHARS);
      }
      for (const listener of session.listeners) {
        try {
          listener.onData(chunk);
        } catch {
          // Detached listener
        }
      }
    });

    ptyProcess.onExit(({ exitCode, signal }) => {
      session.closed = true;
      for (const listener of session.listeners) {
        try {
          if (listener.onExit) listener.onExit(exitCode, signal);
        } catch {
          // Detached listener
        }
      }
      this.sessions.delete(sessionId);
    });

    this.sessions.set(sessionId, session);
    return session;
  }

  attachListener(sessionId, userId, listener) {
    const session = this.sessions.get(sessionId);
    if (!session || session.closed || session.userId !== userId) {
      return null;
    }
    session.lastActivity = Date.now();
    session.listeners.add(listener);
    return session;
  }

  detachListener(sessionId, listener) {
    const session = this.sessions.get(sessionId);
    if (!session) return;
    session.listeners.delete(listener);
  }

  writeInput(sessionId, userId, data) {
    const session = this.sessions.get(sessionId);
    if (!session || session.closed || session.userId !== userId) return false;
    session.lastActivity = Date.now();
    session.pty.write(data);
    return true;
  }

  resize(sessionId, userId, cols, rows) {
    const session = this.sessions.get(sessionId);
    if (!session || session.closed || session.userId !== userId) return false;
    const safeCols = clampInt(cols, 20, 240, session.cols);
    const safeRows = clampInt(rows, 5, 100, session.rows);
    session.cols = safeCols;
    session.rows = safeRows;
    session.lastActivity = Date.now();
    try {
      session.pty.resize(safeCols, safeRows);
      return true;
    } catch {
      return false;
    }
  }

  closeSession(sessionId, userId) {
    const session = this.sessions.get(sessionId);
    if (!session) return false;
    if (userId && session.userId !== userId) return false;
    session.closed = true;
    this.sessions.delete(sessionId);
    try {
      session.pty.kill();
    } catch {
      // Already exited
    }
    return true;
  }

  closeSessionsByAuthSession(authSessionId) {
    let killed = 0;
    for (const [id, session] of Array.from(this.sessions.entries())) {
      if (session.authSessionId === authSessionId) {
        if (this.closeSession(id, null)) killed++;
      }
    }
    return killed;
  }

  closeSessionsByUser(userId, target = null) {
    let killed = 0;
    for (const [id, session] of Array.from(this.sessions.entries())) {
      if (session.userId === userId && (!target || session.target === target)) {
        if (this.closeSession(id, null)) killed++;
      }
    }
    return killed;
  }

  cleanupIdleSessions() {
    const now = Date.now();
    for (const [id, session] of Array.from(this.sessions.entries())) {
      if (now - session.lastActivity > SESSION_IDLE_TIMEOUT_MS) {
        this.closeSession(id, null);
      }
    }
  }

  shutdownAll() {
    clearInterval(this.reaper);
    for (const id of Array.from(this.sessions.keys())) {
      this.closeSession(id, null);
    }
  }
}

function clampInt(val, min, max, fallback) {
  const num = Number(val);
  if (!Number.isFinite(num)) return fallback;
  return Math.max(min, Math.min(max, Math.round(num)));
}

module.exports = { PtyManager };
