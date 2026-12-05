#!/usr/bin/env bash
# SPDX-License-Identifier: Apache-2.0
# Builds the project, runs the tests and the parity check against the mermaid-cli reference output.
# Exit code 0: build green and no parity regression. Prints "parity: <passing>/<total>".
# Extra arguments go to the parity task, for example: ./verify.sh -PupdateBaseline=true
set -euo pipefail
cd "$(dirname "$0")"
./gradlew --quiet build
./gradlew --quiet :parity:parity "$@"
