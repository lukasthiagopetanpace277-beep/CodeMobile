'use strict';

const express = require('express');
const fs = require('fs');
const path = require('path');
const { resolveInsideProject } = require('./security');

const MAX_FILE_BYTES = Number(process.env.MAX_FILE_BYTES || 2 * 1024 * 1024);
const MAX_LIST_ENTRIES = 500;
const IGNORED_DIRS = new Set(['node_modules', '.git', '__pycache__', '.venv']);

/**
 * Authenticated user filesystem API.
 * STRICTLY derives root directory from req.authUser.homeDir (never trusts client userId/path root).
 */
function createFsRouter() {
  const router = express.Router();

  function getUserHome(req, res) {
    const user = req.authUser;
    if (!user || !user.homeDir) {
      res.status(401).json({ error: 'Sessão sem diretório pessoal associado.' });
      return null;
    }
    fs.mkdirSync(user.homeDir, { recursive: true, mode: 0o700 });
    return user.homeDir;
  }

  function applyOwnershipIfRoot(targetPath, user) {
    const runningAsRoot = typeof process.getuid === 'function' && process.getuid() === 0;
    if (runningAsRoot && typeof user.uid === 'number' && typeof user.gid === 'number') {
      try {
        fs.chownSync(targetPath, user.uid, user.gid);
      } catch {
        // Ignore if not supported
      }
    }
  }

  function ensureDirWithOwnership(targetDir, homeDir, user) {
    const rel = path.relative(homeDir, targetDir);
    if (!rel || rel === '.') {
      fs.mkdirSync(homeDir, { recursive: true, mode: 0o700 });
      applyOwnershipIfRoot(homeDir, user);
      return;
    }
    const parts = rel.split(path.sep).filter(Boolean);
    let current = homeDir;
    for (const part of parts) {
      current = path.join(current, part);
      if (!fs.existsSync(current)) {
        fs.mkdirSync(current, { mode: 0o700 });
        applyOwnershipIfRoot(current, user);
      }
    }
  }

  router.get('/list', (req, res) => {
    const homeDir = getUserHome(req, res);
    if (!homeDir) return;

    const entries = [];
    function walk(dir, depth) {
      if (entries.length >= MAX_LIST_ENTRIES || depth > 8) return;
      let items;
      try {
        items = fs.readdirSync(dir, { withFileTypes: true });
      } catch {
        return;
      }
      items.sort((a, b) => {
        if (a.isDirectory() !== b.isDirectory()) return a.isDirectory() ? -1 : 1;
        return a.name.toLowerCase().localeCompare(b.name.toLowerCase());
      });
      for (const item of items) {
        if (entries.length >= MAX_LIST_ENTRIES) break;
        if (item.isSymbolicLink()) continue;
        const full = path.join(dir, item.name);
        const rel = path.relative(homeDir, full).split(path.sep).join('/');
        if (item.isDirectory()) {
          entries.push({ path: rel, name: item.name, isDirectory: true, sizeBytes: 0, depth });
          if (!IGNORED_DIRS.has(item.name)) {
            walk(full, depth + 1);
          }
        } else if (item.isFile()) {
          const stat = fs.statSync(full);
          entries.push({ path: rel, name: item.name, isDirectory: false, sizeBytes: stat.size, depth });
        }
      }
    }

    walk(homeDir, 0);
    return res.json({
      linuxUsername: req.authUser.linuxUsername,
      homeDir,
      entries,
    });
  });

  router.get('/read', (req, res) => {
    const homeDir = getUserHome(req, res);
    if (!homeDir) return;
    const relPath = req.query.path;
    if (typeof relPath !== 'string' || !relPath.trim()) {
      return res.status(400).json({ error: 'Parâmetro path obrigatório.' });
    }
    const target = resolveInsideProject(homeDir, relPath);
    if (!target || !fs.existsSync(target) || !fs.statSync(target).isFile()) {
      return res.status(404).json({ error: 'Arquivo não encontrado.' });
    }
    const stat = fs.statSync(target);
    if (stat.size > MAX_FILE_BYTES) {
      return res.status(413).json({ error: 'Arquivo excede o limite permitido.' });
    }
    const content = fs.readFileSync(target, 'utf8');
    return res.json({
      path: path.relative(homeDir, target).split(path.sep).join('/'),
      content,
      sizeBytes: stat.size,
    });
  });

  router.post('/write', (req, res) => {
    const homeDir = getUserHome(req, res);
    if (!homeDir) return;
    const { path: relPath, content } = req.body || {};
    if (typeof relPath !== 'string' || !relPath.trim() || typeof content !== 'string') {
      return res.status(400).json({ error: 'Campos path e content são obrigatórios.' });
    }
    const byteLen = Buffer.byteLength(content, 'utf8');
    if (byteLen > MAX_FILE_BYTES) {
      return res.status(413).json({ error: 'Conteúdo excede o tamanho máximo permitido.' });
    }
    const target = resolveInsideProject(homeDir, relPath);
    if (!target || target === homeDir) {
      return res.status(400).json({ error: 'Caminho de arquivo inválido.' });
    }
    ensureDirWithOwnership(path.dirname(target), homeDir, req.authUser);
    fs.writeFileSync(target, content, { encoding: 'utf8', mode: 0o600 });
    applyOwnershipIfRoot(target, req.authUser);
    return res.json({
      ok: true,
      path: path.relative(homeDir, target).split(path.sep).join('/'),
      sizeBytes: byteLen,
    });
  });

  router.post('/mkdir', (req, res) => {
    const homeDir = getUserHome(req, res);
    if (!homeDir) return;
    const { path: relPath } = req.body || {};
    if (typeof relPath !== 'string' || !relPath.trim()) {
      return res.status(400).json({ error: 'Campo path obrigatório.' });
    }
    const target = resolveInsideProject(homeDir, relPath);
    if (!target || target === homeDir) {
      return res.status(400).json({ error: 'Caminho de pasta inválido.' });
    }
    ensureDirWithOwnership(target, homeDir, req.authUser);
    return res.json({ ok: true, path: path.relative(homeDir, target).split(path.sep).join('/') });
  });

  router.post('/rename', (req, res) => {
    const homeDir = getUserHome(req, res);
    if (!homeDir) return;
    const { oldPath, newPath } = req.body || {};
    if (typeof oldPath !== 'string' || typeof newPath !== 'string' || !oldPath.trim() || !newPath.trim()) {
      return res.status(400).json({ error: 'Campos oldPath e newPath são obrigatórios.' });
    }
    const src = resolveInsideProject(homeDir, oldPath);
    const dst = resolveInsideProject(homeDir, newPath);
    if (!src || !dst || src === homeDir || dst === homeDir) {
      return res.status(400).json({ error: 'Caminhos inválidos.' });
    }
    if (!fs.existsSync(src)) {
      return res.status(404).json({ error: 'Item de origem não encontrado.' });
    }
    if (fs.existsSync(dst)) {
      return res.status(409).json({ error: 'Já existe um item com esse nome.' });
    }
    ensureDirWithOwnership(path.dirname(dst), homeDir, req.authUser);
    fs.renameSync(src, dst);
    return res.json({ ok: true, newPath: path.relative(homeDir, dst).split(path.sep).join('/') });
  });

  router.delete('/delete', (req, res) => {
    const homeDir = getUserHome(req, res);
    if (!homeDir) return;
    const relPath = req.query.path || (req.body && req.body.path);
    if (typeof relPath !== 'string' || !relPath.trim()) {
      return res.status(400).json({ error: 'Parâmetro path obrigatório.' });
    }
    const target = resolveInsideProject(homeDir, relPath);
    if (!target || target === homeDir) {
      return res.status(400).json({ error: 'Não é permitido remover a pasta pessoal raiz.' });
    }
    if (!fs.existsSync(target)) {
      return res.status(404).json({ error: 'Item não encontrado.' });
    }
    fs.rmSync(target, { recursive: true, force: true });
    return res.json({ ok: true });
  });

  return router;
}

module.exports = { createFsRouter };
