"""Copper & Canvas art descriptions (#506): write, inspect and check the editable brief behind each asset.

python scripts/art_descriptions.py generate [--target ASSET ...] [--plan PLAN ...] [--dry-run] [--max-calls N]
    Describe objects that have no record yet: one text-only request each to a vision-capable language model,
    which sees the original sprites as labelled references and writes structured text. Never requests an image.
    Existing records are skipped, so a rerun on complete inputs makes no calls and changes no file.
python scripts/art_descriptions.py generate --target ASSET --refresh
    Write a proposal beside an existing record and print the diff; the record itself is untouched.
    An existing proposal or unfinished request blocks another call. Reconcile usage and the private
    jobs/descriptions/<target hash>.jsonl file before retrying an interrupted request.
python scripts/art_descriptions.py accept --target ASSET
    Take a proposal. Fields edited by hand since they were generated are kept unless --overwrite-edits is given.
python scripts/art_descriptions.py preview --target ASSET
    Each texture's resolved image prompt, with every rule's layer, source file and hash. Offline.
python scripts/art_descriptions.py affected (--material ID | --family ID | --style ID)
    Textures a shared rule reaches and whether their masters are painted, stale or missing. Buys nothing.
python scripts/art_descriptions.py validate
    JSON, ids, references and ownership of every layer and record, and masters painted from changed rules.
python scripts/art_descriptions.py coverage [--out CSV]
    Every texture in the game, the mods and Coppermine: described, derived, or a gap.

ASSET is namespace:kind/name, such as minecraft:block/oak_door. Records live in art-and-assets/copper-canvas/
descriptions; edit them by hand freely. OPENAI_API_KEY is read from the environment only.
"""
import argparse
import base64
import csv
import difflib
import io
import json
import os
import sys
import threading
import time
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

from PIL import Image

from art import canvas, entity_uv
from art.descriptions import CONTENT, REQUIRED, Art, fingerprint_value, legacy_order, sha, words as plain
import copper_canvas
from copper_canvas import ART, DEFAULT_STYLE, Sources

MODEL = "gpt-5.4-mini"
DETAIL = "high"  # low detail misread small sprites: a round mechanism as square, timber as plate (#504)
RATES = {"gpt-5.4-mini": (0.75e-6, 4.5e-6)}  # USD per input and output token, from OpenAI's model page, Dec 2026
ESTIMATE = (6000, 1500)  # tokens in and out for one object, for dry-run estimates
MAX_IMAGES = 10

INSTRUCTIONS = """You write editable art briefs for Copper & Canvas, an original resource pack for a clockwork voxel world. \
An artist and an image model will paint from your brief, one texture at a time.

Describe the object below as an original Copper & Canvas interpretation. Use the images only to learn what the object \
is and how its textures are laid out; never ask for its pixels to be copied.
- identity and preserve hold what you observe and what must stay: what the object is, its parts and their positions, \
openings, orientation, silhouette and anything a player relies on to recognise it or see its state.
- composition, palette, details, character and extra_direction hold creative choices. Another style could reuse the \
observations with new creative choices.
- Do not invent functional ports, openings, parts or markings the original lacks.
- Name materials from what the sprites show (wood is brown with grain, alloy is pale grey). Never ask to avoid a material \
the sprites show, and never put a detail that belongs to one face (an opening, a socket) in text that applies to all.
- Choose one family and the materials from the given lists. Their shared text is applied separately, so don't repeat it; \
describe only what is particular to this object. Suggest a missing material in new_material_suggestions.
- faces: one entry for each texture the object owns. Say concretely what its sprite shows: its parts, materials and \
layout as they appear (for example "a riveted alloy frame around dark timber boards"), and whether it shows fire, glass \
or an opening. Never write only "the side face" or "top face". part names the piece in a few words ("top cap", \
"lower door half", "inventory icon"); direction is the description of what the sprite shows. Neither lists the sides \
(north, up) it is drawn on.
- When a texture lists model_regions, it is an atlas: each rectangle is one flat surface of a 3D model, named by \
its element and the faces it is drawn on. Say in its face direction what each region is as a physical part (for \
example "the hub's end grain", "the side of a tooth bar") and how it should be painted. Never describe it as a \
picture of the whole object.
- When a texture lists model_boxes, it is a creature's skin: each box is one part of the 3D model (head, robe, \
arm) unfolded into its six faces in Minecraft's box layout (u, v, width, height, depth in pixels). Its face direction \
says what the skin shows on each part as the creature is seen. When it also lists layer_over, it is a layer drawn over \
that base skin (clothes, a profession's gear, a rank badge): describe only the pieces this layer paints, never the \
base's body, and say the rest stays empty. When it lists painted_to_match instead, it is NOT a layer: it is drawn on \
its own (a pottery pattern is a whole clay panel, a chest's half is a whole half chest) and only shares the paint \
of that texture; describe all of it, edge to edge, and never call it an overlay or say any of it stays empty. Every part in model_boxes is painted by this texture (its painted_share \
and colours say how much and in what colours), so none of them is ever empty. Its face direction names every part \
in model_boxes and what each one \
shows (a hat AND a robe, never only the first), and creature_parts gives one entry for each of them saying what \
that part shows; its part says which pieces they are. Choose materials only from what \
the creature wears or is made of (cloth, leather, skin, flesh, hide, wool, feathers, bone, chitin), never from blocks.
- A cut-out (a plant, vine, root, web or anything else drawn over empty pixels) is painted at sixty-four times the \
sprite's size, and words such as thin, slender, airy, sparse, delicate or wispy come back as hair-fine threads covering \
a fraction of the sprite. Describe its stems, strands, threads and leaves as broad and as many as the sprite draws \
them, a stroke of one sprite pixel being a broad stroke, and say how much of the square they cover.
- Put anything you are unsure of in uncertain.
Keep every text field to one or two plain sentences."""


