'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { createApp } = require('../src/server');

async function request(baseUrl, method, route, { token, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const res = await fetch(`${baseUrl}${route}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    json = null;
  }
  return { status: res.status, headers: res.headers, json, text };
}

test('full HTTP multi-user auth, isolation, admin RBAC, and session revocation flow', async () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'cm-api-test-'));
  const prevProvision = process.env.ALLOW_OS_USER_PROVISION;
  const prevReg = process.env.ALLOW_PUBLIC_REGISTRATION;
  process.env.ALLOW_OS_USER_PROVISION = 'false';
  process.env.ALLOW_PUBLIC_REGISTRATION = 'true';

  const instance = createApp({ workspacesRootProvider: () => tmpRoot });
  await new Promise((resolve) => instance.server.listen(0, '127.0.0.1', resolve));
  const { port } = instance.server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    // 1. Health & bootstrap status before any user exists
    const health = await request(baseUrl, 'GET', '/health');
    assert.equal(health.status, 200);
    assert.equal(health.json.needsSetup, true);
    assert.equal(health.json.usersCount, 0);

    const bootstrap = await request(baseUrl, 'GET', '/api/auth/bootstrap-status');
    assert.equal(bootstrap.status, 200);
    assert.equal(bootstrap.json.needsSetup, true);

    // 2. Protected routes reject unauthenticated access
    const unauthMe = await request(baseUrl, 'GET', '/api/auth/me');
    assert.equal(unauthMe.status, 401);
    const unauthFs = await request(baseUrl, 'GET', '/api/fs/list');
    assert.equal(unauthFs.status, 401);

    // 3. First registered user automatically becomes admin with cm_* Linux identity
    const regAdmin = await request(baseUrl, 'POST', '/api/auth/register', {
      body: {
        username: 'admin1',
        email: 'admin1@codemobile.local',
        password: 'AdminPassword!123',
        displayName: 'Administrador',
        rememberMe: true,
      },
    });
    assert.equal(regAdmin.status, 201);
    assert.equal(regAdmin.json.user.role, 'admin');
    assert.equal(regAdmin.json.user.linuxUsername, 'cm_admin1');
    const adminToken = regAdmin.json.token;
    assert.ok(adminToken && adminToken.length >= 32);

    // Cookie must be HttpOnly
    const setCookie = regAdmin.headers.get('set-cookie') || '';
    assert.ok(setCookie.includes('HttpOnly'));

    // 4. Bootstrap is now complete
    const bootstrapAfter = await request(baseUrl, 'GET', '/api/auth/bootstrap-status');
    assert.equal(bootstrapAfter.json.needsSetup, false);

    // 5. Second registered user gets standard 'user' role and separate homeDir
    const regUser = await request(baseUrl, 'POST', '/api/auth/register', {
      body: {
        username: 'devuser',
        email: 'dev@codemobile.local',
        password: 'DevPassword!456',
        displayName: 'Dev User',
        rememberMe: false,
      },
    });
    assert.equal(regUser.status, 201);
    assert.equal(regUser.json.user.role, 'user');
    assert.equal(regUser.json.user.linuxUsername, 'cm_devuser');
    assert.notEqual(regUser.json.user.homeDir, regAdmin.json.user.homeDir);
    const userId = regUser.json.user.id;
    const userToken = regUser.json.token;

    // 6. Wrong password is rejected with 401
    const badLogin = await request(baseUrl, 'POST', '/api/auth/login', {
      body: { identifier: 'devuser', password: 'WrongPassword!' },
    });
    assert.equal(badLogin.status, 401);

    // 7. Login by email succeeds
    const emailLogin = await request(baseUrl, 'POST', '/api/auth/login', {
      body: { identifier: 'dev@codemobile.local', password: 'DevPassword!456', rememberMe: true },
    });
    assert.equal(emailLogin.status, 200);
    assert.equal(emailLogin.json.user.username, 'devuser');
    const userToken2 = emailLogin.json.token;

    // 8. Cross-user file isolation (even if client passes another user's userId or ../)
    const adminWrite = await request(baseUrl, 'POST', '/api/fs/write', {
      token: adminToken,
      body: { path: 'segredo.txt', content: 'somente-admin', userId },
    });
    assert.equal(adminWrite.status, 200);

    const userList = await request(baseUrl, 'GET', `/api/fs/list?userId=${regAdmin.json.user.id}`, {
      token: userToken,
    });
    assert.equal(userList.status, 200);
    assert.equal(userList.json.linuxUsername, 'cm_devuser');
    assert.equal(userList.json.entries.some((e) => e.path === 'segredo.txt'), false);

    const userTraversal = await request(
      baseUrl,
      'GET',
      '/api/fs/read?path=../cm_admin1/segredo.txt',
      { token: userToken }
    );
    assert.equal(userTraversal.status, 404);

    // 9. Admin RBAC: devuser gets 403, admin gets 200
    const userAdminList = await request(baseUrl, 'GET', '/api/admin/users', { token: userToken });
    assert.equal(userAdminList.status, 403);

    const adminList = await request(baseUrl, 'GET', '/api/admin/users', { token: adminToken });
    assert.equal(adminList.status, 200);
    assert.equal(adminList.json.users.length, 2);

    // 10. Profile update ignores role/linuxUsername tampering
    const patchProfile = await request(baseUrl, 'PATCH', '/api/auth/me', {
      token: userToken,
      body: { displayName: 'Dev Atualizado', shell: '/bin/zsh', role: 'admin', linuxUsername: 'root' },
    });
    assert.equal(patchProfile.status, 200);
    assert.equal(patchProfile.json.user.displayName, 'Dev Atualizado');
    assert.equal(patchProfile.json.user.role, 'user');
    assert.equal(patchProfile.json.user.linuxUsername, 'cm_devuser');

    // 11. Password change revokes other sessions for the same user
    const changePw = await request(baseUrl, 'POST', '/api/auth/me/password', {
      token: userToken,
      body: { currentPassword: 'DevPassword!456', newPassword: 'NewDevPassword!789' },
    });
    assert.equal(changePw.status, 200);

    const staleSession = await request(baseUrl, 'GET', '/api/auth/me', { token: userToken2 });
    assert.equal(staleSession.status, 401);

    // 12. Session refresh succeeds for active session
    const refresh = await request(baseUrl, 'POST', '/api/auth/refresh', { token: userToken });
    assert.equal(refresh.status, 200);
    assert.equal(refresh.json.ok, true);

    // 13. Logout revokes session immediately
    const logout = await request(baseUrl, 'POST', '/api/auth/logout', { token: userToken });
    assert.equal(logout.status, 200);

    const afterLogout = await request(baseUrl, 'GET', '/api/auth/me', { token: userToken });
    assert.equal(afterLogout.status, 401);
  } finally {
    clearInterval(instance.heartbeat);
    instance.ptyManager.shutdownAll();
    await new Promise((resolve) => instance.server.close(resolve));
    fs.rmSync(tmpRoot, { recursive: true, force: true });
    if (prevProvision === undefined) delete process.env.ALLOW_OS_USER_PROVISION;
    else process.env.ALLOW_OS_USER_PROVISION = prevProvision;
    if (prevReg === undefined) delete process.env.ALLOW_PUBLIC_REGISTRATION;
    else process.env.ALLOW_PUBLIC_REGISTRATION = prevReg;
  }
});
