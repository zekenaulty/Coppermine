"""Corrupt independent copies only. Run from this evidence directory."""
import json
from pathlib import Path
import tempfile

from verify import ROOT, require, verify


def reject(case, alter):
    source = ROOT / f"t{case}"
    rows = (source / "events.rows").read_text().splitlines()
    saved = json.loads((source / "saved.json").read_text())
    verify(case, source)
    alter(rows, saved)
    with tempfile.TemporaryDirectory() as temp:
        dest = Path(temp)
        (dest / "events.rows").write_text("\n".join(rows) + "\n")
        (dest / "saved.json").write_text(json.dumps(saved))
        try:
            verify(case, dest)
        except ValueError:
            return
        raise RuntimeError("accepted an altered receipt")


def change(tag, index, value):
    def edit(rows, saved):
        i, = [i for i, row in enumerate(rows) if row.startswith(tag + " ")]
        parts = rows[i].split()
        require(parts[index] != value, "ineffective mutation")
        parts[index] = value
        rows[i] = " ".join(parts)
    return edit


if __name__ == "__main__":
    cases = [
        (1, change("paid 50", 5, "16")),
        (1, change("piece 1", 8, "615")),
        (0, change("before", 3, "17.0")),
        (0, change("before", 4, "17")),
        (0, change("before", 5, "0.0")),
        (1, change("incoming", 2, "4.0")),
        (1, change("post", 1, "1.2436363")),
        (3, change("after", 1, "20.0")),
        (2, change("paid 50", 2, "1")),
        (4, lambda rows, saved: rows.remove("refuse Fe 17 14 32")),
        (1, lambda rows, saved: saved["gear"][1]["investments"].update({"minecraft:iron_ingot": 31})),
        (5, lambda rows, saved: saved.update(tickets=1)),
        (3, lambda rows, saved: rows.append(rows[-1])),
    ]
    for case, mutate in cases:
        reject(case, mutate)
    print(len(cases), "altered receipts rejected")
