#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
brewing_test_dir=$(mktemp -d)
trap 'rm -rf "$brewing_test_dir"' EXIT
javac -encoding UTF-8 -d "$brewing_test_dir" \
    src/main/java/the_four_primitives_and_weapons/ai/lisp/LispInterpreter.java \
    src/main/java/the_four_primitives_and_weapons/ai/lisp/FunctionalLisp.java \
    src/main/java/the_four_primitives_and_weapons/brewing/CauldronBrewingScript.java tests/CauldronBrewingScriptTest.java
java -cp "$brewing_test_dir" CauldronBrewingScriptTest
