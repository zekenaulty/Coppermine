"""Author quest chapters for Create: Coppermine. Python 3.11+, no packages or network needed."""

import argparse
import copy
from collections import Counter
import hashlib
import json
import math
import re
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CHAPTERS = ROOT / "coppermine/content/chapters"
QUESTS = ROOT / "coppermine/overrides/config/ftbquests/quests"
RES = ROOT / "coppermine/src/main/resources/data"
JOURNAL = RES / "coppermine/copperline/journal.json"
SCHEMA = ROOT / "coppermine/schema/chapter.schema.json"
REWARDS = ROOT / "coppermine/schema/rewards.json"
# One authored book, one FTB bundle per industrial profile (#432). Normal keeps FTB's own folder, so tools that
# know only config/ftbquests/quests still read the default book; Coppermine points FTB at the world's bundle.
PROFILES = ("easy", "normal", "expert", "extreme")
QUEST_OVERRIDES = {"text", "subtitle", "hints", "rewards", "glance"}
REWARD_OVERRIDES = {"count", "title"}
INVENTORY = ROOT / "docs/quest-rewards.md"
LESSONS = ROOT / "coppermine/src/testmod/resources/fixtures/coppermine/quest_lessons.json"


def bundle_dir(out, profile):
    """The folder of one profile's bundle, beside the Normal book in out."""
    need(profile in PROFILES, f"Unknown profile {profile}")
    return out if profile == "normal" else out.parent / f"{out.name}-{profile}"


class Invalid(ValueError):
    pass


def need(ok, reason):
    if not ok:
        raise Invalid(reason)


def load(path):
    def unique(pairs):
        result = {}
        for k, v in pairs:
            need(k not in result, f"{path}: duplicate JSON key {k}")
            result[k] = v
        return result
    return json.loads(path.read_text(encoding="utf-8-sig"), object_pairs_hook=unique)


def dump(value):
    return (json.dumps(value, indent=2, ensure_ascii=False, allow_nan=False) + "\n").encode()


def validate(value, spec, schema, field):
    """The small JSON Schema subset used by chapter.schema.json."""
    if "$ref" in spec:
        return validate(value, schema["$defs"][spec["$ref"].split("/")[-1]], schema, field)
    if "type" in spec:
        match = {"object": type(value) is dict, "array": type(value) is list,
                 "string": type(value) is str, "boolean": type(value) is bool,
                 "integer": type(value) is int, "number": type(value) in (int, float)}
        need(match[spec["type"]], f"{field}: expected {spec['type']}")
    if "enum" in spec:
        need(value in spec["enum"], f"{field}: expected one of {spec['enum']}")
    if "const" in spec:
        need(value == spec["const"], f"{field}: expected {spec['const']}")
    if type(value) is dict:
        props = spec.get("properties", {})
        for key in spec.get("required", []):
            need(key in value, f"{field}: missing {key}")
        if spec.get("additionalProperties") is False:
            need(not (value.keys() - props.keys()), f"{field}: unknown keys {value.keys()-props.keys()}")
        for key in props.keys() & value.keys():
            validate(value[key], props[key], schema, field + "." + key)
    if type(value) is list:
        need(len(value) >= spec.get("minItems", 0), f"{field}: empty list")
        if spec.get("uniqueItems"):
            need(len(set(map(repr, value))) == len(value), f"{field}: duplicates")
        if "items" in spec:
            for idx, item in enumerate(value):
                validate(item, spec["items"], schema, f"{field}[{idx}]")
    if type(value) is str:
        need(len(value.strip()) >= spec.get("minLength", 0), f"{field}: empty text")
        if "pattern" in spec:
            need(re.fullmatch(spec["pattern"], value), f"{field}: invalid ID {value!r}")
    if type(value) in (float, int):
        need(math.isfinite(value) and value >= spec.get("minimum", -math.inf), f"{field}: invalid number")
    for condition in spec.get("allOf", []):
        try:
            validate(value, condition["if"], schema, field)
        except Invalid:
            continue
        validate(value, condition["then"], schema, field)
    if "not" in spec:
        try:
            validate(value, spec["not"], schema, field)
        except Invalid:
            return
        raise Invalid(f"{field}: incompatible task fields")


def ftb_text(value):
    r"""FTB Quests reads '&' as a formatting code in plain text; a literal ampersand is written '\&'.
    JSON text component lines (starting with '[' or '{') are parsed as JSON and left alone."""
    if isinstance(value, list):
        return [ftb_text(v) for v in value]
    if value.lstrip().startswith(("[", "{")):
        return value
    return re.sub(r"(?<!\\)&", r"\\&", value)


def stable_id(key):
    # Positive signed longs accepted by FTB. Keys are independent of list order, text and positions.
    # FTB numeric IDs are also used in external links. Preserve the original hash input only.
    n = int.from_bytes(hashlib.sha256(("mycraft.quest.v1/" + key).encode()).digest()[:8], "big")
    return f"{(n & ((1 << 63) - 1)) or 1:016X}"


def data_path(data, resource):
    ns, path = resource.split(":", 1)
    need(all(part not in ("", ".", "..") for part in path.split("/")), f"Invalid fact path {resource}")
    return data / ns / "advancement" / (path + ".json")


def advancement_exists(data, packs, fact, owner):
    path = data_path(data, fact)
    if path.is_file():
        definition = load(path)
    else:
        member = "data/" + path.relative_to(data).as_posix()
        for pack in packs:
            with zipfile.ZipFile(pack) as archive:
                if member in archive.namelist():
                    definition = json.loads(archive.read(member))
                    break
        else:
            raise Invalid(f"{owner}: missing advancement definition for {fact} ({member})")
    need(isinstance(definition, dict) and definition.get("criteria"),
         f"{owner}: advancement has no criteria: {fact}")
    return definition


