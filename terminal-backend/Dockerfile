FROM ubuntu:26.04

ENV DEBIAN_FRONTEND=noninteractive \
    NODE_ENV=production \
    PORT=8080 \
    WORKSPACES_ROOT=/data/workspaces \
    ALLOW_OS_USER_PROVISION=true \
    TERM=xterm-256color \
    LANG=C.UTF-8

RUN apt-get update && apt-get install -y --no-install-recommends \
    bash \
    build-essential \
    ca-certificates \
    curl \
    git \
    nodejs \
    npm \
    openssh-server \
    openssh-client \
    qemu-system-x86 \
    qemu-utils \
    cloud-image-utils \
    python3 \
    python3-pip \
    python3-venv \
    sudo \
    zsh \
    nano \
    vim-tiny \
    htop \
    unzip \
    zip \
    && rm -rf /var/lib/apt/lists/*

# Fail the image build if Node.js 20+ or npm are not available in the Ubuntu image.
RUN node --version && npm --version \
    && node -e "if (Number(process.versions.node.split('.')[0]) < 20) process.exit(1)"

WORKDIR /app

COPY package.json ./
RUN npm install --omit=dev && npm rebuild node-pty

COPY src ./src
COPY start.sh /usr/local/bin/codemobile-start
COPY scripts/provision-ubuntu-image.sh /usr/local/bin/codemobile-provision-ubuntu-image
RUN chmod 0755 /usr/local/bin/codemobile-start /usr/local/bin/codemobile-provision-ubuntu-image \
    && mkdir -p /data/workspaces/.auth /data/workspaces/homes /run/sshd \
    && chmod 700 /data/workspaces/.auth \
    && chmod 711 /data/workspaces/homes \
    && ssh-keygen -A

EXPOSE 8080 22

HEALTHCHECK --interval=30s --timeout=5s --start-period=20s --retries=3 \
  CMD curl -fsS "http://127.0.0.1:${PORT}/health" || exit 1

CMD ["/usr/local/bin/codemobile-start"]
