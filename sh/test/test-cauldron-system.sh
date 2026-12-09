#!/usr/bin/env bash
# Full cauldron regression workflow, including real client key input and screenshots.
set -euo pipefail
cd "$(dirname "$0")/../.."
bash sh/test/test-brewing-lisp.sh
bash sh/test/test-cauldron-stir-motion.sh
bash sh/test/test-cauldron-jei.sh
bash sh/test/test-cauldron-brewing.sh
bash sh/test/test-cauldron-client.sh
