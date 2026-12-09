#!/usr/bin/env bash
# Weapon journal book/persistence/notification checks in a disposable loopback-only Forge server.
# No existing worlds, player accounts or running game processes are used.
set -euo pipefail
cd "$(dirname "$0")/../.."
smoke_gradle=(./gradlew)
if [[ -n "${MAW_TEST_GRADLE_INIT:-}" ]]; then smoke_gradle+=(-I "$MAW_TEST_GRADLE_INIT"); fi
journal_smoke_dir=$(mktemp -d)
trap 'rm -rf "$journal_smoke_dir"' EXIT
mkdir -p "$journal_smoke_dir/server"
cat > "$journal_smoke_dir/test.gradle" <<'GRADLE'
allprojects {
    afterEvaluate {
        def scratch = new File(System.getProperty('maw.journalSmokeDir'))
        tasks.register('compileWeaponJournalSmoke', JavaCompile) {
            dependsOn tasks.named('classes')
            source = project.fileTree(System.getenv('MAW_SMOKE_SOURCES') ?: 'tests/weapon-journal') { include '*.java' }
            source project.file('tests/weapon-journal/WeaponJournalSmokeAgent.java')
            classpath = project.sourceSets.main.runtimeClasspath
            destinationDirectory = new File(scratch, 'classes')
            options.compilerArgs += ['-proc:none']
        }
        tasks.matching { it.name == 'runServer' }.configureEach {
            jvmArgs "-javaagent:${scratch}/smoke.jar=${scratch}/result.txt"
            systemProperty 'maw.smoke.class', System.getenv('MAW_SMOKE_CLASS') ?: 'WeaponJournalSmoke'
        }
    }
}
GRADLE
"${smoke_gradle[@]}" -Dmaw.journalSmokeDir="$journal_smoke_dir" -I "$journal_smoke_dir/test.gradle" compileWeaponJournalSmoke --offline --console=plain
printf 'Premain-Class: WeaponJournalSmokeAgent\n' > "$journal_smoke_dir/MANIFEST.MF"
jar cfm "$journal_smoke_dir/smoke.jar" "$journal_smoke_dir/MANIFEST.MF" -C "$journal_smoke_dir/classes" .
printf 'eula=true\n' > "$journal_smoke_dir/server/eula.txt"
cat > "$journal_smoke_dir/server/server.properties" <<'PROPERTIES'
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
if ! "${smoke_gradle[@]}" -Dmaw.journalSmokeDir="$journal_smoke_dir" -I "$journal_smoke_dir/test.gradle" \
    -PdevRunDirectory="$journal_smoke_dir/server" -PsmokeTest runServer --offline -x downloadAssets --console=plain \
    > "$journal_smoke_dir/server.log" 2>&1; then
    tail -80 "$journal_smoke_dir/server.log"
    exit 1
fi
if [[ ! -f "$journal_smoke_dir/result.txt" ]]; then
    tail -80 "$journal_smoke_dir/server.log"
    echo 'Weapon journal smoke: no result from server' >&2
    exit 1
fi
cat "$journal_smoke_dir/result.txt"
grep -qx PASS "$journal_smoke_dir/result.txt"
