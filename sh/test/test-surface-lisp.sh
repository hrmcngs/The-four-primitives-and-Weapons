#!/usr/bin/env bash
# Test surface-placement math without Minecraft or Python.
set -euo pipefail
cd "$(dirname "$0")/../.."
surface_test_dir=$(mktemp -d)
trap 'rm -rf "$surface_test_dir"' EXIT
javac -encoding UTF-8 -d "$surface_test_dir" \
    src/main/java/the_four_primitives_and_weapons/ai/lisp/LispInterpreter.java \
    src/main/java/the_four_primitives_and_weapons/surface/TerrainRules.java tests/TerrainRulesTest.java
java -cp "$surface_test_dir" TerrainRulesTest
