# Multi-user real Linux terminal environment for CodeMobile (Railway)
FROM node:20-bookworm-slim

ENV DEBIAN_FRONTEND=noninteractive \
    NODE_ENV=production \
    PORT=8080 \
    WORKSPACES_ROOT=/data/workspaces \
    ALLOW_OS_USER_PROVISION=true \
    TERM=xterm-256color

# Install node-pty native build deps + real Linux dev tools (Bash, Zsh, Python, Git, GCC/G++, Java, editors)
RUN apt-get update && apt-get install -y --no-install-recommends \
    bash \
    zsh \
    build-essential \
    ca-certificates \
    curl \
    default-jdk-headless \
    g++ \
    gcc \
    git \
    make \
    nano \
    python3 \
    python3-pip \
    python3-venv \
    vim-tiny \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY package.json ./
RUN npm install --omit=dev && npm rebuild node-pty

COPY src ./src

# Persistent volume directory for auth store + isolated 0700 user home directories
RUN mkdir -p /data/workspaces/.auth /data/workspaces/homes \
    && chmod 700 /data/workspaces/.auth \
    && chmod 711 /data/workspaces/homes

# NOTE: This control daemon runs useradd + pty.spawn({ uid, gid }) strictly so EVERY
# user shell executes as its own unprivileged Linux user (cm_<username>) with zero sudo.
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD curl -fsS "http://127.0.0.1:${PORT}/health" || exit 1

CMD ["node", "src/server.js"]
