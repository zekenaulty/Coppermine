"""The click_latency.Relay delay on a private McBotty loopback pair. Keep only timing, no data."""
import json
import os
from pathlib import Path
import time
import socket

import rcon
from click_latency import Relay

root = Path(os.environ['RELAY'])
server = Path(os.environ['S'])
assert (server / '.mcbotty-disposable').is_file()
props = rcon.properties(server)
assert props['server-ip'] == '127.0.0.1' and props['level-seed'] == '484'
root.mkdir()
timings = []


class Measured(Relay):
    @staticmethod
    def write(sink, queue):
        direction = 'up' if sink.getpeername()[1] == int(props['server-port']) else 'down'
        while True:
            due, data = queue.get()
            time.sleep(max(0, due - time.monotonic()))
            try:
                if not data:
                    sink.shutdown(socket.SHUT_WR)
                    return
                # The scheduled time already includes the requested hold. Record excess only.
                start = time.monotonic()
                sink.sendall(data)
                timings.append((direction, round(start * 1000, 3), round((start - due) * 1000, 3)))
            except OSError:
                return


relay = Measured(('127.0.0.1', int(props['server-port'])))
(root / 'address').write_text(relay.address)
prev = None
while not (root / 'stop').exists():
    if (root / 'request').is_file():
        value = (root / 'request').read_text().strip()
        if value and value != prev:
            assert value in ('0', '100')
            relay.one_way = int(value) / 1000
            prev = value
            (root / 'current').write_text(value)
    time.sleep(.05)
(root / 'times.json').write_text(json.dumps(timings) + '\n')
