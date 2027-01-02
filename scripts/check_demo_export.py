"""Rehearse a Create: Coppermine launcher import, then boot the shipped JAR on loopback."""
import argparse
import hashlib
import io
import json
import queue
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
import zipfile
from pathlib import Path, PurePosixPath

import guidance
import quests

ROOT = Path(__file__).resolve().parents[1]


def require(value, message):
    if not value:
        raise ValueError(message)


def stage(archive, run, base, mods):
    with zipfile.ZipFile(archive) as z:
        require(z.testzip() is None, "Corrupt pack archive")
        require(len(set(z.namelist())) == len(z.namelist()), "Duplicate pack entries")
        manifest = json.loads(z.read("manifest.json"))
        require(manifest["name"] == base["name"] == "Create: Coppermine"
                and manifest["version"] == base["version"], "Incorrect pack title or version")
        require(manifest["manifestType"] == "minecraftModpack" and manifest["manifestVersion"] == 1
                and manifest["overrides"] == "overrides", "Incorrect pack manifest format")
        pins = mods + guidance.shader_packs()
        refs = [(f["projectID"], f["fileID"]) for f in manifest["files"] if f["required"]]
        require(len(refs) == len(pins) == len(manifest["files"]) and set(refs) == {(m["projectID"],m["fileID"]) for m in pins}, "Manifest pins differ")
        require(manifest["minecraft"]["version"] == base["minecraft"] and manifest["minecraft"]["modLoaders"] == [{"id":"neoforge-"+base["neoforge"],"primary":True}], "Loader or Minecraft version differs")
        prefix = "overrides/"
        jarname = "mods/" + guidance.runtime_name(base)
        checked = set()
        game = guidance.PROFILES[guidance.GAME]
        source = game / "overrides"
        for n in z.namelist():
            if n == "manifest.json":
                continue
            require(n.startswith(prefix) and "\\" not in n, "Unexpected pack path " + n)
            rel = PurePosixPath(n[len(prefix):])
            require(rel.parts and all(piece not in (".", "..") and ":" not in piece for piece in rel.parts) and not rel.is_absolute(), "Unexpected override")
            data = z.read(n)
            if str(rel) == jarname:
                with zipfile.ZipFile(io.BytesIO(data)) as jar:
                    names = jar.namelist()
                    guidance.verify_runtime(jar, base)
                    excluded = {p.stem.lower() for p in (game / "src/testmod/java").rglob("*.java")}
                    require(all(PurePosixPath(k).stem.split("$")[0].lower() not in excluded and "gametest" not in k.lower() and "testmod" not in k.lower() for k in names), "Test code in shipped jar")
                    resources = game / "src/main/resources"
                    journal = "data/coppermine/copperline/journal.json"
                    require(jar.read(journal) == (resources / journal).read_bytes(), "Stale packed journal")
                    table_resources = [
                        "assets/coppermine/blockstates/project_table.json", "assets/coppermine/models/item/project_table.json",
                        "assets/coppermine/models/block/project_table.json", "assets/coppermine/textures/gui/container/project_table.png",
                        "assets/coppermine/lang/en_us.json", "data/coppermine/recipe/project_table.json",
                        "data/coppermine/loot_table/blocks/project_table.json", "data/coppermine/advancement/field/project_table.json",
                        "data/coppermine/advancement/recipes/decorations/project_table.json", "data/minecraft/tags/block/mineable/axe.json"
                    ]
                    model = json.loads((resources/"assets/coppermine/models/block/project_table.json").read_text(encoding="utf-8"))
                    table_resources.extend("assets/coppermine/textures/" + tex.split(":",1)[1] + ".png"
                                           for tex in model["textures"].values() if tex.startswith("coppermine:"))
                    for resource in table_resources:
                        require(resource in names and jar.read(resource) == (resources/resource).read_bytes(),
                                "Missing or stale Project Table resource " + resource)
                    kit_items = ["seed_patty", "toasted_seedcake", "mess_tin", "porters_supper", "survey_cord"]
                    kit_resources = [f"assets/coppermine/{path}/{item}.{ext}" for item in kit_items
                                     for path, ext in [("models/item", "json"), ("textures/item", "png")]]
                    for name in ("seed_patty", "mess_tin", "porters_supper", "survey_cord", "seedcake_on_campfire",
                                 "seedcake_in_furnace", "seedcake_in_smoker"):
                        kit_resources.append(f"data/coppermine/recipe/{name}.json")
                    kit_resources += ["data/coppermine/tags/item/supper_fillings.json", "data/coppermine/advancement/field/first_supper.json",
                                      "data/coppermine/advancement/field/measure_route.json"]
                    for resource in kit_resources:
                        require(resource in names and jar.read(resource) == (resources/resource).read_bytes(),
                                "Missing or stale field kit resource " + resource)
                    # The whole in-game library must travel with the compiled code, including fabrication
                    # plans, inherited models, quest witnesses and textures only referenced by other assets.
                    for tree in ("data", "assets"):
                        expected = {p.relative_to(resources).as_posix(): p for p in (resources/tree).rglob("*") if p.is_file()}
                        for key, path in expected.items():
                            require(key in names and jar.read(key) == path.read_bytes(), "Missing or stale pack resource " + key)
            else:
                allowed_configs = {
                    "config/invtweaks-client.toml",
                    "config/ftbchunks-client.snbt",
                    "config/ftbchunks-world.snbt",
                    "config/defaultoptions/keybindings.txt",
                    "config/defaultoptions/options.txt",
                    "journeymap/server/6.0/journeymap.server.global.config",
                }
                # One quest bundle per industrial profile (#432): quests/ for Normal, quests-<profile>/ for the others.
                require(re.match(r"config/ftbquests/quests(-easy|-expert|-extreme)?/", rel.as_posix()) is not None
                        or str(rel) in allowed_configs or rel.parts[:2] == ("resourcepacks", "Connected-Glass"),
                        "Unexpected packaged override " + str(rel))
                require((source/rel).read_bytes() == data, "Stale packaged file " + str(rel))
            target = run / rel
            target.parent.mkdir(parents=True, exist_ok=True)
            target.write_bytes(data)
            checked.add(str(rel))
        require(checked == {p.relative_to(source).as_posix() for p in source.rglob("*") if p.is_file()} | {jarname}, "Incomplete overrides")
    for m in guidance.server_mods(mods):
        p = ROOT / ".local/mod-cache" / guidance.GAME / m["filename"]
        require(hashlib.sha256(p.read_bytes()).hexdigest() == m["sha256"], "Bad cached jar " + p.name)
        shutil.copyfile(p, run/"mods"/p.name)


