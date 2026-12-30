"""Offline, matched visual review. Only first/ is for the initial reviewer."""
import argparse
import hashlib
import json
from io import BytesIO
from pathlib import Path
import secrets
from zipfile import BadZipFile, ZipFile

from PIL import Image


def require(ok, reason):
    if not ok:
        raise ValueError(reason)


def load(path):
    return json.loads(path.read_bytes())


def write(path, obj):
    with path.open("x", encoding="utf-8") as stream:
        json.dump(obj, stream, indent=2, sort_keys=True)
        stream.write("\n")


def sha(data):
    return hashlib.sha256(data).hexdigest()


def file_sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def fingerprint(obj):
    return sha(json.dumps(obj, sort_keys=True, separators=(",", ":")).encode())


def rectangle(box, size):
    require(len(box) == 4 and all(type(x) is int for x in box), "expected a pixel rectangle")
    x, y, r, b = box
    require(0 <= x < r <= size[0] and 0 <= y < b <= size[1], "region outside image")
    return box


def capture(path):
    raw = path.read_bytes()
    meta = path.with_suffix(".json").read_bytes()
    info = json.loads(meta)
    with Image.open(BytesIO(raw)) as im:
        require(im.format == "PNG" and im.n_frames == 1 and im.convert("RGBA").getchannel("A").getextrema()
                == (255, 255), "use a single opaque capture")
        size = [info["window"]["width"], info["window"]["height"]]
        require(info["image"] == path.name and list(im.size) == size and info["screen"]["present"] is False,
                "mismatched capture or menu visible")
        # Start from pixels only. Even a plain PNG copy can carry filenames, prompts and EXIF.
        clean = Image.frombytes("RGB", im.size, im.convert("RGB").tobytes())
    return clean, {"png": sha(raw), "sidecar": sha(meta), "size": size}, info


def runtime_inputs(root, case):
    """Resolve the same private identities at acquisition, preparation and reporting."""
    required = case["required"]
    require(required and len(required) == len(set(required)) and set(required) <=
            {"front", "back", "side", "top", "bottom", "idle", "moving"}, "invalid required views")
    require(case["class"] in ("entity", "item", "block") and case["edition"] in (16, 32, 64),
            "unsupported public context")
    require(case["captures"] and set(case["captures"]) <= set(required), "invalid capture set")
    require(case["crops"] and set(case["crops"]) <= set(case["captures"]), "missing crop view")
    record = {k: case[k] for k in ("texture", "member", "scene", "state", "class", "edition")}
    for key in ("texture", "member", "scene", "state"):
        require(record[key].strip(), "missing identity")
    record["master"] = file_sha(root / case["master"])
    for key in ("model", "renderer"):
        item = case[key]
        require(item["id"].strip(), "missing model or renderer")
        record[key] = {"id": item["id"], "sha256": file_sha(root / item["file"])}
    pack = root / case["pack"]
    member = case["member"]
    meta = member + ".mcmeta"
    record["pack"] = file_sha(pack)
    with ZipFile(pack) as z:
        require(z.namelist().count(member) == 1 and z.namelist().count(meta) <= 1, "ambiguous or absent member")
        record["png"] = sha(z.read(member))
        record["mcmeta"] = sha(z.read(meta)) if meta in z.namelist() else None
    return record


def receipt(root, case):
    assets = runtime_inputs(root, case)
    record = dict(assets, required=case["required"], crops=case["crops"])
    images, record["views"] = {}, {}
    for view, filename in case["captures"].items():
        path = root / filename
        image, details, info = capture(path)
        if case.get("acquisition") == "mcbotty":
            proof = path.with_suffix(".capture.json")
            require(proof.is_file() and info.get("action"), "unassessed McBotty capture")
            raw = proof.read_bytes()
            stamp = json.loads(raw)
            context = stamp["context"]
            require(context["inputs"] == dict(assets, view=view) and info["step"] == fingerprint(context)
                    and stamp["frame"] == details and stamp["action"] == info["action"],
                    "unassessed McBotty capture")
            details.update(acquisition=sha(raw), camera=context["camera"])
        else:
            require("action" not in info and "acquisition" not in case, "unassessed McBotty capture")
            binding = {k: assets[k] for k in ("pack", "edition", "model", "renderer", "scene", "state")}
            require(info.get("runtime") == dict(binding, view=view), "capture context mismatch")
        images[view] = image
        record["views"][view] = details
        if view in case["crops"]:
            rectangle(case["crops"][view], image.size)
    return record, images


def export(directory, cases, images, directed=False):
    directory.mkdir()
    index = {}
    for token in sorted(cases):
        record = cases[token]["record"]
        views = {}
        for name, im in sorted(images[token].items()):
            if directed:
                if name not in record["crops"]:
                    continue
                im = im.crop(record["crops"][name])
            path = directory / f"{token}-{name}.png"
            im.save(path)
            views[name] = path.name
        index[token] = {"class": record["class"], "edition": record["edition"], "views": views}
    write(directory / "index.json", index)
    return inventory(directory)


def inventory(directory):
    require(all(p.is_file() and not p.is_symlink() for p in directory.iterdir()), "unexpected export entry")
    return {p.name: file_sha(p) for p in directory.iterdir()}


