#!/usr/bin/env bash
# Runs ./gradlew with the output captured to $CI_GRADLE_LOG (default: gradle-build.log).
# On failure it emits a GitHub error annotation (plus a step-summary block) with the
# Gradle error excerpt, so the cause stays visible even when raw log downloads
# (results-receiver.actions.githubusercontent.com) are unavailable from a given network.
set -uo pipefail

LOG="${CI_GRADLE_LOG:-gradle-build.log}"

./gradlew "$@" 2>&1 | tee "$LOG"
status=${PIPESTATUS[0]}

if [ "$status" -ne 0 ]; then
  python3 - "$LOG" <<'PY'
import os
import re
import sys

path = sys.argv[1]
try:
    log = open(path, encoding="utf-8", errors="replace").read()
except OSError:
    log = ""

parts = []

# "FAILURE: ... What went wrong: ..." block (build errors, missing keystore, OOM…).
failure = re.search(r"(?s)FAILURE: .*?(?=\n\* Try:|\nBUILD FAILED|\Z)", log)
if failure:
    parts.append(failure.group(0).strip())

# Kotlin/Java compilation errors ("e: file.kt:…").
compile_errors = [line for line in log.splitlines() if line.startswith("e: ")]
if compile_errors:
    parts.append("\n".join(compile_errors[:40]))

if not parts:
    parts.append("\n".join(log.splitlines()[-80:]))

excerpt = "\n\n".join(parts)[:6000]

summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
if summary_path:
    try:
        with open(summary_path, "a", encoding="utf-8") as handle:
            handle.write("### Gradle build failed\n\n```\n" + excerpt + "\n```\n")
    except OSError:
        pass

encoded = excerpt.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")
print("::error title=Gradle build failed::" + encoded)
PY
fi

exit "$status"