def run_check():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--eula-file", required=True, type=Path, help="Already accepted Minecraft EULA for this local test server")
    args = parser.parse_args()
    require(any(line.strip().lower() == "eula=true" for line in args.eula_file.read_text().splitlines()), "No previous EULA acceptance in supplied file")
    base, mods = guidance.lock_data()
    book, _ = quests.compile_book(quests.approved(quests.CHAPTERS))
    chapters = [json.loads(data) for name, data in book.items() if name.startswith("chapters/")]
    expected_counts = (len(chapters), sum(len(chapter["quests"]) for chapter in chapters))
    archive = ROOT / "dist" / guidance.archive_name(base)
    (ROOT/"runs").mkdir(exist_ok=True)
    run = Path(tempfile.mkdtemp(prefix="export-", dir=ROOT/"runs"))
    stage(archive, run, base, mods)
    shutil.copyfile(args.eula_file, run/"eula.txt")
    (run/"server.properties").write_text("server-ip=127.0.0.1\nserver-port=0\nonline-mode=false\nview-distance=3\nsimulation-distance=3\n")
    cmd = guidance.gradle(offline=True) + ["--project-cache-dir", ".gradle/export-check", "runServer",
                                          "-PcopperExportRun=" + run.name, "--console=plain"]
    print("Pure MDK, imported mod files and quest overrides in", run, flush=True)
    seen = {"boot": False, "quests": False, "stop": False}
    loaded_counts = None
    messages = queue.Queue()
    with (run/"check.log").open("w", encoding="utf-8") as log:
        proc = subprocess.Popen(cmd, cwd=ROOT, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8", errors="replace")
        def relay():
            for line in proc.stdout:
                messages.put(line)
            messages.put(None)
        threading.Thread(target=relay, daemon=True).start()
        sent = False
        try:
            deadline = time.monotonic() + 300
            while time.monotonic() < deadline:
                try:
                    line = messages.get(timeout=1)
                except queue.Empty:
                    continue
                if line is None:
                    break
                log.write(line)
                log.flush()
                l = line.lower()
                seen["boot"] |= "done (" in l and 'for help' in l
                book_counts = re.search(r"loaded \d+ chapter groups?, (\d+) chapters?, (\d+) quests?\b", l)
                if book_counts:
                    loaded_counts = tuple(map(int, book_counts.groups()))
                    seen["quests"] = loaded_counts == expected_counts
                seen["stop"] |= "stopping server" in l
                if "error" in l or "exception" in l or book_counts or "done (" in l or "0 of a max" in l or "build successful" in l:
                    print(line.rstrip(), flush=True)
                if seen["boot"] and loaded_counts is not None and not sent:
                    proc.stdin.write("list\nstop\n")
                    proc.stdin.flush()
                    sent = True
            if not sent and proc.poll() is None:
                proc.stdin.write("stop\n")
                proc.stdin.flush()
            rc = proc.wait(timeout=60)
        finally:
            if proc.poll() is None:
                proc.terminate()
    require(rc == 0 and all(seen.values()), f"Server check incomplete {seen}, exit {rc}. "
            f"Loaded chapter and quest counts {loaded_counts}, expected {expected_counts}. See {run/'check.log'}")
    print(f"Verified packaged world boot, {expected_counts[0]} chapters and {expected_counts[1]} quests, clean shutdown. SHA-256", hashlib.sha256(archive.read_bytes()).hexdigest())


if __name__ == "__main__":
    try:
        run_check()
    except (OSError, ValueError, KeyError, subprocess.SubprocessError, zipfile.BadZipFile) as err:
        sys.exit(str(err))