def split(asset):
    """(namespace, kind, name); a texture at the top of a mod's textures (Lootr's chest) has no kind."""
    namespace, rest = asset.split(":", 1)
    kind, name = rest.split("/", 1) if "/" in rest else ("", rest)
    return namespace, kind, name


def display_name(sources, asset):
    namespace, kind, name = split(asset)
    lang = sources.json(f"{namespace}:en_us", "lang") or {}
    return lang.get(f"{kind}.{namespace}.{name.replace('/', '.')}") or plain(name).title()


def faces_of(sources, asset):
    """The textures an object owns (named after it) and those it shares with other objects."""
    namespace, kind, name = split(asset)
    textures = sources.textures_of(f"{namespace}:{name}") if kind in ("block", "item") else {asset}
    if not textures and sources.has(asset):
        textures = {asset}  # a texture no block or item is named after is its own object
    stem = name.split("/")[-1]
    leaf = lambda t: t.split(":", 1)[-1].split("/")[-1]  # noqa: E731
    own = sorted(t for t in textures if leaf(t) == stem or leaf(t).startswith(stem + "_"))
    return own, sorted(set(textures) - set(own))


def facts(sources, texture):
    image = sources.image(texture)
    found = {"texture": texture, "size": list(image.size), "alpha": image.getchannel("A").getextrema()[0] < 255,
             "animated": sources.read(texture, ".mcmeta") is not None, "biome_tint": copper_canvas.grey(image)}
    if entity_uv.is_entity(texture):
        # An entity skin: the game model's parts, each unfolded into six faces in Minecraft's box layout.
        extras = entity_uv.plan_extras(texture, image.convert("RGBA"), entity_uv.load())
        if extras:
            found["model_boxes"] = [dict(part_colours(image, (u, v, w, h, d)), part=name, box_uv_whd=[u, v, w, h, d])
                                    for name, u, v, w, h, d in extras["boxes"]]
            if extras.get("anchors"):
                # a trim drawn over a skin is a layer; a pattern or a chest's half only matches its anchor's paint
                found["painted_to_match" if entity_uv.matches_only(texture) else "layer_over"] = extras["anchors"][0]
    regions = sources.regions(texture, describe_turns=True) if hasattr(sources, "regions") else []
    if regions:
        # The model's own map of the atlas: element names and the faces each rectangle is drawn on.
        found["model_regions"] = [{"pixels": list(rect), "drawn_on": label} for rect, label in regions]
    return found