def check_needs(data, packs, task, owner):
    """A card may not hide several server checks behind one task title (#905): each requirement group gets its own line."""
    fact, needs = task["value"], task.get("needs", [])
    definition = advancement_exists(data, packs, fact, owner)
    for other in [n["advancement"] for n in needs if "advancement" in n]:
        need(other != fact, f"{owner}: {fact} cannot be its own requirement")
        advancement_exists(data, packs, other, owner)
    groups = definition.get("requirements") or [[name] for name in definition["criteria"]]
    listed = [n["criteria"] for n in needs if "criteria" in n]
    if len(groups) > 1 or listed:
        need(sorted(map(sorted, listed)) == sorted(map(sorted, groups)),
             f"{owner}: {fact} checks {len(groups)} separate things, so its task needs one entry for each of {groups}")


SHOP_FACT = "coppermine:shop/open"
SHOP_ORDER = 100
LEVEL_POINTS = ((5, 55), (10, 160), (15, 315), (20, 550), (30, 1395))


def line(*parts):
    """One quest-book line as a JSON text component; FTB Quests parses a description line that starts with '['."""
    return json.dumps(list(parts), ensure_ascii=False)


SHELF_COLUMNS = 8


def stock_fact(offer):
    """The advancement that puts a locked parcel on the quest-book shelf; the game earns it when the unlock holds."""
    return "coppermine:shop/offer/" + offer["id"]


def discovery_fact(item):
    """Personal, persistent first acquisition of one exact item; forms never imply each other."""
    need(isinstance(item, str) and re.fullmatch(r"[a-z0-9_.-]+:[a-z0-9/._-]+", item),
         f"shop: invalid discovery item {item!r}")
    namespace, path = item.split(":", 1)
    need(all(part not in ("", ".", "..") for part in (namespace, *path.split("/"))),
         f"shop: invalid discovery item {item!r}")
    return "coppermine:shop/discovered/" + namespace + "/" + path


def shop_advancements(shop):
    """Stock visibility and exact-item discovery facts, relative to the data root.

    Native inventory changes earn discovery directly. The server awards the same
    criterion for real deliveries into equipped belt stock and old-save reconciliation.
    Neither advancement consumes an item or grants an item/XP reward.
    """
    output = {f"coppermine/advancement/shop/offer/{o['id']}.json": dump({"criteria": {"witnessed": {"trigger": "minecraft:impossible"}}})
              for o in shop["offers"] if o.get("unlock")}
    for offer in shop["offers"]:
        for alternative in offer.get("unlock", []):
            for condition in alternative.split("+"):
                if condition.startswith("obtained:"):
                    item = condition.removeprefix("obtained:")
                    fact = discovery_fact(item).removeprefix("coppermine:")
                    output[f"coppermine/advancement/{fact}.json"] = dump({"criteria": {"witnessed": {
                        "trigger": "minecraft:inventory_changed", "conditions": {"items": [{"items": [item]}]}
                    }}})
    return output


