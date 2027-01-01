"""Reconcile the saved samples without launching a player or touching a world."""
from pathlib import Path
import re

def records(which):
    return (Path(__file__).parent / which / "server.txt").read_text().splitlines()

def check(rows, *tokens):
    found = next((r for r in rows if all(t in r for t in tokens)), None)
    assert found, tokens
    return found

def paid(rows, count, feed):
    line = check(rows, f"feed=[{feed}] depot=0 minecraft:air", "buffer=0 minecraft:air",
                 f"high=[{count} coppermine:copperline_conduit]", "carried=[1 minecraft:written_book]")
    drawer = line.split("table=[")[1].split("]")[0]
    assert set(re.findall(r"=(\d+)", drawer)) == {"0"}, line

south, east, north = map(records, ("c", "w", "f"))
for rows in [south, east, north]:
    check(rows, "BAD971", "preview=null] conduit")
    check(rows, "conduit", "next=Next 8 need", "table parts.", "Missing from Supplies")
    check(rows, "next=Next 8 need", "by Depot.", "Other parts stocked")
    check(rows, "conduit", "next=Refresh to check recent delivery", "on Depot")
check(south, "conduit", "feed=[4 create:copper_sheet]", "create:copper_sheet=0", "high=[]")
check(south, "create:copper_sheet=4", "front table supplies", "1 × Andesite Alloy")
check(south, "create:copper_sheet=3", "depot=1 minecraft:copper_ingot", "high=[8 ")
paid(south, 8, "")
paid(south, 16, "")
for mode, copper, extra in [
    ("NORMAL", 4, []), ("EASY", 2, []),
    ("EXPERT", 2, ["Pressure Frame", "Ceramic Seal"]),
    ("EXTREME", 2, ["Reinforced Frame Bank", "Thermal Regulator"]),
]:
    trial = check(east, f" {mode} east tier=4", "STK971 read")
    bill = check(east, "BILL971 " + trial.split()[2] + " ", f"{copper} × Copper Ingot",
                 "2 × Andesite Alloy", "1 × Redstone Dust", "1 × Shaft", "1 × Fluid Pipe",
                 *("1 × " + s for s in extra))
    assert bill.count(" × ") == 5 + len(extra), bill
check(east, "CREW971", "bonus=false", "rearSheet=1")
paid(east, 8, "")
check(north, "CREW971", "linked=true bonus=true assembly=64.0", "rearSheet=1")
check(north, "CREW971 assembly true")
paid(north, 8, "4 create:copper_sheet")
check(records("g"), "conduit", "feed=[4 create:copper_sheet]", "4 × Copper Sheet left", "high=[]", "create:copper_sheet=0")
print("Matched the retained stock, two shortages, paid receivers, three orientations, four bills and two crew states.")
