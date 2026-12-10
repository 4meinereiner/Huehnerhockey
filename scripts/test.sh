#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
javac --release 8 -encoding UTF-8 -d "$OUT" \
  src/de/huehnerhockey/Match.java src/de/huehnerhockey/Lan.java tests/GameTest.java
java -cp "$OUT" de.huehnerhockey.GameTest
