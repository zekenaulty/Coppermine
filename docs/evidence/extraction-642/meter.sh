#!/usr/bin/env bash
# Run after the stock control. Build outside source roots. Copy manually to the stopped disposable server only.
set -eu
root=$(dirname "$0")
target=$(mktemp -d)
mkdir -p "$target/META-INF"
classpath=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}"/caches/modules-2/files-2.1 -name '*.jar' -print | paste -sd:)
javac -proc:none -cp "build/copper-tests/moddev/artifacts/neoforge-21.1.268.jar:$classpath" \
    -d "$target" "$root/Meter.java"
cat > "$target/META-INF/neoforge.mods.toml" <<'META'
modLoader="javafml"
loaderVersion="[4,)"
license="All Rights Reserved"
[[mods]]
modId="meter642"
version="1"
displayName="Disposable #642 meter"
displayTest="IGNORE_ALL_VERSION"
META
jar --create --file "${Q:?set a private evidence directory}/meter642.jar" -C "$target" .
