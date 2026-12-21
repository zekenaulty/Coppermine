"""Offline Copperline workshop renovations. Only the explicit generate command calls Terra."""
import argparse
import gzip
import hashlib
import io
import json
from collections import Counter
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

import nbtlib as n
from underworks.provider import respond, write_json, MODELS

ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "coppermine/src/main/resources/data/coppermine/structure/village"
# Target lot, floor datum, limits of the replaceable roof, and preserved trade.
LOTS = {
    "sand_mill": (15, 11, 1, 7, "Miller. Preserve the east drill, enclosed lava, gears, millstone and collection barrel."),
    "washhouse": (10, 12, 1, 7, "Washer. Keep the west waterwheel, fan, basin and depot open below the drying loft."),
    "dispatch_post": (11, 13, 0, 8, "Cartographer. Keep the Project Table, both barrels and the front and rear delivery approaches."),
}
OPTIONS = {
    "timber": ["spruce", "dark_oak", "oak"],
    "panels": ["white_terracotta", "calcite", "yellow_terracotta", "packed_mud"],
    "roof": ["deepslate_tile", "dark_prismarine", "spruce", "brick", "waxed_oxidized_cut_copper"],
    "ridge": ["east-west", "north-south"],
    "jetty": ["front", "wrap", "side"],
    "windows": ["paired", "ribbon", "lancet"],
    "feature": ["hoist", "steam_stack", "cupola"],
    "furnishing": ["map_room", "drying_racks", "stores"],
    "accent": ["cyan", "ochre", "red", "green"],
}


def source(key):
    return BASE / ("v1" if key == "dispatch_post" else "jobs") / (key + ".nbt")


def digest(path):
    return hashlib.sha256(gzip.decompress(path.read_bytes())).hexdigest()


def record(fields):
    return dict(type="object", properties=fields, required=list(fields), additionalProperties=False)


def brief():
    rows = []
    for key, (width, depth, floor, _, trade) in LOTS.items():
        t = n.load(source(key))
        anchors = [(str(t["palette"][int(b["state"])]["Name"]), list(map(int, b["pos"])))
                   for b in t["blocks"] if not str(t["palette"][int(b["state"])]["Name"]).startswith("minecraft:")
                   or str(t["palette"][int(b["state"])]["Name"]) in ("minecraft:jigsaw", "minecraft:barrel")]
        rows.append(f"{key}: {list(map(int,t['size']))} XYZ to {width} by {depth} XZ, floor Y={floor}. {trade} {anchors}")
    return """Design a street of three original medieval, early-steampunk Minecraft renovations.
You are the architect. The builder retains the lower workshop and adds a stair-served jettied storey,
a pitched roof and your trade-specific fittings. Vary the outlines, rhythm and roofs while sharing
materials across the street. Think half-timbered watermills with sack cranes and exposed Create power.
West entrances except dispatch (north). Front jetties project toward the street, side toward the yard.
Use each feature and furnishing once. Give a short English shop name and one sentence explaining
the choices. Avoid promises of new functional machinery. Existing structures and locked equipment:
""" + "\n".join(rows)


def generate(folder):
    fields = {k: dict(type="string", enum=v) for k, v in OPTIONS.items()}
    fields.update(title=dict(type="string"), intent=dict(type="string"))
    schema = record({key: record(fields) for key in LOTS})
    folder.mkdir(parents=True, exist_ok=False)
    message = brief()
    (folder / "brief.txt").write_text(message, encoding="utf-8")
    write_json(folder / "receipt.json", dict(model=MODELS["terra"], status="submitted"))
    result = respond("terra", message, schema=schema, name="village_renovations")
    write_json(folder / "receipt.json", {k: result.get(k) for k in ("model", "id", "usage", "status")})
    if result.get("status") != "completed":
        raise ValueError("Incomplete response. No automatic retry.")
    raw, = [part["text"] for item in result["output"] if item["type"] == "message"
            for part in item["content"] if part["type"] == "output_text"]
    write_json(folder / "plan.json", dict(mode="renovation", sources={k: digest(source(k)) for k in LOTS},
                                          buildings=json.loads(raw)))


def xyz(pos):
    return n.List[n.Int](pos)


def cells(t):
    return {tuple(map(int, b["pos"])): (t["palette"][int(b["state"])], b.get("nbt"))
            for b in t["blocks"] if t["palette"][int(b["state"])]["Name"] != "minecraft:air"}


