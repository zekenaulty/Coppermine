"""#148 · Commission both sides in the real menu, interrupt a four-receiver load and recover one cartridge.

See docs/compact-reactor.md for the isolated flat-world fixture. Start with the reactor gauges open,
two cartridges in Fuel, no prior credit, both banks ready but unfitted. Only one player may be online.
The scenario freezes the QA world, temporarily removes its east fin, repairs it, and leaves the unit disabled.
Run with --game-dir runs/qa-client-NAME --server runs/qa-server-NAME --evidence EVIDENCE_DIR.
"""
import argparse
import json
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import coppermine_client as mc  # noqa: E402
import mcbotty  # noqa: E402
import rcon  # noqa: E402
import ui  # noqa: E402

CORE = "8 -60 8"
FIN = "9 -59 8"


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def run(client, server, evidence):
    require(all((path / mc.MARKER).is_file() for path in (client, server)), "Use a disposable McBotty pair")
    player = mc.client_user(client)
    session = ui.Session(client, evidence, player)
    remote = rcon.Rcon.for_server(server)
    cmd = remote.command
    require(session.state()["player"]["name"] == player and re.search(rf"There are 1 .*: {re.escape(player)}\s*$",
                                                                      cmd("list")), "Expected one QA player")
    require(session.screen_class().endswith(".CompactReactorScreen"), "Open the reactor gauges")
    require("frozen" not in cmd("tick query").lower(), "Start on an unfrozen server")
    rows = []

    def block(pos, expected):
        require("Test passed" in cmd(f"execute if block {pos} coppermine:{expected}"),
                f"Missing {expected} at {pos}")

    def data():
        return cmd(f"data get block {CORE}")

    def button(label, active=True):
        screen = session.screen()
        matches = [w for _, w in mcbotty.walk(screen) if w.get("visible") and mcbotty.label_of(w) == label]
        require(len(matches) == 1, f"Missing or duplicate {label}")
        w = matches[0]
        require(w["active"] == active, f"{label} availability changed")
        require(0 <= w["x"] <= screen["gui_width"] - w["width"]
                and 0 <= w["y"] <= screen["gui_height"] - w["height"], f"Clipped {label}")
        return w

    def press(label):
        button(label)
        session.click(label, label)
        # Inventory packets still arrive while the server is frozen. McBotty settle waits on
        # world time, so poll the actual button transition instead of advancing the paid interval.
        deadline = time.monotonic() + 15
        while any(w.get("visible") and mcbotty.label_of(w) == label for w in session.widgets()):
            require(time.monotonic() < deadline, f"{label} did not change the screen")
            time.sleep(.15)

    def capture(label):
        session.act(label, "mouse", "move", "--x", 4, "--y", 4)
        time.sleep(.5)
        session.frame(label)

    def ticks():
        reply = cmd("time query gametime")
        return int(re.search(r"(\d+)\s*$", reply).group(1))

    def step(label, paid, heat):
        start = ticks()
        cmd("tick step 10")
        deadline = time.monotonic() + 20
        while ticks() < start + 10 and time.monotonic() < deadline:
            time.sleep(.1)
        require(ticks() == start + 10, f"{label} did not advance one thermal interval")
        state = data()
        match = re.search(r"Credit: (\d+)", state)
        require(match and int(match.group(1)) == 12_000_000 - paid, f"{label} incorrect fuel debit")
        for slot, item in ((0, "verdant_cartridge"), (2, "spent_verdant_cartridge")):
            require("Test passed" in cmd(f'execute if data block {CORE} {{Slot{slot}:{{id:"coppermine:{item}",count:1}}}}'),
                    f"{label} expected exactly one {item}")
        for x in range(7, 11):
            block(f"{x} -60 10", f"solar_heat_receiver[blaze={heat}]")
        rows.append(dict(stage=label, tick=start + 10, credit=int(match.group(1)), shells=1, fresh=1, receivers=[heat]*4))

    block(CORE, "compact_reactor[facing=north,jacket=0,lit=false]")
    block(FIN, "reactor_fin")
    block("7 -59 8", "reactor_fin")
    require("Test passed" in cmd(f'execute if data block {CORE} {{Enabled:0b,Slot0:{{id:"coppermine:verdant_cartridge",count:2}}}}')
            and not re.search(r"Credit:|JacketLeft:|JacketRight:|Slot[123]:|Completed:", data()), "Use a fresh reactor")
    press("Jacket")
    button("Fit left")
    button("Fit right")
    capture("ready")
    press("Fit left")
    button("Free left")
    press("Fit right")
    button("Free right")
    block(CORE, "compact_reactor[jacket=3]")
    capture("fitted")
    removed = False
    cmd("tick freeze")
    try:
        press("Enable")
        button("Free right", False)
        press("Gauges")
        step("both", 48_000, "seething")
        capture("supplying")
        removed = True
        cmd(f"setblock {FIN} air")
        require("Test passed" in cmd(f"execute if block {FIN} air"), "Could not remove the fin")
        step("broken", 48_000, "none")
        capture("held")
        press("Jacket")
        w = button("Free left", False)
        session.act("position", "mouse", "move", "--x", w["x"] + 12, "--y", w["y"] + 6)
        time.sleep(.7)
        session.frame("repair")
        cmd(f"setblock {FIN} coppermine:reactor_fin keep")
        block(FIN, "reactor_fin")
        removed = False
        step("restored", 96_000, "seething")
        press("Disable")
        step("disabled", 96_000, "none")
        press("Free left")
        block(CORE, "compact_reactor[jacket=2,lit=false]")
        press("Gauges")
        capture("released")
    finally:
        try:
            if removed:
                cmd(f"setblock {FIN} coppermine:reactor_fin keep")
        finally:
            cmd("tick unfreeze")
            remote.close()
    (evidence / "ledger.json").write_text(json.dumps(rows, indent=2) + "\n", encoding="utf-8")
    print("Four intervals verified. Inspect the hover, gauges and alignment in the frames.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for flag in ("--game-dir", "--server", "--evidence"):
        parser.add_argument(flag, required=True, type=Path)
    args = parser.parse_args()
    run(args.game_dir, args.server, args.evidence)
