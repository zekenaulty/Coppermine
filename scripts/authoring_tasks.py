"""Design adapters. A task binds a reviewed context to one compiler, independent of the author."""
import copy
from dataclasses import dataclass
from pathlib import Path
from typing import Callable

from authoring_io import DOCS, ROOT, accepted, load, validate
from underworks.provider import write_json

TASKS = ("room", "pilot", "landmarks", "citadel", "towns", "islands", "astra", "revision")


@dataclass
class Task:
    prompt: str
    schema: dict
    example: dict
    checks: str
    source: str
    compile: Callable[[dict, Path], None]


def room_task(name):
    import dungeon_library as library
    import dungeon_studio as studio
    from underworks import contract
    from underworks.proof import compile_room

    if name is not None:
        if not name.strip():
            raise ValueError("Expected a nonempty published room name")
        entries = library.validate_library(ROOT)
        if name not in {entry["name"] for entry in entries}:
            raise ValueError("Supply an exact reviewed room ID from rooms.json")
        path = ROOT / library.PLANS / (name + ".json")
        example = load(path)
        brief = example["hook"]
    else:
        path = ROOT / "docs/dungeon-studio/last-shift-bellworks.json"
        example = accepted(path)
        brief = studio.read(path.with_name("brief.txt"), 6000)
    compile_room(example)

    def build(plan, out):
        studio.emit(out, plan, compile_room(plan))

    return Task(contract.prompt(brief), contract.SCHEMA, example,
                "Check schema, graph, cast, physical paths, seal and gate before and after victory. "
                "Inspect preview.html and checks.json, then run the isolated native rehearsal before admission.",
                str(path.relative_to(ROOT).as_posix()), build)


def studio_task(kind):
    import village_studio as pilot
    import village_landmarks as landmarks
    import village_citadel as citadel
    import village_towns as towns

    if kind in ("landmarks", "towns"):
        landmarks.mill_parent()
    path = DOCS / (kind + ".json")
    example = accepted(path)
    source = path.relative_to(ROOT).as_posix()
    if kind == "pilot":
        sources = pilot.reviewed_sources()

        def renovate(design, out):
            pilot.build(dict(mode="renovation", sources=sources, buildings=design), out / "compiled")

        return Task(pilot.brief(), pilot.design_schema(), example["buildings"],
                    "Use each feature and furnishing once. The host binds the reviewed source hashes. "
                    "Preserve protected cells, entities, machine access, stairs and landing clearances.",
                    source, renovate)

    if kind == "landmarks":
        return Task(landmarks.BRIEF, landmarks.design_schema(), example,
                    "All four stages must keep the entrance and earlier stops accessible. "
                    "Reserve the mill, hedge maze and dome as directed.",
                    source, lambda design, out: landmarks.build_street(design, out / "compiled"))
    if kind == "citadel":
        return Task(citadel.BRIEF, citadel.design_schema(), example,
                    "Distinct caps, crops and frontages. Check five stages, tower sockets and wall circuits.",
                    source, lambda design, out: citadel.build(design, out / "compiled"))
    return Task(towns.BRIEF, towns.design_schema(), example,
                "All six services per town. Verify all 12 layouts, wall modules and upgrade deltas.",
                source, lambda design, out: towns.build(out / "compiled", design))


def network_example(decision):
    """Expose the original embedded crew as fields without changing any compiled text."""
    for region in decision["designs"].values():
        if "crew" in region:
            continue
        lines = region["growth"].splitlines()
        region["districtStory"] = lines[1]
        region["crew"] = {}
        for i, line in enumerate(lines[-4:]):
            first, last, work = line.split(" ", 2)
            daily, handoff = work.split(". ", 1)
            region["crew"][str(i)] = dict(name=f"{first} {last}", daily=daily + ".", handoff=handoff)
    return decision


def ordered_task(kind, batch):
    import village_astra as queue
    import village_astra_build as estate
    import village_astra_revise as revise

    revision = kind == "revision"
    parent = queue.BASE.parent.parent if revision else None
    plans = DOCS / ("revision-2" if revision else "astra")
    decisions = queue.run(plans, parent)
    prompt, schema = queue.ordered_request(batch, plans, parent)
    example = copy.deepcopy(decisions[batch - 1])
    if batch == 8 and not revision:
        example = network_example(example)
    group, _ = list(queue.batches())[batch - 1]
    source = (plans / f"{batch:02}_{group}.json").relative_to(ROOT).as_posix()

    def build(design, out):
        target = out / "compiled"
        if revision:
            revise.build_candidate(parent, plans, target, batch, design)
        else:
            candidate = copy.deepcopy(decisions)
            candidate[batch - 1] = design
            (target / "copperline").mkdir(parents=True)
            estate.build(candidate, target / "structure/astra", target / "copperline/astra.json", target)

    return Task(prompt, schema, example,
                f"Replace only batch {batch} in the reviewed edition for a full isolated preview. "
                "Preserve every ID, protected workshop, resident, path and handoff. Verify the compiled "
                "lots, tower roles, district assignments and crew. Recheck later continuity before adoption.",
                source, build)


def task_for(kind, batch=None, room=None):
    if (batch is not None) != (kind in ("astra", "revision")):
        raise ValueError("--batch 1..8 is required exclusively for astra and revision")
    if room is not None and kind != "room":
        raise ValueError("--room is only for a library room")
    if kind == "room":
        return room_task(room)
    if kind in ("astra", "revision", "towns"):
        accepted(DOCS / "landmarks.json")
        accepted(DOCS / "citadel.json")
    if kind in ("astra", "revision"):
        return ordered_task(kind, batch)
    if kind == "islands":
        import village_astra_islands as islands
        return Task(islands.prompt(), islands.SCHEMA, islands.replay(),
                    "Supply all six named profiles. Keep their keys and distinct names. "
                    "Review terrain and approaches in fresh placements before adoption.",
                    "docs/village-studio/islands/islands.json",
                    lambda plan, out: write_json(out / "astra_islands.json", plan))
    return studio_task(kind)


def check_text(value, path="$"):
    # Historical wire schemas describe text as a string. Reject blank fields locally.
    if isinstance(value, dict):
        for key, item in value.items():
            check_text(item, path + "." + key)
    elif isinstance(value, str) and not value.strip():
        raise ValueError(f"{path}: supply nonblank text")


def validate_design(kind, task, design):
    validate(task.schema, design)
    if kind != "room":
        check_text(design)
    if kind in ("citadel", "pilot"):
        for key in (("cap", "crop", "frontage") if kind == "citadel" else ("feature", "furnishing")):
            if len({item[key] for item in design.values()}) != len(design):
                raise ValueError(f"Choose a distinct {key} for every design")
    if kind == "landmarks":
        for key, item in design.items():
            if ((item["forecourt"] == "hedge_maze") != (key == "inn") or
                    (item["east_tower"] == "copper_dome") != (key == "stars")):
                raise ValueError(f"{key}: reserve hedge_maze for the inn and copper_dome for stars")
    if kind == "islands" and len({v["name"].strip().casefold() for v in design.values()}) != 6:
        raise ValueError("Choose six distinct island names")
