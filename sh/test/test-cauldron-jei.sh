#!/usr/bin/env bash
# Pure update-planning tests; the JEI API adapter is verified by compileJava.
set -euo pipefail
cd "$(dirname "$0")/../.."
jei_test_dir=$(mktemp -d)
trap 'rm -rf "$jei_test_dir"' EXIT
javac -encoding UTF-8 -d "$jei_test_dir" \
    src/main/java/the_four_primitives_and_weapons/ai/lisp/LispInterpreter.java \
    src/main/java/the_four_primitives_and_weapons/ai/lisp/FunctionalLisp.java \
    src/main/java/the_four_primitives_and_weapons/brewing/CauldronBrewingScript.java \
    src/main/java/the_four_primitives_and_weapons/integration/jei/JeiRecipeSnapshot.java tests/CauldronJeiSyncTest.java
java -cp "$jei_test_dir" CauldronJeiSyncTest