def renovate(key, design):
    w, d, floor, right, _ = LOTS[key]
    t = n.load(source(key))
    before = cells(t)
    blocks = before.copy()
    dispatch = key == "dispatch_post"
    mill = key == "sand_mill"
    loft = floor + 4
    # All edits stay in original template coordinates. Keep the mill's fireproof cap.
    def locked(pos):
        x, y, z = pos
        state, tag = before[pos]
        return (y < loft or (mill and x > right) or tag is not None
                or not state["Name"].startswith("minecraft:"))

    for pos in before:
        if not locked(pos):
            del blocks[pos]

    def put(x, y, z, name, **props):
        pos = x, y, z
        if not (0 <= x < w and 0 <= z < d and 0 <= y < 19):
            raise ValueError(f"{key}: outside reserved lot at {pos}")
        if pos in before and locked(pos):
            raise ValueError(f"{key}: protected {before[pos][0]['Name']} at {pos}")
        state = n.Compound(Name=n.String("minecraft:" + name))
        if props:
            state["Properties"] = n.Compound({k: n.String(v) for k, v in props.items()})
        blocks[pos] = state, None

    timber = design["timber"]
    beam = "stripped_" + timber + "_log"
    boards = timber + "_planks"
    accent = dict(ochre="yellow").get(design["accent"], design["accent"])
    front = design["jetty"] in ("front", "wrap")
    side = design["jetty"] in ("side", "wrap")
    # West-facing mill and washhouse, north-facing post. Grow the actual upper floor.
    x0 = 0 if dispatch else (2 if mill else 3) - int(front or side)
    x1 = right + int(dispatch and side) if dispatch else right - int(not side)
    z0 = int(not front) if dispatch else 1
    z1 = 8 if dispatch else d - 3
    landing = 6 if dispatch else 5
    stair_z = d - 2
    for x in range(w):
        for z in range(d):
            if (x, floor, z) not in blocks and (z >= z1 or x > right or x == 0):
                put(x, floor, z, "stone_bricks" if (x + z) % 4 else "andesite")
    for step in range(1, 5):
        x = landing - 5 + step
        for i in range(1, step):
            put(x, floor + i, stair_z, "stone_bricks" if i == 1 else boards)
        put(x, floor + step, stair_z, timber + "_stairs", facing="east")
        put(x, floor + step, stair_z + 1, beam, axis="x")
        put(x, floor + step + 1, stair_z + 1, timber + "_fence")
    for z in range(z1 + 1, stair_z + 1):
        put(landing, loft, z, boards)
        put(landing + 1, loft, z, beam, axis="z")
        put(landing + 1, loft + 1, z, timber + "_fence")
    for y in range(floor + 1, loft):
        put(landing + 1, y, stair_z, beam)
    put(landing, loft, stair_z + 1, boards)
    put(landing, loft + 1, stair_z + 1, timber + "_fence")
    put(landing + 1, loft + 2, stair_z, "lantern")

    # Rim joists, continuous corner posts, plaster, inset lights and open stair head.
    top = loft + 4
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            end, edge = x in (x0, x1), z in (z0, z1)
            if not (end or edge):
                put(x, loft, z, boards)
                continue
            put(x, loft, z, beam, axis="z" if end else "x")
            u, span = (z - z0, z1 - z0) if end else (x - x0, x1 - x0)
            post = u in (0, span) or u == span // 2
            window = {"paired": u % 3 != 0, "ribbon": True, "lancet": u % 2 == 1}[design["windows"]]
            for i in range(1, 4):
                if z == z1 and x == landing and i <= 2:
                    continue
                glass = window and (i == 2 or (i == 3 and design["windows"] == "lancet"))
                if glass and not post:
                    joins = {"north":"true", "south":"true"} if end else {"east":"true", "west":"true"}
                    put(x, loft+i, z, "light_blue_stained_glass_pane", **joins)
                else:
                    put(x, loft+i, z, beam if post else design["panels"])
            put(x, top, z, beam, axis="z" if end else "x")
    # The street corners carry the projecting beams. Keep machine and entry cells clear.
    for x in (x0, x1):
        for z in (z0, z1):
            if all((x, y, z) not in blocks for y in range(floor + 1, loft)):
                if (x, floor, z) not in blocks:
                    put(x, floor, z, "stone_bricks")
                for y in range(floor + 1, loft):
                    put(x, y, z, "stone_bricks" if y == floor + 1 else beam)
            elif (x, loft - 1, z) not in blocks:
                put(x, loft - 1, z, timber + "_stairs", facing="east" if x == x0 else "west", half="top")

    # Gable ends follow the upper storey, even where it overhangs the shop.
    east = design["ridge"] == "east-west"
    roof = design["roof"]
    a, b, c, e = (z0, z1, x0, x1) if east else (x0, x1, z0, z1)
    def roof_at(u, y, v, name, **props):
        x, z = (v, u) if east else (u, v)
        if 0 <= x < w and 0 <= z < d and not (mill and x > right):
            put(x, y, z, name, **props)
    for u in range(a - 1, b + 2):
        rise = min(u - a, b - u) + 1
        facing = ("south" if east else "east") if u <= (a+b)/2 else ("north" if east else "west")
        for v in range(c - 1, e + 2):
            if v in (c, e):
                for i in range(1, rise):
                    roof_at(u, top + i, v, beam if u == (a+b)//2 else design["panels"])
            roof_at(u, top + rise, v, roof + "_stairs", facing=facing)
    mid = (a + b) // 2
    peak = top + (b - a)//2 + 1
    for v in range(c - 1, e + 2):
        roof_at(mid, peak + 1, v, "waxed_cut_copper_slab")

    # Cross gables break the long pitch. Leave the air behind each attic light open.
    bays = [c + 2, e - 2] if e - c >= 8 else [(c + e)//2]
    for bay in bays:
        for offset in (-1, 0, 1):
            for u in (a, a+1):
                roof_at(u, top+1, bay+offset, beam if offset else "glass")
                roof_at(u, top+2, bay+offset, "waxed_cut_copper_stairs" if offset else "glass",
                        **({"facing": ("east" if east else "south") if offset < 0 else
                            ("west" if east else "north")} if offset else {}))
                if not offset:
                    roof_at(u, top+3, bay, "waxed_cut_copper_slab")
            roof_at(a, top, bay+offset, beam, axis="x" if east else "z")
    for v in (c, e):
        roof_at(mid, top+1, v, "waxed_cut_copper")
        roof_at(mid, top+2, v, "ochre_froglight")
    # A target marks the dispatch office from across the street.
    if dispatch:
        roof_at(mid, top+2, c, "target")
        for x in (2, 7):
            put(x, loft+1, z0, "waxed_cut_copper")
            put(x, loft+3, z0, "green_stained_glass")
    else:
        # Street-side flower boxes, projecting corbels and a coloured cloth valance.
        for z in range(z0, z1 + 1):
            if z in (z0, z1, (z0+z1)//2):
                put(x0-1, loft, z, timber + "_stairs", half="top", facing="east")
                put(x0-1, loft+3, z, timber + "_fence")
                put(x0-1, loft+2, z, "lantern", hanging="true")
            elif z != z0+2 or not mill:
                put(x0-1, loft+1, z, "flowering_azalea_leaves" if mill else "spruce_trapdoor",
                    **({"persistent":"true"} if mill else {"half":"top","facing":"west"}))
                if not mill:
                    put(x0-1, loft+3, z, accent + "_wool" if z%2 else "white_wool")
        for x in range(x0+1, x1):
            put(x, loft+1, z0-1, timber + "_trapdoor", half="top", facing="north")
            put(x, loft+2, z0-1, "potted_poppy" if x%2 else "potted_azure_bluet")

    # Fittings are deliberately non-powered. The working line below is the original.
    feature = design["feature"]
    if feature == "hoist":
        for x in range(0, x0 + 3):
            put(x, top, z0 + 2, beam, axis="x")
        for y in range(loft + 1, top):
            put(0, y, z0 + 2, "chain")
        put(0, loft, z0 + 2, "hay_block")
    elif feature == "steam_stack":
        for y in range(top, peak + 3):
            put(x1 - 1, y, z0 + 2, "bricks" if y < peak else "waxed_cut_copper")
        put(x1 - 1, peak + 3, z0 + 2, "lightning_rod")
    else:
        cx, cz = (x0+x1)//2, (z0+z1)//2
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for i in range(3):
                    put(cx+dx, peak+i, cz+dz, "waxed_cut_copper" if i == 0 else
                        beam if dx and dz else "glowstone" if dx == dz == 0 else "glass")
                put(cx+dx, peak+3, cz+dz, "waxed_oxidized_cut_copper_slab")
        put(cx, peak+3, cz, "waxed_cut_copper")
        put(cx, peak+4, cz, "lightning_rod")
    for x in range(x0 + 1, x1):
        put(x, loft + 1, z0 + 1, {"stores":"hay_block", "drying_racks":"loom",
            "map_room":"bookshelf"}[design["furnishing"]])
    put(x0+1, loft+1, z0+2, "lantern")
    for z in range(z0 + 3, z1):
        put(x0 + 1, loft + 1, z, accent + "_carpet")
    if design["furnishing"] == "map_room":
        put(x0+2, loft+1, z0+3, "cartography_table")
    if design["furnishing"] == "drying_racks":
        for z in range(z0+3, z1-1):
            put(x1-1, loft+3, z, beam, axis="z")
            put(x1-1, loft+2, z, accent + "_wool" if z%2 else "white_wool")
    for x in range(right + 1, w):
        for z in (1, z1 - 1):
            if (x, floor+1, z) not in blocks and (x, floor, z) in blocks and x == w-1:
                put(x, floor+1, z, "moss_block")
                put(x, floor+2, z, "flowering_azalea")
    # A renovation must leave the original functional cells intact, including NBT.
    for pos, cell in before.items():
        if locked(pos) and blocks.get(pos) != cell:
            raise ValueError(f"{key}: disturbed protected cell {pos}")
    for z in range(z1 - 1, stair_z + 1):
        if any((landing, loft + head, z) in blocks for head in (1, 2)):
            raise ValueError(f"{key}: obstructed upper landing at {landing}, {z}")
    return t, before, blocks, (w, max(y for x,y,z in blocks)+1, d)


def encode(t, blocks, size):
    palette, ids, rows = [], {}, []
    for pos, (state, tag) in sorted(blocks.items()):
        i = ids.setdefault(state.snbt(), len(palette))
        if i == len(palette):
            palette.append(state)
        row = n.Compound(pos=xyz(pos), state=n.Int(i))
        if tag is not None:
            row["nbt"] = tag
        rows.append(row)
    t.update(size=xyz(size), palette=n.List[n.Compound](palette), blocks=n.List[n.Compound](rows))
    stream = io.BytesIO()
    t.write(stream)
    return gzip.compress(stream.getvalue(), mtime=0)


def changes(before, after):
    def state(cells, p):
        return cells[p][0].snbt() if p in cells else None
    edits = [dict(at=p, old=state(before,p), new=state(after,p))
             for p in sorted(before.keys() | after.keys(), key=lambda p: (p[1],p[0],p[2]))
             if before.get(p) != after.get(p)]
    return dict(keep=[p for p in sorted(before) if before[p] == after.get(p)],
                remove=[e for e in reversed(edits) if e["old"]],
                place=[e for e in edits if e["new"]],
                needed=Counter(str(after[tuple(e["at"])][0]["Name"]) for e in edits if e["new"]))


def build(plan, folder):
    if plan.get("mode") != "renovation" or set(plan["buildings"]) != set(LOTS):
        raise ValueError("Expected three renovations")
    compiled = {}
    for key in LOTS:
        design = plan["buildings"][key]
        if set(design) != set(OPTIONS) | {"title", "intent"} or any(
                design.get(k) not in values for k, values in OPTIONS.items()):
            raise ValueError("Unknown design choice for " + key)
        if plan["sources"][key] != digest(source(key)):
            raise ValueError("Source changed. Recheck protected cells for " + key)
        t, before, after, size = renovate(key, design)
        compiled[key] = encode(t, after, size), changes(before, after)
    folder.mkdir(parents=True, exist_ok=False)
    write_json(folder / "plan.json", plan)
    with ZipFile(folder / "village-pilot.zip", "w", ZIP_DEFLATED) as pack:
        pack.writestr("pack.mcmeta", json.dumps({"pack":{"pack_format":48,"description":"Copperline village trials"}}))
        for key, (data, delta) in compiled.items():
            path = f"data/coppermine/structure/village_pilot/{key}.nbt"
            pack.writestr(path, data)
            w, d, floor, _, trade = LOTS[key]
            write_json(folder / (key + ".json"), dict(
                mode="renovation", source=plan["sources"][key], target=hashlib.sha256(gzip.decompress(data)).hexdigest(),
                footprint=[w, d], paving_y=floor, protect=trade, **delta))
            print(key, len(delta["keep"]), "retained,", len(delta["remove"]), "removed,", len(delta["place"]), "placed")


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    commands = cli.add_subparsers(dest="command", required=True)
    commands.add_parser("generate", help="One paid Terra request").add_argument("folder", type=Path)
    offline = commands.add_parser("build", help="Compile a saved proposal offline")
    offline.add_argument("plan", type=Path)
    offline.add_argument("folder", type=Path)
    args = cli.parse_args()
    if args.command == "generate":
        generate(args.folder)
    else:
        build(json.loads(args.plan.read_text(encoding="utf-8")), args.folder)
