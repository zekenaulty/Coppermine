"""#484 normal save with two belts. Reuse only the marked f250s disposable fixture."""
import time

import recovery_save
import recovery_stop
from disk import record, player
from replay import (s, r, S, OUT, WHO, fixture, snapshot, require, open_held, tap, button, leave, page_five,
                    frame, cmd, tick, quiet, drops, test_cursor, entity, CURSOR, ADDRESS)


def snap(case, step):
    label = case + "-" + step
    row = snapshot(12, 254, label)
    row["pos"] = entity("Pos")
    record(label, row)
    print(label, row["ticks"], row["menu"], row["split"], flush=True)
    return row


def disk_sample(case, step):
    pk = player()
    ground = drops()
    record(case + "-" + step, dict(player=pk, ground=ground, tick=tick()))
    print(step, "held", [(v["Slot"], v["Quantity"]) for v in pk["held"]["Stock"]],
          "pending", pk["recovery"], "loose", pk["loose"], "ground", ground, flush=True)
    return pk


def partial(case):
    require(case in ("escape", "kick") and not (OUT / (case + "-open.json")).exists(), "fresh run")
    if not s.status()["in_world"]:
        with quiet():
            s.join_server(ADDRESS, timeout=180)
        time.sleep(2)
    fixture(12, 254)
    open_held()
    require(snap(case, "open")["split"] == [23, 254, 0, 0, 0], "initial")
    page_five()
    snap(case, "both")
    tap(10)
    require(snap(case, "lift")["split"] == [0, 254, 23, 0, 0], "lift")
    button("+ Belt")
    before = snap(case, "before-save")
    require(before["split"] == [0, 256, 21, 0, 0], "partial move")
    frame(case + "-partial")
    recovery_save.save_records(r.command)
    pk = disk_sample(case, "live-save")
    after = snap(case, "after-save")
    for key in ("held", "worn", "loose", "recovery"):
        require(before[key] == after[key] == pk[key], ("save mismatch", key))
    require(before["menu"] == after["menu"] and after["split"] == before["split"], "save changed menu")


def offline():
    with quiet():
        s.wait_for("left", lambda st: not st.get("in_world"), 60)
    time.sleep(1.2)
    require(cmd("list").startswith("There are 0 of "), "need zero online")


def quit_empty():
    require(not s.screen_class() and not test_cursor("*") and not entity(CURSOR, True), "close empty")
    with quiet():
        s.disconnect()
    offline()


def departure(case):
    require(s.screen_class().endswith("ProjectTableScreen") and test_cursor("*") == 21, "need 21")
    if case == "escape":
        with quiet():
            s.act("escape", "raw-key", "key.keyboard.escape", "click")
        time.sleep(.7)
        require(snap(case, "returned")["split"] == [21, 256, 0, 0, 0], "return")
        recovery_save.save_records(r.command)
        disk_sample(case, "closed-save")
        quit_empty()
    elif case == "kick":
        require(cmd("list").startswith("There are 1 of "), "only one disposable player")
        cmd(f"kick {WHO} QA interrupted carry")
        offline()
    else:
        raise ValueError("unknown departure")
    disk_sample(case, "departed")


def stop():
    require(recovery_stop.stop_and_verify(S, r), "shutdown")
    print("Server stopped cleanly with zero online and world lock released.")


def login(label):
    require(not s.status()["in_world"] and not (OUT / (label + "-joined.json")).exists(), "new login")
    require(cmd("list").startswith("There are 0 of "), "unexpected players")
    disk_sample(label, "prejoin")
    with quiet():
        s.join_server(ADDRESS, timeout=180)
    time.sleep(2)
    require(not s.screen_class(), "unexpected menu on login")
    start = snap(label, "joined")
    require(not start["cursor"] and start["recovery"] is None, "cursor still present")
    require(start["split"][1] == 256, "worn count")
    require(start["split"][0] == (21 if label.startswith("escape") else 0), "held count")
    require(s.state()["crosshair"].get("type") != "block", "need to look at sky")
    open_held()
    page_five()
    snap(label, "reopened")
    frame(label + "-open")
    leave()
    snap(label, "closed")
    recovery_save.save_records(r.command)
    disk_sample(label, "saved")
    quit_empty()
    disk_sample(label, "offline")


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["partial", "departure", "login"])
    parser.add_argument("label", choices=["escape", "kick", "escape1", "escape2", "kick1", "kick2",
                                          "checkpoint1", "checkpoint2"])
    args = parser.parse_args()
    try:
        if args.action == "partial":
            partial(args.label)
        elif args.action == "departure":
            departure(args.label)
            stop()
        else:
            login(args.label)
            stop()
    finally:
        r.close()
