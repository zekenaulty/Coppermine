#!/usr/bin/env bash
# Run from an authorized disposable checkout, using an isolated prepared cache.
set -euo pipefail
e=$(cd "$(dirname "$0")" && pwd -P)
case "${1:---check}" in --check|--run) ;; *) echo 'Use --check or --run' >&2; exit 2 ;; esac
base=23c9c4614b907cfcd031d2b30204ab92bf9d0ce6
wanted=b08bfeeddd56e77c6231f2f0b5436a1f1cf490b9
file=coppermine/src/testmod/java/dev/zythis/coppermine/ConduitHardwareEditGameTests.java
git cat-file -e "$base^{commit}"
python3 -B "$e/verify.py" "$e/observed.txt"
d=$(mktemp -d "${TMPDIR:-/tmp}"/coppermine-boundaries-XXXXXXXX)
echo "Private scratch directory $d"
(
    export GIT_INDEX_FILE="$d/index"
    export GIT_ALTERNATE_OBJECT_DIRECTORIES="$(git rev-parse --path-format=absolute --git-path objects)"
    mkdir "$d/objects"
    export GIT_OBJECT_DIRECTORY="$d/objects"
    git read-tree "$base"
    git apply --cached --check "$e/probe.patch"
    git apply --cached "$e/probe.patch"
    test "$(git diff --cached --name-only "$base")" = "$file"
    test "$(git write-tree --prefix=coppermine/src/)" = "$wanted"
    git show ":$file" > "$d/probe.java"
    echo "Verified source tree $wanted"
)
if [[ ${1:---check} == --check ]]; then exit 0; fi
: "${JAVA_HOME:?Use a JDK 21}"
: "${GRADLE_USER_HOME:?Use an isolated, prepared Gradle cache}"
test -d .local/mod-cache
mkdir -p "$d/trial/.local"
git archive "$base" | tar xf - -C "$d/trial"
cp -R .local/mod-cache "$d/trial/.local/"
cd "$d/trial"
cp "$d/probe.java" "$file"
export PATH="$JAVA_HOME/bin:$PATH"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1" COPPERMINE_OFFLINE=1
opts=(--offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -q)
sh gradlew "${opts[@]}" compileJava > ../compile.log 2>&1
python3 -B "$e/savecalls.py" build/copper-tests/moddev/artifacts/neoforge-21.1.268.jar
sh gradlew "${opts[@]}" runGameTestServer -PgameTests=stage_boundaries_638,conduit_hardware > ../test.log 2>&1
python3 -B "$e/verify.py" ../test.log --log
