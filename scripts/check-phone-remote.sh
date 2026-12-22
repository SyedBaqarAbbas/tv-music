#!/usr/bin/env bash
# Isolated phone sessions, loopback HTTP and offline YouTube playlist contracts.
set -euo pipefail
project="$(cd -- "$(dirname -- "$0")/.." && pwd)"
cd "$project"
if [[ -z "${JAVA_HOME:-}" && -x .tools/jdk-17/bin/javac ]]; then export JAVA_HOME="$project/.tools/jdk-17"; fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
framework=.tools/java-check/android-all-11-robolectric-6757853.jar
if [[ ! -f "$framework" ]]; then ./scripts/check-native-provider.sh; fi
classes="$(mktemp -d "${TMPDIR:-/tmp}/phone-remote.XXXXXXXX")"
trap 'rm -rf -- "$classes"' EXIT
native=app/src/main/java/dev/ytmusictv/nativeapp
javac -J-Xmx256m --release 17 -d "$classes" -cp "$framework" \
    "$native"/model/*.java "$native"/provider/{NativeMusicProvider,ProviderHttp}.java \
    "$native"/remote/{Catalogue,GoogleLists,LanServer,Library,Phones,Problem,RemoteArtwork,RemoteConfig,YouTubeAccount}.java \
    tests/nativeapp/remote/*.java
for test in PhoneRemoteTest GoogleListsTest; do
    java -Xmx96m -cp "$classes:$framework" dev.ytmusictv.nativeapp.remote."$test"
done
