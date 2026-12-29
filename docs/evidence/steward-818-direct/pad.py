"""One input, one PNG. Keep this file and the socket in a fresh private directory."""
import json
from pathlib import Path
import socket
import sys

root = Path(__file__).resolve().parent
try:
    with socket.socket(socket.AF_UNIX) as sock:
        sock.settimeout(35)
        sock.connect(str(root / "input"))
        sock.sendall(json.dumps(sys.argv[1:]).encode())
        sock.shutdown(socket.SHUT_WR)
        result = sock.recv(128).decode()
    print(root / result if result.endswith(".png") else result)
except OSError:
    print("No frame available.")
