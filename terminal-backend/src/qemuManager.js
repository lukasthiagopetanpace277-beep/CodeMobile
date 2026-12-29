'use strict';

const fs = require('fs');
const path = require('path');
const os = require('os');
const crypto = require('crypto');
const { spawn } = require('child_process');
const net = require('net');

const DEFAULT_MEMORY_MB = 512;
const MAX_MEMORY_MB = 768;

/**
 * Opt-in QEMU/TCG guest lifecycle manager.
 *
 * Safety properties:
 * - Disabled unless QEMU_ENABLED=true.
 * - Never uses host block devices or /dev/kvm.
 * - One guest per authenticated account; directory names are opaque hashes.
 * - Guest SSH is forwarded only to 127.0.0.1 on the host.
 * - Uses a per-guest SSH key and cloud-init; no password is generated or logged.
 * - Requires an operator-provisioned, checksum-verified Ubuntu cloud image.
 */
class QemuManager {
  constructor(options = {}) {
    this.enabled = options.enabled ?? process.env.QEMU_ENABLED === 'true';
    this.root = options.root || process.env.QEMU_DATA_DIR || '/data/qemu';
    this.baseImage = options.baseImage || process.env.QEMU_BASE_IMAGE || path.join(this.root, 'ubuntu-base.img');
    this.memoryMb = clamp(Number(options.memoryMb || process.env.QEMU_MEMORY_MB || DEFAULT_MEMORY_MB), 256, MAX_MEMORY_MB);
    this.maxVms = clamp(Number(options.maxVms || process.env.QEMU_MAX_VMS || 1), 1, 4);
    this.qemuBin = options.qemuBin || process.env.QEMU_SYSTEM_BIN || 'qemu-system-x86_64';
    this.imgBin = options.imgBin || process.env.QEMU_IMG_BIN || 'qemu-img';
    this.cloudLocaldsBin = options.cloudLocaldsBin || 'cloud-localds';
    this.vms = new Map();
    this.starting = new Map();
  }

  status(userId) {
    if (!this.enabled) return { enabled: false, state: 'disabled', reason: 'QEMU_ENABLED não está habilitado.' };
    const vm = this.vms.get(this._key(userId));
    if (!vm) return { enabled: true, state: 'stopped' };
    return { enabled: true, state: vm.state, sshPort: vm.sshPort || null, pid: vm.child?.pid || null };
  }

  async start(userId) {
    const key = this._key(userId);
    if (this.starting.has(key)) return this.starting.get(key);
    const current = this.vms.get(key);
    if (current && current.state === 'running') return this.status(userId);
    if (current && current.state === 'starting') return this.waitForSsh(userId);
    const activeVms = Array.from(this.vms.values()).filter(vm => vm.state === 'starting' || vm.state === 'running').length;
    if (activeVms + this.starting.size >= this.maxVms) throw new Error('Limite de VMs simultâneas atingido neste servidor.');
    const pending = this._start(userId, key);
    this.starting.set(key, pending);
    try { return await pending; }
    finally { if (this.starting.get(key) === pending) this.starting.delete(key); }
  }

  async _start(userId, key) {
    if (!this.enabled) throw new Error('QEMU está desabilitado neste ambiente.');
    if (this.vms.has(key)) {
      const current = this.vms.get(key);
      if (current.state === 'running') return this.status(userId);
      if (current.state === 'starting') return this.waitForSsh(userId);
      this.vms.delete(key);
    }
    if (!fs.existsSync(this.baseImage)) throw new Error('Imagem base Ubuntu ausente. Provisione e valide QEMU_BASE_IMAGE antes de habilitar a VM.');
    await fs.promises.mkdir(this.root, { recursive: true, mode: 0o700 });
    const dir = path.join(this.root, key);
    await fs.promises.mkdir(dir, { recursive: true, mode: 0o700 });
    const disk = path.join(dir, 'root.qcow2');
    const userData = path.join(dir, 'user-data');
    const metaData = path.join(dir, 'meta-data');
    const seed = path.join(dir, 'seed.iso');
    const privateKey = path.join(dir, 'id_ed25519');
    const publicKey = privateKey + '.pub';

    if (!fs.existsSync(privateKey)) {
      await run('ssh-keygen', ['-q', '-t', 'ed25519', '-N', '', '-f', privateKey]);
      await fs.promises.chmod(privateKey, 0o600);
    }
    const pub = (await fs.promises.readFile(publicKey, 'utf8')).trim();
    if (!fs.existsSync(disk)) {
      await run(this.imgBin, ['create', '-f', 'qcow2', '-F', 'qcow2', '-b', this.baseImage, disk, '8G']);
    }
    await fs.promises.writeFile(userData, [
      '#cloud-config',
      'users: [default]',
      'ssh_authorized_keys:',
      '  - ' + JSON.stringify(pub),
      'ssh_pwauth: false',
      'disable_root: true',
      ''
    ].join('\n'), { mode: 0o600 });
    await fs.promises.writeFile(metaData, 'instance-id: codemobile-' + key + '\nlocal-hostname: codemobile-ubuntu\n', { mode: 0o600 });
    await run(this.cloudLocaldsBin, [seed, userData, metaData]);

    const sshPort = await reservePort();
    const args = [
      '-machine', 'q35,accel=tcg',
      '-cpu', 'max',
      '-smp', '1',
      '-m', String(this.memoryMb),
      '-nodefaults',
      '-display', 'none',
      '-serial', 'file:' + path.join(dir, 'serial.log'),
      '-monitor', 'none',
      '-no-reboot',
      '-drive', 'file=' + disk + ',format=qcow2,if=virtio',
      '-drive', 'file=' + seed + ',format=raw,media=cdrom,readonly=on',
      '-netdev', 'user,id=net0,hostfwd=tcp:127.0.0.1:' + sshPort + '-:22',
      '-device', 'virtio-net-pci,netdev=net0'
    ];
    const child = spawn(this.qemuBin, args, { stdio: 'ignore', detached: false });
    const vm = { state: 'starting', child, sshPort, dir, privateKey, disk, startedAt: Date.now() };
    this.vms.set(key, vm);
    child.once('error', () => { vm.state = 'failed'; });
    child.once('exit', () => { vm.state = 'stopped'; });
    return this.waitForSsh(userId);
  }

