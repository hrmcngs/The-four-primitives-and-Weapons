#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
stir_test_dir=$(mktemp -d)
trap 'rm -rf "$stir_test_dir"' EXIT
javac -encoding UTF-8 -d "$stir_test_dir" src/main/java/the_four_primitives_and_weapons/brewing/CauldronStirMotion.java tests/CauldronStirMotionTest.java
java -cp "$stir_test_dir" CauldronStirMotionTest
