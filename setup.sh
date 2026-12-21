#!/bin/sh
set -eu
umask 077
cd "$(dirname "$0")"
if [ "$(id -u)" = 0 ]; then echo 'Run this as your regular Linux user, without sudo.'; exit 1; fi
command -v openssl >/dev/null || { echo 'Install openssl with your distribution package manager.'; exit 1; }
if command -v uv >/dev/null; then
    if [ ! -x .venv/bin/python ]; then uv --no-config venv --python ">=3.11" .venv; fi
    if ! cmp -s requirements.txt .venv/installed; then
        uv --no-config pip install --python .venv/bin/python -r requirements.txt
        cp requirements.txt .venv/installed
    fi
else
    python3 -c 'import sys;sys.exit(sys.version_info < (3,11))' || {
        echo 'Install Python 3.11 or newer with venv, or install uv.'; exit 1; }
    if [ ! -x .venv/bin/python ]; then python3 -m venv .venv || { echo 'Install python3-venv or use uv.'; exit 1; }; fi
    if ! cmp -s requirements.txt .venv/installed; then
        .venv/bin/python -m pip install -r requirements.txt
        cp requirements.txt .venv/installed
    fi
fi
exec .venv/bin/python server/bridge.py "$@"
