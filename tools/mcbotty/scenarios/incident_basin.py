"""#402: compare local incident capture off/on using an integrated #399 basin.

python tools/mcbotty/scenarios/incident_basin.py --game-dir runs/qa-client-NAME --evidence NEW_DIR

Start at the title screen in a freshly prepared McBotty client. Creates a disposable Creative Superflat
world and switches to Survival for the interactions. Commands build the rig, seed stocks and filter,
position the player and read the server. Virtual player inputs drop, crank, collect, bookmark and
change slots while saving. These are injected controls, not earned progression or a human playthrough.

Each pair compares the same rig with recording off and on. Use --cases uneven for a short smoke run.
The server's /tick query provides rolling tick percentiles. Bridge and PNG wall times include transport
and rendering overhead and cannot establish frame time. Keep the raw evidence and incidents local.
"""
import argparse
import hashlib
import json
import re
import sys
import time
from collections import Counter
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client  # noqa: E402
import ui  # noqa: E402
from basin_seals import BASIN, CHIPS, CRANK, DUST, QUARTZ, SEAL, Rig  # noqa: E402

WATCH = "key.coppermine.watch_basin"
MARK = "key.coppermine.mark_incident"
STOCK = {QUARTZ: 6, SEAL: 1, "minecraft:clay_ball": 3}
SINGLE = "coppermine:industry/ceramic_seal"
# Initial load, filter, expected result including leftovers, expected selection, existing server coverage.
# The uneven GameTest checks conservation and requires one quartz with one dust left in both load orders (#648).
CASES = {
    "exact": ({CHIPS: 2, DUST: 1}, None, {SEAL: 1}, SINGLE,
              "aCrankedPressMakesOneSealFromTwoChipsAndOneClayDustInEitherOrder"),
    "bulk": ({CHIPS: 4, DUST: 2}, None, {SEAL: 2}, SINGLE + "_bulk",
             "aCrankedPressMakesTwoSealsFromFourChipsAndTwoClayDust"),
    "uneven": ({CHIPS: 4, DUST: 1}, None, {QUARTZ: 1, DUST: 1}, "coppermine:quartz_from_quartz_chips",
               "oneSealsWorthWithExtraChipsIsRecordedAndConserved"),
    "filtered": ({CHIPS: 4, DUST: 1}, SEAL, {SEAL: 1, CHIPS: 2}, SINGLE,
                 "aSealFilterMakesOneSealFromFourChipsAndOneClayDust"),
}


def require(ok, why):
    if not ok:
        raise RuntimeError(why)


def stock_slots():
    return {n: (item, count) for n, (item, count) in enumerate(STOCK.items(), 4)}


def require_collected(slots, result):
    counts = Counter()
    for item, n in slots.values():
        counts[item] += n
    require(counts == Counter(STOCK) + Counter(result), "wrong collected totals")
    for slot, (item, n) in stock_slots().items():
        require(slots.get(slot) == (item, n + result.get(item, 0)), "pre-existing stack did not balance")


