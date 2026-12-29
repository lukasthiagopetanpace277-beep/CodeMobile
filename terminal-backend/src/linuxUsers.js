'use strict';

const { execFileSync } = require('child_process');
const fs = require('fs');
const path = require('path');

const LINUX_USER_REGEX = /^cm_[a-z][a-z0-9_]{2,24}$/;

function deriveLinuxUsername(appUsername) {
  const normalized = String(appUsername || '')
    .toLowerCase()
    .replace(/[^a-z0-9_]/g, '_')
    .replace(/^[^a-z]+/, 'u');
  const candidate = `cm_${normalized}`.slice(0, 27);
  if (!LINUX_USER_REGEX.test(candidate)) {
    throw new Error('Não foi possível gerar identidade Linux válida.');
  }
  return candidate;
}

function resolveShellPath(preferred) {
  const wantZsh = String(preferred || '').toLowerCase().includes('zsh');
  if (wantZsh && fs.existsSync('/bin/zsh')) return '/bin/zsh';
  if (wantZsh && fs.existsSync('/usr/bin/zsh')) return '/usr/bin/zsh';
  return fs.existsSync('/bin/bash') ? '/bin/bash' : '/bin/sh';
}

function lookupPasswdEntry(linuxUsername) {
  if (!fs.existsSync('/etc/passwd')) return null;
  const content = fs.readFileSync('/etc/passwd', 'utf8');
  for (const line of content.split('\n')) {
    if (!line || line.startsWith('#')) continue;
    const cols = line.split(':');
    if (cols[0] === linuxUsername && cols.length >= 7) {
      return {
        username: cols[0],
        uid: Number(cols[2]),
        gid: Number(cols[3]),
        homeDir: cols[5],
        shell: cols[6],
      };
    }
  }
  return null;
}

/**
 * Apply sudo membership according to the CodeMobile role.
 * Only the first/admin account receives sudo; ordinary users stay unprivileged
 * so they cannot escape per-user filesystem/process isolation.
 */
function setLinuxSudoAccess(linuxUsername, enabled) {
  if (!/^cm_[a-z][a-z0-9_]{2,24}$/.test(String(linuxUsername || ''))) {
    throw new Error('Identidade Linux inválida.');
  }
  if (typeof process.getuid !== 'function' || process.getuid() !== 0) {
    throw new Error('O backend precisa executar como root para configurar permissões Linux.');
  }
  if (!lookupPasswdEntry(linuxUsername)) {
    throw new Error('Conta Linux ainda não foi provisionada.');
  }
  try {
    const groups = execFileSync('id', ['-nG', linuxUsername], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] })
      .trim().split(/\\s+/);
    const alreadyInSudo = groups.includes('sudo');
    if (enabled && !alreadyInSudo) {
      execFileSync('usermod', ['-aG', 'sudo', linuxUsername], { stdio: 'ignore' });
    } else if (!enabled && alreadyInSudo) {
      execFileSync('gpasswd', ['-d', linuxUsername, 'sudo'], { stdio: 'ignore' });
    }
  } catch {
    throw new Error('Não foi possível atualizar as permissões sudo da conta Linux.');
  }
}

/**
 * Configure the Linux password through chpasswd stdin. The secret is never
 * placed in argv, environment variables, persistent storage, or application logs.
 */
function readLinuxPasswordHash(linuxUsername) {
  const shadow = fs.readFileSync('/etc/shadow', 'utf8');
  const row = shadow.split('\n').find((line) => line.startsWith(`${linuxUsername}:`));
  const hash = row ? row.split(':')[1] : '';
  if (!hash || hash === '!' || hash === '*' || hash.startsWith('!')) {
    throw new Error('Não foi possível confirmar a senha Linux configurada.');
  }
  return hash;
}

function setLinuxPasswordHash(linuxUsername, passwordHash) {
  if (!/^\$(?:y|6)\$/.test(String(passwordHash || '')) || passwordHash.length > 256) {
    throw new Error('Hash de senha Linux persistido inválido.');
  }
  if (typeof process.getuid !== 'function' || process.getuid() !== 0) {
    throw new Error('O backend precisa executar como root para restaurar a senha Linux.');
  }
  if (!lookupPasswdEntry(linuxUsername)) throw new Error('Conta Linux ainda não foi provisionada.');
  try {
    execFileSync('usermod', ['-p', passwordHash, linuxUsername], { stdio: 'ignore', timeout: 10000 });
  } catch {
    throw new Error('Não foi possível restaurar a senha da conta Linux.');
  }
}

