#!/usr/bin/env bash
# Starts the dev gateway, runs the Kotlin end-to-end check against it, stops the gateway. Needs node, npm ci in edge/, and kotlinc.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
PORT="${PORT:-8791}"
cd "$ROOT/edge"
FREE_DAILY_TRANSFORMS=9 RATE_PER_MINUTE=1000 PORT=$PORT npx tsx scripts/dev-server.ts > /tmp/kern-dev-gateway.log 2>&1 &
GW=$!
trap 'kill $GW 2>/dev/null || true' EXIT
for i in $(seq 1 60); do curl -s -o /dev/null "http://127.0.0.1:$PORT/v1/nope" && break; sleep 0.5; done
cd "$ROOT"
CORE=$(find android/core/src/main/kotlin -name '*.kt' ! -name AppContainer.kt)
kotlinc -classpath "${ANDROID_JAR:-/tmp/dl/android36.jar}" $CORE scripts/e2e/*.kt -include-runtime -d /tmp/kern-e2e.jar 2>&1 | grep -E "error:|^e:" || true
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp /tmp/kern-e2e.jar E2EKt "http://127.0.0.1:$PORT"
