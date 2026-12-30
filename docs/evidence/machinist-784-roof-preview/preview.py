"""Informed author preview for #784. Only the single measured layout 2 roof edit."""
import argparse
import csv
from dataclasses import dataclass, replace
from hashlib import sha256
from pathlib import Path
import re
import sys

HERE = Path(__file__).resolve().parent
JAVA = HERE.parents[2] / "coppermine/src/main/java/dev/zythis/coppermine"
# The explanations below describe these sources only. Refuse to guess on another revision.
PINS = {
    "VillageBlueprint": "b01c3bfec9b80a7b938c32d4481aedfd3803ad6a9247f938ee5bb7c1017113b4",
    "ConstructionJob": "36cb0822ff28ab709d220a76d275edcf7f2e4ae0adbd666118440b6bee0233d5",
    "VillageBoard": "f4a595d369580ec1b536a0a7ff4c63b7834cc5816b1a4fc87a3bf85bc0409096",
    "SchematicShelf": "e97cc53426874def45d8a7a6b2c92ac8b470664e138b481983560a037e8a4460",
    "WorkshopLot": "fd247d79cd183cb5e4779e078b1bd7b7d0a00967160d3281ed15af754942ba51",
    "ConstructionPlan": "05699c31de23fe86b50d9c782ada37026f11594b0a3d5406ef4ae29726b2637d",
}


def checked(path, expected):
    text = path.read_text(encoding="utf-8")
    if sha256(text.encode()).hexdigest() != expected:
        raise ValueError(f"{path.name} differs from the reviewed input. Recheck the rule before previewing.")
    return text


def roof_tags(source):
    # Read the actual R predicates. The builder also checks the item's class and namespace.
    rule, = (line for line in source.splitlines() if "case 'R' -> state.is(BlockTags." in line)
    return tuple(tag.lower() for tag in re.findall(r"BlockTags\.(\w+)", rule))


def inputs():
    source = {name: checked(JAVA / (name + ".java"), pin) for name, pin in PINS.items()}
    data = checked(HERE / "roof.tsv", "ca85d5c5ce27776ab11307e3c5d9174129e062b2985f60715548013874addecc")
    row, = csv.DictReader(data.splitlines(), delimiter="\t")
    return row, roof_tags(source['VillageBlueprint']), roof_tags(source['ConstructionJob'])


def label(state):
    return state.split("[")[0].removeprefix("minecraft:").replace("_", " ")


@dataclass(frozen=True)
class Sheet:
    layout: int | None
    sample: str


@dataclass(frozen=True)
class Preview:
    # Immutable examples of prior issues. A new default never rewrites one.
    issued: tuple[Sheet, ...]
    future: Sheet

    def issue(self):
        return replace(self, issued=self.issued + (self.future,))

    def propose(self, sample, intent):
        if intent == "require-brick":
            return self, "DECLINED", "The roof rule cannot require brick. Spruce still passes."
        if intent is None and sample == self.future.sample:
            return self, "UNCHANGED", "No change to the drawing or cost."
        if intent != "example":
            return self, "DECLINED", "Intent missing or unknown. Choose example or require-brick."
        return replace(self, future=Sheet(2, sample)), "SIMULATED", "Example only. Material choices stay the same."


def scenarios(row):
    old, edit, undo = (row[key] for key in ("unchanged", "edited", "reverted"))
    base = Preview(tuple(Sheet(v, old) for v in (None, 1, 2)), Sheet(2, old))
    example, _, _ = base.propose(edit, "example")
    # The two refusals are independent proposals against the original. Revert follows issuance.
    return {
        "unchanged": ("Original drawing", base, old, None),
        "example": ("Example only", base, edit, "example"),
        "require-brick": ("Require one brick slab", base, edit, "require-brick"),
        "missing": ("Missing intent", base, edit, None),
        "revert": ("Revert example", example.issue(), undo, "example"),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("drawing", choices=("demo", "unchanged", "edited", "revert"))
    parser.add_argument("--intent", choices=("example", "require-brick"))
    args = parser.parse_args()
    if args.intent and args.drawing != "edited":
        parser.error("--intent only applies to the edited drawing")
    try:
        row, player, builder = inputs()
    except (OSError, ValueError) as exc:
        parser.error(str(exc))

    cases = scenarios(row)
    selection = (args.intent or "missing") if args.drawing == "edited" else args.drawing
    if selection != "demo":
        cases = {selection: cases[selection]}

    print("MILLING HOUSE  /  mill_house, layout 2  /  Offline simulation  /  #836")
    print(f"Front roof corner ({row['right,up,forward']}) · bottom slab, dry · 15 other roof cells unchanged.")
    print("No sheet, job or inventory is changed in the game.\n")
    print(f"Player     Roof inspection accepts {', '.join(player)}. Spruce and brick slabs both pass.")
    print(f"Builder    Eligible plain vanilla items only ({', '.join(builder)}). Stairs are excluded.")
    print("           One item per successful placement, zero for a matching cell. Brick is optional.")
    print("Future     Only new Milling House jobs and fresh prints of the learned plan.")
    print("Pinned     Unversioned and v1 stay raised. Issued v2 stays on its own floor drawing.")
    print("           Reissues, paperless jobs, existing lots, trials and upgrades keep their drawings.")
    if selection == "demo":
        print("The first four cases start from spruce. Revert follows the example-only edit.")
    for key, (title, before, sample, intent) in cases.items():
        after, status, reason = before.propose(sample, intent)
        print(f"\n{title}  ·  {status}")
        print(f"  Requested           {label(before.future.sample)} -> {label(sample)}")
        print(f"  Future sheet        {label(after.future.sample)} shown. {reason}")
        if key == "revert":
            print(f"  Issued during edit  {label(after.issued[-1].sample)} still shown.")
        if selection != "demo" and status == "DECLINED":
            return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
