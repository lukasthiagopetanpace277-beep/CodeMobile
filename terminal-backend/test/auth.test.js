'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const {
  hashPassword,
  verifyPassword,
  generateSessionToken,
  hashSessionToken,
  validateUsername,
  validateEmail,
  validatePassword,
} = require('../src/auth');
const { AuthStore } = require('../src/db');
const { deriveLinuxUsername, provisionLinuxUser } = require('../src/linuxUsers');
const { resolveInsideProject } = require('../src/security');

test('scrypt password hashing verifies correct password and rejects wrong one', () => {
  const hash = hashPassword('MinhaSenhaForte!2026');
  assert.ok(hash.startsWith('scrypt$'));
  assert.ok(!hash.includes('MinhaSenhaForte'));
  assert.equal(verifyPassword('MinhaSenhaForte!2026', hash), true);
  assert.equal(verifyPassword('SenhaErrada', hash), false);
});

test('validators enforce username, email, and password constraints', () => {
  assert.equal(validateUsername('joao_dev').ok, true);
  assert.equal(validateUsername('../root').ok, false);
  assert.equal(validateEmail('dev@exemplo.com').ok, true);
  assert.equal(validateEmail('invalido').ok, false);
  assert.equal(validatePassword('1234567').ok, false);
  assert.equal(validatePassword('12345678').ok, true);
  assert.equal(validatePassword('senha\nquebrada').ok, false);
});

test('multi-user AuthStore isolates accounts, enforces token hashes, and revokes sessions', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'cm-auth-test-'));
  try {
    const store = new AuthStore(tmpRoot);
    assert.equal(store.countUsers(), 0);

    const linux1 = provisionLinuxUser('usuario1', tmpRoot);
    const linux2 = provisionLinuxUser('usuario2', tmpRoot);
    assert.equal(linux1.linuxUsername, 'cm_usuario1');
    assert.equal(linux2.linuxUsername, 'cm_usuario2');
    assert.notEqual(linux1.homeDir, linux2.homeDir);

    // Cross-user path traversal must be blocked
    assert.equal(resolveInsideProject(linux1.homeDir, '../cm_usuario2/secret.txt'), null);
    assert.equal(resolveInsideProject(linux2.homeDir, '../../etc/passwd'), null);

    // Write private file for usuario1 and confirm isolated path
    const secretFile = path.join(linux1.homeDir, 'privado.txt');
    fs.writeFileSync(secretFile, 'segredo-1', 'utf8');
    assert.equal(fs.existsSync(path.join(linux2.homeDir, 'privado.txt')), false);

    const u1 = store.insertUser({
      id: 'u-1',
      username: 'usuario1',
      email: 'u1@test.com',
      displayName: 'Usuário 1',
      passwordHash: hashPassword('SenhaUm!123'),
      role: 'admin',
      linuxUsername: linux1.linuxUsername,
      homeDir: linux1.homeDir,
      shell: '/bin/bash',
      disabled: false,
      createdAt: Date.now(),
      updatedAt: Date.now(),
    });

    store.updateUser(u1.id, { linuxPasswordHash: '$y$j9T$example$hash' });
    const reloadedStore = new AuthStore(tmpRoot);
    assert.equal(reloadedStore.findUserById(u1.id).linuxPasswordHash, '$y$j9T$example$hash');

    const token = generateSessionToken();
    const tokenHash = hashSessionToken(token);
    assert.notEqual(token, tokenHash);

    const session = store.insertSession({
      id: 's-1',
      tokenHash,
      userId: u1.id,
      rememberMe: true,
      createdAt: Date.now(),
      lastSeenAt: Date.now(),
      expiresAt: Date.now() + 60_000,
      revoked: false,
    });

    assert.equal(store.findSessionByTokenHash(tokenHash)?.userId, 'u-1');
    assert.equal(store.findSessionByTokenHash(hashSessionToken('wrong-token')), null);

    // Revoke session simulates logout
    store.revokeSession(session.id);
    assert.equal(store.findSessionByTokenHash(tokenHash), null);
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test('deriveLinuxUsername sanitizes input into safe cm_* POSIX identifier', () => {
  assert.equal(deriveLinuxUsername('Maria.Silva'), 'cm_maria_silva');
  assert.equal(deriveLinuxUsername('root'), 'cm_root');
  assert.ok(/^cm_[a-z]/.test(deriveLinuxUsername('123user')));
});

test('Linux account accepts the CodeMobile password with sudo and restores from persisted hash', {
  skip: process.getuid() !== 0 || process.env.RUN_LINUX_ACCOUNT_TESTS !== 'true',
}, () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'cm-sudo-test-'));
  const previousProvision = process.env.ALLOW_OS_USER_PROVISION;
  const username = 'ci_sudo_test';
  const password = 'CodeMobile-CI-Password-2026!';
  const linuxUsername = deriveLinuxUsername(username);
  const runSudoCheck = (expectedPassword) => execFileSync(
    'sudo',
    ['-u', linuxUsername, '--', 'sudo', '-S', '-k', '-p', '', 'id', '-u'],
    { input: `${expectedPassword}\n`, encoding: 'utf8', stdio: ['pipe', 'pipe', 'ignore'], timeout: 15000 }
  ).trim();

  try {
    process.env.ALLOW_OS_USER_PROVISION = 'true';
    const first = provisionLinuxUser(username, tmpRoot, '/bin/bash', { password, sudo: true });
    assert.ok(first.uid !== null && first.gid !== null);
    assert.match(first.linuxPasswordHash, /^\$(?:y|6)\$/);
    assert.equal(runSudoCheck(password), '0');
    assert.throws(() => runSudoCheck('DefinitelyWrongPassword!'));

    // Simulate a fresh container: the OS account is gone, while its home and
    // the persisted shadow hash remain available on the Railway volume.
    execFileSync('userdel', [linuxUsername], { stdio: 'ignore' });
    const restored = provisionLinuxUser(username, tmpRoot, '/bin/bash', {
      passwordHash: first.linuxPasswordHash,
      sudo: true,
    });
    assert.ok(restored.uid !== null && restored.gid !== null);
    assert.equal(runSudoCheck(password), '0');
  } finally {
    try { execFileSync('userdel', [linuxUsername], { stdio: 'ignore' }); } catch {}
    fs.rmSync(tmpRoot, { recursive: true, force: true });
    if (previousProvision === undefined) delete process.env.ALLOW_OS_USER_PROVISION;
    else process.env.ALLOW_OS_USER_PROVISION = previousProvision;
  }
});