def shop_terms(shop):
    """Static FTB cards show all profiles. The server quotes the active world and checks every purchase."""
    industrial = shop.get("industrial")
    if not industrial:
        return {}
    profiles = ("easy", "normal", "expert", "extreme")
    rates = industrial["percent"]
    need(set(rates) == set(profiles) and all(type(v) is int and v > 0 for v in rates.values()),
         "shop: invalid industrial price rates")
    offers = {o["id"]: o for o in shop["offers"] if o["shelf"] in ("parts", "tools", "machines", "golems", "materials")}
    prices = {}
    for rule in industrial["rules"]:
        for key in rule["offers"]:
            need(key in offers and key not in prices, f"shop: unknown or repeated industrial rule for {key}")
            terms = prices[key] = {}
            for profile in profiles:
                units = rule[profile] if profile in ("expert", "extreme") else 0
                base = rule.get("basis", {}).get(profile, offers[key]["cost"])
                need(type(base) is int and base > 0 and (units == "make" or type(units) is int and units >= 0),
                     f"shop: invalid {profile} production rule for {key}")
                price = (base * rates[profile] + 99) // 100
                need(price <= 2_147_483_647 // 64, f"shop: overflowing {profile} price for {key}")
                terms[profile] = (0, 0) if units == "make" else (price, units)
    need(set(prices) == set(offers), f"shop: missing industrial rules for {set(offers) - set(prices)}")
    return prices


def shelf_chapter(shop, ident, lang):
    """Ada's supply shelf as a quest-book chapter: a row of parcel icons per shelf, each opening to a [Buy] link.

    A gated parcel appears when the team completes its stock task. Purchase eligibility is personal.
    The links run /coppermine shop buy, the same server command as the
    chat shelf, which checks the unlock, the price and inventory room on every click. The book cannot know a
    player's balance, so each page links the chat shelf, which shows it.
    """
    prices = shop_terms(shop)
    c_id = ident("chapter/supply_shelf")
    lang[f"chapter.{c_id}.title"] = "Ada’s Supply Shelf"
    lang[f"chapter.{c_id}.chapter_subtitle"] = ["Eight sections for supplies, growing, building, parts, equipment, machines, golems and materials."]
    output = {"id": c_id, "filename": "supply_shelf", "order_index": SHOP_ORDER,
              "icon": {"id": "minecraft:experience_bottle", "count": 1}, "quests": []}
    ids = set()
    levels = ", ".join(f"level {lv} is {pts}" for lv, pts in LEVEL_POINTS)
    y = 0.0
    for shelf in shop["shelves"]:
        offers = [o for o in shop["offers"] if o["shelf"] == shelf["id"]]
        need(offers, f"shop: shelf {shelf['id']} is empty")
        chat = {"text": "[Open the shelf in chat]", "color": "yellow", "underlined": True,
                "clickEvent": {"action": "run_command", "value": "/coppermine shop " + shelf["id"]},
                "hoverEvent": {"action": "show_text", "contents": "Shows your balance and every parcel, locked ones too"}}
        key = "supply_shelf." + shelf["id"]
        q_id = ident("quest/" + key)
        lang[f"quest.{q_id}.title"] = shelf["label"]
        lang[f"quest.{q_id}.quest_subtitle"] = "Click a parcel to buy it"
        lang[f"quest.{q_id}.quest_desc"] = [
            shelf.get("description", "Spend experience points on this section's supplies."),
            "Open a parcel for its prices. The chat shelf shows this world's profile, your price and your own progress. "
            "A teammate or an earlier profile can reveal a card. Only your own current unlocks let you buy.",
            f"Prices are experience points: {levels}.",
            line(chat, {"text": " shows your balance.", "color": "gray"}),
        ]
        output["quests"].append({"id": q_id, "x": 0.0, "y": y, "icon": {"id": offers[0]["item"], "count": 1},
                                 "shape": "square", "optional": True, "disable_toast": True,
                                 "tasks": [{"id": ident("task/" + key + "/open"), "type": "advancement", "advancement": SHOP_FACT}]})
        for i, o in enumerate(offers):
            need(o["id"] not in ids, f"shop: duplicate offer {o['id']}")
            ids.add(o["id"])
            okey = "supply_shelf.offer." + o["id"]
            o_id = ident("quest/" + okey)
            what = f"{o['count']} × {o['name']}"
            buy = "/coppermine shop buy " + o["id"]
            terms = prices.get(o["id"])
            price = "Mode prices below" if terms else f"{o['cost']} XP"
            hint = "Check this profile’s price below" if terms else f"Spend {o['cost']} XP"
            four = "Stops early if you run short" if terms else f"{4 * o['cost']} XP"
            text = [line({"text": f"[Buy {what}]", "color": "aqua", "underlined": True,
                          "clickEvent": {"action": "run_command", "value": buy},
                          "hoverEvent": {"action": "show_text", "contents": hint}},
                         {"text": "   ", "underlined": False},
                         {"text": "[×4]", "color": "aqua", "underlined": True,
                          "clickEvent": {"action": "run_command", "value": buy + " 4"},
                          "hoverEvent": {"action": "show_text", "contents": f"Buy {4 * o['count']} × {o['name']} · {four}"}},
                         {"text": "   ", "underlined": False},
                         {"text": "[Stack]", "color": "aqua", "underlined": True,
                          "clickEvent": {"action": "run_command", "value": buy + " stack"},
                          "hoverEvent": {"action": "show_text", "contents": "Buy up to a full stack. Stops early if you run short."}})]
            if terms:
                for mode, (cost, units) in terms.items():
                    label = f"{cost} XP" if cost else "Factory only"
                    if units:
                        label += f" · produce {units} in this mode first"
                    text.append(f"{mode.title()} · {label}")
            if o.get("requirement"):
                text.append(f"{o['requirement']}.")
            text.append(line(chat, {"text": " for your balance and unlocks.", "color": "gray"}))
            lang[f"quest.{o_id}.title"] = what
            lang[f"quest.{o_id}.quest_subtitle"] = price
            lang[f"quest.{o_id}.quest_desc"] = text
            entry = {"id": o_id, "x": 1.5 + i % SHELF_COLUMNS, "y": y + i // SHELF_COLUMNS,
                     "icon": {"id": o["item"], "count": o["count"]}, "optional": True, "disable_toast": True,
                     "tasks": [{"id": ident("task/" + okey + "/stock"), "type": "advancement",
                                "advancement": stock_fact(o) if o.get("unlock") else SHOP_FACT}]}
            if o.get("unlock"):
                entry["invisible"] = True
            output["quests"].append(entry)
        y += (len(offers) - 1) // SHELF_COLUMNS + 2.5
    return output


def equipment_reference(key, data):
    """Generate the default reference tables from the same inputs the game and JEI read."""
    if key not in {"toolmaking.omni_reference", "toolmaking.armor_reference", "toolmaking.flintlock_reference"}:
        return []
    gear = key.split(".")[1].removesuffix("_reference")
    maps = data / "coppermine/data_maps/item"
    materials = load(maps / "omni_material.json")["values"]
    lines = ["Use Project Table → Equipment. Shift-click the result or Apply for all affordable upgrades. "
             "Blocks pay their item value and return change. Each metal starts at 1, 2, 2 and 3 items per unit. "
             "Each repeat gives 80% of the previous bonus. Hold Shift on an ingredient for its source and effects."]
    cores = []
    for metal in materials.values():
        core = metal.get("core")
        if not core or not core["units"]:
            continue
        name = metal["material"]
        units = core["units"]
        total = sum(1 + (n + 1) // 2 for n in range(units))
        rank = core["mining_level"]
        if gear == "armor":
            rank = 2 * core["tier"]
        elif gear == "flintlock":
            rank = {"iron": 2, "bronze": 3}.get(name, rank)
        cores.append((rank, f"{name.title()} • {units} units for {total} items • "
                           f"{'Mining' if gear == 'omni' else 'Rank'} {rank}"))
    lines.append("Core requirements with the Toolmaking Module")
    lines.extend(text for _, text in sorted(cores))
    if gear != "armor":
        lines.append("Cost per treatment level")
        for item, entry in load(maps / "omni_treatment.json")["values"].items():
            treatment = entry["treatment"]
            if gear == "flintlock" and treatment not in {"haste", "reinforced", "honed"}:
                continue
            ingredient = item.split(":")[1].replace("_", " ")
            lines.append(f"{treatment.replace('_', ' ').title()} • {entry.get('count', 1)} × {ingredient}")
    return lines


def for_profile(entry, overrides, profile, owner):
    """entry as one profile sees it: its own fields, then that profile's overrides, if any."""
    table = entry.get("profiles", {})
    need(isinstance(table, dict) and set(table) <= set(PROFILES),
         f"{owner}: unknown profiles {sorted(set(table) - set(PROFILES)) if isinstance(table, dict) else table}")
    for name, change in table.items():
        need(isinstance(change, dict) and change, f"{owner}: empty {name} override")
        need(set(change) <= overrides, f"{owner}: {name} cannot override {sorted(set(change) - overrides)}")
    result = {k: v for k, v in entry.items() if k != "profiles"}
    change = copy.deepcopy(table.get(profile, {}))
    if "glance" in change:
        # A profile rewords its glance; the lesson it teaches is the same everywhere.
        need("lesson" not in change["glance"], f"{owner}: {profile} cannot change the lesson a card teaches")
        change["glance"] = {**entry.get("glance", {}), **change["glance"]}
    result.update(change)
    return result


def check_rewards(rewards):
    """Per-profile reward changes keep the token, so its claim key, and change only how much or what it is called."""
    for token, definition in rewards.items():
        for profile in PROFILES:
            resolved = for_profile(definition, REWARD_OVERRIDES, profile, f"reward {token}")
            need(type(resolved["count"]) is int and resolved["count"] >= 1, f"reward {token}: {profile} count must be positive")
            need(isinstance(resolved["title"], str) and resolved["title"].strip(), f"reward {token}: {profile} needs a title")


MESHES = ("fiber", "iron", "copper", "brass", "gold", "diamond", "netherite")
MESH_FEEDS = (("minecraft:gravel", "Gravel"), ("minecraft:sand", "Sand"), ("minecraft:cobblestone", "Cobblestone"))
ITEM_NAMES = ROOT / "coppermine/src/main/resources/assets/coppermine/lang/en_us.json"
BUILDER = ROOT / "coppermine/src/main/java/dev/zythis/coppermine/BuilderSkill.java"
# Tiers a machine's upgraded versions are named after; a glance folds them into one entry.
TIERS = ("Advanced", "Reinforced", "Industrial", "Concentrated", "Radiant", "Master")


def item_name(item, names):
    """An item's English name: Coppermine's own from its lang file, any other from its ID."""
    ns, path = item.split(":", 1)
    return names.get(f"item.{ns}.{path}") or names.get(f"block.{ns}.{path}") or path.replace("_", " ").title()


def mesh_reference(key, data):
    """Generated lines for a mesh progression card (#430, #432), read from the recipes the game and JEI load: the upgrade
    craft, and what each feed's roll adds to the tier below. Mesh recipes are the same in every industrial profile."""
    chapter, _, card = key.partition(".")
    tier = card.removesuffix("_mesh")
    if chapter != "quarryworks" or not card.endswith("_mesh") or tier not in MESHES:
        return []
    names = load(ITEM_NAMES) if ITEM_NAMES.is_file() else {}
    recipes = data / "coppermine/recipe"
    lines = []
    i = MESHES.index(tier)
    if i:
        recipe = load(recipes / f"{tier}_mesh.json")
        counts = Counter(ch for row in recipe["pattern"] for ch in row if ch != " ")
        parts = []
        for symbol, n in sorted(counts.items(), key=lambda kv: (not kv[1] == 1, kv[0])):
            ingredient = recipe["key"][symbol]
            if "tag" in ingredient:
                need(ingredient["tag"].startswith("c:plates/"), f"{key}: unexpected mesh ingredient {ingredient}")
                name = ingredient["tag"].removeprefix("c:plates/").replace("_", " ").title() + " Sheet"
            else:
                name = item_name(ingredient["item"], names)
            parts.append(name if n == 1 else f"{n} × {name}")
        lines.append(f"Upgrade at a crafting table: {' + '.join(parts)}. The recipe is the same in every profile.")

    def roll(mesh, feed):
        suffix = "" if feed == "minecraft:gravel" else "_from_" + feed.split(":")[1]
        recipe = load(recipes / "sifting" / f"{mesh}_mesh{suffix}.json")
        need(recipe["input"] == feed and recipe["mesh"] == f"coppermine:{mesh}_mesh", f"{key}: mismatched sifting recipe")
        return Counter((r["item"], r.get("count", 1), r.get("chance_percent", 100)) for r in recipe["results"])

    def says(results):
        results = sorted(results, key=lambda r: (r[2] < 100, r[0]))
        sure = {item for item, _, chance in results if chance == 100}
        return "; ".join((f"{chance}% " if chance < 100 else "") + ("another " if chance < 100 and item in sure else "")
                         + (f"{count} × " if count > 1 else "") + item_name(item, names) for (item, count, chance) in results)
    by_feed = {}
    for feed, label in MESH_FEEDS:
        gained = roll(tier, feed) - (roll(MESHES[i - 1], feed) if i else Counter())
        by_feed.setdefault(says(gained.elements()) or "nothing new", []).append(label)
    lines.append("Each roll gives:" if not i else f"Each roll keeps everything the {MESHES[i - 1].title()} Mesh gives and adds:")
    for result, feeds in by_feed.items():
        where = " and ".join([feeds[0]] + [f.lower() for f in feeds[1:]]) if len(feeds) < 3 else "Gravel, sand and cobblestone"
        lines.append(f"{where}: {result}.")
    lines.append("By hand over flowing water, one roll spends four blocks of the feed. The Quarry Refinery on Full line and "
                 "the Advanced Refinery on Gravel crush roll the gravel recipe once per cobblestone charge.")
    return lines


def ingredient(entry):
    """One recipe key as a comparable label: an item ID, '#tag', or alternatives joined by '|'."""
    if isinstance(entry, list):
        return "|".join(sorted(ingredient(e) for e in entry))
    return entry["item"] if "item" in entry else "#" + entry["tag"]


def ingredient_name(label, names):
    if "|" in label:
        return " or ".join(ingredient_name(part, names) for part in label.split("|"))
    if label.startswith("#"):
        return "any " + label.split(":", 1)[-1].replace("/", " ").replace("_", " ")
    return item_name(label, names)


def plans(data, profile):
    """The Project Table plans a profile loads: plan file stem → (result, ingredient counts, required lessons).
    A profile's pack replaces a plan of the same name, as IndustrialRecipePack does in game."""
    base = data / "coppermine/recipe/integration"
    over = data / f"coppermine/industrial_profiles/{profile}/coppermine/integration"
    stems = {p.stem for p in base.glob("*.json")} | ({p.stem for p in over.glob("*.json")} if profile != "normal" else set())
    found = {}
    for stem in sorted(stems):
        path = over / f"{stem}.json" if profile != "normal" and (over / f"{stem}.json").is_file() else base / f"{stem}.json"
        recipe = load(path)
        if recipe.get("type") != "coppermine:integration":
            continue
        shape = recipe["assembly"]
        cells = Counter(ch for row in shape["pattern"] for ch in row if ch != " ")
        parts = Counter()
        for symbol, n in cells.items():
            parts[ingredient(shape["key"][symbol])] += n
        found[stem] = (shape["result"]["id"], parts, tuple(recipe["requires"]))
    return found


NBSP = "\u00a0"


def amounts(counter, names):
    """Counted parts by name: 2 × Chest, Furnace."""
    named = sorted((ingredient_name(label, names), n) for label, n in counter.items())
    # No-break spaces keep a quantity on the same line as its item (#434); Minecraft wraps only at plain spaces.
    return ", ".join(f"{n} × {name}".replace(" ", NBSP) if n > 1 else name for name, n in named)


def plan_names(results, names):
    """Plan results in plan order, with the tiers of one machine folded together: Compound Gearbox (2×, 4×, 8×), or
    Battery (Reinforced, Industrial, Master)."""
    tiers = {}
    shown = [item_name(result, names) for result in dict.fromkeys(results)]
    split = {name: name.split(" ", 1) for name in shown if name.split(" ", 1)[0] in TIERS}
    machines = Counter([base for _, base in split.values()] + shown)
    for name in shown:
        if name in split and machines[split[name][1]] > 1:
            tier, base = split[name]
        else:
            base, _, tier = name.partition(" (")
        tiers.setdefault(base, []).append(tier.removesuffix(")"))
    def order(tier):
        if tier in TIERS:
            return [TIERS.index(tier)]
        return [int(t) if t.isdigit() else t for t in re.split(r"(\d+)", tier)]
    folded = []
    for base, labels in tiers.items():
        plain, labels = "" in labels, [label for label in labels if label]
        folded.append(f"{base} ({'also ' if plain and labels else ''}{', '.join(sorted(labels, key=order))})" if labels else base)
    return folded


def glance_line(label, text, color):
    """A description line FTB Quests reads as a JSON text component: a coloured label, then plain text."""
    return json.dumps({"text": "", "extra": [{"text": label, "color": color, "bold": True}, {"text": text}]},
                      ensure_ascii=False)


def builder_marks(source=BUILDER):
    """The builder marks each achievement pays once per player, read from the game's own milestone table."""
    table = {f"coppermine:{path}": int(n) for path, n in
             re.findall(r'Map\.entry\("([a-z_/]+)",(\d+)\)', source.read_text(encoding="utf-8"))}
    need(table, "BuilderSkill lists no milestones; update builder_marks to match it")
    return table


def milestone_gain(fact, data):
    """What earning this achievement pays by itself, as BuilderSkill.creditMilestone does, or None."""
    marks = builder_marks().get(fact)
    if not marks:
        return None
    path = data / "coppermine/advancement" / f"{fact.split(':', 1)[1]}.json"
    own = load(path).get("rewards", {}).get("experience", 0) if path.is_file() else 0
    return f"{marks} builder marks, {own or (16 if marks >= 18 else 10)} XP and an engineering dividend, once per player."


def glance(key, q, payouts, data, profile, earlier=frozenset()):
    """At-a-glance lines (#434) placed above the card's story: what to do, what this profile's card pays, what a build
    still needs, what it opens and why it matters, all resolved from the same profile data as the payout. earlier holds
    the achievements of the card's prerequisites, whose automatic gains those cards already show."""
    g = q.get("glance")
    if not g:
        return []
    names = load(ITEM_NAMES) if ITEM_NAMES.is_file() else {}
    lines = []
    if todo := [t["title"] for t in q["tasks"] if "title" in t]:
        lines.append(glance_line("Do: ", "; ".join(todo) + ".", "aqua"))
    if payouts:
        scopes = {d["team"] for d in payouts}
        scope = "once per team" if scopes == {True} else "once per player" if scopes == {False} else "as marked on each"
        lines.append(glance_line(f"Rewards ({scope}): ", amounts(Counter({d["item"]: d["count"] for d in payouts}), names) + ".",
                                 "gold"))
    book = plans(data, profile)
    if stem := g.get("builds"):
        need(stem in book, f"{key}: builds {stem}, but {profile} has no such Project Table plan")
        result, parts, _ = book[stem]
        have = Counter()
        for d in payouts:
            have[d["item"]] += d["count"]
        covered, missing, spare = parts & have, parts - have, have - parts
        what = item_name(result, names)
        lines.append(glance_line(f"Covers for this {what}: ", (amounts(covered, names) or "none of its parts") + ".", "green"))
        if missing:
            lines.append(glance_line("Still to supply: ", amounts(missing, names) + ". JEI shows how each is made.", "red"))
        if spare:
            lines.append(glance_line("Not used by this recipe: ", amounts(spare, names) + ".", "gray"))
    if lesson := g.get("lesson"):
        only = plan_names([r for r, _, req in book.values() if req == (lesson,)], names)
        shared = plan_names([r for r, _, req in book.values() if lesson in req and len(req) > 1], names)
        need(only or shared, f"{key}: no {profile} plan requires the {lesson} lesson")
        if only:
            lines.append(glance_line("Opens for you: ", ", ".join(only) + " at the Project Table.", "light_purple"))
        if shared:
            lines.append(glance_line("Counts toward: ", ", ".join(shared) + (", which need" if len(shared) > 1 else ", which needs")
                                     + " other lessons as well.", "light_purple"))
    own = [t["value"] for t in q["tasks"] if t["type"] == "advancement" and t["value"] not in earlier]
    if gains := [gain for fact in own if (gain := milestone_gain(fact, data))] + g.get("gains", []):
        lines.append(glance_line("Earned by doing it: ", " ".join(gains), "yellow"))
    if g.get("info"):
        lines.append(glance_line("Guidance only: ", "nothing to earn here. Tick the card when you've read it.", "gray"))
    if benefit := g.get("benefit"):
        lines.append(glance_line("Why: ", benefit, "dark_aqua"))
    # Two empty lines set the summary apart from the story, whose own paragraphs follow one another directly.
    return lines + ["", ""]


def glance_index(chapters):
    """Stable keys for the live panel: each card's lesson, and what a compound task still needs (#905). FTB supplies all
    profile-dependent text, counts and reward state."""
    def card(q):
        needs = [{"title": n["title"], "advancement": n.get("advancement", t["value"]), "criteria": n.get("criteria", [])}
                 for t in q["tasks"] for n in t.get("needs", [])]
        return {k: v for k, v in (("lesson", q["glance"].get("lesson")), ("needs", needs)) if v}
    return dump({stable_id("quest/" + c["id"] + "." + q["id"]): card(q)
                 for c in chapters for q in c["quests"] if q.get("glance")})


def lesson_fixture(chapters):
    """Which card teaches which Project Table lesson, for the GameTest that checks it against the game's own table."""
    cards = {}
    for chapter in chapters:
        for q in chapter["quests"]:
            if lesson := q.get("glance", {}).get("lesson"):
                cards[chapter["id"] + "." + q["id"]] = lesson
    return (json.dumps(cards, indent=2, sort_keys=True) + "\n").encode()


def compile_book(chapters, data=RES, schema=None, packs=(), shop=None, profile="normal"):
    """The FTB bundle one industrial profile loads: shared cards with that profile's text and reward overrides."""
    need(profile in PROFILES, f"Unknown profile {profile}")
    schema = schema or load(SCHEMA)
    rewards = load(REWARDS)
    check_rewards(rewards)
    need(chapters, "No approved chapter files")
    for i, chapter in enumerate(chapters):
        validate(chapter, schema, schema, f"chapter[{i}]")
    chapters = sorted(chapters, key=lambda c: (c["order"], c["id"]))
    by_id, chapter_ids, used = {}, set(), {}

    def ident(key):
        result = stable_id(key)
        need(result not in used or used[result] == key, f"Stable ID collision: {key}")
        used[result] = key
        return result

    for chapter in chapters:
        cid = chapter["id"]
        need(cid not in chapter_ids, f"Duplicate chapter {cid}")
        chapter_ids.add(cid)
        slots = set()
        for q in chapter["quests"]:
            k = cid + "." + q["id"]
            need(k not in by_id, f"Duplicate quest {k}")
            need((q["x"], q["y"]) not in slots, f"Overlapping quest icons at {k}")
            slots.add((q["x"], q["y"]))
            by_id[k] = q
    fact_cache = {}

    def get_facts(k, path=()):
        need(k in by_id, f"Unknown quest link {k} from {' -> '.join(path)}")
        need(k not in path, f"Dependency cycle {' -> '.join(path + (k,))}")
        if k in fact_cache:
            return fact_cache[k]
        q = by_id[k]
        ancestors = set()
        for dep in q.get("requires", []):
            ancestors.update(get_facts(dep, path + (k,)))
        own = {t["value"] for t in q["tasks"] if t["type"] == "advancement"}
        for task in q["tasks"]:
            if task["type"] == "advancement":
                check_needs(data, packs, task, k)
        fact_cache[k] = ancestors | own
        missing = set(q.get("facts", [])) - fact_cache[k]
        need(not missing, f"{k}: callback has no advancement evidence for {sorted(missing)}")
        return fact_cache[k]

    lang, files, journal, issued = {}, {}, [], set()
    for k in by_id:
        get_facts(k)
    for chapter in chapters:
        cid = chapter["id"]
        c_id = ident("chapter/" + cid)
        output = {"id": c_id, "filename": cid, "order_index": chapter["order"],
                  "icon": {"id": chapter["icon"], "count": 1}, "quests": []}
        lang[f"chapter.{c_id}.title"] = chapter["title"]
        lang[f"chapter.{c_id}.chapter_subtitle"] = [chapter["description"]]
        for q in sorted(chapter["quests"], key=lambda q: (q["y"], q["x"], q["id"])):
            k = cid + "." + q["id"]
            q = for_profile(q, QUEST_OVERRIDES, profile, k)
            q_id = ident("quest/" + k)
            entry = {"id": q_id, "x": q["x"], "y": q["y"], "icon": {"id": q["icon"], "count": 1}}
            if deps := q.get("requires"):
                entry["dependencies"] = [ident("quest/" + dep) for dep in deps]
                entry["hide_until_deps_complete"] = True
                entry["hide_details_until_startable"] = True
            if q.get("optional"):
                entry["optional"] = True
            if q.get("hidden"):
                need(q.get("optional") and all(t["type"] == "advancement" for t in q["tasks"]),
                     f"{k}: hidden discoveries must be optional and use only advancement tasks")
                entry["invisible"] = True
            lang[f"quest.{q_id}.title"] = q["title"]
            if "subtitle" in q:
                lang[f"quest.{q_id}.quest_subtitle"] = q["subtitle"]
            earlier = frozenset().union(*(fact_cache[dep] for dep in q.get("requires", [])))
            payouts = [for_profile(rewards[t], REWARD_OVERRIDES, profile, f"reward {t}") for t in q.get("rewards", []) if t in rewards]
            lang[f"quest.{q_id}.quest_desc"] = glance(k, q, payouts, data, profile, earlier) + q["text"] + equipment_reference(k, data) + mesh_reference(k, data) + [
                f"Hint {i}. {hint}" for i, hint in enumerate(q.get("hints", []), 1)]
            for token in q.get("rewards", []):
                need(token in rewards, f"{k}: unknown named reward {token}")
                definition = for_profile(rewards[token], REWARD_OVERRIDES, profile, f"reward {token}")
                if milestone := definition.get("requiresAdvancement"):
                    own = {t["value"] for t in q["tasks"] if t["type"] == "advancement"}
                    need(milestone in own, f"{k}: reward {token} belongs on the direct {milestone} milestone")
                    need(token not in issued, f"{k}: duplicate milestone reward {token}")
                    issued.add(token)
                r_id = ident("reward/" + k + "/" + token)
                stack = {"id": definition["item"], "count": 1}
                if name := definition.get("customName"):
                    # 1.21.1 stores the custom_name component as a serialized JSON text component inside SNBT.
                    stack["components"] = {"minecraft:custom_name": json.dumps({"text": name, "italic": False}, ensure_ascii=False)}
                entry.setdefault("rewards", []).append({
                    "id": r_id, "type": "item", "item": stack,
                    "count": definition["count"], "team_reward": definition["team"],
                })
                lang[f"reward.{r_id}.title"] = definition["title"]
            entry["tasks"] = []
            seen = set()
            for task in q["tasks"]:
                kind = task["type"]
                # Preserve FTB task IDs. Only the hash input uses the original namespace.
                value = task.get("value", "")
                if value.startswith("coppermine:"):
                    value = "mycraft:" + value.removeprefix("coppermine:")
                key = task.get("id", kind + "/" + value)
                need(key not in seen, f"{k}: duplicate task key {key}, supply a unique task id")
                seen.add(key)
                t_id = ident("task/" + k + "/" + key)
                t = {"id": t_id, "type": kind}
                if kind == "item":
                    t["item"] = {"id": task["value"], "count": 1}
                    if task.get("count", 1) != 1:
                        t["count"] = task["count"]
                elif kind == "advancement":
                    t["advancement"] = task["value"]
                if "title" in task:
                    lang[f"task.{t_id}.title"] = task["title"]
                entry["tasks"].append(t)
            output["quests"].append(entry)
        files[f"chapters/{cid}.snbt"] = dump(output)
        # Within an age the native book reads in the author's narrative order, independent of map layout.
        for q in chapter["quests"]:
            if "journal" in q:
                journal.append({"id": cid + "." + q["id"], "requires": sorted(q.get("facts", [])),
                                "title": q["title"], "text": q["journal"]})
    shop_file = data / "coppermine/copperline/shop.json"
    if shop is None and shop_file.is_file():
        shop = load(shop_file)
    if shop is not None:
        need(SHOP_ORDER > max(c["order"] for c in chapters), "The supply shelf must stay the last chapter")
        advancement_exists(data, packs, SHOP_FACT, "supply_shelf")
        files["chapters/supply_shelf.snbt"] = dump(shelf_chapter(shop, ident, lang))
    files["lang/en_us.snbt"] = dump({k: ftb_text(v) for k, v in lang.items()})
    files["data.snbt"] = dump({"version": 13, "fallback_locale": "en_us", "progression_mode": "linear",
                                "default_consume_items": False, "drop_loot_crates": False,
                                "default_autoclaim_rewards": "disabled", "detection_delay": 20})
    return files, journal


def identities(files):
    """Each card's ID with its prerequisites and task IDs, and its reward IDs, as one bundle's chapter files define them."""
    cards, rewards = {}, {}
    for name, content in files.items():
        if name.startswith("chapters/"):
            for q in json.loads(content)["quests"]:
                cards[q["id"]] = (name, q.get("dependencies", []), [t["id"] for t in q["tasks"]])
                rewards[q["id"]] = {r["id"] for r in q.get("rewards", [])}
    return cards, rewards


def compile_bundles(chapters, data=RES, packs=()):
    """Every profile's bundle, checked to share one book: the same cards, tasks and prerequisites, and the same native
    journal. A profile may change a card's text, its reward amounts and which rewards it has, never which card it is.
    """
    bundles = {profile: compile_book(chapters, data, packs=packs, profile=profile) for profile in PROFILES}
    cards, _ = identities(bundles["normal"][0])
    for profile, (files, journal) in bundles.items():
        need(journal == bundles["normal"][1], f"{profile}: the native journal must not depend on the profile")
        need(set(files) == set(bundles["normal"][0]), f"{profile}: bundle files differ from Normal")
        need(identities(files)[0] == cards, f"{profile}: cards, tasks or prerequisites differ from Normal")
    return bundles


def reward_inventory(chapters, bundles):
    """The generated card and reward inventory (#432): every authored card with what each profile's bundle pays for it."""
    def payouts(files):
        lang = json.loads(files["lang/en_us.snbt"])
        out = {}
        for name, content in files.items():
            if name.startswith("chapters/"):
                for q in json.loads(content)["quests"]:
                    out[q["id"]] = [(lang[f"reward.{r['id']}.title"], r["count"], r["item"]["id"], r["team_reward"])
                                    for r in q.get("rewards", [])]
        return out
    paid = {profile: payouts(files) for profile, (files, _) in bundles.items()}
    rows = ["# Quest rewards by profile", "",
            "Generated by `scripts/quests.py build` from `coppermine/content/chapters` and `coppermine/schema/rewards.json`. "
            "Do not edit by hand.", "",
            "Each world loads the quest bundle built for its industrial profile (#432). A reward is claimed from its card once the "
            "card is complete; nothing is claimed automatically. Item rewards go to an equipped Work Belt first, then the "
            "inventory. A team reward is claimed once per team, a personal one once per player. Skill experience, mastery, "
            "recipes, plans and shop unlocks come from the game's own milestones, not from these cards.", "",
            "Two Easy surpluses are intentional (#432): the second-kiln parts include a chest and two hoppers that Easy's "
            "smaller Integrated Kiln doesn't use, and the roll trial's gearbox is spare because Easy's Paired Roll Crusher "
            "needs none. Every other profile's kiln card pays exactly its own recipe.", ""]
    quiet = []
    for chapter in sorted(chapters, key=lambda c: (c["order"], c["id"])):
        table = []
        for q in sorted(chapter["quests"], key=lambda q: (q["y"], q["x"], q["id"])):
            key = chapter["id"] + "." + q["id"]
            ident = stable_id("quest/" + key)
            per = {profile: paid[profile].get(ident, []) for profile in PROFILES}
            if not any(per.values()):
                quiet.append(f"{chapter['title']}: {q['title']}")
                continue
            requires = ", ".join(f"`{r}`" for r in q.get("requires", [])) or "—"
            def cell(rewards):
                return "<br>".join(f"{count} × `{item}`" for _, count, item, _ in rewards) or "nothing"
            same = all(per[p] == per["normal"] for p in PROFILES)
            amounts = [cell(per["normal"])] * 4 if same else [cell(per[p]) for p in PROFILES]
            scope = {"team" if team else "personal" for rewards in per.values() for *_, team in rewards}
            titles = "<br>".join(dict.fromkeys(title for rewards in per.values() for title, *_ in rewards))
            table.append(f"| {q['title']} | `{key}` | {requires} | {titles} | " + " | ".join(amounts)
                         + f" | {' and '.join(sorted(scope))} |")
        if table:
            rows += [f"## {chapter['title']}", "",
                     "| Card | ID | Requires | Reward | Easy | Normal | Expert | Extreme | Claimed |",
                     "| --- | --- | --- | --- | --- | --- | --- | --- | --- |", *table, ""]
    rows += ["## Cards with no claimable reward", "",
             f"These {len(quiet)} cards guide or record progress. Some activities pay the player directly. "
             "For example, Ada sends four copper nuggets on the player's first personal Foldstone find.", ""]
    rows += [f"- {name}" for name in quiet]
    return ("\n".join(rows) + "\n").encode()


def approved(directory):
    return [load(p) for p in sorted(directory.glob("*.json"))]


def review_draft(chapters, draft, data=RES, packs=()):
    need(set(draft) == {"status", "author", "chapter", "quest"} and draft["status"] == "draft",
         "Expected an unpublished draft with status, author, chapter and quest")
    need(isinstance(draft["author"], str) and draft["author"].strip(), "Draft author is required")
    proposed = copy.deepcopy(chapters)
    chapter = next((c for c in proposed if c["id"] == draft["chapter"]), None)
    need(chapter is not None, f"Unknown draft destination {draft['chapter']}")
    chapter["quests"].append(draft["quest"])
    compile_bundles(proposed, data, packs=packs)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--chapters", type=Path, default=CHAPTERS)
    parser.add_argument("--resources", type=Path, default=RES, help="Source data root for pack advancements")
    parser.add_argument("--advancement-pack", type=Path, action="append", default=[],
                        help="An additional datapack ZIP or mod/game jar supplying external advancement definitions")
    parser.add_argument("--out", type=Path, default=QUESTS, help="FTB quest config directory")
    parser.add_argument("--journal", type=Path, default=JOURNAL, help="Native journal resource output")
    sub = parser.add_subparsers(dest="command", required=True)
    for name in ("build", "check", "preview"):
        sub.add_parser(name)
    sub.add_parser("review-draft").add_argument("file", type=Path)
    sub.add_parser("export").add_argument("file", type=Path, help="Quest overrides ZIP for a pack author")
    args = parser.parse_args()
    chapters = approved(args.chapters)
    if args.command == "review-draft":
        review_draft(chapters, load(args.file), args.resources, args.advancement_pack)
        print("Draft passes authoring checks. No content published and no game state changed.")
        return
    pricing_file = args.resources / "coppermine/copperline/shop_pricing.json"
    if pricing_file.is_file():
        import shop_pricing
        try:
            shop_pricing.Pricing(load(args.resources / "coppermine/copperline/shop.json"),
                                 load(pricing_file), args.resources).audit()
        except shop_pricing.Invalid as error:
            raise Invalid(f"Shop recipe pricing: {error}") from error
    bundles = compile_bundles(chapters, args.resources, packs=args.advancement_pack)
    journal = bundles["normal"][1]
    if args.command == "preview":
        for page in journal:
            print(f"## {page['title']} [{', '.join(page['requires']) or 'welcome'}]\n{page['text']}\n")
        return
    if args.command == "export":
        args.file.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(args.file, "w") as archive:
            for profile, (files, _) in bundles.items():
                folder = bundle_dir(Path("config/ftbquests/quests"), profile).as_posix()
                for path, content in sorted(files.items()):
                    archive.writestr(zipfile.ZipInfo(folder + "/" + path), content, compress_type=zipfile.ZIP_DEFLATED)
            archive.writestr(zipfile.ZipInfo("data/coppermine/copperline/journal.json"), dump(journal),
                             compress_type=zipfile.ZIP_DEFLATED)
            archive.writestr(zipfile.ZipInfo("data/coppermine/copperline/glances.json"), glance_index(chapters),
                             compress_type=zipfile.ZIP_DEFLATED)
        print(f"Compiled author resources into {args.file}")
        return
    outputs = {bundle_dir(args.out, profile) / rel: data
               for profile, (files, _) in bundles.items() for rel, data in files.items()}
    outputs[args.journal] = dump(journal)
    outputs[args.journal.with_name("glances.json")] = glance_index(chapters)
    outputs[INVENTORY] = reward_inventory(chapters, bundles)
    outputs[LESSONS] = lesson_fixture(chapters)
    shop_file = args.resources / "coppermine/copperline/shop.json"
    stock_dir = args.resources / "coppermine/advancement/shop/offer"
    discovery_dir = args.resources / "coppermine/advancement/shop/discovered"
    if shop_file.is_file():
        outputs.update({args.resources / rel: data for rel, data in shop_advancements(load(shop_file)).items()})
    stale = {p for directory in (stock_dir, discovery_dir) if directory.is_dir()
             for p in directory.rglob("*.json") if p not in outputs}
    need(not stale, f"Shop advancements for offers no longer locked or listed (remove them): {stale}")
    # Prevent deleted source chapters from silently shipping stale quests.
    extra = {p for profile in PROFILES for p in bundle_dir(args.out, profile).rglob("*.snbt") if p not in outputs}
    need(not extra, f"Unexpected generated files (compare and remove obsolete files): {extra}")
    for path, content in outputs.items():
        if args.command == "check":
            need(path.is_file() and path.read_bytes().replace(b"\r\n", b"\n") == content,
                 f"Generated output stale: {path}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            if not path.is_file() or path.read_bytes() != content:
                path.write_bytes(content)
    print(f"{len(chapters)} chapters in {len(bundles)} profile bundles, {len(journal)} native journal entries, "
          f"{len(outputs)} generated files.")


if __name__ == "__main__":
    try:
        main()
    except (Invalid, ValueError, OSError) as error:
        raise SystemExit(str(error)) from error
