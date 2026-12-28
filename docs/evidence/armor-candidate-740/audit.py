"""Reconcile the complete visit list without admitting a failed visit as a clean control."""
import json
from pathlib import Path
import sys
from candidate_verify import checker, ORDER, HERE, trial


def inspect(folder, disk):
    code = folder.name
    steps = int(code[1:])
    base = checker(steps == 227)
    check = base.check
    rows = base.read(folder / "events.rows")
    base.fixture(rows, steps)
    end_tick, kind, finish = rows[-1]
    check(kind == "return" and finish["pending"] == "0" and finish["overworld"] == "true", "return")
    base.disk(folder / "saved.json", finish, steps)
    check(disk["trial"] == code and disk["food"] == int(finish["food"])
          and disk["hp"] == float(finish["hp"]), "saved vitals")
    observations = [(tick, kind, f["effects"]) for tick,kind,f in rows if f.get("effects")]
    result = {"case":code, "steps":steps, "effects":observations, "saved_effects":disk["effects"]}
    try:
        summary = trial(folder)
    except ValueError as exc:
        # Report effect failures as failures. No filtering or rewriting of the observation stream.
        if str(exc) != "perk or effect" or not observations:
            raise
        check(all(int(f.get("spent","0")) == 0 for _,_,f in rows), "purchased defense")
        check(all(e == "minecraft:hunger.0" and int(f["wave"]) >= 5
                  for _,_,f in rows if (e:=f.get("effects"))), "unexpected effect")
        husks = [(tick, int(f["who"])) for tick,kind,f in rows if kind == "hit" and
                 f["owner"] == "minecraft:husk" and f["direct"] == "minecraft:husk" and f["value"] != "NaN"]
        check(husks and husks[0][0] <= observations[0][0], "missing earlier husk")
        check(all(e["id"] == "minecraft:hunger" and e["amplifier"] == 0 and e["ticks"]>0
                  for e in disk["effects"]), "other saved effect")
        check(not disk["effects"] or finish["effects"] == "minecraft:hunger.0", "unobserved terminal effect")
        result.update(status="EXCLUDED", failure=str(exc), husks=husks, return_tick=end_tick,
                      return_effect=finish["effects"], recorded_clears=int(finish["cleared"]))
    else:
        check(not observations and not disk["effects"], "unobserved effect")
        result.update(status="PASS", summary=summary)
    return result


def main(root):
    effects = [json.loads(line) for line in (root/"stopped.jsonl").read_text().splitlines()]
    if [x["trial"] for x in effects] != ORDER or {p.name for p in root.iterdir() if p.is_dir()} != set(ORDER):
        raise ValueError("incomplete or unexpected visit list")
    for record in effects:
        print(json.dumps(inspect(root/record["trial"],record),sort_keys=True,allow_nan=False))


if __name__ == "__main__":
    main(Path(sys.argv[1]) if len(sys.argv)>1 else HERE/"receipts")
