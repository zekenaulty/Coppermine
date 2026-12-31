"""Check stale villager actions after a focus switch in the directed #902 restart fixture."""
import re
import sys
import time
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from rcon import Rcon
from ui import Session


def check(evidence):
    # Disposable deep902 only. Requires the recovered Wash sheet and two active notices.
    client = Session("runs/qa-client-deep902", evidence)
    server = Rcon.for_server("runs/qa-server-deep902")
    client.join_server("127.0.0.1:25902", timeout=150)
    time.sleep(2)
    assert client.state()["player"]["name"] == "Deep902"
    query = "data get entity Deep902 NeoForgeData.PlayerPersisted.CoppermineCopperline.VillageCommissions"

    def command(text):
        client.act("switch", "command", "coppermine village " + text)
        time.sleep(.8)

    def focus(index):
        client.act("pick", "mouse", "click", "--x", 440, "--y", 128 + index * 34)
        time.sleep(.8)
        assert not client.screen_class()

    data = server.command(query)
    assert 'Job: "wash_house"' in data
    assert re.findall(r'Plan: "(\w+)"', data) == ["WALK", "MILL_HOUSE"]
    inventory = server.command("data get entity Deep902 Inventory")
    assert "Wash house" in inventory and inventory.count("Copy:") == 1
    client.act("empty", "key", "key.hotbar.9", "click")
    time.sleep(.5)
    client.act("open", "key", "key.use", "click")
    time.sleep(1)
    assert client.screen_class().endswith(".VillageBoardScreen")
    for label in ("Buildings", "Projects"):
        client.click("pick", label)
        time.sleep(.6)
    assert client.screen_class().endswith(".BuildingScreen")
    focus(1)
    first = server.command(query + ".ActiveProject")
    assert 'Plan: "WALK"' in first
    words = re.search(r"ProjectId: \[I; ([^\]]+)\]", first).group(1).split(", ")
    walk = uuid.UUID(bytes=b"".join(int(w).to_bytes(4, "big", signed=True) for w in words))
    second = server.command(query + ".OtherProjects[0].ActiveProject")
    assert 'Plan: "MILL_HOUSE"' in second
    words = re.search(r"ProjectId: \[I; ([^\]]+)\]", second).group(1).split(", ")
    mill = uuid.UUID(bytes=b"".join(int(w).to_bytes(4, "big", signed=True) for w in words))
    command("board focus " + str(mill))
    switched = server.command(query)
    assert 'Plan: "MILL_HOUSE"' in server.command(query + ".ActiveProject")
    command("cancel " + str(walk))
    assert switched == server.command(query)
    assert inventory == server.command("data get entity Deep902 Inventory")
    client.act("guard", "frame", "902-guard")
    print("Stale walk cancellation preserved the selected Mill, pending Wash, Walk and inventory.")


if __name__ == "__main__":
    check(Path(sys.argv[1]))
