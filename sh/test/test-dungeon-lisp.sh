#!/usr/bin/env bash
# Deterministic dungeon layout tests; no Minecraft world or Gradle required.
set -euo pipefail
cd "$(dirname "$0")/../.."
dungeon_test_dir=$(mktemp -d)
trap 'rm -rf "$dungeon_test_dir"' EXIT
javac -encoding UTF-8 -d "$dungeon_test_dir" \
    src/main/java/the_four_primitives_and_weapons/ai/lisp/LispInterpreter.java \
    src/main/java/the_four_primitives_and_weapons/dungeon/DungeonLayoutScript.java \
    src/main/java/the_four_primitives_and_weapons/dungeon/DungeonTemplatePlan.java tests/DungeonLayoutScriptTest.java
java -cp "$dungeon_test_dir" DungeonLayoutScriptTest
