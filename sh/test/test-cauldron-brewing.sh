#!/usr/bin/env bash
# Real Forge server test using the shared disposable-world runner.
set -euo pipefail
MAW_SMOKE_SOURCES=tests/cauldron-brewing MAW_SMOKE_CLASS=CauldronBrewingSmoke \
    bash "$(dirname "$0")/test-weapon-journal.sh"
