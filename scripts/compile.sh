#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_DIR="$ROOT_DIR/out"

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

SOURCE_LIST="$OUT_DIR/sources.txt"
find "$ROOT_DIR/src/main/java" -name '*.java' | sort > "$SOURCE_LIST"

if [[ ! -s "$SOURCE_LIST" ]]; then
  echo "No main Java sources found."
  exit 1
fi

javac -encoding UTF-8 -d "$OUT_DIR" @"$SOURCE_LIST"
