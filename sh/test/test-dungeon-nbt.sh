#!/usr/bin/env bash
# Decode bundled templates with Minecraft's NBT implementation; offline Gradle caches required.
set -euo pipefail
cd "$(dirname "$0")/../.."
nbt_test_dir=$(mktemp -d)
trap 'rm -rf "$nbt_test_dir"' EXIT
cat > "$nbt_test_dir/test.gradle" <<'GRADLE'
allprojects {
    afterEvaluate {
        tasks.register('compileDungeonNbtTest', JavaCompile) {
            dependsOn tasks.named('classes')
            source = project.files(project.file('tests/DungeonNbtTest.java'))
            classpath = project.sourceSets.main.runtimeClasspath
            destinationDirectory = project.layout.buildDirectory.dir('dungeonNbtTest')
            options.compilerArgs += ['-proc:none']
        }
        tasks.register('testDungeonNbt', JavaExec) {
            dependsOn tasks.named('compileDungeonNbtTest')
            workingDir = project.projectDir
            classpath = project.files(project.layout.buildDirectory.dir('dungeonNbtTest')) + project.sourceSets.main.runtimeClasspath
            mainClass = 'DungeonNbtTest'
        }
    }
}
GRADLE
./gradlew -I "$nbt_test_dir/test.gradle" testDungeonNbt --offline --console=plain
