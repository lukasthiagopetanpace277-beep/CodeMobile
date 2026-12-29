# CodeMobile Auth + Linux Terminal Backend (Railway)

Backend Linux real em **Node.js + node-pty + WebSocket + Bash/Zsh** com **autenticação multiusuário real** e **usuários Linux individuais** (`cm_<username>`), além de API REST isolada para sincronização do explorador de arquivos do app Android **CodeMobile**.

## Como Implantar na Railway

1. Crie um novo projeto na [Railway](https://railway.app).
2. Conecte este repositório e defina o **Root Directory** do serviço como `terminal-backend`.
3. A Railway detectará automaticamente o `railway.json` e o `Dockerfile`.
4. Adicione um **Volume persistente** montado em:
   ```
   /data/workspaces
   ```
5. Em **Variables**, configure conforme necessário:
   - `WORKSPACES_ROOT=/data/workspaces`
   - `ALLOW_OS_USER_PROVISION=true` (cria usuários Linux reais `cm_<username>` com `useradd`, `chmod 700` e `uid`/`gid` isolados)
   - `ALLOW_PUBLIC_REGISTRATION=true` (defina `false` após criar o administrador inicial, se desejar acesso fechado)
   - `ALLOWED_ORIGINS=` (lista separada por vírgula para clientes Web, opcional para o app Android)
   - `MAX_SESSIONS_PER_USER=4`
   - `SESSION_IDLE_TIMEOUT_MS=1800000`
   - `SESSION_TTL_SHORT_MS=86400000` (24h sem "Permanecer conectado")
   - `SESSION_TTL_LONG_MS=2592000000` (30d com "Permanecer conectado")
6. Gere um domínio público em **Networking → Generate Domain** (ex: `https://meu-terminal.up.railway.app`).
7. Verifique o healthcheck em `https://meu-terminal.up.railway.app/health`.

## Primeiro Acesso (Bootstrap do Administrador)

1. Quando o banco `/data/workspaces/.auth/store.json` está vazio, `GET /health` e `GET /api/auth/bootstrap-status` retornam `"needsSetup": true`.
2. A **primeira conta cadastrada** recebe automaticamente o papel `admin`.
3. As contas seguintes recebem o papel `user`.
4. Cada conta é associada a uma identidade Linux real (`cm_<usuario>`) com diretório pessoal isolado (`/data/workspaces/homes/cm_<usuario>`, permissão `0700`) e shell Bash/Zsh sem privilégios de `root` ou `sudo`.

## Como Conectar no App Android (CodeMobile)

1. Ao abrir o **CodeMobile**, informe a **URL do Servidor** (ex: `https://meu-terminal.up.railway.app`).
2. Crie a conta inicial de administrador ou faça login com usuário/e-mail e senha.
3. O aplicativo autentica a sessão, inicia automaticamente o terminal Linux real com a sua identidade (`cm_<usuario>`) e sincroniza os arquivos do seu `$HOME`.
4. Para verificar a identidade real do processo dentro do container Linux na Railway, execute:
   ```bash
   whoami
   id
   echo "$HOME"
   ```

## Rotas de Autenticação (`/api/auth/*`)

- `GET /api/auth/bootstrap-status` — verifica se é necessária configuração inicial
- `POST /api/auth/register` — cadastra nova conta (primeira = `admin`)
- `POST /api/auth/login` — login por usuário ou e-mail (`rememberMe` opcional)
- `POST /api/auth/logout` — revoga a sessão e encerra imediatamente os PTYs vinculados
- `POST /api/auth/refresh` — renova validade da sessão
- `GET /api/auth/me` — retorna perfil e identidade Linux do usuário autenticado
- `PATCH /api/auth/me` — atualiza `displayName` e shell preferido (`bash`/`zsh`)
- `POST /api/auth/me/password` — altera senha (exige senha atual e revoga demais sessões)

## Rotas Administrativas (`/api/admin/*`)

Exigem sessão autenticada com papel `admin`:
- `GET /api/admin/users` — lista contas, identidades Linux e sessões ativas
- `PATCH /api/admin/users/:id` — altera papel (`admin`/`user`) ou ativa/desativa conta
- `DELETE /api/admin/users/:id/sessions` — força desconexão e encerra PTYs do usuário

## Protocolo WebSocket (`/ws/terminal`)

Header obrigatório no handshake: `Authorization: Bearer <sessionToken>` (ou cookie HTTP-only `cm_session`).

A identidade Linux (`uid`, `gid`, `homeDir`, `shell`) é **sempre derivada da sessão autenticada no servidor** — qualquer `userId` ou `linuxUsername` enviado pelo cliente é ignorado.

## API REST do Workspace (`/api/fs/*`)

Todas exigem sessão autenticada e operam exclusivamente dentro do `$HOME` do usuário autenticado:
- `GET /api/fs/list`
- `GET /api/fs/read?path=...`
- `POST /api/fs/write` `{ path, content }`
- `POST /api/fs/mkdir` `{ path }`
- `POST /api/fs/rename` `{ oldPath, newPath }`
- `DELETE /api/fs/delete?path=...`

## Segurança

- Senhas protegidas com `scrypt` e salt aleatório individual por usuário (`timingSafeEqual` na verificação).
- Tokens opacos de 32 bytes; apenas o hash SHA-256 é persistido em disco (`0700` dir / `0600` file).
- Cookies HTTP-only (`Secure; SameSite=None; Partitioned`) e suporte a header `Authorization: Bearer`.
- Revalidação da sessão em cada mensagem WebSocket e encerramento imediato de processos PTY no logout ou desativação.
- Cada processo Bash/Zsh roda com queda de privilégios (`uid`/`gid`) para o usuário `cm_*` sem `sudo`.
- Nenhum segredo do servidor é repassado ao ambiente do shell do usuário.
- Bloqueio estrito contra path traversal e symlinks fora do `$HOME`.

## Testes Locais do Backend

```bash
cd terminal-backend
npm test
```

## Solução de Problemas: HTTP 502 ("Application failed to respond")

Se o app exibir `HTTP 502` na Railway:
1. Confirme no painel da Railway se o serviço publicado é o **`terminal-backend`** (Root Directory: `terminal-backend`) e está com status **Active/Online** (não um container Ubuntu vazio sem servidor HTTP).
2. Em **Variables**, confirme que `PORT` (padrão `8080`) coincide com a **Target Port** configurada em **Networking → Public Networking** do domínio público.
3. Abra **Deploy Logs** e verifique se aparece:
   `[CodeMobile Auth+PTY Backend] Listening on ...`
   e teste no navegador: `https://seu-app.up.railway.app/health`.
