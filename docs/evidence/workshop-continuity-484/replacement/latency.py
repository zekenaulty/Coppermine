"""Temporarily add symmetric latency on A's own disposable connection via the unmodified QA relay."""
import os
from pathlib import Path
import time

from click_latency import Relay
import rcon

root = Path(os.environ["RELAY"])
server = Path(os.environ["S"])
props = rcon.properties(server)
if (server.name != "qa-server-f250s" or not (server / ".mcbotty-disposable").is_file()
        or props["server-ip"] != "127.0.0.1" or props["level-seed"] != "484"):
    raise ValueError("marked QA world only")
root.mkdir()
link = Relay(("127.0.0.1", int(props["server-port"])))
(root / "address").write_text(link.address)
previous = 0
start = time.monotonic()
while not (root / "stop").exists():
    value = 5 if (root / "delay").exists() else 0
    if value != previous:
        now = time.monotonic()
        if value == 5 and now - start < 6:
            raise RuntimeError("wait for previous traffic")
        link.one_way = value
        (root / "current").write_text(str(value))
        print(now, value, flush=True)
        previous, start = value, now
    if value and time.monotonic() - start > 12:
        (root / "delay").unlink(missing_ok=True)
    time.sleep(.01)