def reconstruct(directory):
    """Derive the controls from the captured evidence before comparing to the external trial."""
    paths = [directory / f for f in ("manifest.json", "events.jsonl", "timeline.txt")]
    require(all(p.is_file() and not p.is_symlink() and 0 < p.stat().st_size <= 8 * 1024 * 1024 for p in paths),
            "missing or oversized incident file")
    manifest = json.loads(paths[0].read_bytes())
    data = paths[1].read_bytes()
    require(hashlib.sha256(data).hexdigest() == manifest["events_sha256"], "event digest mismatch")
    events = [json.loads(line) for line in data.splitlines()]
    require(events and manifest["schema"] == 1
            and not manifest["partial"] and not manifest["gaps"] and manifest["records"] == len(events),
            "missing timeline or incomplete incident")
    require(all(e["schema"] == 1 and e["side"] == "server" and e["session_id"] == manifest["session_id"]
                and e["incident_id"] == manifest["incident_id"]
                for e in events) and manifest["incident_id"] == directory.name, "mixed incidents")
    require(all(b["seq"] == a["seq"] + 1 and b["tick"] >= a["tick"] for a, b in zip(events, events[1:])),
            "discontinuous incident")
    states = [(e["tick"], e["evidence"]["state"]) for e in events if "state" in e["evidence"]]
    applies = [e for e in events if e["kind"] == "apply" and e["phase"] == "result" and e["outcome"] == "committed"]
    cranks = [e for e in events if e["kind"] == "crank"]
    marks = [e for e in events if e["kind"] == "bookmark"]
    require(events[0]["kind"] == "baseline" and events[-1]["kind"] == "end"
            and len(applies) == len(marks) == 1 and cranks, "missing or unexpected actions")
    start, finish = states[0][1], states[-1][1]
    turn = cranks[0]["tick"]
    require(manifest["press_facing"] == "east" and manifest["allow_square_compaction"]
            and cranks[0]["evidence"]["hand"] == "MAIN_HAND" and cranks[0]["evidence"]["face"] == "east",
            "unexpected press, compaction setting or crank interaction")
    loads = [(tick, +Counter(s["in"])) for tick, s in states if tick < turn and s["rpm"] == 0 and any(s["in"].values())]
    require(loads and list(loads[0][1]) == [CHIPS] and loads[0][0] < loads[-1][0],
            "cannot reconstruct stopped chips-first loading")
    loaded = loads[-1][1]
    matches = [name for name, (inputs, flt, *_) in CASES.items() if inputs == loaded and flt == (start["filter"] or None)]
    require(len(matches) == 1, "unknown load/filter")
    case = matches[0]
    inputs, _, result, recipe, test = CASES[case]
    first_dust = next(t for t, load in loads if DUST in load)
    require(loads[0][1] == {CHIPS: inputs[CHIPS]} and all(s["filter"] == start["filter"] for _, s in states),
            "unexpected first drop or filter change")
    applied = applies[0]
    pre = [e for e in events if e["kind"] == "apply" and e["phase"] == "pre"
           and e["action_id"] == applied["action_id"] and e["tick"] == applied["tick"]]
    require(len(pre) == 1 and Counter(pre[0]["evidence"]["state"]["in"]) == Counter(inputs),
            "missing matching pre-action state")
    require(turn <= applied["tick"] < marks[0]["tick"] and applied["evidence"]["recipe"] == recipe
            and any(abs(s["rpm"]) == 32 for _, s in states), "unexpected timing, recipe or crank speed")
    require(any(applied["tick"] <= t < marks[0]["tick"] and
                Counter(s["in"]) + Counter(s["out"]) + Counter(s["overflow"]) == result for t, s in states),
            "missing post-press balance")
    require(Counter(start["player"]) == Counter(STOCK) + Counter(inputs)
            and Counter(finish["player"]) == Counter(STOCK) + Counter(result)
            and all(not any(s[k].values()) for s in (start, finish) for k in ("in", "out", "overflow", "drops")),
            "initial or collected player, basin or drop totals differ")
    require_collected({v["slot"]: (v["item"], v["count"]) for v in start["slots"]}, inputs)
    require_collected({v["slot"]: (v["item"], v["count"]) for v in finish["slots"]}, result)
    return {"case": case, "id": directory.name, "records": len(events), "bytes": sum(p.stat().st_size for p in paths),
            "profile": manifest["profile"], "build": manifest["coppermine_sha256"], "load": loaded,
            "filter": start["filter"], "before": start["player"], "after": finish["player"],
            "chips_tick": loads[0][0], "dust_tick": first_dust, "crank_tick": turn,
            "apply_tick": applied["tick"], "bookmark_tick": marks[0]["tick"], "recipe": recipe,
            "test": "IndustrialRecipeGameTests." + test,
            "sampler": {k: v for k, v in manifest.items() if k.startswith("sample_") or k == "server_samples"}}


def tick_query(rig):
    text = " ".join(rig.chat_after("tick query"))
    match = re.search(r"P50: ([\d.]+)ms P95: ([\d.]+)ms P99: ([\d.]+)ms, sample: (\d+)", text)
    require(match, "no server tick percentiles from /tick query")
    return {"p50_ms": float(match[1]), "p95_ms": float(match[2]), "p99_ms": float(match[3]), "n": int(match[4])}


def inventory(session):
    items = session.state()["player"]["inventory"]
    return {v["slot"]: (v["id"], v["count"]) for v in items if not v["empty"]}


