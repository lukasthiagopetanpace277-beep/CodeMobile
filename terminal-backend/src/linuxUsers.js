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
 * Provisions a real individual Linux OS user with an isolated 0700 home directory
 * on the persistent volume. Uses execFileSync with argument arrays (zero shell injection).
 */
function provisionLinuxUser(appUsername, baseWorkspacesRoot, preferredShell = '/bin/bash') {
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
      // Fall back to existing check if account race occurred
      existing = lookupPasswdEntry(linuxUsername);
      osProvisioned = Boolean(existing);
    }
  }

  // Ensure isolated personal directory exists with strict POSIX 0700 permissions
  const resolvedHome = existing ? existing.homeDir : homeDir;
  fs.mkdirSync(resolvedHome, { recursive: true, mode: 0o700 });
  try {
    fs.chmodSync(resolvedHome, 0o700);
    if (existing && runningAsRoot) {
      fs.chownSync(resolvedHome, existing.uid, existing.gid);
    }
  } catch {
    // Best-effort on non-root dev environments
  }

  // Seed clean .bashrc if missing so prompt & UTF-8 locale load cleanly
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
      if (existing && runningAsRoot) {
        fs.chownSync(bashrcPath, existing.uid, existing.gid);
      }
    } catch {
      // Ignore if directory read-only
    }
  }

  return {
    linuxUsername,
    homeDir: resolvedHome,
    shell: existing ? existing.shell : shell,
    uid: existing ? existing.uid : null,
    gid: existing ? existing.gid : null,
    osProvisioned,
  };
}

module.exports = {
  deriveLinuxUsername,
  resolveShellPath,
  lookupPasswdEntry,
  provisionLinuxUser,
};
