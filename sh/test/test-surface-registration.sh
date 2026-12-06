#!/usr/bin/env bash
# Real Minecraft datapack discovery/reload tests, without starting a world.
set -euo pipefail
cd "$(dirname "$0")/../.."
surface_registration_dir=$(mktemp -d)
trap 'rm -rf "$surface_registration_dir"' EXIT
cat > "$surface_registration_dir/test.gradle" <<'GRADLE'
allprojects {
    afterEvaluate {
        tasks.register('compileSurfaceRegistrationTest', JavaCompile) {
            dependsOn tasks.named('classes')
            source = project.files(project.file('tests/SurfaceBuildingRegistrationTest.java'))
            classpath = project.sourceSets.main.runtimeClasspath
            destinationDirectory = project.layout.buildDirectory.dir('surfaceRegistrationTest')
            options.compilerArgs += ['-proc:none']
        }
        tasks.register('testSurfaceRegistration', JavaExec) {
            dependsOn tasks.named('compileSurfaceRegistrationTest')
            workingDir = project.layout.buildDirectory.dir('surfaceRegistrationTest').get().asFile
            classpath = project.files(project.layout.buildDirectory.dir('surfaceRegistrationTest')) + project.sourceSets.main.runtimeClasspath
            mainClass = 'the_four_primitives_and_weapons.surface.SurfaceBuildingRegistrationTest'
        }
    }
}
GRADLE
./gradlew -I "$surface_registration_dir/test.gradle" testSurfaceRegistration --offline --console=plain