  async stop(userId) {
    const key = this._key(userId);
    const pending = this.starting.get(key);
    if (pending) {
      try { await pending; } catch { /* startup failed; still perform cleanup */ }
    }
    const vm = this.vms.get(key);
    if (!vm) return { enabled: this.enabled, state: 'stopped' };
    if (vm.child && vm.state !== 'stopped') {
      vm.child.kill('SIGTERM');
      await Promise.race([
        new Promise(resolve => vm.child.once('exit', resolve)),
        new Promise(resolve => setTimeout(resolve, 5000))
      ]);
      if (vm.child.exitCode === null) vm.child.kill('SIGKILL');
    }
    vm.state = 'stopped';
    this.vms.delete(key);
    return { enabled: this.enabled, state: 'stopped' };
  }

  sshConfig(userId) {
    const vm = this.vms.get(this._key(userId));
    if (!vm || vm.state === 'stopped') throw new Error('VM Ubuntu não está em execução.');
    return { host: '127.0.0.1', port: vm.sshPort, privateKey: vm.privateKey, username: 'ubuntu' };
  }

  async waitForSsh(userId, timeoutMs = 90000) {
    const config = this.sshConfig(userId);
    const started = Date.now();
    let lastError = null;
    while (Date.now() - started < timeoutMs) {
      const vm = this.vms.get(this._key(userId));
      if (!vm || vm.state === 'failed' || vm.child.exitCode !== null) throw new Error('A VM Ubuntu encerrou durante a inicialização.');
      try {
        await run('ssh', [
          '-i', config.privateKey,
          '-p', String(config.port),
          '-o', 'BatchMode=yes',
          '-o', 'StrictHostKeyChecking=no',
          '-o', 'UserKnownHostsFile=/dev/null',
          '-o', 'ConnectTimeout=3',
          '-o', 'LogLevel=ERROR',
          'ubuntu@127.0.0.1',
          'true'
        ], 5000);
        vm.state = 'running';
        return this.status(userId);
      } catch (err) {
        lastError = err;
        await new Promise(resolve => setTimeout(resolve, 1500));
      }
    }
    await this.stop(userId);
    throw new Error('Tempo esgotado aguardando o Ubuntu e o SSH. ' + (lastError?.message || ''));
  }

  async waitForSsh(userId, timeoutMs = 90000) {
    const config = this.sshConfig(userId);
    const started = Date.now();
    let lastError = null;
    while (Date.now() - started < timeoutMs) {
      const vm = this.vms.get(this._key(userId));
      if (!vm || vm.child.exitCode !== null) throw new Error('A VM Ubuntu encerrou durante a inicialização.');
      try {
        await run('ssh', [
          '-F', '/dev/null', '-i', config.privateKey, '-p', String(config.port),
          '-o', 'BatchMode=yes', '-o', 'StrictHostKeyChecking=no',
          '-o', 'UserKnownHostsFile=/dev/null', '-o', 'ProxyCommand=none', '-o', 'ProxyJump=none', '-o', 'ConnectTimeout=3',
          '-o', 'LogLevel=ERROR', 'ubuntu@127.0.0.1', 'true'
        ], 5000);
        vm.state = 'running';
        return this.status(userId);
      } catch (err) {
        lastError = err;
        await new Promise(resolve => setTimeout(resolve, 1500));
      }
    }
    await this.stop(userId);
    throw new Error('Tempo esgotado aguardando Ubuntu/SSH. ' + (lastError?.message || ''));
  }

  shutdownAll() {
    for (const vm of this.vms.values()) {
      try { vm.child?.kill('SIGTERM'); } catch { /* process already exited */ }
      vm.state = 'stopped';
    }
    this.vms.clear();
  }

  _key(userId) {
    if (typeof userId !== 'string' || !userId.trim()) throw new Error('Usuário autenticado inválido.');
    return crypto.createHash('sha256').update(userId).digest('hex').slice(0, 24);
  }
}

function clamp(n, min, max) {
  return Number.isFinite(n) ? Math.max(min, Math.min(max, Math.round(n))) : DEFAULT_MEMORY_MB;
}
function run(command, args, timeoutMs = 0) {
  return new Promise((resolve, reject) => {
    const child = spawn(command, args, { stdio: ['ignore', 'ignore', 'pipe'] });
    let stderr = '';
    child.stderr.on('data', chunk => { stderr = (stderr + chunk.toString()).slice(-2000); });
    let timer = null;
    if (timeoutMs > 0) timer = setTimeout(() => { child.kill('SIGKILL'); reject(new Error(command + ' excedeu o tempo limite.')); }, timeoutMs);
    child.once('error', err => { if (timer) clearTimeout(timer); reject(err); });
    child.once('exit', code => { if (timer) clearTimeout(timer); code === 0 ? resolve() : reject(new Error(command + ' falhou (' + code + '): ' + stderr)); });
  });
}
function reservePort() {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.once('error', reject);
    server.listen(0, '127.0.0.1', () => {
      const port = server.address().port;
      server.close(error => error ? reject(error) : resolve(port));
    });
  });
}

module.exports = { QemuManager };
