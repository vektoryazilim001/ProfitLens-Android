#!/usr/bin/env sh
set -eu
ROOT="$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
OUT="$ROOT/build/manual-tests"
mkdir -p "$OUT"
javac -d "$OUT" "$ROOT/app/src/main/java/com/profitlens/app/ProfitMath.java" "$ROOT/tests/ProfitMathTest.java"
java -cp "$OUT" ProfitMathTest
