"""Read-only Test 0032 screen and asset census. Run python3 scan.py REPO RELEASE_DIR > report.json.
Use a clean Coppermine checkout with first-parent history. No registry dump or runtime behavior implied.
"""
import collections, hashlib, json, re, subprocess, sys, zipfile
from pathlib import Path
repo,release=map(Path,sys.argv[1:])
r=Path("coppermine/src/main/resources/assets/coppermine")
j=Path("coppermine/src/main/java/dev/zythis/coppermine")
def git(*args):return subprocess.check_output(["git","-C",repo,*args],text=True).strip()
def digest(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def files(folder,ext):
    root=repo/r/folder
    return sorted(p.relative_to(root).as_posix() for p in root.rglob("*."+ext))
def delta(pin,path,added=False):
    args=["diff","--name-only"]
    if added:args.append("--diff-filter=A")
    return [str(Path(p).relative_to(path)) for p in git(*args,pin,"HEAD","--",path).splitlines()]
def shared(root,seen=()):
    if root in seen:raise ValueError(root)
    obj=json.loads((repo/r/"models"/(root+".json")).read_bytes())
    parent=obj.get("parent","")
    ts=shared(parent.split(":",1)[1],seen+(root,)) if parent.startswith("coppermine:") else set()
    for target in obj.get("textures",{}).values():
        if not target.startswith("#"):
            ns,key=target.split(":",1)
            ts.add("assets/"+ns+"/textures/"+key+".png")
    return ts
sums={line.split()[1]:line.split()[0] for line in (release/"SHA256SUMS").read_text().splitlines()}
assert digest(release/"manifest.json")==sums["manifest.json"]
m=json.loads((release/"manifest.json").read_bytes())
assert m["version"]=="0032" and m["inventory"]=="manifest/snapshot-0005.json"
# Timestamp in Snapshot 5's inventory. Uploader revision is absent from this clone.
time="2026-12-28T05:39:00Z"
pin=git("rev-list","--first-parent","-1","--before="+time,"HEAD")
assert not git("diff","--name-only","HEAD","--",r,j)
java={p.name:p.read_text() for p in sorted((repo/j).rglob("*.java")) if p.parent.name=="client" or p.parent==repo/j}
screens=sorted({k for text in java.values() if 'RegisterMenuScreensEvent' in text for k in re.findall(r'\.register\([^;\n,]+,\s*(\w+)::new\s*\)',text)})
refs=collections.defaultdict(list)
for file,text in java.items():
    for name in set(re.findall(r"StationArt\.(\w+)",text)):
        refs[name.lower()].append(file)
assets={k:set(files("textures/"+k,"png")) for k in ("gui","block","item")}
new={p[:-5]:sorted(shared(p[:-5].removeprefix('models/'))) for p in delta(pin,r,True) if p.startswith("models/")}
newclasses={}
for path in delta(pin,j,True):
    if path.startswith("client/") and path.endswith("Screen.java"):
        cls=Path(path).stem
        text=java[cls+".java"]
        newclasses[cls]={"open_from":[file for file,s in java.items() if cls+".open(" in s],
            "fill_lines":[i for i,line in enumerate(text.splitlines(),1) if ".fill(" in line],
            "uses_station_kit":"StationUi." in text or "StationArt." in text,"blit_calls":text.count(".blit")}
report={"source":git("rev-parse","HEAD"),"test":m["version"],"art":m["artwork"],"snapshot_time":time,
 "time_proxy_main":pin,"assets_since_snapshot":delta(pin,r),
 "assets_since_0032_pipeline":delta(m["pipeline"],r),"java_menu_constructor_refs":screens,
 "menu_count":len(screens),"new_client_screen_classes":newclasses,"station_art_refs":dict(sorted(refs.items())),
 "source_files":{f:len(files(f,"json")) for f in ("blockstates","models/item","models/block")},
 "new_model_slots":new,"editions":{},
 "limits":["Static model, class and PNG census only. Models are files, not a runtime registry dump.",
 "Menu constructor references exclude packet-opened screens. Check GUI paths in a real client.",
 "Test ZIPs only. Counts all source PNGs including the missing fitting. Excludes pending overlays.",
 "16x leaves station kit to the mod. Separate StationArt plates come from gui/station/ at every size.",
 "gui/container/project_table.png has no direct Java user. ProjectTableScreen uses StationUi and StationArt."]}
for n in sorted(m["editions"]):
    p=release/f"Copper-and-Canvas-{n}x-0032.zip"
    assert digest(p)==sums[p.name]
    with zipfile.ZipFile(p) as z:
        names=set(z.namelist())
    e={"sha256":sums[p.name],"new_model_inputs_missing":sorted(set(sum(new.values(),[]))-names),
       "station_theme":"assets/coppermine/station_theme.json" in names,
       "tiered_storage_background":"assets/minecraft/textures/gui/container/generic_54.png" in names}
    for k,src in assets.items():
        prefix="assets/coppermine/textures/"+k+"/"
        got={p[len(prefix):] for p in names if p.startswith(prefix) and p.endswith(".png")}
        e[k]={"source":len(src),"overridden":len(src&got),"fallbacks":sorted(src-got)}
    report["editions"][n]=e
print(json.dumps(report,indent=2))
