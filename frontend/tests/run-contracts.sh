#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
BUILD=$(mktemp -d)
trap 'rm -rf "$BUILD"' EXIT
if [ -x node_modules/.bin/tsc ]; then TSC=node_modules/.bin/tsc; else TSC=tsc; fi
"$TSC" --strict --target ES2022 --module commonjs --moduleResolution node --outDir "$BUILD" src/api/client.ts src/api/contracts.ts src/models/types.ts
CONTRACT_BUILD="$BUILD" node --test tests/contracts.test.cjs
