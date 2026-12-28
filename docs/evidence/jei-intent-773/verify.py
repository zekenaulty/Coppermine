"""Read the archived payloads without JEI. Optionally verify the original #587 handler trace."""
import argparse
from hashlib import sha256
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def verify(log, trace):
    lines = log.read_text(encoding="utf-8").splitlines()
    events = [line.split() for line in lines if line.startswith("INTENT773 ")]
    require(len(events) == 9 and len({e[1] for e in events}) == 9, "Expected nine unique probe records")
    rows = {event[1]: dict(part.split("=", 1) for part in event[2:]) for event in events}
    # In this fixture every VarInt is a single byte. No generic decoder is needed.
    for codec in ("plain", "counted"):
        step = [] if codec == "plain" else [1]
        moves = [b for i in range(1, 10) for b in [1, i, *step]]
        expected = bytes([9, *moves, 9, *range(1, 10), 63, *range(10, 73), 0, 1, 42])
        for which in ("iron", "block"):
            require(bytes.fromhex(rows[which][codec]) == expected, f"{which} {codec} payload mismatch")
        print(codec, len(expected), "bytes each, same nine moves, both lists, flags and ID")
    for name in ("gold", "empty", "block", "planks", "component"):
        require(rows[name]["guard"] == "refused-both" and rows[name]["dispatches"] == "0", name)
    require(rows["gold"]["stock"] == "SUCCESS" and rows["gold"]["center"] == "gold"
            and rows["gold"]["peer"] == "iron" and rows["gold"]["result"] == "empty"
            and rows["empty"]["stock"] == "REJECTED"
            and rows["empty"]["returned-iron"] == "SUCCESS", "stock or retry")
    require(rows["block"]["planner"] == "JEI" and rows["block"]["fresh-gold"] == "SUCCESS"
            and rows["planks"]["fresh-birch"] == "SUCCESS" and rows["component"]["fresh-B-piston"] == "SUCCESS",
            "fresh transfers")
    require(all(rows["block"][k] == "true" for k in ("same", "shift-diff", "id-diff")), "wire controls")
    require(rows["planks"]["oak"] == rows["planks"]["birch"] == "true"
            and rows["component"]["piston"] == "both" and rows["component"]["strict"] == "A-only", "ingredients")
    require(rows["maximum"] == {"stock": "SUCCESS", "sets": "2"}
            and rows["count-only"] == {"iron": "2->1", "stock": "SUCCESS", "sets": "1", "peer": "iron"}, "Shift+")
    require(rows["overflow"]["stock"] == "REJECTED-both" and rows["overflow"]["dispatches"] == "2"
            and rows["overflow"]["drawers"] == "27"
            and rows["overflow"]["stowed"] == "9" and rows["overflow"]["freed-slot"] == "SUCCESS", "stowage")
    require(sum("All 16 required tests passed" in line for line in lines) == 1, "missing required tests")
    print("Checked guard, unmodified JEI, retry, quantity and stowage outcomes")
    if trace:
        raw = trace.read_bytes()
        require(sha256(raw).hexdigest() == "9becd538f06c0605706fd71ffe16f1cd2b84641a712f1d91f01b2e6704c2076c",
                "Expected the original observed/jeitrace587.jsonl")
        readings = {(r["tick"], r["phase"]): r for r in map(json.loads, raw.splitlines())}
        sources = [71, 71, 71, 70, 1, 70, 70, 68, 70]
        for tick, accepted, center in [(4041, False, None), (4656, True, ["minecraft:iron_ingot", 1]),
                                        (5749, True, ["minecraft:gold_ingot", 1])]:
            before, after = readings[tick, "entry"], readings[tick, "return"]
            ops = [(op["from"], op["to"], op["count"]) for op in before["operations"]]
            require(ops == [(v, i, 1) for i, v in enumerate(sources, 1)]
                    and not before["maximum"] and before["complete"], f"unexpected plan at {tick}")
            require(after["accepted"] == accepted and before["grid"]["1"] == center
                    and after["grid"]["5"] == center, f"unexpected outcome at {tick}")
        print("Verified the original three common-handler plans and outcomes")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--log", type=Path, default=HERE / "results.txt")
    parser.add_argument("--trace", type=Path)
    args = parser.parse_args()
    verify(args.log, args.trace)
