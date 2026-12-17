"""OpenAI source sheets for the complete Copperline overlay. One durable request per sheet."""
from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass
import io
import json
import os

from PIL import Image
from art.texture_sheets import STYLE, digest, png, request_image


@dataclass
class Sheet:
    name: str
    sources: list
    columns: int
    rows: int
    direction: str
    kind: str = "block"


def initial_sheets(work):
    """Include the first two groups when building a library without the original pilot."""
    groups = [
        Sheet("metals", ["block/" + m + "_block" for m in ("bronze", "rose_gold", "steel", "tin")],
              2, 2, "Four brushed metal plates with matching bevels. Preserve each alloy's color."),
        Sheet("kiln", ["block/" + m for m in ("integrated_kiln_front", "integrated_kiln_front_lit",
              "integrated_kiln_side", "integrated_kiln_top", "project_table_copper", "quarry_band")],
              3, 2, "Matching cold and lit stone kilns with a narrow vent. Last two tiles are quiet "
              "copper and dark metal material swatches. Follow the guide."),
    ]
    for sheet in groups:
        saved = work / "collection/jobs" / sheet.name / "request.json"
        if saved.exists() or any(not (work / "textures" / (n[6:] + ".png")).exists() for n in sheet.sources):
            yield sheet


def block_sheets():
    def group(name, labels, columns, direction, folder="block/"):
        names = labels.split()
        return Sheet(name, [folder + s for s in names], columns,
                     (len(names) + columns - 1)//columns, direction)

    yield group("workshop", "project_table_front project_table_side project_table_top project_table_wood",
                2, "Carpenter's workbench. Sun-warmed walnut boards, copper trim, dark teal crafting grid on top. "
                "Lower right is a quiet seamless walnut material swatch. No tools on it.")
    yield group("station", "freight_station_front freight_station_side freight_station_top clockwork_bearing "
                "column_order_plate column_outlet_plate", 3,
                "First row: timber freight depot, patinated green trim, blank ivory plaque. Keep the faces "
                "registered. Second row: dark bearing, three brass sliders, one bold arrow pointing RIGHT.")
    yield group("crucible", "crucible_face_0 crucible_face_1 crucible_face_2 crucible_stone", 2,
                "Three views of exactly the same square stone furnace front in three states. Cold, lit with "
                "bright coals, then a few dying embers. Fourth is plain matching masonry.")
    yield group("cobbleforge", "cobbleforge", 1, "A seamless full tile of large rough angular basalt cobbles "
                "with a branching glow of teal water from the lower left and orange lava from the lower right "
                "meeting at a tiny copper hub. Hand-inked, calm flat stone facets. No border.")
    for tier in ("", "advanced_", "industrial_"):
        names = [tier + kind + "_water_mill_" + face for kind in ("compact", "heavy")
                 for face in ("lid", "plate", "rim")]
        yield group(tier + "mills", " ".join(names), 3, "Two water turbine variants. Each row shows "
                    "three full square textures: square vented lid, machine plate, uninterrupted horizontal "
                    "rim bands. Keep the two rows distinct, preserve all square mechanical details.")
    for machine in ("thermal_exchanger", "hydraulic_washing_chamber"):
        labels = [machine + "_" + s for s in ("front", "front_active", "top", "side", "side_active", "shell")]
        yield group(machine, " ".join(labels), 3, "First two columns are pairs of identical machine "
                    "panels with matching hardware, left idle, middle active. Respect the guide's "
                    "copper inspection window and pipes. Upper right is a vent, bottom right plain casing.")
    yield group("refinery", " ".join("refinery_" + metal + "_weave" for metal in
                ("fiber", "copper", "iron", "brass", "gold", "diamond")), 3,
                "Mesh screen inserts. Each has exactly the same large square open weave and same framing. "
                "Retain distinctive material colors. Thin, clean bars, strong dark recesses.")
    yield group("indicators", "refinery_badge refinery_badge_active index_forward index_inverse "
                "roller_arrow_left roller_arrow_left_active roller_arrow_right roller_arrow_right_active", 4,
                "Machine indicator plates. Retain the blank red and turquoise panels. Second row has curved "
                "rotation arrows left, left, right, right with matching directions and lights per guide.")
    yield group("crusher", "crusher_drive_plate crusher_drive_plate_active crusher_drive_socket crusher_drum_end "
                "crusher_flutes_east quarry_roll quarry_millstone quarry_grate quarry_iron", 3,
                "Dark mechanical panels. Preserve the orientation of the fluted cylinders, grate, rollers "
                "and drive socket. Cylinder stripes repeat continuously from edge to edge with no end caps.")
    yield group("hardware", "conduit_window processing_band power/power_base power/power_trim "
                "power/dynamo_lid power/red_alloy_wire", 3,
                "Top left is a thin square rim surrounding a clear, neutral opening. Plain metal bands in "
                "other cells. Bottom middle is a square copper socket. Bottom right is solid red alloy.")
    for name, labels, cols, brief in [
        ("battery", "battery_gauge_0 battery_gauge_1 battery_gauge_2 battery_gauge_3", 2,
         "Four charge indicators. Identical plates, three horizontal slots each: empty; red lower bar; "
         "red plus amber; red plus amber plus green. Keep lamp count and position exact."),
        ("batteries", "battery_band battery_shell battery_coil reinforced_battery_band reinforced_battery_shell "
         "industrial_battery_band industrial_battery_shell master_battery_band master_battery_shell", 3,
         "Battery casing swatches. Preserve band direction, large flat fields, metallic shine. No new controls."),
        ("lights", "electric_lamp electric_lamp_lit electric_lamp_end simple_lamp simple_lamp_lit glow_core "
         "glow_core_lit glow_window glow_window_lit", 3,
         "Lit versions glow cream and amber, unlit versions are matte. Preserve window layout and grid."),
        ("generators", " ".join(t+"glowstone_core_generator_"+f for t in
         ("", "concentrated_", "radiant_", "master_") for f in ("band", "shell")), 2,
         "Each row is one tier: horizontal metal band on left, plain casing material on right. No buttons."),
        ("solar", " ".join(t+"solar_generator_"+f for t in
         ("", "concentrated_", "radiant_", "master_") for f in ("side", "top", "top_lit")), 3,
         "Four tiers, one per row. Left is the housing; middle and right are dark and shining blue "
         "photovoltaic cells. Preserve the four tier colors along the top edges and side accents."),
    ]:
        yield group(name, labels, cols, brief, "block/power/")


def special_sheets():
    yield Sheet("pack", [], 1, 1,
        "Create a striking square video game resource-pack emblem, legible at 48 pixels. A single "
        "adorable front-facing miniature clockwork railway golem head with two large luminous turquoise "
        "glass eyes in dark sockets, a copper engineer's peaked cap integrated into its metal head, "
        "a tiny gold diamond badge, and a warm, jaunty expression. Behind the head is a single "
        "large golden brass cog halo with eight bold teeth. Bold central silhouette filling 88 percent "
        "of the square. Rich very dark teal enamel background to every edge. Bold clean ink contours "
        "and sharply faceted cel-shading like a polished European fantasy comic, warm orange copper, "
        "brilliant golden edge highlights, rich shadow. Flat graphic emblem with sculpted facets, "
        "minimal detail, no text, no letters, no words, no bevel frame, no scenery.", "icon")
    yield Sheet("materials", [], 3, 3,
        "An exact 3 by 3 array of nine equal square seamless, edge-to-edge material swatches, "
        "all muted midtones, all with restrained angular shine. Row one: hammered red copper, "
        "honey brass, cold silver steel. Row two: dark forged iron, oiled walnut, warm brown leather. "
        "Row three: verdigris teal paint, woven sand canvas, slate stone. Subtle broad diagonal "
        "reflections. No icons, no perspective, no hardware, no rivets, no rims or framing.", "material")


def make_request(sheet, root, colors):
    c, r = sheet.columns, sheet.rows
    size = {1: 1024, 2: 640, 3: 448, 4: 384}[max(c, r)]
    if c*r == 4:
        size = 512
    guide = None
    names = []
    if sheet.sources:
        icons = sheet.kind in ("item", "fitted")
        canvas = Image.new("RGB", (size*c, size*r), "#ff00fe" if icons else "#737373")
        for i, name in enumerate(sheet.sources):
            with Image.open(root / (name + ".png")) as src:
                sprite = src.convert("RGBA")
            if sheet.kind == "fitted":
                metal = name.removesuffix("_fixed") + "_metal.png"
                with Image.open(root / metal) as layer:
                    sprite.alpha_composite(layer.convert("RGBA"))
            sprite = sprite.crop((0, 0, sprite.width, sprite.width))
            x, y = (i % c)*size, (i // c)*size
            if icons:
                sprite = sprite.crop(sprite.getbbox())
                scale = .79 * size / max(sprite.size)
                wh = tuple(max(1, round(v*scale)) for v in sprite.size)
                x += (size-wh[0])//2
                y += (size-wh[1])//2
            else:
                wh = (size, size)
            sprite = sprite.resize(wh, Image.Resampling.NEAREST)
            canvas.paste(sprite, (x, y), sprite)
            names.append(name.split("/")[-1].replace("_", " "))
        guide = png(canvas)
    if sheet.kind == "icon":
        prompt = sheet.direction
    else:
        style = ITEM_STYLE if sheet.kind in ("item", "fitted") else STYLE
        prompt = style + "\n" + colors + "\n"
        if names:
            prompt += (f"Redraw this exact sheet at higher fidelity. {c} equal columns by {r} equal rows. "
                       "Every cell is an independent SQUARE. Preserve order, palette, position, scale and "
                       "orientation from the guide. Smooth out stair steps. No rearranging or unifying. "
                       "Reading in row-major order: " + " | ".join(names) + ".\n")
        prompt += sheet.direction
    params = dict(model="gpt-image-2.6-sunburst", quality="medium", n=1, output_format="png",
                  size=f"{size*c}x{size*r}", prompt=prompt)
    return params, guide


def sheet_request(sheet, root, colors, jobs):
    from block_textures import encode, save
    folder = jobs / sheet.name
    params, guide = make_request(sheet, root, colors)
    spec = encode(dict(params=params, sources=sheet.sources, guide=digest(guide) if guide else None,
                       grid=[sheet.columns, sheet.rows], kind=sheet.kind))
    folder.mkdir(parents=True, exist_ok=True)
    raw = folder / "raw.png"
    ticket = folder / "request.json"
    if ticket.exists():
        if ticket.read_bytes() != spec:
            raise ValueError(f"{sheet.name}: different source or prompt. Use a new sheet name.")
        if not raw.exists():
            raise ValueError(f"{sheet.name}: prior attempt unresolved, no automatic retry.")
        return False
    key = os.environ.get("OPENAI_API_KEY", "").strip()
    if not key:
        raise ValueError("Set OPENAI_API_KEY")
    if guide:
        save(folder / "guide.png", guide)
    with ticket.open("xb") as f:
        f.write(spec)
    print("Requesting", sheet.name, params["size"], flush=True)
    try:
        data, receipt = request_image(params, guide, key)
    except RuntimeError as exc:
        save(folder / "error.txt", str(exc).encode())
        raise
    save(raw, data)
    save(folder / "receipt.json", encode({**receipt, "sha256": digest(data)}))
    with Image.open(io.BytesIO(data)) as im:
        im.load()
        print("Received", sheet.name, im.size, flush=True)
    return True


def run_sheets(sheets, root, colors, jobs, limit, workers=3):
    todo = [s for s in sheets if not (jobs / s.name / "raw.png").exists()]
    if not todo:
        print("No new sheets")
        return
    if len(todo) > limit:
        raise ValueError(f"{len(todo)} sheets need requests, cap is {limit}. Narrow the selection.")
    errors = []
    with ThreadPoolExecutor(max_workers=workers) as pool:
        futures = {pool.submit(sheet_request, sheet, root, colors, jobs): sheet for sheet in todo}
        for f in as_completed(futures):
            if f.cancelled():
                continue
            try:
                f.result()
            except Exception as exc:
                errors.append((futures[f].name, str(exc)))
                for other in futures:
                    other.cancel()
    if errors:
        raise RuntimeError(errors)



ITEM_STYLE = """A production sheet of isolated inventory sprites for a clockwork voxel adventure.
Redraw the pixelated guides as polished, compact, clean illustrated game icons, each readable at
64 pixels. Graphic European comic style, bold dark colored outlines, simple chunky angular facets,
light from upper left, two or three cel-shaded values, tiny golden glints, little wear. No texture
noise, no photorealism, no floor shadows, no gradients or glow behind objects. Flat solid pure
chroma-key MAGENTA (#ff00ff) across the entire background including all holes. Absolutely no
magenta in the subjects. Keep each icon well inside its own grid cell, centered, taking up
roughly 78% of the cell width or height. Leave clear magenta gutters. Exactly one icon per
source sprite, exactly the same order and facing. No borders, grid lines, letters, words or UI."""


def item_sheets(root, jobs=None):
    """Group the item sprites. Requested sheets in jobs keep their cells, so an item added
    later gets a small sheet of its own instead of shifting a paid sheet's layout."""
    fresh = list(item_groups(root))
    if jobs is None:
        yield from fresh
        return
    present = {"item/" + p.stem for p in (root / "item").glob("*.png")}
    briefs = {sheet.direction for sheet in fresh if sheet.direction}
    saved = {}
    for ticket in sorted(jobs.glob("items_*/request.json")):
        rec = json.loads(ticket.read_bytes())
        if set(rec["sources"]) <= present:
            # An unresolved ticket stays too, so paint still refuses to repeat it.
            brief = next((b for b in briefs if rec["params"]["prompt"].endswith(b)), "")
            columns, rows = rec["grid"]
            saved[ticket.parent.name] = Sheet(ticket.parent.name, rec["sources"], columns, rows, brief, "item")
    covered = {name for sheet in saved.values() for name in sheet.sources}
    yield from saved.values()
    taken = set(saved) | {p.name for p in jobs.glob("items_*")}
    added = {}
    for sheet in fresh:
        new = [name for name in sheet.sources if name not in covered]
        if new == sheet.sources and sheet.name not in taken:
            taken.add(sheet.name)
            yield sheet
        elif new:
            added.setdefault(sheet.direction, []).extend(new)
    for brief, names in added.items():
        for start in range(0, len(names), 16):
            chunk = names[start:start+16]
            name, n = "items_" + chunk[0].removeprefix("item/"), 2
            while name in taken:
                name, n = f"items_{chunk[0].removeprefix('item/')}_{n}", n + 1
            taken.add(name)
            columns = next(c for c in range(1, 5) if c*c >= len(chunk))
            yield Sheet(name, chunk, columns, (len(chunk)+columns-1)//columns, brief, "item")


def item_groups(root):
    remaining = {p.stem for p in (root / "item").glob("*.png") if not p.name.startswith("omni_tool_")}
    def group(name, members, columns=4, brief=""):
        remaining.difference_update(members)
        return Sheet("items_" + name, ["item/" + m for m in members], columns,
                     (len(members)+columns-1)//columns, brief, "item")
    metals = ["copper", "gold", "iron", "tin", "zinc"]
    yield group("minerals", [f"{m}_fines{s}" for m in metals for s in ("", "_pile")] +
                ["coal_dust", "clay_dust", "lapis_concentrate", "luminous_grit", "quartz_chips", "redstone_grit"],
                brief="Small clusters of ore. Match amount, material, color and size differences within pairs.")
    yield group("foundry", [f"washed_{m}_grain{s}" for m in metals for s in ("", "_pile")] +
                [f"{m}_{form}" for m in ("bronze", "rose_gold", "steel") for form in ("ingot", "nugget")],
                brief="Precious washed metal shards in clusters and polished ingots and nuggets on the last rows.")
    yield group("mesh", sorted(m for m in remaining if m.endswith(("_mesh", "storage_matrix"))),
                brief="Keep the meshes square and see-through. Preserve the individual colored tile patterns. "
                "If the last row is short, unused cells are empty magenta.")
    yield group("components", sorted(m for m in remaining if m.endswith("_cartridge")),
                brief="Colored fantasy crystal orbs on identical low angular metal bases. Keep their unique "
                "accent colors and small symbols. Leave unused final cells plain magenta.")
    yield group("parts", sorted(m for m in remaining if m.startswith("flintlock_") or m.endswith("_core")),
                brief="Follow the abstract game icons in each cell closely. Any unused cells are plain magenta.")
    yield group("gear", sorted(m for m in remaining if m.startswith(("spring_", "belt_", "companion_")) or
                m in ("rotor_harness", "work_belt", "field_bag", "focused_belt_magnet", "resonant_belt_magnet")),
                brief="Small workshop gadgets and fittings. Keep shapes clear. Leave unused cells plain magenta.")
    while remaining:
        items = sorted(remaining)
        count = min(16, len(items))
        if 16 < len(items) < 24:
            count = 12
        yield group(items[0], items[:count], 4 if count > 9 else 3,
                    "Keep the source silhouettes distinct. Leave unused cells in last row plain magenta.")
    yield Sheet("crops", [f"block/flax_{i}" for i in range(4)], 2, 2,
                "Four growth stages of flax. Two tiny sprouts, green stalks, delicate blue flowers on green "
                "stalks, then golden ripe stalks with blue flowers. Isolated botanical illustrations. "
                "No soil, no pot, no ground line, no roots. Match the guide.", "item")



def fitted_sheets():
    for start, end in ((0, 3), (3, 5)):
        names = [f"item/armor/{part}/base_{i}" for i in range(start, end)
                 for part in ("helmet", "chestplate", "leggings", "boots")]
        yield Sheet(f"wardrobe_{start}", names, 4, end-start,
                    "Each row shows one clockwork suit in this exact order: helmet, breastplate, "
                    "trousers, pair of boots. Keep identical profile, delicate brass rivets, distinct "
                    "material colors per row, bright turquoise lenses. Maintain every silver inset.", "fitted")
    yield Sheet("omni", [f"item/omni/base_{i}_fixed" for i in range(5)] + ["item/omni/broken_fixed"],
                3, 2, "Compact mechanical crafting tool, six different material grades including the "
                "final broken variant. Respect the outlines and orientation exactly.", "fitted")