def aim(rig, block):
    if block == CRANK:
        rig.aim_at_crank()
    else:
        # Throw from just north of the rim, below the press. Aiming down keeps the drops in the basin.
        rig.cmd("tp @s 20.5 -60 19.62 0 40")
    for _ in range(12):
        hair = rig.session.state().get("crosshair", {})
        if tuple(hair.get(k) for k in "xyz") == block:
            return
        time.sleep(.15)
    raise RuntimeError(f"missed {block}")


def drop(session, slot):
    session.act("select", "key", f"key.hotbar.{slot + 1}", "click")
    session.act("select", "settle", 3)
    require(session.state()["player"]["selected_slot"] == slot, "wrong active slot")
    session.act("whole-stack", "raw-key", "key.keyboard.left.control", "down")
    try:
        session.act("throw", "key", "key.drop", "click")
        session.act("throw", "settle", 3)
    finally:
        session.act("whole-stack", "raw-key", "key.keyboard.left.control", "up")
    session.act("arrival", "settle", 9)
    require(slot not in inventory(session), "stack was not dropped")


def bundles(game):
    return {p.parent for p in (game / "incidents").glob("*/manifest.json") if re.fullmatch("[A-Za-z0-9]{6}", p.parent.name)}


def elapsed_ms(start):
    return round((time.monotonic() - start) * 1000, 2)


def hud_frames(session, label, key):
    """Local QA frames with McBotty action IDs and game ticks on both sides of each capture."""
    times = []
    for suffix in ("mark", "confirm"):
        time.sleep(.45)
        image = session.frame(f"{label}-{suffix}")
        with image.open("rb") as stream:
            require(stream.read(8) == b"\x89PNG\r\n\x1a\n", "missing HUD frame")
        times.append(elapsed_ms(key))
    return times


class IncidentRig(Rig):
    def chat_after(self, command):
        lines = super().chat_after(command)
        if command.startswith("data get block") and not command.endswith(" Speed"):
            require(any("create:basin" in line and "InputItems" in line and "OutputItems" in line for line in lines),
                    "missing basin server readback")
        return lines


def trial(rig, game, row):
    session = rig.session
    label = row["label"]
    inputs, flt, result, _, _ = CASES[row["case"]]
    prior = bundles(game)
    rig.cmd("clear @s")
    rig.build(False)
    if flt:
        rig.cmd(f'data merge block 20 -60 20 {{Filter:{{id:"{flt}",count:1}}}}')
    slots = {0: (CHIPS, inputs[CHIPS]), 1: (DUST, inputs[DUST]), **stock_slots()}
    for slot, (item, n) in slots.items():
        rig.cmd(f"item replace entity @s hotbar.{slot} with {item} {n}")
    aim(rig, BASIN)
    require(session.state()["player"]["gamemode"] == "survival" and inventory(session) == slots,
            "wrong gamemode or seeded inventory")
    status = session.status()
    require(status["window"]["active"] and not status["screen"].get("present"), "focus the QA client")
    if row["armed"]:
        session.act(label, "key", WATCH, "click")
        session.act("arm", "settle", 5)
    drop(session, 0)
    drop(session, 1)
    loaded, actual_filter = rig.basin()
    row.update(loaded=loaded, filter=actual_filter)
    require(loaded == inputs and actual_filter == flt, "basin did not receive the intended load or filter")

    aim(rig, CRANK)
    begin_tick = session.bridge.game_time()
    begin = time.monotonic()
    try:
        rig.crank(True)
        session.act("work", "settle", 105)
        row["work_wall_ms"] = elapsed_ms(begin)
        row["work_ticks"] = session.bridge.game_time() - begin_tick
        row["work_server"] = tick_query(rig)
        row["rpm"] = rig.press_speed()
    finally:
        rig.crank(False)
    session.act("stop", "settle", 15)
    row["pressed"], _ = rig.basin()
    require(abs(row["rpm"] or 0) == 32 and row["pressed"] == result, "wrong crank speed or press result")
    aim(rig, BASIN)
    session.act("collect", "key", "key.use", "click")
    session.act("collect", "settle", 8)
    row["collected"] = inventory(session)
    require_collected(row["collected"], result)

    key = time.monotonic()
    session.act(label, "key", MARK, "click")
    row["key_call_ms"] = elapsed_ms(key)
    # Only the QA operator samples the HUD. An immediate bridge frame can
    # precede the server response. Never press the bookmark key a second time.
    session.act("continue", "key", "key.hotbar.9", "click")
    row["key_to_frame_ms"] = hud_frames(session, label, key)
    session.act("continue", "settle", 3)
    require(session.state()["player"]["selected_slot"] == 8 and not session.screen_class(),
            "gameplay did not continue after marking")
    session.act("aftermath", "settle", 105)
    row["aftermath_server"] = tick_query(rig)
    row["remaining"], _ = rig.basin()
    loose = rig.chat_after("execute unless entity @e[type=item,x=20,y=-60,z=20,distance=..6]")
    require(not row["remaining"] and any("Test passed" in line for line in loose)
            and inventory(session) == row["collected"], "basin, ground or player changed after collection")
    if row["armed"]:
        deadline = time.monotonic() + 20
        while bundles(game) == prior and time.monotonic() < deadline:
            time.sleep(.1)
    added = bundles(game) - prior
    require(len(added) == int(row["armed"]), f"expected {int(row['armed'])} new incidents, found {len(added)}")
    if added:
        row["reconstructed"] = reconstruct(added.pop())
        require(row["reconstructed"]["case"] == row["case"], "reconstruction differs from external fixture")
    row["pass"] = True