def part_colours(image, box):
    """How much of one model box's faces the texture paints, and its three commonest colours (hex, by share), so a
    describer reading a tiny atlas still knows what each part holds."""
    from art.canvas_guides import box_faces
    rgba = image.convert("RGBA")
    counts, painted, total = {}, 0, 0
    for _, x0, y0, x1, y1 in box_faces(*box):
        if x0 >= rgba.width or y0 >= rgba.height:
            continue  # a fin or foot that reaches past the texture's edge (the tropical fish): nothing to read there
        for pixel in rgba.crop((x0, y0, min(x1, rgba.width), min(y1, rgba.height))).getdata():
            total += 1
            if pixel[3]:
                painted += 1
                key = tuple(c // 16 * 16 + 8 for c in pixel[:3])
                counts[key] = counts.get(key, 0) + 1
    top = sorted(counts.items(), key=lambda kv: -kv[1])[:3]
    return {"painted_share": round(painted / max(1, total), 2),
            "colours": [f"#{r:02x}{g:02x}{b:02x} {n / max(1, painted):.0%}" for (r, g, b), n in top]}


def picture(image, size=256, backdrop_colour=(255, 0, 255)):
    image = image.convert("RGBA")
    scale = max(1, size // max(image.size))
    image = image.resize((image.width * scale, image.height * scale), Image.NEAREST)
    backdrop = Image.new("RGBA", image.size, backdrop_colour + (255,))
    backdrop.alpha_composite(image)
    return canvas.png(backdrop.convert("RGB"))


def schema(art, own, parts=None):
    """The reply's JSON schema. PARTS, for a creature skin, lists its model's painted parts: each face then also
    carries one 'shows' entry per part, so a layer's hat and robe are both described (#504)."""
    text = {"type": "string"}
    texts = {"type": "array", "items": text}
    face = {"type": "object", "additionalProperties": False, "required": ["texture", "part", "direction"],
            "properties": {"texture": {"type": "string", "enum": own}, "part": text, "direction": text}}
    extra = {}
    if parts:  # one required field per painted part, so none can be left undescribed
        extra = {"creature_parts": {"type": "object", "additionalProperties": False, "required": list(parts),
                                    "properties": {part: text for part in parts}}}
    return {"type": "object", "additionalProperties": False,
            "required": ["identity", "family", "materials", "composition", "palette", "details", "character",
                         "extra_direction", "preserve", "avoid", "faces", "uncertain", "new_material_suggestions",
                         *(["creature_parts"] if parts else [])],
            "properties": {
                "identity": text, "family": {"type": "string", "enum": art.layer_ids("families")},
                "materials": {"type": "array", "items": {"type": "string", "enum": art.layer_ids("materials")}},
                "composition": text, "palette": text, "details": text, "character": text,
                "extra_direction": {"type": "array", "items": {
                    "type": "object", "additionalProperties": False, "required": ["aspect", "text"],
                    "properties": {"aspect": text, "text": text}}},
                "preserve": texts, "avoid": texts, "uncertain": texts, "new_material_suggestions": texts,
                "faces": {"type": "array", "items": face}, **extra}}


def creature_line(owned):
    """For a creature skin, the parts it paints, each with its painted share and colours: every one is described in
    creature_parts. Empty for a block or item."""
    boxes = [box for facts_ in owned for box in facts_.get("model_boxes", [])]
    if not boxes:
        return ""
    listed = "; ".join(f"{b['part']} ({b['painted_share']:.0%} of its faces painted, mostly {', '.join(b['colours'])})"
                       for b in boxes)
    return (f"\nThis skin paints these parts of the creature, and each of them shows something, none is empty: {listed}. "
            "In creature_parts, say for each one what it is (which garment, gear or body part) and how it looks.")


def creature_parts(owned):
    """The painted parts of a creature skin's model, in order, or None for a block or item."""
    names = [box["part"] for facts_ in owned for box in facts_.get("model_boxes", [])]
    return list(dict.fromkeys(names)) or None


def gather(asset, sources, art, library, style_id):
    """Everything one description request needs: the prompt, labelled images and a hash of the inputs."""
    own, shared = faces_of(sources, asset)
    if not own:
        raise ValueError(f"{asset} owns no textures (shared: {', '.join(shared) or 'none'})")
    style, _ = art.style(style_id)
    namespace, kind, name = split(asset)
    partials = sorted({n.split("/")[-1][:-5] for n in sources.index
                       if n.startswith(f"assets/{namespace}/models/block/{name}/") and n.endswith(".json")})
    images = []
    for texture in own + shared:
        if len(images) >= MAX_IMAGES:
            break
        role = "identity and layout" if texture in own else "context only: shared, described with another object"
        # A creature skin is mostly empty: on magenta its few pieces were read as magenta-violet (a blue washer's
        # smock, #504), so it is shown on neutral grey.
        backdrop = (128, 128, 128) if entity_uv.is_entity(texture) else (255, 0, 255)
        images.append((f"original sprite of {texture} ({role}, empty pixels shown as "
                       f"{'grey' if ':entity/' in texture else 'magenta'})", picture(sources.image(texture), backdrop_colour=backdrop)))
        master = library.master_path(texture)
        if texture in own and master.is_file() and len(images) < MAX_IMAGES:
            with canvas.reference_painting(library, texture) as painting:
                images.append((f"earlier Copper & Canvas painting of {texture} (comparison only)",
                               picture(painting.resize((256, 256), Image.LANCZOS))))
    inputs = {"asset": asset, "name": display_name(sources, asset), "owned": [facts(sources, t) for t in own],
              "shared": shared, "partial_models": partials, "style": style_id,
              "families": {f: art.layer("families", f)["text"] for f in art.layer_ids("families")},
              "materials": {m: art.layer("materials", m)["text"] for m in art.layer_ids("materials")},
              "images": [[label, sha(data)] for label, data in images]}
    labels = "\n".join(f"Image {i + 1}: {label}." for i, (label, _) in enumerate(images))
    prompt = (f"{INSTRUCTIONS}\n\nThe pack's global style, applied separately:\n{style['text']}\n\n"
              f"Families:\n" + "\n".join(f"- {k}: {v}" for k, v in inputs["families"].items()) +
              "\n\nMaterials:\n" + "\n".join(f"- {k}: {v}" for k, v in inputs["materials"].items()) +
              f"\n\nObject: {inputs['name']} ({asset}).\nTextures it owns: "
              + json.dumps(inputs["owned"]) + f"\nTextures it shares with other objects: {json.dumps(shared)}"
              + (f"\nMoving or separately drawn parts: {', '.join(partials)}" if partials else "")
              + creature_line(inputs["owned"])
              + f"\n\n{labels}")
    return {"inputs": inputs, "inputs_sha256": sha(inputs), "prompt": prompt, "images": images,
            "schema": schema(art, own, creature_parts(inputs["owned"])), "own": own, "shared": shared}


def call(model, prompt, images, schema_, key, timeout=(15, 300)):
    """One text-only Responses request. Returns the parsed JSON and the usage."""
    import requests
    content = [{"type": "input_text", "text": prompt}] + [
        {"type": "input_image", "detail": DETAIL, "image_url": "data:image/png;base64," + base64.b64encode(data).decode()}
        for _, data in images]
    body = {"model": model, "input": [{"role": "user", "content": content}],
            "text": {"format": {"type": "json_schema", "name": "art_description", "strict": True, "schema": schema_}}}
    try:
        response = requests.post("https://api.openai.com/v1/responses", json=body, timeout=timeout, allow_redirects=False,
                                 headers={"Authorization": "Bearer " + key})
    except requests.RequestException as exc:
        raise RuntimeError(f"Responses request interrupted ({type(exc).__name__}), outcome unknown") from None
    if response.status_code != 200:
        raise RuntimeError(f"Responses API returned HTTP {response.status_code}")
    data = response.json()
    try:
        text = next(part["text"] for item in data["output"] if item.get("type") == "message"
                    for part in item["content"] if part.get("type") == "output_text")
        result = json.loads(text)
    except (AttributeError, KeyError, TypeError, ValueError, StopIteration):
        result = None  # Even an unusable answer can have billable usage.
    return result, data.get("usage") or {}


def cost(model, usage):
    rate_in, rate_out = RATES.get(model, (0, 0))
    return usage.get("input_tokens", 0) * rate_in + usage.get("output_tokens", 0) * rate_out


def to_record(asset, out, request, art, model, style_id, name):
    """The editable record: observations and creative choices from the model, technical links from rules."""
    family = art.layer("families", out["family"])
    direction = {k: out[k] for k in ("composition", "palette", "details", "character")}
    for extra in out["extra_direction"]:
        direction.setdefault(extra["aspect"].strip().lower().replace(" ", "_"), extra["text"])
    faces = {}
    for texture in request["own"]:
        said = next((f for f in out["faces"] if f["texture"] == texture), {"part": "", "direction": ""})
        text = said["direction"] or out["identity"]
        if out.get("creature_parts"):  # a creature skin: what each painted part of the model shows, in model order
            shown = "; ".join(f"{part}: {shows.strip().rstrip('.')}" for part, shows in out["creature_parts"].items()
                              if shows.strip())
            text = f"{text.rstrip('.')}. By part: {shown}."
        faces[texture] = {"part": said["part"], "direction": text}
    if family.get("kind") == "door":
        for texture in request["own"]:
            if texture.endswith("_top") and texture[:-4] + "_bottom" in faces:
                faces[texture[:-4] + "_bottom"]["linked"] = texture
    record = {"asset": asset, "name": name, "family": out["family"], "materials": out["materials"],
              "identity": out["identity"], "art_direction": direction, "preserve": out["preserve"],
              "avoid": out["avoid"], "faces": faces, "shared": request["shared"], "uncertain": out["uncertain"]}
    record["provenance"] = {"method": "generated", "model": model, "style": style_id, "revision": 1,
                            "inputs_sha256": request["inputs_sha256"],
                            "suggested_materials": out["new_material_suggestions"],
                            "generated": {field: sha(fingerprint_value(record, field)) for field in CONTENT}}
    return record


def dump(record):
    return json.dumps(record, indent=2, ensure_ascii=False) + "\n"


def objects_in_plans(paths):
    found = []
    for path in paths:
        for entry in json.loads(Path(path).read_text(encoding="utf-8"))["jobs"]:
            if "object" in entry and entry["object"] not in found:
                found.append(entry["object"])
    return found


def generate(args, art=None, sources=None, library=None, caller=call):
    art, sources, library = art or Art(ART), sources or Sources(), library or canvas.Library()
    targets = list(args.target or []) + objects_in_plans(args.plan or [])
    if not targets:
        targets = objects_in_plans(sorted((art.root / "plans").glob("*.json")))
    todo = [t for t in dict.fromkeys(targets) if args.refresh or art.record(t) is None]
    for target in targets:
        if target not in todo:
            print(f"have {target}")
    missing = [t for t in todo if art.record(t) is None]
    print(f"{len(missing)} missing record(s){': ' + ', '.join(missing) if missing else ''}")
    if args.dry_run or args.max_calls <= 0 or not todo:
        rate_in, rate_out = RATES.get(args.model, (0, 0))
        print(f"would make {len(todo)} text request(s) to {args.model}, about "
              f"${len(todo) * (ESTIMATE[0] * rate_in + ESTIMATE[1] * rate_out):.2f}")
        return 0
    legacy_order()  # Verify the record writer's frozen input before any paid call.
    key = os.environ.get("OPENAI_API_KEY", "").strip()
    if not key and caller is call:
        raise SystemExit("Set OPENAI_API_KEY in the environment for description requests.")
    made, failed = 0, []
    library.root.mkdir(parents=True, exist_ok=True)  # before any paid call, so its ledger can always be written
    lock = threading.Lock()

    def describe(target):
        nonlocal made
        request = gather(target, sources, art, library, args.style)
        path = art.record_path(target)
        path.parent.mkdir(parents=True, exist_ok=True)
        proposal = path.with_suffix(".proposed.json")
        destination = proposal if args.refresh and path.is_file() else path
        # Lock the target across workers and restarts, including refreshes with changed inputs.
        pending = library.root / "jobs" / "descriptions" / f"{sha(target)}.jsonl"
        pending.parent.mkdir(parents=True, exist_ok=True)
        try:
            with pending.open("x", encoding="utf-8") as marker:
                marker.write(json.dumps({"time": time.strftime("%Y-%m-%dT%H:%M:%S"), "target": target,
                                         "model": args.model, "inputs_sha256": request["inputs_sha256"]}) + "\n")
        except FileExistsError:
            raise RuntimeError(f"Unfinished description. Check usage and reconcile {pending.name} first.") from None
        if proposal.exists() or destination.exists():
            pending.unlink()
            raise FileExistsError("A record or proposal already exists. Review it before requesting another.")
        with lock:
            made += 1
        out, usage = caller(args.model, request["prompt"], request["images"], request["schema"], key)
        # Keep the answer private and recoverable if conversion, ledger or publication fails.
        with pending.open("a", encoding="utf-8") as marker:
            marker.write(json.dumps({"output": out, "usage": usage}) + "\n")
        row = {"time": time.strftime("%Y-%m-%dT%H:%M:%S"), "kind": "text", "model": args.model,
               "usage": usage, "usd": round(cost(args.model, usage), 5), "tags": {"describe": target}}
        with lock:
            with (library.root / "ledger.jsonl").open("a", encoding="utf-8") as ledger:
                ledger.write(json.dumps(row, sort_keys=True) + "\n")
            if not isinstance(out, dict):
                raise ValueError("No usable description in the response. Check the receipt before continuing.")
            record = to_record(target, out, request, art, args.model, args.style, request["inputs"]["name"])
            with destination.open("x", encoding="utf-8") as result:
                result.write(dump(record))
            pending.unlink()
            if destination == proposal:
                print(f"proposed {target} -> {proposal.name}")
                sys.stdout.writelines(difflib.unified_diff(path.read_text(encoding="utf-8").splitlines(True),
                                                           dump(record).splitlines(True), path.name, proposal.name))
            else:
                print(f"described {target} -> {path.relative_to(art.root).as_posix()}", flush=True)

    batch = todo[:args.max_calls]
    for target in todo[args.max_calls:args.max_calls + 1]:
        print(f"stop: --max-calls {args.max_calls} reached before {target}")
    # Text requests wait on the network, so several run side by side; records and ledger lines are written one at a time.
    with ThreadPoolExecutor(max_workers=max(1, getattr(args, "workers", 1))) as pool:
        futures = {pool.submit(describe, target): target for target in batch}
        for future in as_completed(futures):
            target = futures[future]
            try:
                future.result()
            except Exception as exc:  # unreconciled requests remain blocked on the next run
                failed.append(target)
                print(f"failed {target}: {type(exc).__name__}: {exc}", flush=True)
    print(f"{made} request(s) attempted; {len(failed)} failed{': ' + ', '.join(failed) if failed else ''}")
    return 1 if failed else 0


def accept(args, art=None):
    art = art or Art(ART)
    path = art.record_path(args.target)
    proposal = path.with_suffix(".proposed.json")
    if not proposal.is_file():
        raise SystemExit(f"no proposal for {args.target}; run generate --target {args.target} --refresh")
    current = json.loads(path.read_text(encoding="utf-8"))
    new = json.loads(proposal.read_text(encoding="utf-8"))
    generated = current.get("provenance", {}).get("generated", {})
    if not args.overwrite_edits:
        for field in CONTENT:
            if field in current:
                if sha(fingerprint_value(current, field)) != generated.get(field):
                    new[field] = current[field]
                    print(f"kept your edit to {field}")
            elif field not in REQUIRED and field in generated and generated[field] != sha(None):
                new.pop(field, None)
                print(f"kept your removal of {field}")
    new["provenance"]["revision"] = current.get("provenance", {}).get("revision", 0) + 1
    path.write_text(dump(new), encoding="utf-8")
    proposal.unlink()
    print(f"accepted {args.target} (revision {new['provenance']['revision']})")
    return 0


def preview(args, art=None, sources=None, library=None):
    art, sources, library = art or Art(ART), sources or Sources(), library or canvas.Library()
    words = copper_canvas.style(args.style, art)
    incomplete = False
    for entry in art.entries(args.target):
        print(f"== {entry['target']} ({entry['kind']}{', with ' + entry['bottom'] if entry.get('bottom') else ''})")
        print(f"  style     {words['style_source'][0]}  {words['style_source'][1][:12]}")
        for layer, source, digest, _ in art.rules(args.target, entry["target"]):
            print(f"  {layer:<9} {source}  {digest[:12]}")
        try:
            job, _, _ = copper_canvas.build(entry, library, sources, words, art)
        except FileNotFoundError as exc:
            print(f"  preview unavailable: {exc}")
            incomplete = True
            continue
        for index, (label, _) in enumerate(job.images):
            print(f"  image {index + 1}   {label}")
        print(f"  prompt    {sha(job.prompt.encode('utf-8'))[:12]}  job {job.name()[:12]}\n")
        print(job.prompt + "\n")
    return int(incomplete)


def affected(args, art=None, library=None):
    art, library = art or Art(ART), library or canvas.Library()
    found = art.affected(args.material, args.family, args.style, library)
    for texture, asset, state in found:
        print(f"{state:<12} {texture}  ({asset})")
    print(f"{len(found)} texture(s); nothing was repainted")
    return 0


def validate(args, art=None, sources=None, library=None):
    art, sources, library = art or Art(ART), sources or Sources(), library or canvas.Library()
    problems = art.validate(sources)
    stale = []
    for path in sorted((library.root / "masters").rglob("*.json")) if (library.root / "masters").is_dir() else []:
        record = json.loads(path.read_text(encoding="utf-8"))
        changed = art.stale(record)
        if changed:
            stale.append(f"{record['resource']}: painted before a change to {', '.join(changed)}")
    for line in problems:
        print("problem:", line)
    for line in stale:
        print("stale:", line)
    print(f"{len(problems)} problem(s), {len(stale)} stale master(s); nothing was regenerated")
    return 1 if problems else 0


def coverage(args, art=None, sources=None, library=None):
    art, sources, library = art or Art(ART), sources or Sources(), library or canvas.Library()
    names = set()
    for name in sources.index:
        parts = name.split("/", 3)
        if len(parts) == 4 and parts[2] == "textures" and name.endswith(".png"):
            names.add(f"{parts[1]}:{parts[3][:-4]}")
    derived_path = library.root / "derived.json"
    derived = json.loads(derived_path.read_text(encoding="utf-8")) if derived_path.is_file() else {}
    states = art.coverage(names, derived)
    totals = {}
    for texture, state in states.items():
        namespace = texture.split(":", 1)[0]
        totals.setdefault(namespace, {}).setdefault(state, 0)
        totals[namespace][state] += 1
    for namespace, counts in sorted(totals.items(), key=lambda kv: -sum(kv[1].values())):
        print(f"{namespace:<24} " + "  ".join(f"{k} {v}" for k, v in sorted(counts.items())))
    print(f"{len(states)} textures: " + ", ".join(f"{v} {k}" for k, v in sorted(
        {s: list(states.values()).count(s) for s in set(states.values())}.items())))
    if args.out:
        with open(args.out, "w", newline="", encoding="utf-8") as out:
            writer = csv.writer(out)
            writer.writerow(["texture", "state", "owner"])
            owners = art.owners()
            for texture, state in states.items():
                writer.writerow([texture, state, " ".join(owners.get(texture, [])) or derived.get(texture, "")])
    return 0


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("generate")
    p.add_argument("--target", nargs="*")
    p.add_argument("--plan", nargs="*", help="describe the objects these plans name")
    p.add_argument("--missing", action="store_true", help="the default: only objects with no record")
    p.add_argument("--refresh", action="store_true", help="propose a new record beside an existing one")
    p.add_argument("--dry-run", action="store_true")
    p.add_argument("--max-calls", type=int, default=1, help="maximum text requests (default 1, 0 previews only)")
    p.add_argument("--workers", type=int, default=1, help="requests to run side by side")
    p.add_argument("--model", default=MODEL)
    p.add_argument("--style", default=DEFAULT_STYLE)
    p = sub.add_parser("accept")
    p.add_argument("--target", required=True)
    p.add_argument("--overwrite-edits", action="store_true")
    p = sub.add_parser("preview")
    p.add_argument("--target", required=True)
    p.add_argument("--style", default=DEFAULT_STYLE)
    p = sub.add_parser("affected")
    group = p.add_mutually_exclusive_group(required=True)
    group.add_argument("--material")
    group.add_argument("--family")
    group.add_argument("--style")
    sub.add_parser("validate")
    p = sub.add_parser("coverage")
    p.add_argument("--out")
    args = parser.parse_args(argv)
    if args.cmd == "affected" and not hasattr(args, "material"):
        args.material = args.family = None
    return {"generate": generate, "accept": accept, "preview": preview, "affected": affected, "validate": validate,
            "coverage": coverage}[args.cmd](args)


if __name__ == "__main__":
    sys.exit(main())
