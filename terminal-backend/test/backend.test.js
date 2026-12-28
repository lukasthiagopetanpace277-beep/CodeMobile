'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const {
  timingSafeMatch,
  verifyTokenValue,
  sanitizeId,
  ensureProjectDir,
  resolveInsideProject,
  isOriginAllowed,
} = require('../src/security');

test('sanitizeId accepts valid identifiers and rejects traversal/invalid chars', () => {
  assert.equal(sanitizeId('meu-projeto_01', null), 'meu-projeto_01');
  assert.equal(sanitizeId('../secret', null), null);
  assert.equal(sanitizeId('a/b', null), null);
  assert.equal(sanitizeId('', null), null);
});

test('timingSafeMatch validates tokens accurately', () => {
  assert.equal(timingSafeMatch('abc123', 'abc123'), true);
  assert.equal(timingSafeMatch('abc124', 'abc123'), false);
  assert.equal(timingSafeMatch('short', 'longer-secret'), false);
  assert.equal(timingSafeMatch('', 'secret'), false);
});

test('verifyTokenValue enforces configured TERMINAL_AUTH_TOKEN', () => {
  const prev = process.env.TERMINAL_AUTH_TOKEN;
  try {
    delete process.env.TERMINAL_AUTH_TOKEN;
    assert.equal(verifyTokenValue('anything').ok, false);
    assert.equal(verifyTokenValue('anything').status, 503);

    process.env.TERMINAL_AUTH_TOKEN = 'test-secret-token-xyz';
    assert.equal(verifyTokenValue('wrong').status, 401);
    assert.equal(verifyTokenValue('test-secret-token-xyz').ok, true);
  } finally {
    if (prev === undefined) delete process.env.TERMINAL_AUTH_TOKEN;
    else process.env.TERMINAL_AUTH_TOKEN = prev;
  }
});

test('ensureProjectDir and resolveInsideProject block path traversal', () => {
  const tmpRoot = fs.mkdtempSync(path.join(os.tmpdir(), 'codemobile-test-'));
  try {
    const ctx = ensureProjectDir('user1', 'proj1', tmpRoot);
    assert.ok(fs.existsSync(ctx.projectDir));

    const validFile = resolveInsideProject(ctx.projectDir, 'src/app.py');
    assert.ok(validFile && validFile.startsWith(ctx.projectDir + path.sep));

    assert.equal(resolveInsideProject(ctx.projectDir, '../../etc/passwd'), null);
    assert.equal(resolveInsideProject(ctx.projectDir, '../proj2/secret.txt'), null);
  } finally {
    fs.rmSync(tmpRoot, { recursive: true, force: true });
  }
});

test('isOriginAllowed handles mobile clients and explicit allowlist', () => {
  const prev = process.env.ALLOWED_ORIGINS;
  try {
    delete process.env.ALLOWED_ORIGINS;
    assert.equal(isOriginAllowed(undefined), true);
    assert.equal(isOriginAllowed('https://evil.example'), false);

    process.env.ALLOWED_ORIGINS = 'https://app.example.com,https://admin.example.com';
    assert.equal(isOriginAllowed('https://app.example.com'), true);
    assert.equal(isOriginAllowed('https://evil.example'), false);
  } finally {
    if (prev === undefined) delete process.env.ALLOWED_ORIGINS;
    else process.env.ALLOWED_ORIGINS = prev;
  }
});
