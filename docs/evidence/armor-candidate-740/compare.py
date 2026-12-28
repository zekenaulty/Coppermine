"""Report every trial from both builds. Keep excluded attempts visible without scoring them."""
import csv
import json
import sys
from pathlib import Path
from candidate_verify import HERE, ORDER, checker
from audit import inspect

prior = checker(False)
rows = csv.writer(sys.stdout, lineterminator="\n")
rows.writerow("build case steps status first_hit defeat_wave clears incoming post hp_lost healed wear_each rank_end defense hp_by_wave".split())


def record(build, name, steps, outcome):
    if outcome is None:
        rows.writerow([build, name, steps, "excluded-effect"] + [""]*11)
        return
    d = outcome
    rows.writerow([build,name,steps,d["result"],round(d["first"],5),
                   d["wave"] if d["result"]=="defeat" else "", d["cleared"],d["attempts"],d["post"],
                   d["loss"],d["recovered"],d["wear"],d["rank"],d["defense"],
                   "|".join("%.2f"%w["hp"] for w in d["waves"])])


for name in prior.ORDER:
    record("3bfac62f",name,int(name[1:]),prior.trial(HERE.parent/"armor-arena-740"/"receipts"/name))
root = HERE/"receipts"
effects = [json.loads(line) for line in (root/"stopped.jsonl").read_text().splitlines()]
if [x["trial"] for x in effects] != ORDER:
    raise ValueError("unexpected trial order")
for disk in effects:
    name = disk["trial"]
    data = inspect(root/name,disk)
    record("aec15cf1",name,data["steps"],data.get("summary"))