function setLinuxPassword(linuxUsername, password) {
  if (typeof password !== 'string' || password.length < 8 || password.length > 128 ||
      /[\r\n\0]/.test(password)) {
    throw new Error('Senha Linux inválida.');
  }
  if (typeof process.getuid !== 'function' || process.getuid() !== 0) {
    throw new Error('O backend precisa executar como root para configurar a senha Linux.');
  }
  if (!lookupPasswdEntry(linuxUsername)) {
    throw new Error('Conta Linux ainda não foi provisionada.');
  }
  try {
    execFileSync('chpasswd', [], {
      input: Buffer.from(`${linuxUsername}:${password}\n`, 'utf8'),
      stdio: ['pipe', 'ignore', 'ignore'],
      timeout: 10000,
    });
    return readLinuxPasswordHash(linuxUsername);
  } catch {
    throw new Error('Não foi possível sincronizar a senha da conta Linux.')
  }
}

/**
 * Creates an OS identity and persistent home. The plaintext password is used
 * only in-memory; only the OS-generated shadow hash is persisted for restart recovery.
 */
function provisionLinuxUser(appUsername, baseWorkspacesRoot, preferredShell = '/bin/bash', options = {}) {
  const linuxUsername = deriveLinuxUsername(appUsername);
  const homesBase = path.join(path.resolve(baseWorkspacesRoot), 'homes');
  fs.mkdirSync(homesBase, { recursive: true, mode: 0o711 });
  const homeDir = path.join(homesBase, linuxUsername);
  const shell = resolveShellPath(preferredShell);

  const allowOsProvision = process.env.ALLOW_OS_USER_PROVISION !== 'false';
  const runningAsRoot = typeof process.getuid === 'function' && process.getuid() === 0;

  let existing = lookupPasswdEntry(linuxUsername);
  let osProvisioned = Boolean(existing);

  if (allowOsProvision && runningAsRoot && !existing) {
    try {
      execFileSync('useradd', ['-m', '-d', homeDir, '-s', shell, '-U', linuxUsername], {
        stdio: 'ignore',
      });
      existing = lookupPasswdEntry(linuxUsername);
      osProvisioned = Boolean(existing);
    } catch {
      existing = lookupPasswdEntry(linuxUsername);
      if (!existing) throw new Error('Não foi possível criar a conta Linux.');
      osProvisioned = true;
    }
  }

  const resolvedHome = existing ? existing.homeDir : homeDir;
  fs.mkdirSync(resolvedHome, { recursive: true, mode: 0o700 });
  try {
    fs.chmodSync(resolvedHome, 0o700);
    if (existing && runningAsRoot) fs.chownSync(resolvedHome, existing.uid, existing.gid);
  } catch {
    // Non-root development environments cannot change ownership.
  }

  const bashrcPath = path.join(resolvedHome, '.bashrc');
  if (!fs.existsSync(bashrcPath)) {
    const rcContent = [
      '# CodeMobile user environment',
      'export LANG=C.UTF-8',
      'export TERM=xterm-256color',
      'export PS1="\\[\\033[1;32m\\]\\u@linux\\[\\033[0m\\]:\\[\\033[1;34m\\]\\w\\[\\033[0m\\]\\$ "',
      'alias ll="ls -la --color=auto"',
      'ulimit -u 256 2>/dev/null || true',
      '',
    ].join('\n');
    try {
      fs.writeFileSync(bashrcPath, rcContent, { encoding: 'utf8', mode: 0o600 });
      if (existing && runningAsRoot) fs.chownSync(bashrcPath, existing.uid, existing.gid);
    } catch {
      // Ignore read-only development directories.
    }
  }

  if (allowOsProvision && runningAsRoot && existing) {
    setLinuxSudoAccess(linuxUsername, Boolean(options.sudo));
    let linuxPasswordHash = options.passwordHash || null;
    if (typeof options.password === 'string') linuxPasswordHash = setLinuxPassword(linuxUsername, options.password);
    else if (linuxPasswordHash) setLinuxPasswordHash(linuxUsername, linuxPasswordHash);
    return {
      linuxUsername,
      homeDir: resolvedHome,
      shell: existing.shell,
      uid: existing.uid,
      gid: existing.gid,
      osProvisioned,
      linuxPasswordHash,
    };
  }

  return {
    linuxUsername,
    homeDir: resolvedHome,
    shell: existing ? existing.shell : shell,
    uid: existing ? existing.uid : null,
    gid: existing ? existing.gid : null,
    osProvisioned,
    linuxPasswordHash: null,
  };
}

module.exports = {
  deriveLinuxUsername,
  resolveShellPath,
  lookupPasswdEntry,
  setLinuxPassword,
  setLinuxPasswordHash,
  setLinuxSudoAccess,
  provisionLinuxUser,
};
