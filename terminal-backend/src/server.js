'use strict';

require('dotenv').config();
const http = require('http');
const express = require('express');
const { WebSocketServer } = require('ws');
const { isOriginAllowed, getWorkspacesRoot } = require('./security');
const { AuthStore } = require('./db');
const { extractRequestToken, hashSessionToken } = require('./auth');
const { createAuthRouter } = require('./authRoutes');
const { provisionLinuxUser } = require('./linuxUsers');
const { createFsRouter } = require('./fsRoutes');
const { PtyManager } = require('./ptyManager');
const { QemuManager } = require('./qemuManager');

function createApp({ workspacesRootProvider = getWorkspacesRoot } = {}) {
  const MAX_WS_MESSAGE_BYTES = Number(process.env.MAX_WS_MESSAGE_BYTES || 65536);

  const authStore = new AuthStore(workspacesRootProvider());

  // /etc/passwd and /etc/shadow belong to the disposable container layer.
  // Recreate OS users at boot from persistent account records and password hashes.
  if (process.env.ALLOW_OS_USER_PROVISION !== 'false' && typeof process.getuid === 'function' && process.getuid() === 0) {
    for (const savedUser of authStore.listUsers()) {
      if (!savedUser.linuxPasswordHash) authStore.revokeUserSessions(savedUser.id);
      const identity = provisionLinuxUser(savedUser.username, workspacesRootProvider(), savedUser.shell, {
        passwordHash: savedUser.linuxPasswordHash || null,
        sudo: savedUser.role === 'admin',
      });
      authStore.updateUser(savedUser.id, {
        linuxUsername: identity.linuxUsername,
        homeDir: identity.homeDir,
        shell: identity.shell,
        uid: identity.uid,
        gid: identity.gid,
        osProvisioned: identity.osProvisioned,
      });
    }
  }

  const ptyManager = new PtyManager();
  const qemuManager = new QemuManager();
  const { router: authRouter, requireSession } = createAuthRouter({
    authStore,
    ptyManager,
    workspacesRootProvider,
  });

  const app = express();
  app.disable('x-powered-by');
  app.use(express.json({ limit: '4mb' }));

  // Strict CORS (never wildcard * on authenticated routes)
  app.use((req, res, next) => {
    const origin = req.headers.origin;
    if (origin) {
      if (!isOriginAllowed(origin)) {
        return res.status(403).json({ error: 'Origem não autorizada.' });
      }
      res.setHeader('Access-Control-Allow-Origin', origin);
      res.setHeader('Vary', 'Origin');
      res.setHeader('Access-Control-Allow-Credentials', 'true');
      res.setHeader('Access-Control-Allow-Headers', 'Authorization, Content-Type');
      res.setHeader('Access-Control-Allow-Methods', 'GET, POST, PATCH, DELETE, OPTIONS');
    }
    if (req.method === 'OPTIONS') return res.sendStatus(204);
    return next();
  });

  // Public health check for Railway
  app.get('/health', (_req, res) => {
    res.json({
      status: 'ok',
      service: 'codemobile-terminal-backend',
      authMode: 'multi-user-sessions',
      needsSetup: authStore.countUsers() === 0,
      uptimeSec: Math.round(process.uptime()),
      activeSessions: ptyManager.sessions.size,
      usersCount: authStore.countUsers(),
      qemu: { enabled: qemuManager.enabled },
    });
  });

  // Auth & admin account routes
  app.use('/api/auth', authRouter);
  app.use('/api', authRouter);

  // Authenticated user-scoped filesystem routes (uses req.authUser.homeDir)
  app.use('/api/fs', requireSession, createFsRouter());

  // QEMU lifecycle is authenticated and isolated by server-derived account ID.
  app.get('/api/qemu', requireSession, (req, res) => {
    res.json(qemuManager.status(req.authUser.id));
  });
  app.post('/api/qemu/start', requireSession, async (req, res) => {
    try { res.status(202).json(await qemuManager.start(req.authUser.id)); }
    catch (err) { res.status(503).json({ error: err.message || 'Não foi possível iniciar a VM.' }); }
  });
  app.post('/api/qemu/stop', requireSession, async (req, res) => {
    try {
      ptyManager.closeSessionsByUser(req.authUser.id, 'qemu');
      res.json(await qemuManager.stop(req.authUser.id));
    } catch (err) { res.status(500).json({ error: err.message || 'Não foi possível parar a VM.' }); }
  });

  const server = http.createServer(app);
  const wss = new WebSocketServer({
    noServer: true,
    maxPayload: MAX_WS_MESSAGE_BYTES,
  });

  server.on('upgrade', (req, socket, head) => {
    const parsedUrl = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
    if (parsedUrl.pathname !== '/ws/terminal') {
      socket.write('HTTP/1.1 404 Not Found\r\n\r\n');
      socket.destroy();
      return;
    }

    const origin = req.headers.origin;
    if (origin && !isOriginAllowed(origin)) {
      socket.write('HTTP/1.1 403 Forbidden\r\n\r\n');
      socket.destroy();
      return;
    }

    const token = extractRequestToken(req);
    if (!token) {
      socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n');
      socket.destroy();
      return;
    }
    const session = authStore.findSessionByTokenHash(hashSessionToken(token));
    if (!session) {
      socket.write('HTTP/1.1 401 Unauthorized\r\n\r\n');
      socket.destroy();
      return;
    }
    const user = authStore.findUserById(session.userId);
    if (!user || user.disabled) {
      socket.write('HTTP/1.1 403 Forbidden\r\n\r\n');
      socket.destroy();
      return;
    }

    wss.handleUpgrade(req, socket, head, (ws) => {
      wss.emit('connection', ws, req, user, session);
    });
  });

  function sendJson(ws, payload) {
    if (ws.readyState === ws.OPEN) {
      ws.send(JSON.stringify(payload));
    }
  }

  wss.on('connection', (ws, _req, authUser, authSession) => {
    const attachedListeners = new Map(); // sessionId -> listener

    ws.isAlive = true;
    ws.on('pong', () => {
      ws.isAlive = true;
    });

    sendJson(ws, {
      type: 'session_state',
      state: 'connected',
      linuxUsername: authUser.linuxUsername,
      homeDir: authUser.homeDir,
      message: `Autenticado como ${authUser.username} (Linux: ${authUser.linuxUsername}).`,
    });

    ws.on('message', async (raw) => {
      // Re-check session validity on every incoming message
      const liveSession = authStore.findSessionByTokenHash(authSession.tokenHash);
      const liveUser = authStore.findUserById(authUser.id);
      if (!liveSession || !liveUser || liveUser.disabled) {
        sendJson(ws, { type: 'error', message: 'Sessão encerrada ou expirada.' });
        ws.close(4001, 'Session revoked');
        return;
      }

      let msg;
      try {
        msg = JSON.parse(raw.toString('utf8'));
      } catch {
        sendJson(ws, { type: 'error', message: 'Mensagem JSON inválida.' });
        return;
      }
      if (!msg || typeof msg.type !== 'string') {
        sendJson(ws, { type: 'error', message: 'Campo type obrigatório.' });
        return;
      }

      switch (msg.type) {
        case 'ping': {
          sendJson(ws, { type: 'pong', ts: Date.now() });
          break;
        }

        case 'create_session': {
          try {
            // Identity and VM ownership always come from the authenticated session.
            const target = msg.target === 'qemu' ? 'qemu' : 'host';
            let sshConfig = null;
            if (target === 'qemu') {
              await qemuManager.start(liveUser.id);
              sshConfig = qemuManager.sshConfig(liveUser.id);
            }
            const session = ptyManager.createSession({
              authUser: liveUser,
              authSessionId: liveSession.id,
              target,
              sshConfig,
              cols: msg.cols || 80,
              rows: msg.rows || 24,
              onData: null,
              onExit: null,
            });
            const listener = {
              onData: (data) => sendJson(ws, { type: 'output', sessionId: session.id, data }),
              onExit: (exitCode, signal) => {
                attachedListeners.delete(session.id);
                sendJson(ws, {
                  type: 'session_state',
                  sessionId: session.id,
                  state: 'exited',
                  exitCode,
                  signal,
                });
              },
            };
            ptyManager.attachListener(session.id, liveUser.id, listener);
            attachedListeners.set(session.id, listener);
            sendJson(ws, {
              type: 'session_state',
              sessionId: session.id,
              state: 'ready',
              linuxUsername: liveUser.linuxUsername,
              homeDir: liveUser.homeDir,
              shell: session.shell,
              cols: session.cols,
              rows: session.rows,
            });
          } catch (err) {
            sendJson(ws, { type: 'error', message: err.message || 'Erro ao iniciar PTY Linux.' });
          }
          break;
        }

        case 'reconnect': {
          const { sessionId } = msg;
          if (typeof sessionId !== 'string') {
            sendJson(ws, { type: 'error', message: 'sessionId inválido.' });
            return;
          }
          const listener = {
            onData: (data) => sendJson(ws, { type: 'output', sessionId, data }),
            onExit: (exitCode, signal) => {
              attachedListeners.delete(sessionId);
              sendJson(ws, { type: 'session_state', sessionId, state: 'exited', exitCode, signal });
            },
          };
          // Enforces strict userId match so User A can NEVER attach to User B's PTY
          const session = ptyManager.attachListener(sessionId, liveUser.id, listener);
          if (!session) {
            sendJson(ws, { type: 'session_state', sessionId, state: 'not_found' });
            return;
          }
          attachedListeners.set(sessionId, listener);
          sendJson(ws, {
            type: 'session_state',
            sessionId: session.id,
            state: 'ready',
            linuxUsername: liveUser.linuxUsername,
            reconnected: true,
          });
          if (session.scrollback) {
            sendJson(ws, { type: 'output', sessionId: session.id, data: session.scrollback });
          }
          break;
        }

        case 'input': {
          const { sessionId, data } = msg;
          if (!attachedListeners.has(sessionId) || typeof data !== 'string') {
            sendJson(ws, { type: 'error', sessionId, message: 'Sessão inválida para entrada.' });
            return;
          }
          ptyManager.writeInput(sessionId, liveUser.id, data);
          break;
        }

        case 'resize': {
          const { sessionId, cols, rows } = msg;
          if (attachedListeners.has(sessionId)) {
            ptyManager.resize(sessionId, liveUser.id, cols, rows);
          }
          break;
        }

        case 'stop_qemu': {
          try {
            ptyManager.closeSessionsByUser(liveUser.id, 'qemu');
            const stopped = await qemuManager.stop(liveUser.id);
            sendJson(ws, { type: 'session_state', state: 'qemu_stopped', ...stopped });
          } catch (err) {
            sendJson(ws, { type: 'error', message: err.message || 'Não foi possível desligar a VM.' });
          }
          break;
        }

        case 'close_session': {
          const { sessionId } = msg;
          const listener = attachedListeners.get(sessionId);
          if (listener) {
            ptyManager.detachListener(sessionId, listener);
            ptyManager.closeSession(sessionId, liveUser.id);
            attachedListeners.delete(sessionId);
          }
          sendJson(ws, { type: 'session_state', sessionId, state: 'closed' });
          break;
        }

        default:
          sendJson(ws, { type: 'error', message: `Tipo desconhecido: ${msg.type}` });
      }
    });

    ws.on('close', () => {
      for (const [sessionId, listener] of attachedListeners.entries()) {
        ptyManager.detachListener(sessionId, listener);
      }
      attachedListeners.clear();
    });
  });

  const heartbeat = setInterval(() => {
    wss.clients.forEach((ws) => {
      if (!ws.isAlive) return ws.terminate();
      ws.isAlive = false;
      ws.ping();
    });
  }, 30000);
  if (typeof heartbeat.unref === 'function') heartbeat.unref();

  return { app, server, wss, authStore, ptyManager, heartbeat };
}

