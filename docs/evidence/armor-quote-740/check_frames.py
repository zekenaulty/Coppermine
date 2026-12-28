"""Check exact bench frame metadata, ordering and dimensions against adjacent observations."""
import json
from pathlib import Path
import struct

here = Path(__file__).resolve().parent
anchors = [
    ("threshold_quote", "threshold_paid", "threshold small-threshold small-apply"),
    ("threshold_paid", "stowed_4", "threshold-wide-ctrl"),
    ("cap_quote", "cap_paid", "cap-shift"),
    ("cap_paid", "iron_refusal_before", "cap-refused cap-item"),
    ("iron_refusal_shift", "gold_quote", "cap-wide-item"),
    ("gold_quote", "gold_paid", "gold"),
    ("core_quote", "bronze_1", "core-small"),
    ("bronze_1", "bronze_4", "core-settled-result core-settled-apply core-settled-status core-mid-apply core-wide-apply"),
    ("bronze_refusal_shift", "returned", "bronze-wide bronze-hint bronze-disabled"),
]
small = {"small-threshold", "small-apply", "cap-shift", "cap-refused", "cap-item", "core-small",
         "core-settled-result", "core-settled-apply", "core-settled-status"}


def check(folder, shots, scripted=False):
    ticks = {x["label"]: x["time"] for x in map(json.loads, (folder / "ledger.jsonl").read_text().splitlines())}
    seen = set()
    for start, end, names in anchors:
        previous = ticks[start]
        if scripted and start == "bronze_refusal_shift":
            names = "bronze-wide bronze-disabled bronze-hint"
        for name in names.split():
            meta = json.loads((shots / (name + ".json")).read_text())
            path = shots / (name + ".png")
            data = path.read_bytes()
            w, h = (640, 480) if name in small else (854, 480) if name == "core-mid-apply" else (1100, 684)
            window = meta["window"]
            screen = meta["screen"]
            if not (meta["step"] == name and meta["image"] == path.name and meta["action"] not in seen
                    and previous <= meta["game_time_before"] <= meta["game_time_after"] <= ticks[end]
                    and window["active"] and window["gui_scale"] == 2
                    and (window["width"], window["height"]) == (w, h)
                    and screen["class"] == "dev.zythis.coppermine.client.ToolmakingClient$Bench"
                    and (screen["width"], screen["height"]) == (w // 2, h // 2)
                    and data[:8] == b"\x89PNG\r\n\x1a\n" and struct.unpack(">II", data[16:24]) == (w, h)):
                raise ValueError(name)
            seen.add(meta["action"])
            previous = meta["game_time_after"]
    print(f"{len(seen)} different bench frames at GUI scale 2 in the expected purchase intervals.")


if __name__ == "__main__":
    check(here / "receipts", here / "frames")
