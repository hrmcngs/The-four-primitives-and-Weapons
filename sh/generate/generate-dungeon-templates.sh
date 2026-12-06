#!/usr/bin/env bash
# Rebuild the bundled example rooms using Java 17 and Minecraft's NBT writer.
# This overwrites structures/dungeon/{square,cross}.nbt; custom room IDs are unaffected.
set -euo pipefail
cd "$(dirname "$0")/../.."
./gradlew -I tools/dungeon/generate-templates.gradle generateDungeonTemplates --offline --console=plain