def run(args):
    game = args.game_dir.resolve()
    expected = coppermine_client.client_dir(game.name.removeprefix("qa-client-"))
    require(game == expected and (game / coppermine_client.MARKER).is_file(), "use a marked QA client in this checkout")
    require(not any((game / "saves").glob("*")) and not (game / "incidents").exists(),
            "prepare a fresh client without saves or incidents")
    require(args.repeats > 0 and len(args.cases) * args.repeats <= 32, "choose 1 to 32 incident pairs")
    require(len(set(args.cases)) == len(args.cases), "use --repeats for repeated cases")
    args.evidence.mkdir(parents=True, exist_ok=False)
    session = ui.Session(game, args.evidence)
    status = session.status()
    require(not status["in_world"] and (status["screen"].get("class") or "").endswith("TitleScreen")
            and status["input_isolation"]["mode"] == "process_local_virtual", "need an isolated client at title")
    report = {"world": "Superflat", "seed": "402", "setup": "injected, Survival inputs via McBotty",
              "window": status["window"], "pairs": []}
    rig = IncidentRig(session)
    try:
        session.create_world("402")
        for cmd in ("gamerule sendCommandFeedback false", "gamerule doDaylightCycle false", "time set 6000",
                    "weather clear", "difficulty peaceful", "curios replace belt 0 @s with minecraft:air",
                    "gamemode survival", "tp @s 20.5 -60 19.62"):
            rig.cmd(cmd)
        session.act("warmup", "settle", 100)
        for n in range(args.repeats):
            for i, case in enumerate(args.cases):
                pair = {"case": case, "round": n + 1}
                report["pairs"].append(pair)
                # Alternate order across cases and repetitions to expose warm-up and drift.
                for mode in (("off", "on") if (i + n) % 2 == 0 else ("on", "off")):
                    row = {"label": f"{case}-{n+1}-{mode}", "case": case, "armed": mode == "on", "pass": False}
                    pair[mode] = row
                    try:
                        trial(rig, game, row)
                        if "on" in pair and "off" in pair:
                            pair["on_minus_off_ms"] = {
                                stage: {k: round(pair["on"][stage][k] - pair["off"][stage][k], 3)
                                        for k in ("p50_ms", "p95_ms", "p99_ms")}
                                for stage in ("work_server", "aftermath_server")}
                    except (Exception, SystemExit) as exc:
                        row["error"] = str(exc)
                        raise
                    finally:
                        (args.evidence / "report.json").write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
                        print("RESULT", json.dumps(row), flush=True)
    finally:
        session.act("done", "release-all")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game-dir", type=Path)
    parser.add_argument("--evidence", type=Path)
    parser.add_argument("--cases", nargs="+", choices=CASES, default=list(CASES))
    parser.add_argument("--repeats", type=int, default=1)
    parser.add_argument("--inspect", type=Path, help="reconstruct one synthetic #402 incident directory offline")
    args = parser.parse_args()
    if args.inspect:
        print(json.dumps(reconstruct(args.inspect), indent=2))
    elif args.game_dir and args.evidence:
        run(args)
    else:
        parser.error("provide --game-dir and --evidence, or --inspect")
