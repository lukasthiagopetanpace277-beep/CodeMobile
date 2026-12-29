#!/usr/bin/env bash
set -Eeuo pipefail

# The Railway volume is mounted at /data and survives container rebuilds.
mkdir -p /run/sshd /data/home/ubuntu/.ssh /data/workspaces/.auth /data/workspaces/homes
chmod 700 /data/workspaces/.auth
chmod 711 /data/workspaces/homes

if ! id ubuntu >/dev/null 2>&1; then
  useradd --create-home --home-dir /data/home/ubuntu --shell /bin/bash ubuntu
fi
chown -R ubuntu:ubuntu /data/home/ubuntu
chmod 700 /data/home/ubuntu/.ssh

# SSH remains key-only. Until SSH_AUTHORIZED_KEYS is configured, no remote key can log in.
if [[ -n "${SSH_AUTHORIZED_KEYS:-}" ]]; then
  printf '%s\n' "$SSH_AUTHORIZED_KEYS" > /data/home/ubuntu/.ssh/authorized_keys
else
  : > /data/home/ubuntu/.ssh/authorized_keys
fi
chown ubuntu:ubuntu /data/home/ubuntu/.ssh/authorized_keys
chmod 600 /data/home/ubuntu/.ssh/authorized_keys

cat > /etc/ssh/sshd_config.d/99-codemobile.conf <<'EOF'
Port 22
PermitRootLogin no
PasswordAuthentication no
KbdInteractiveAuthentication no
PubkeyAuthentication yes
# Use the persistent volume path explicitly; the existing ubuntu account has /home/ubuntu as its passwd home.
AuthorizedKeysFile /data/home/ubuntu/.ssh/authorized_keys
AllowUsers ubuntu
X11Forwarding no
AllowTcpForwarding no
EOF

/usr/sbin/sshd -t
/usr/sbin/sshd -D -e &
SSHD_PID=$!

node /app/src/server.js &
NODE_PID=$!

shutdown() {
  kill -TERM "$NODE_PID" "$SSHD_PID" 2>/dev/null || true
  wait "$NODE_PID" 2>/dev/null || true
  wait "$SSHD_PID" 2>/dev/null || true
}
trap shutdown TERM INT

set +e
wait -n "$NODE_PID" "$SSHD_PID"
STATUS=$?
set -e
shutdown
exit "$STATUS"
