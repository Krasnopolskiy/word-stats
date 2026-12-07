#!/usr/bin/env bash
# Fills inventory.example.ini in a private temporary directory, at deploy time.
#
#   SSH_HOST=... SSH_PORT=... SSH_USER=... KNOWN_HOSTS='[host]:port ssh-ed25519 ...' ci-inventory.sh <dir>
#
# Writes <dir>/known_hosts (the pinned host key, no ssh-keyscan) and
# <dir>/inventory.ini, then prints the inventory path. Nothing is written to the
# repository, and the values are never echoed.
set -euo pipefail

dir=${1:?usage: ci-inventory.sh <dir>}
: "${SSH_HOST:?}" "${SSH_PORT:?}" "${SSH_USER:?}" "${KNOWN_HOSTS:?}"

umask 077
mkdir -p "$dir"
printf '%s\n' "$KNOWN_HOSTS" > "$dir/known_hosts"
# Comment lines of the template are dropped, placeholders are filled in the rest.
sed -e '/^#/d' \
    -e "s|<SSH_HOST>|$SSH_HOST|" \
    -e "s|<SSH_PORT>|$SSH_PORT|" \
    -e "s|<SSH_USER>|$SSH_USER|" \
    -e "s|<KNOWN_HOSTS_FILE>|$dir/known_hosts|" \
    "$(dirname "$0")/inventory.example.ini" > "$dir/inventory.ini"
echo "$dir/inventory.ini"
