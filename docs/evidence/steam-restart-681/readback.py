"""Export only the seven fixture block entities from the stopped disposable Linux server."""
import fcntl
import json
import struct
import sys
import uuid
from pathlib import Path

import world_files


def capture(server):
    if server.name != "qa-server-restart681" or not (server / ".mcbotty-disposable").is_file():
        raise ValueError("Expected the disposable restart681 server")
    world = server / "world"
    with (world / "session.lock").open("rb") as lock:
        fcntl.lockf(lock, fcntl.LOCK_SH | fcntl.LOCK_NB)
        states, blocks = world_files.area(world / "region", (-1, 110, 8), (16, 110, 9))
        time = world_files.read(world / "level.dat")["Data"]["Time"]
    expected = {(x, 110, 8) for x in (-1, 1, 2, 14, 15, 16)} | {(16, 110, 9)}
    if set(blocks) != expected:
        raise ValueError("Unexpected block entities. Check the spawn and plot before comparing.")
    tag = blocks[16, 110, 8]["QAQuarryLot"].copy()
    lot = str(uuid.UUID(bytes=struct.pack(">4i", *tag.pop("Lot"))))
    last = tag.pop("LastTick")
    parts = {f"{x},{z}": {"state": states[x, y, z], "entity": be}
             for (x, y, z), be in sorted(blocks.items())}
    return dict(gameTime=time, lastTick=last, lot=lot, ledger=tag, parts=parts)


if __name__ == "__main__":
    print(json.dumps(capture(Path(sys.argv[1]).resolve()), indent=2, sort_keys=True))
