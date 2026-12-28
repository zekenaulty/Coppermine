"""One-sided delivery hold on the disposable loopback client. Never read or write packet contents."""
import json, os, socket, sys, threading, time
from pathlib import Path
sys.path.insert(0,'tools/mcbotty/scenarios')
sys.path.insert(0,'tools/mcbotty')
from click_latency import Relay

root = Path(__file__).parent
target = ('127.0.0.1',25732)
lock = threading.Lock()
hold = False
sent = blocked = 0
def event(stage):
    with (root/'timing.jsonl').open('a') as f:
        print(json.dumps(dict(stage=stage, mono_ns=time.monotonic_ns(), sent=sent, withheld=blocked)),file=f)

class OneSide(Relay):
    @staticmethod
    def write(sink,queue):
        global blocked,sent
        if sink.getpeername() == target:
            return Relay.write(sink,queue)
        while True:
            due,data=queue.get()
            try:
                if not data:
                    sink.shutdown(socket.SHUT_WR)
                    return
                queued=False
                while True:
                    with lock:
                        if not hold:
                            sink.sendall(data)
                            sent+=len(data)
                            break
                        if not queued:
                            blocked+=len(data)
                            event("first held buffer")
                            queued=True
                    time.sleep(.005)
            except OSError:
                return

assert not (root/'address').exists()
r=OneSide(target)
(root/'address').write_text(r.address)
event('ready')
while not (root/'done').exists():
    with lock:
        desired=(root/'hold').is_file()
        if desired!=hold:
            if desired:
                until=time.monotonic()+12
                blocked=0
            hold=desired
            event('gate closed' if hold else 'gate opened')
            if hold:
                (root/'ack').touch()
            else:
                (root/'ack').unlink(missing_ok=True)
        elif hold and time.monotonic()>until:
            event("timeout")
            (root/'hold').unlink(missing_ok=True)
    time.sleep(.005)
event("done")
