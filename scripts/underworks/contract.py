"""Small, closed authoring language shared by the offline and API lanes."""
import json
from collections import deque

from jsonschema import Draft202012Validator

CELLS = {f"{col}{row}": (x, row-1) for row in range(1, 4) for x, col in enumerate("ABCDE")}
MOBS = {
    "runner": "coppermine:rivet_goblin", "cutter": "coppermine:rivet_axeman",
    "sentry": "coppermine:ratchet_marksman", "warden": "coppermine:slag_warden",
    "ember": "minecraft:blaze", "husk": "minecraft:husk",
}
# A cell at column E, row 2 is the prize room. Only the compiler may cut its gate.
FLOOR = [c for c in CELLS if c not in {"A1", "E2"}]
POSTS = [c for c in FLOOR if c != "A2"]


def obj(**fields):
    return dict(type="object", properties=fields, required=list(fields), additionalProperties=False)


def many(item, low, high):
    return dict(type="array", items=item, minItems=low, maxItems=high)


def choice(values):
    return dict(type="string", enum=list(values))


def line(n):
    return dict(type="string", minLength=1, maxLength=n, pattern="^[ -~]+$")


SCHEMA = obj(
    version=dict(type="integer", enum=[1]), status=choice(["candidate"]),
    slug=dict(type="string", pattern="^[a-z][a-z0-9_]{2,30}$"), title=line(38),
    hook=line(220), palette=choice(["verdigris", "ember", "ivory"]),
    bays=many(obj(cell=choice(FLOOR), name=line(26), roof=choice(["low", "vault", "lantern"]),
                  feature=choice(["clear", "bell", "pool", "stacks", "forge", "columns"])), 6, 12),
    links=many(dict(type="string", pattern="^[A-E][1-3]-[A-E][1-3]$"), 6, 19),
    puzzle=obj(rule=choice(["sequence", "all", "quiet_last"]),
               controls=many(obj(cell=choice(POSTS), label=line(10)), 2, 3),
               inscription=many(line(15), 2, 4)),
    waves=many(obj(warning=dict(type="integer", minimum=40, maximum=160),
                   cast=many(obj(post=choice(POSTS), role=choice(MOBS), name=line(32)), 1, 4)), 2, 3),
)
VALIDATOR = Draft202012Validator(SCHEMA)
INSTRUCTIONS = """Design ONE original Copperline Underworks dungeon hall for human rehearsal.
Return just the candidate JSON. Use printable ASCII. Never give commands or code.
Place bays on a 5-column (A..E west to east) by 3-row (1..3 north to south) grid.
Use 6 to 12 bays, leaving purposeful cutouts in the silhouette. A2 is the west foyer,
feature clear. D2 is the final approach. Never declare E2 or a link to it: the builder
adds the locked treasury there and joins D2 to it. Do not use A1 (adjacent shelter).
Connect all declared bays by explicit undirected links e.g. A2-B2. Each link moves
one column OR row by one. Touching does not connect. Include a loop so the player can
flank or retreat. Use at least two roof heights and two different non-clear features.
A low roof narrows focus, a vault opens sightlines, a lantern tower marks a goal.
Columns and stacks give cover. Pools and forges are contained. A bell hangs overhead.
The hook explains why this place existed, what went wrong, and what remains to discover.
Keep names, props, positions, clues and antagonists tied to that mystery.
Put each labelled floor lever in a DIFFERENT declared bay, never the foyer or treasury.
Keep the ten-character labels distinct. Their list order is the intended solution.
sequence means raise each in order, all means raise all, quiet_last means raise all
except the last. An entrance plaque prints the exact rule and labels automatically.
Write a short evocative second inscription (2-4 lines, each <=15 characters) that
makes sense alongside it. Levers start off. The first wave wakes on entry. The next
wave requires the relays solved and the last guard defeated. Finish all waves to open
the vault. Each actor takes one named bay's center post. Different posts within a wave,
never in A2/E2. Avoid an overwhelming opening. The warden is a heavy final guard.
A runner is a goblin, cutter an axeman, sentry a ranged raider, ember a blaze.
Use unique actor names and wait 40-160 ticks before each wave (20 ticks per second).
Design for a single explorer. The room is a proposal, subject to physical checks."""


