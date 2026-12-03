#!/usr/bin/env bash
# Measure allocations/time for six default Luna rules. Java 17 required.
# Optional argument: baseline Git revision (e.g. 7ab0db26).
set -euo pipefail
cd "$(dirname "$0")/../.."
if (( $# > 1 )); then echo "Usage: bash sh/test/benchmark-luna-lisp.sh [baseline-revision]" >&2; exit 1; fi
benchmark_dir=$(mktemp -d)
trap 'rm -rf "$benchmark_dir"' EXIT
formula=src/main/resources/data/the_four_primitives_and_weapons/luna/formula.lisp
if (( $# == 1 )); then
    baseline=$(git rev-parse --verify --end-of-options "$1^{commit}")
    mkdir -p "$benchmark_dir/source"
    git show "$baseline:src/main/java/the_four_primitives_and_weapons/util/LunaBehaviorScript.java" > "$benchmark_dir/source/LunaBehaviorScript.java"
    git show "$baseline:src/main/java/the_four_primitives_and_weapons/ai/lisp/LispInterpreter.java" > "$benchmark_dir/source/LispInterpreter.java"
    # Both revisions intentionally receive the same formula and sensor inputs.
    javac -encoding UTF-8 -d "$benchmark_dir/before" "$benchmark_dir/source/"*.java tests/LunaEvaluationBenchmark.java
    echo "Baseline: $baseline"
    java -cp "$benchmark_dir/before" LunaEvaluationBenchmark "$formula"
fi
javac -encoding UTF-8 -d "$benchmark_dir/after" \
    src/main/java/the_four_primitives_and_weapons/ai/lisp/LispInterpreter.java \
    src/main/java/the_four_primitives_and_weapons/util/LunaBehaviorScript.java tests/LunaEvaluationBenchmark.java
echo "Current working tree"
java -cp "$benchmark_dir/after" LunaEvaluationBenchmark "$formula"
