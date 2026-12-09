#!/usr/bin/env bash
# Real Minecraft client input in a disposable single-player world; never opens the user's saves.
set -euo pipefail
cd "$(dirname "$0")/../.."
mkdir -p build/cauldron-client-smoke
client_report=$(mktemp -d "$PWD/build/cauldron-client-smoke/run.XXXXXX")
client_scratch=$(mktemp -d)
cleanup() {
    for shot in "$client_scratch/client/screenshots/"*.png; do
        if [[ -f "$shot" ]]; then cp "$shot" "$client_report/"; fi
    done
    rm -rf "$client_scratch"
}
trap cleanup EXIT
mkdir -p "$client_scratch/client"
cat > "$client_scratch/client/options.txt" <<'OPTIONS'
renderDistance:2
simulationDistance:5
maxFps:30
pauseOnLostFocus:false
lang:ja_jp
tutorialStep:none
soundCategory_master:0.0
OPTIONS
cat > "$client_report/test.gradle" <<'GRADLE'
allprojects {
    afterEvaluate {
        def report = new File(System.getProperty('maw.clientSmokeReport'))
        tasks.register('compileCauldronClientSmoke', JavaCompile) {
            dependsOn tasks.named('classes')
            source = project.fileTree('tests/cauldron-client') { include '*.java' }
            classpath = project.sourceSets.main.runtimeClasspath
            destinationDirectory = new File(report, 'classes')
            options.compilerArgs += ['-proc:none']
        }
        tasks.matching { it.name == 'runClient' }.configureEach {
            jvmArgs "-javaagent:${report}/smoke.jar=${report}/result.txt"
            if (System.getProperty('os.name').toLowerCase().contains('mac')) jvmArgs '-XstartOnFirstThread'
            maxHeapSize = '2G'
            args '--width', '960', '--height', '600'
        }
    }
}
GRADLE
client_gradle=(./gradlew)
if [[ -n "${MAW_TEST_GRADLE_INIT:-}" ]]; then client_gradle+=(-I "$MAW_TEST_GRADLE_INIT"); fi
printf 'Client automation report: %s\n' "$client_report"
"${client_gradle[@]}" -Dmaw.clientSmokeReport="$client_report" -I "$client_report/test.gradle" compileCauldronClientSmoke --offline --console=plain
printf 'Premain-Class: CauldronClientSmokeAgent\n' > "$client_report/MANIFEST.MF"
jar cfm "$client_report/smoke.jar" "$client_report/MANIFEST.MF" -C "$client_report/classes" .
if ! "${client_gradle[@]}" -Dmaw.clientSmokeReport="$client_report" -I "$client_report/test.gradle" \
    -PdevRunDirectory="$client_scratch/client" runClient --offline -x downloadAssets --console=plain > "$client_report/client.log" 2>&1; then
    tail -90 "$client_report/client.log"
    if [[ -f "$client_report/result.txt" ]]; then cat "$client_report/result.txt"; fi
    exit 1
fi
if [[ ! -f "$client_report/result.txt" ]]; then tail -90 "$client_report/client.log"; echo 'No client automation result'; exit 1; fi
cat "$client_report/result.txt"
grep -qx PASS "$client_report/result.txt"
