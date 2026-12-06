#!/usr/bin/env bash
# Actual command/effect/particle/debug checks in a disposable loopback-only Forge server.
# No existing worlds, player accounts or running game processes are used.
set -euo pipefail
cd "$(dirname "$0")/../.."
element_smoke_dir=$(mktemp -d)
trap 'rm -rf "$element_smoke_dir"' EXIT
mkdir -p "$element_smoke_dir/server"
cat > "$element_smoke_dir/test.gradle" <<'GRADLE'
allprojects {
    afterEvaluate {
        def scratch = new File(System.getProperty('maw.elementSmokeDir'))
        tasks.register('compileElementCommandSmoke', JavaCompile) {
            dependsOn tasks.named('classes')
            source = project.fileTree('tests/element-command') { include '*.java' }
            classpath = project.sourceSets.main.runtimeClasspath
            destinationDirectory = new File(scratch, 'classes')
            options.compilerArgs += ['-proc:none']
        }
        tasks.matching { it.name == 'runServer' }.configureEach {
            jvmArgs "-javaagent:${scratch}/smoke.jar=${scratch}/result.txt"
            systemProperty 'maw.smoke.class', System.getenv('MAW_SMOKE_CLASS') ?: 'ElementDamageCommandSmoke'
        }
    }
}
GRADLE
./gradlew -Dmaw.elementSmokeDir="$element_smoke_dir" -I "$element_smoke_dir/test.gradle" compileElementCommandSmoke --offline --console=plain
printf 'Premain-Class: ElementDamageCommandSmokeAgent\n' > "$element_smoke_dir/MANIFEST.MF"
jar cfm "$element_smoke_dir/smoke.jar" "$element_smoke_dir/MANIFEST.MF" -C "$element_smoke_dir/classes" .
printf 'eula=true\n' > "$element_smoke_dir/server/eula.txt"
cat > "$element_smoke_dir/server/server.properties" <<'PROPERTIES'
server-ip=127.0.0.1
server-port=0
online-mode=false
level-type=minecraft:flat
generate-structures=false
view-distance=2
simulation-distance=2
spawn-protection=0
max-tick-time=0
PROPERTIES
if ! ./gradlew -Dmaw.elementSmokeDir="$element_smoke_dir" -I "$element_smoke_dir/test.gradle" \
    -PdevRunDirectory="$element_smoke_dir/server" -PsmokeTest runServer --offline -x downloadAssets --console=plain \
    > "$element_smoke_dir/server.log" 2>&1; then
    tail -80 "$element_smoke_dir/server.log"
    exit 1
fi
if [[ ! -f "$element_smoke_dir/result.txt" ]]; then
    tail -80 "$element_smoke_dir/server.log"
    echo 'Element command smoke: no result from server' >&2
    exit 1
fi
cat "$element_smoke_dir/result.txt"
grep -qx PASS "$element_smoke_dir/result.txt"
