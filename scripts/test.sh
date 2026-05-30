#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_DIR="$ROOT_DIR/out-test"

rm -rf "$OUT_DIR"
mkdir -p "$OUT_DIR"

SOURCE_LIST="$OUT_DIR/sources.txt"
find "$ROOT_DIR/src/main/java" "$ROOT_DIR/src/test/java" -name '*.java' | sort > "$SOURCE_LIST"

if [[ ! -s "$SOURCE_LIST" ]]; then
  echo "No Java sources found."
  exit 1
fi

javac -encoding UTF-8 -d "$OUT_DIR" @"$SOURCE_LIST"

tests=(
  com.rcwxx.notification.FileNotificationStoreTest
  com.rcwxx.notification.JsonCodecTest
  com.rcwxx.notification.NotificationServiceTest
  com.rcwxx.notification.NotificationValidationTest
  com.rcwxx.notification.ContractSmokeTest
  com.rcwxx.notification.DeliveryWorkerTest
  com.rcwxx.notification.RetryPolicyTest
  com.rcwxx.notification.RestartRecoveryTest
  com.rcwxx.notification.NotificationQueryTest
  com.rcwxx.notification.ManualResolutionTest
)

for test in "${tests[@]}"; do
  echo "Running $test"
  java -ea -cp "$OUT_DIR" "$test"
done
