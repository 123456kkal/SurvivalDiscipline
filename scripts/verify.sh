#!/usr/bin/env bash
set -euo pipefail
if [[ $# -ne 1 ]]; then echo "Usage: $0 patched-client.jar"; exit 2; fi
java -jar patcher/build/libs/survival-discipline-patcher-1.0.0.jar --verify "$1"
sha256sum "$1"
