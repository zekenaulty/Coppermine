#!/usr/bin/env bash
# From an authorized disposable checkout. Only the temporary index and export are written.
set -euo pipefail
e=$(cd "$(dirname "$0")" && pwd -P)
case "${1:---check}" in --check|--run) ;; *) echo 'Use --check or --run' >&2; exit 2 ;; esac
base=5fe3349cb85ef7e2caae2b4c2aaf678b690eb730
hardware=23c9c4614b907cfcd031d2b30204ab92bf9d0ce6
local_head=d5bd396f5951576c4fc6f9fcbb360508512365cc
clipboard=7829b9a477e05bf21f9ffbd56a2731f67fd76398
wanted=175afc26ee0d84c9f3034129a92babcc57849ca1
tests=coppermine/src/testmod/java/dev/zythis/coppermine
file="$tests/FoundryClipboardPairGameTests.java"
python3 -B "$e/verify.py" "$e/observed.txt"
for revision in "$base" "$hardware" "$local_head" "$clipboard"; do
    git cat-file -e "$revision^{commit}"
done
d=$(mktemp -d "${TMPDIR:-/tmp}"/coppermine-confirm-XXXXXXXX)
echo "Private scratch directory $d"
(
    export GIT_INDEX_FILE="$d/index"
    export GIT_ALTERNATE_OBJECT_DIRECTORIES="$(git rev-parse --path-format=absolute --git-path objects)"
    mkdir "$d/objects"
    export GIT_OBJECT_DIRECTORY="$d/objects"
    git read-tree "$base"
    git diff --no-ext-diff --no-textconv --binary --full-index "$base" "$clipboard" -- coppermine/src | git apply --cached
    git diff --no-ext-diff --no-textconv --binary --full-index "$hardware" "$local_head" -- coppermine/src | git apply --cached
    git show ":$tests/StationClipboardGameTests.java" > "$d/setup.java"
    python3 -B - "$d/setup.java" "$e/fixture.java.inc" > "$d/probe.java" <<'PY'
from pathlib import Path
import sys

setup, added = map(Path, sys.argv[1:])
prefix = setup.read_text().split("    @GameTest(", 1)[0]
prefix = prefix.replace("StationClipboardGameTests", "FoundryClipboardPairGameTests")
prefix = prefix.replace('"explorer_clipboard"', '"conduit_clip_638"')
prefix = prefix.replace("import net.minecraft.gametest.framework.GameTest;", """import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestRunner;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.LevelTickEvent;""")
print(prefix + "\n" + added.read_text(), end="")
PY
    oid=$(git hash-object -w "$d/probe.java")
    git update-index --add --cacheinfo "100644,$oid,$file"
    test "$(git write-tree --prefix=coppermine/src/)" = "$wanted"
    echo "Verified source tree $wanted"
    if [[ ${1:---check} == --run ]]; then
        mkdir "$d/trial"
        git archive "$(git write-tree)" | tar xf - -C "$d/trial"
    fi
)
if [[ ${1:---check} == --check ]]; then exit 0; fi
: "${JAVA_HOME:?Use JDK 21}"
: "${GRADLE_USER_HOME:?Use an isolated prepared Gradle cache}"
test -d .local/mod-cache
mkdir -p "$d/trial/.local"
cp -R .local/mod-cache "$d/trial/.local/"
cd "$d/trial"
export PATH="$JAVA_HOME/bin:$PATH"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=4 -XX:TieredStopAtLevel=1" COPPERMINE_OFFLINE=1
opts=(--offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -q)
sh gradlew "${opts[@]}" compileJava > ../compile.log 2>&1
sh gradlew "${opts[@]}" runGameTestServer -PgameTests=stage_delay_638,stage_poll_638,conduit_clip_638,conduit_stage,explorer_clipboard,explorer_edits,explorer_claim,explorer_supply,conduit_hardware,conduit_schedule > ../test.log 2>&1
python3 -B "$e/verify.py" ../test.log --log
python3 -B "$e/damage.py" ../test.log
