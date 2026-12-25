"""#432: the first Crushing Wheels on each difficulty, as a player on a dedicated server sees them.

python scenarios/wheel_reward.py --client runs/qa-client-NAME --server runs/qa-server-NAME --digest DIGEST
                                 --evidence EVIDENCE_DIR [--heap 3G] [--modes easy normal expert extreme]
Needs a server from `prepare-server NAME --level-type minecraft:flat` already running from DIGEST, and one launched
client at GUI scale 2 whose player is not an operator. Each mode is queued from the console and the server restarted.
Then the player opens The Shed with Two Wheels before and after its mill batch is done, clicks where the reward sits
twice, a reopened card apart, and looks up Cobbled Deepslate (U) and Redstone Grit (R) in JEI, one frame per category
page. The bridge can't read FTB's or JEI's pages, so the frames show them; the report counts the wheels received.
"""
import argparse
import json
import sys
import time
from pathlib import Path

from PIL import Image

HERE = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(HERE), str(HERE / "scenarios")]
import coppermine_client  # noqa: E402
import ui  # noqa: E402
from server_profile_jei import MODES, close, found, open_inventory, point, ready, screen_name  # noqa: E402
from two_players import Server  # noqa: E402

SHED, BEFORE = "06FD7FC8832ACC72", "5CD6DAA72FC8191E"
WHEEL = "create:crushing_wheel"
LOOKUPS = [("deepslate", "minecraft:cobbled_deepslate", "u", 4), ("grit", "coppermine:redstone_grit", "r", 4)]


def reward_spot(frame):
    """The first reward's place, in GUI pixels at scale 2, measured from the card's red close cross."""
    image = Image.open(frame).convert("RGB")
    w, h = image.size
    red = [(x, y) for y in range(0, h * 2 // 3) for x in range(w // 2, w * 3 // 4)
           if image.getpixel((x, y))[0] > 200 and max(image.getpixel((x, y))[1:]) < 100]
    top = min(y for _, y in red)
    cross = [x for x, y in red if y < top + 14]
    return (sum(cross) / len(cross) - 92) / 2, (top + 72) / 2


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("client", "server", "digest", "evidence"):
        p.add_argument("--" + name, required=True)
    p.add_argument("--heap", default="3G")
    p.add_argument("--modes", nargs="*", choices=MODES, default=MODES)
    a = p.parse_args()
    evidence = Path(a.evidence)
    evidence.mkdir(parents=True, exist_ok=True)
    server = Server(a.server, evidence, a.digest, a.heap)
    user = coppermine_client.client_user(Path(a.client))
    client = ui.Session(Path(a.client), evidence / "client", user)
    path = evidence / "report.json"
    report = json.loads(path.read_text(encoding="utf-8")) if path.exists() else {}
    for mode in a.modes:
        out = report[mode] = {"queued": server.run(mode, f"coppermine difficulty set {mode}")}
        server.stop(mode)
        client.wait_for("left", lambda s: "Disconnected" in (s["screen"].get("class") or ""), timeout=60)
        server.launch()
        client.join_server(server.address)
        time.sleep(4)
        ready(server, user)
        out["active"] = server.run(mode, "coppermine difficulty")
        server.run(mode, f"ftbquests change_progress {user} complete {BEFORE}")
        server.run(mode, f"ftbquests change_progress {user} reset {SHED}")
        server.run(mode, f"advancement revoke {user} only coppermine:assay/mill_batch")

        def card(name):
            close(client)
            server.run(mode, f"execute as {user} run ftbquests open_book {SHED}")
            time.sleep(1.5)
            return client.frame(f"{mode}-card-{name}", 5)

        card("open")
        close(client)
        server.run(mode, f"advancement grant {user} only coppermine:assay/mill_batch")
        time.sleep(1)
        out["wheels"] = []
        for step in ("done", "claimed"):
            x, y = reward_spot(card(step))
            client.act(mode, "mouse", "click", "--x", x, "--y", y)
            time.sleep(1.2)
            client.frame(f"{mode}-card-{step}-clicked", 3)
            close(client)
            out["wheels"].append(found(server, user, WHEEL))
        server.run(mode, f"clear {user}")
        for i, (name, item, key, pages) in enumerate(LOOKUPS):
            server.run(mode, f"item replace entity {user} hotbar.{i} with {item}")
            time.sleep(0.6)
            open_inventory(client, name)
            client.act(name, "mouse", "move", "--x", point(client, 36 + i)[0], "--y", point(client, 36 + i)[1])
            time.sleep(0.6)
            client.act(name, "raw-key", f"key.keyboard.{key}", "click")
            time.sleep(1.5)
            out[name] = screen_name(client)
            client.act(name, "mouse", "move", "--x", 4, "--y", 4)
            for page in range(pages):
                if page:  # Shift+Page Down moves to JEI's next category
                    client.act(name, "raw-key", "key.keyboard.left.shift", "down")
                    client.act(name, "raw-key", "key.keyboard.page.down", "click")
                    client.act(name, "raw-key", "key.keyboard.left.shift", "up")
                    time.sleep(0.7)
                client.frame(f"{mode}-{name}-{page + 1}", 2)
            close(client)
        path.write_text(json.dumps(report, indent=1) + "\n", encoding="utf-8")
        print("MODE", mode, json.dumps(out), flush=True)


if __name__ == "__main__":
    main()
