'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const os = require('os');
const path = require('path');
const { QemuManager } = require('../src/qemuManager');

test('QEMU stays disabled by default and reports an explicit state', () => {
  const manager = new QemuManager({ enabled: false, root: path.join(os.tmpdir(), 'codemobile-qemu-disabled') });
  assert.deepEqual(manager.status('user-1'), {
    enabled: false,
    state: 'disabled',
    reason: 'QEMU_ENABLED não está habilitado.'
  });
});

test('VM directory keys are opaque and deterministic per user', () => {
  const manager = new QemuManager({ enabled: true, root: path.join(os.tmpdir(), 'codemobile-qemu-keys') });
  const a = manager._key('account-a');
  const b = manager._key('account-b');
  assert.match(a, /^[a-f0-9]{24}$/);
  assert.notEqual(a, b);
  assert.equal(a, manager._key('account-a'));
});

test('invalid account identifiers are rejected', () => {
  const manager = new QemuManager({ enabled: true });
  assert.throws(() => manager.status(''), /Usuário autenticado inválido/);
});

test('start refuses to boot without an operator-provisioned Ubuntu base image', async () => {
  const root = path.join(os.tmpdir(), 'codemobile-qemu-missing-image-' + process.pid);
  const manager = new QemuManager({ enabled: true, root, baseImage: path.join(root, 'missing.img') });
  await assert.rejects(manager.start('account-a'), /Imagem base Ubuntu ausente/);
});
