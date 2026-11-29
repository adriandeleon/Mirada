#!/usr/bin/env bash
#
# Fetches the Maven that ./mvnw runs, retrying, before a CI job's first ./mvnw. The wrapper
# downloads it once per fresh runner with a single wget and no retry, and that fetch from
# repo.maven.apache.org has failed now and then (four times on one day in 2026-11), failing jobs
# that had nothing wrong with them. Once it is in ~/.m2/wrapper, ./mvnw uses that copy.
set -euo pipefail
cd "$(dirname "$0")/.."
for attempt in 1 2 3 4 5; do
  if ./mvnw -B -q --version >/dev/null; then exit 0; fi
  echo "Fetching Maven failed (attempt $attempt of 5); trying again in $((attempt * 15)) s" >&2
  sleep $((attempt * 15))
done
echo "Could not fetch Maven after 5 attempts" >&2
exit 1
