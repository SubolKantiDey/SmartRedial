#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/com/smartclinic/redial/RetryPolicy.java tests/RetryPolicyTest.java
java -cp "$out" RetryPolicyTest
