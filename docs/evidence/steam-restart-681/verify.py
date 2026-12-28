"""Compare only the recorded #681 clean restart evidence, without opening a world."""
import hashlib
import json
import re
import struct
import uuid
from pathlib import Path


ROOT = Path(__file__).resolve().parent
OBSERVER = "44d8ee49424b9a8f5b0da4e5eecc857de461ba83998b9521d14f75099c7b69f6"
LOT = "fb3a020b-1ccf-4679-b12a-5da9e7cf91a0"


def packed(x):
    return (x << 38) + (8 << 12) + 110


def verify(root):
    if not __debug__:
        raise RuntimeError("Verification requires Python assertions")
    assert hashlib.sha256((root / "observer/Restart681.java").read_bytes()).hexdigest() == OBSERVER
    text = (root / "observations.txt").read_text()
    assert text.count("PURCHASE ") == text.count("ACCEPT ") == text.count("DISARM ") == 1
    assert "ACCEPT tick=24 received=39" in text and "DISARM tick=25 spent=20 shaftBefore=64.0" in text
    assert text.count("All dimensions are saved") == 3 and "HALT" not in text
    stages = re.split(r"^\[(?:cold|return|repeat)\]\n", text, flags=re.MULTILINE)[1:]
    assert len(stages) == 3
    prev = None
    for name, rows in zip(("cold", "return", "repeat"), stages):
        record = json.loads((root / f"{name}.check.json").read_text())
        parts = record["parts"]

        def entity(x, z=8):
            return parts[f"{x},{z}"]["entity"]

        drive = entity(16)
        tag = drive["QAQuarryLot"]
        assert drive["QAQuarryPrepaid"] == 1 and drive["Speed"] == entity(16, 9)["Speed"] == 0
        assert record["lot"] == str(uuid.UUID(bytes=struct.pack(">4i", *tag["Lot"]))) == LOT
        assert tag["LastTick"] == record["lastTick"] <= record["gameTime"]
        assert record["ledger"] == dict(Drive=packed(16), Reserve=361, Inlet=19, Spent=20, Exhaust=20)
        assert all(tag[key] == value for key, value in record["ledger"].items())
        assert tag["Reserve"] + tag["Inlet"] + tag["Spent"] == 400
        expected = ((400 - tag["Reserve"]) * 401 + tag["Spent"]) * 401 + tag["Spent"] - tag["Exhaust"]
        assert entity(-1)["NeoForgeData"]["QAQuarryReceipt"] == expected == 6279259
        assert entity(-1).get("StoredJoules", 0) == 0
        for x in (-1, 1, 2, 14, 15):
            assert entity(x)["NeoForgeData"]["QAQuarryLot"] == tag["Lot"]
        for x in (1, 15):
            assert entity(x)["id"] == "minecraft:enchanting_table"
            assert "neoforge:attachments" not in entity(x)
        for x, other, face, mode in ((2, 14, "west", "extract"), (14, 2, "east", "insert")):
            assert entity(x)["RemotePeer"] == packed(other)
            port = entity(x)["Ports"]["fluid"][face]
            assert port[mode.title()] == 1 and port["Extract"] + port["Insert"] == 1
            assert port.get("Speed", 0) == 0
            if x == 2:
                assert port["Cursor"] == 1
            link = mode if name == "cold" else "none"
            assert f"{face}_link={link}" in parts[f"{x},8"]["state"]

        if prev:
            assert f"FIRST tick={prev['gameTime'] + 1} last={prev['lastTick']} stopped=true paid=true" in rows
            assert "PURCHASE" not in rows
        samples = [row for row in rows.splitlines() if row.startswith(("inspect ", "probe "))]
        assert [row.split()[0] for row in samples] == (["inspect", "probe", "probe", "inspect"] if prev else ["inspect", "inspect"])
        ticks = []
        for row in samples:
            obs = dict(pair.split("=") for pair in row.split()[1:])
            assert obs["lot"] == LOT and obs["levels"] == "31/30/31" and obs["promotions"] == "0"
            assert obs["last"] == obs["tick"] and obs["stopped"] == obs["pair"] == "true"
            assert obs["endpoints"] == ("---/---" if prev else "FIE/FIE")
            assert obs["live"] == ("false" if prev else "true")
            assert all(int(obs[key]) == value for key, value in
                       dict(shaft=0, heat=0, receipt=expected, stock=361, inlet=19,
                            spent=20, exhaust=20, vent=0, stamps=5).items())
            ticks.append(int(obs["tick"]))
        assert ticks[-1] == record["gameTime"] and ticks[-1] - ticks[0] == 45
        if prev:
            assert ticks[2] - ticks[1] == 45 and "probe tries=2" in rows
        prev = record


if __name__ == "__main__":
    verify(ROOT)
    print("One purchase, three stopped saves, two fresh restarts and four refusals reconciled.")
