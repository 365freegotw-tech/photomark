#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
docker build -t photomark-android:34-jdk17 .
docker run --rm --cpus=2 --memory=4g --user "$(id -u):$(id -g)" -e HOME=/tmp -e GRADLE_USER_HOME=/workspace/.gradle-home -v "$PWD:/workspace" -w /workspace photomark-android:34-jdk17 bash -lc 'set -euo pipefail; export JAVA_HOME=/opt/java17; export PATH="$JAVA_HOME/bin:$PATH"; java -version; test -s .signing/photomark-release.jks; test -s .signing/release.properties; ./gradlew test assembleRelease --console=plain; cp app/build/outputs/apk/release/app-release.apk app/build/outputs/apk/release/PhotoMark-v1.1.apk'
