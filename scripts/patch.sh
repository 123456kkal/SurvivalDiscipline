#!/usr/bin/env bash
set -euo pipefail
if [[ $# -ne 2 ]]; then echo "Usage: $0 input-client.jar output-client.jar"; exit 2; fi
INPUT="$(realpath "$1")"
OUTPUT="$2"
[[ -f "$INPUT" ]] || { echo "Input JAR not found"; exit 1; }
[[ ! -e "$OUTPUT" ]] || { echo "Output already exists; refusing overwrite"; exit 1; }
cp -n "$INPUT" "$INPUT.survival-discipline.backup"
java -jar patcher/build/libs/survival-discipline-patcher-1.0.0.jar --input "$INPUT" --output "$OUTPUT"
java -jar patcher/build/libs/survival-discipline-patcher-1.0.0.jar --verify "$OUTPUT"
