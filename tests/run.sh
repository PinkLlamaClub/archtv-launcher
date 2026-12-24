#!/usr/bin/env bash
# Checks the settings, the config file and that docs/config.md is up to date. Needs only a JDK.
# "tests/run.sh docs" writes docs/config.md.
set -euo pipefail
cd "$(dirname "$0")/.."
out=$(mktemp -d); trap 'rm -rf "$out"' EXIT
javac -d "$out" src/dev/archtv/launcher/{Config,Presets}.java tests/*.java
if [[ ${1:-} == docs ]]; then java -cp "$out" Docs > docs/config.md; echo "wrote docs/config.md"; exit; fi
java -cp "$out" ConfigTest
java -cp "$out" Docs | diff -q - docs/config.md >/dev/null || { echo "docs/config.md is out of date: run tests/run.sh docs"; exit 1; }
echo "docs/config.md is up to date"
