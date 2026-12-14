#!/usr/bin/env bash
# Retry dependency transport failures once. Never retry failing tests or compilation.
set -euo pipefail
log=$1
shift
run_gradle() {
  ./gradlew --no-daemon --console=plain "$@" 2>&1 | tee -a "$log"
}
if ! run_gradle "$@"; then
  if grep -Eq 'could not resolve plugin artifact|Could not (GET|HEAD)|Read timed out|Connection reset' "$log" &&
     ! grep -Eq 'tests? failed|Compilation error|There were failing tests|Lint found errors' "$log"; then
    echo '::warning::Gradle dependency download failed. Retrying with the Google-hosted Maven Central mirror in 15 seconds.' | tee -a "$log"
    sleep 15
    run_gradle -PciCentralMirror=true --info "$@"
  else
    exit 1
  fi
fi
