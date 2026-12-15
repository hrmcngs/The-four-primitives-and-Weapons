#!/usr/bin/env bash
set -euo pipefail
MAW_SMOKE_SOURCES=tests/iron-katana MAW_SMOKE_CLASS=IronKatanaSmoke \
    bash "$(dirname "$0")/test-weapon-journal.sh"
