#!/bin/bash
set -e
cd "$(dirname "$0")/.."
export PATH="/opt/homebrew/bin:/usr/local/bin:$PATH"
./dev.sh start
open "http://127.0.0.1:${VITE_PORT:-5173}/login"
