#!/usr/bin/env bash
# Run from the root of a disposable candidate export. See README for prerequisites.
set -euo pipefail
D=$(cd "$(dirname "$0")" && pwd)
Q=.local/k3
R=runs/coppermine-qa-server
test -f gradlew && test ! -e .git && test ! -e "$Q" && test ! -e "$R" || exit 2
grep -qx 'eula=true' "${ACCEPTED_EULA:?Path to already accepted disposable QA eula.txt}"
mkdir -p "$Q/extra" "$R"
cp "$D/PaidDeparture825.java.txt" "$Q/extra/PaidDeparture825.java"
cp "$ACCEPTED_EULA" "$R/eula.txt"
cat > "$Q/driver.gradle" <<'GRADLE'
allprojects { p ->
    p.afterEvaluate {
        if (p == p.rootProject && p.hasProperty('copperTests')) {
            p.sourceSets.main.java.srcDir(p.file('.local/k3/extra'))
        }
    }
}
GRADLE
cat > "$R/server.properties" <<'PROPS'
server-ip=127.0.0.1
server-port=28251
online-mode=false
enable-rcon=false
enable-query=false
level-name=k3-paid-825
level-type=minecraft:flat
generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains"}
level-seed=825
view-distance=5
simulation-distance=4
max-players=1
difficulty=peaceful
PROPS
export COPPERMINE_OFFLINE=1 JAVA_TOOL_OPTIONS=-XX:ActiveProcessorCount=3
for phase in seed early late locked approach; do
  if [[ $phase != seed ]]; then cp -a "$Q/seed" "$R/k3-paid-825"; fi
  echo "$phase" > "$R/paid825.phase"
  log="$Q/$phase.log"
  bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
    -Pcoppermine -PcopperTests -I "$Q/driver.gradle" compileJava runServer --console=plain > "$log" 2>&1
  grep -F "K3 PASS $phase" "$log"
  grep -q 'All dimensions are saved' "$log"
  grep -q 'BUILD SUCCESSFUL' "$log"
  grep -qx 'done' "$R/paid825.phase"
  mv "$R/k3-paid-825" "$Q/$phase"
done