def prepare(root, plan, out):
    cases, images = {}, {}
    signatures, captures = set(), set()
    for alias, spec in plan["cases"].items():
        token = secrets.token_hex(16)
        record, images[token] = receipt(root, spec)
        for frame in record["views"].values():
            require(frame["sidecar"] not in captures, "reused capture")
            captures.add(frame["sidecar"])
        match = {k: record[k] for k in ("texture", "member", "class", "edition", "model", "renderer", "scene",
                                       "state", "required", "crops")}
        match["views"] = {k: [v["size"], v.get("camera")] for k, v in record["views"].items()}
        signatures.add(fingerprint(match))
        cases[token] = {"alias": alias, "answer": spec["answer"], "expected": spec["expected"],
                        "record": record, "id": fingerprint(record)}
    require(len(signatures) == 1 and {c["answer"] for c in cases.values()} == {"control", "candidate"},
            "need a matched control and candidate")
    out.mkdir(mode=0o700)
    first = export(out / "first", cases, images)
    write(out / "scorer.json", {"cases": cases, "first": first})


def disposition(cases, observations, directed):
    """Report in original screen coordinates. Missing answers cannot grant coverage."""
    result = {}
    for token, case in cases.items():
        record = case["record"]
        required = record["crops"] if directed else record["required"]
        result[token] = {"unassessed": list(required), "findings": []}
    for row in observations:
        require(row["phase"] == ("directed" if directed else "first"), "wrong review phase")
        token, view, status = row["case"], row["view"], row["status"]
        record = cases[token]["record"]
        available = record["crops"] if directed else record["views"]
        absent = not directed and view in record["required"] and status == "unassessed"
        require(view in available or absent, "no exported view")
        require(status in ("observed", "defect", "unassessed") and row["observation"].strip(), "invalid answer")
        item = dict(row)
        if status == "defect":
            require(all(row[k].strip() for k in ("expected", "severity", "confidence")), "incomplete defect")
            w, h = record["views"][view]["size"]
            x, y, r, b = record["crops"][view] if directed else (0, 0, w, h)
            local = rectangle(row["region"], (r - x, b - y))
            item["screen_region"] = [a + offset for a, offset in zip(local, (x, y, x, y))]
        result[token]["findings"].append(item)
    for case in result.values():
        seen = {r["view"] for r in case["findings"] if r["status"] != "unassessed"}
        unseen = {r["view"] for r in case["findings"] if r["status"] == "unassessed"}
        case["unassessed"] = [v for v in case["unassessed"] if v not in seen or v in unseen]
    return result


def review(root, plan, out, action, observations):
    key = load(out / "scorer.json")
    cases = key["cases"]
    require(inventory(out / "first") == key["first"], "changed first export")
    require(set(plan["cases"]) == {c["alias"] for c in cases.values()}, "changed cohort")
    images, report = {}, {}
    for token, case in cases.items():
        spec = plan["cases"][case["alias"]]
        require(fingerprint(case["record"]) == case["id"] and spec["answer"] == case["answer"]
                and spec["expected"] == case["expected"],
                "changed scorer key")
        # Only explicit visual events for this source count here. Never write to the ledger.
        past = [e["textures"][spec["texture"]] for e in plan.get("source_events", [])
                if e["stage"] == "visual" and spec["texture"] in e["textures"]]
        source = "stale" if past else "unassessed"
        try:
            if past and file_sha(root / spec["master"]) in past:
                source = "current"
            record, images[token] = receipt(root, spec)
            current = fingerprint(record) == case["id"]
        except (OSError, KeyError, TypeError, ValueError, BadZipFile):
            current = False
        report[token] = {"alias": case["alias"], "answer": case["answer"], "expected": case["expected"],
                         "source_review": source,
                         "receipt": case["id"], "runtime": "current" if current else "stale"}
    if any(r["runtime"] == "stale" for r in report.values()):
        require(action == "report", "stale runtime evidence")
        return {"status": "stale", "cases": report}  # Suppress scores for the whole matched set.

    frozen = out / "first-responses.json"
    if action == "direct":
        require(observations and not frozen.exists(), "supply first answers once")
        disposition(cases, observations, False)
        write(frozen, observations)
        followup = export(out / "directed", cases, images, directed=True)
        write(out / "seal.json", {"responses": file_sha(frozen), "directed": followup, "key": fingerprint(key)})
        return
    seal = load(out / "seal.json")
    require(fingerprint(key) == seal["key"], "changed scorer key")
    require(file_sha(frozen) == seal["responses"] and inventory(out / "directed") == seal["directed"],
            "changed responses or directed export")
    for phase, rows in (("first", load(frozen)), ("directed", observations)):
        for token, summary in disposition(cases, rows, phase == "directed").items():
            report[token][phase] = summary
    return {"status": "current", "cases": report}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("prepare", "direct", "report"))
    parser.add_argument("plan", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("responses", nargs="?", type=Path)
    args = parser.parse_args()
    plan = load(args.plan)
    if args.action == "prepare":
        require(not args.responses, "unexpected answers")
        prepare(args.plan.parent, plan, args.output)
        return
    rows = load(args.responses) if args.responses else []
    result = review(args.plan.parent, plan, args.output, args.action, rows)
    if result is not None:
        print(json.dumps(result, indent=2, sort_keys=True))


if __name__ == "__main__":
    main()