if (require.main === module) {
  const PORT = Number(process.env.PORT || 8080);
  const HOST = process.env.HOST || undefined;
  let instance;
  try {
    instance = createApp();
  } catch (err) {
    console.error('[CodeMobile Auth+PTY Backend] Startup error:', err);
    process.exit(1);
  }

  const shutdown = () => {
    clearInterval(instance.heartbeat);
    instance.ptyManager.shutdownAll();
    instance.qemuManager.shutdownAll();
    instance.wss.close();
    instance.server.close(() => process.exit(0));
  };
  process.on('SIGTERM', shutdown);
  process.on('SIGINT', shutdown);
  process.on('unhandledRejection', (reason) => {
    console.error('[CodeMobile Auth+PTY Backend] Unhandled rejection:', reason);
  });

  instance.server.on('error', (err) => {
    console.error('[CodeMobile Auth+PTY Backend] Server listen error:', err);
    process.exit(1);
  });

  const onListening = () => {
    const addr = instance.server.address();
    const bindInfo = typeof addr === 'string' ? addr : `${addr.address}:${addr.port}`;
    console.log(`[CodeMobile Auth+PTY Backend] Listening on ${bindInfo}`);
    console.log(`[CodeMobile Auth+PTY Backend] Workspaces root: ${getWorkspacesRoot()}`);
  };

  if (HOST) {
    instance.server.listen(PORT, HOST, onListening);
  } else {
    // Omitting host enables dual-stack (IPv6 + IPv4) on Linux so Railway's proxy always connects
    instance.server.listen(PORT, onListening);
  }
}

module.exports = { createApp };
