#!/usr/bin/env bash
# Pure-Java tests for the compiled rune DSL. Java 17; no Minecraft runtime needed.
set -euo pipefail
cd "$(dirname "$0")/../.."
rune_test_dir=$(mktemp -d)
trap 'rm -rf "$rune_test_dir"' EXIT
javac -encoding UTF-8 -d "$rune_test_dir" \
    src/main/java/the_four_primitives_and_weapons/ai/lisp/LispInterpreter.java \
    src/main/java/the_four_primitives_and_weapons/rune/RuneScript.java tests/RuneScriptTest.java
java -cp "$rune_test_dir" RuneScriptTest
