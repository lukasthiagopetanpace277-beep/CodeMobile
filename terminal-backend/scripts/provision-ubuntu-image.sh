#!/usr/bin/env bash
set -Eeuo pipefail

# Download only an official Ubuntu cloud image whose SHA-256 was copied from
# the matching Ubuntu release manifest. The target lives on Railway's /data volume.
QEMU_DATA_DIR="${QEMU_DATA_DIR:-/data/qemu}"
TARGET="${QEMU_DATA_DIR}/ubuntu-base.img"
URL="${UBUNTU_CLOUD_IMAGE_URL:?Set UBUNTU_CLOUD_IMAGE_URL to the official Ubuntu cloud image URL}"
EXPECTED_SHA256="${UBUNTU_CLOUD_IMAGE_SHA256:?Set UBUNTU_CLOUD_IMAGE_SHA256 from Ubuntu's official SHA256SUMS}"

for command in curl sha256sum qemu-img; do
  command -v "$command" >/dev/null 2>&1 || { echo "Missing required command: $command" >&2; exit 1; }
done

if [[ ! "$EXPECTED_SHA256" =~ ^[a-fA-F0-9]{64}$ ]]; then
  echo "UBUNTU_CLOUD_IMAGE_SHA256 must contain exactly 64 hexadecimal characters." >&2
  exit 1
fi

mkdir -p "$QEMU_DATA_DIR"
chmod 0700 "$QEMU_DATA_DIR"
if [[ -e "$TARGET" ]]; then
  echo "Base image already exists at $TARGET; refusing to overwrite a persistent guest base." >&2
  exit 1
fi

TMP="$(mktemp "${QEMU_DATA_DIR}/ubuntu-base.XXXXXX")"
cleanup() { rm -f "$TMP"; }
trap cleanup EXIT

echo "Downloading official Ubuntu cloud image to persistent storage..."
curl --fail --location --retry 3 --retry-delay 2 --output "$TMP" "$URL"
printf '%s  %s\n' "$EXPECTED_SHA256" "$TMP" | sha256sum --check -
qemu-img info "$TMP" >/dev/null
qemu-img check "$TMP"

chmod 0444 "$TMP"
mv "$TMP" "$TARGET"
trap - EXIT
echo "Verified Ubuntu base image installed at: $TARGET"
echo "Keep QEMU_ENABLED=false until the VM boot + SSH smoke test succeeds."