def prompt(brief, previous=None):
    if not brief.strip() or len(brief) > 1500:
        raise ValueError("Brief must be 1 to 1500 characters.")
    if previous is None:
        return INSTRUCTIONS + "\nBrief:\n" + brief.strip()
    validate(previous)
    return (INSTRUCTIONS + "\nRevise this previous candidate. Retain its strengths and return the full JSON."
            + "\nPrevious candidate:\n" + json.dumps(previous, separators=(",", ":"))
            + "\nHuman playtest feedback:\n" + brief.strip())


def reachable(graph, start):
    seen = {start}
    queue = deque([start])
    while queue:
        for other in graph[queue.popleft()] - seen:
            seen.add(other)
            queue.append(other)
    return seen


def validate(plan):
    issues = [f"{err.json_path}: {err.message[:180]}" for err in VALIDATOR.iter_errors(plan)]
    if issues:
        raise ValueError("\n".join(issues[:8]))

    # JSON Schema's '$' may also match immediately before a trailing newline.
    def clean(value):
        if isinstance(value, str) and (not value.strip() or not value.isprintable()):
            raise ValueError("Expected a non-empty single line")
        if isinstance(value, (dict, list)):
            for child in value.values() if isinstance(value, dict) else value:
                clean(child)
    clean(plan)

    def require(test, message):
        if not test:
            issues.append(message)

    def unique(values, name):
        values = [v.strip().lower() for v in values]
        require(all(values) and len(set(values)) == len(values), f"Duplicate or empty {name}")

    bays = {b["cell"]: b for b in plan["bays"]}
    require(len(bays) == len(plan["bays"]), "Multiple bays on one cell")
    require("A1" not in bays, "Keep the northwest cutout A1 free")
    require("D2" in bays and bays.get("A2", {}).get("feature") == "clear", "Need clear A2 and an approach D2")
    require(len({b["roof"] for b in bays.values()}) >= 2, "Vary the roofline")
    require(len({b["feature"] for b in bays.values()} - {"clear"}) >= 2, "Choose two different features")
    unique([b["name"] for b in bays.values()], "bay name")
    graph = {c: set() for c in bays}
    for link in plan["links"]:
        a, b = link.split("-")
        if a not in bays or b not in bays:
            issues.append(f"{link}: use only declared bays")
        elif sum(abs(p-q) for p, q in zip(CELLS[a], CELLS[b])) != 1:
            issues.append(f"{link}: only orthogonal neighbours can share an opening")
        elif a in graph[b]:
            issues.append(f"{link}: duplicate opening")
        else:
            graph[a].add(b)
            graph[b].add(a)
    if "A2" in graph:
        missing = sorted(set(bays) - reachable(graph, "A2"))
        require(not missing, f"No open path from A2 to {missing}")
    require(sum(map(len, graph.values())) >= 2*len(bays), "Add a loop for tactical retreat")
    controls = plan["puzzle"]["controls"]
    unique([c["label"] for c in controls], "lever label")
    require(all(c["label"].strip().lower() not in {"seal", "treasury", "__proto__"} for c in controls),
            "Choose a distinct lever label (Seal and Treasury are reserved)")
    unique([c["cell"] for c in controls], "lever bay")
    used = {c["cell"] for c in controls}
    names = []
    for i, wave in enumerate(plan["waves"]):
        unique([a["post"] for a in wave["cast"]], f"post in wave {i+1}")
        for actor in wave["cast"]:
            used.add(actor["post"])
            names.append(actor["name"])
            require(actor["role"] != "warden" or i == len(plan["waves"])-1, "Put wardens in the final wave")
    unique(names, "cast name")
    require(used <= bays.keys(), f"Undeclared control or actor bays: {sorted(used - bays.keys())}")
    if issues:
        raise ValueError("\n".join(issues))
    return graph


def packet(brief, previous=None):
    return prompt(brief, previous) + "\nJSON Schema:\n" + json.dumps(SCHEMA, indent=2) + "\n"
