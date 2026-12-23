"""A small Minecraft RCON client for McBotty scenarios that need the server's side: positions, facts and setup.

python rcon.py --server-dir runs/qa-server-NAME COMMAND...
    Run one server command and print its reply.

It reads the port and password from the server folder's server.properties, refuses a server that does not listen on
loopback, and never prints or logs the password. Nothing here knows about any particular mod.
"""
import argparse
import socket
import struct
import subprocess
import sys
import time
from pathlib import Path

LOOPBACK = ("127.0.0.1", "localhost", "::1")
LOGIN, COMMAND, REPLY = 3, 2, 0
# The vanilla server splits a reply into packets of at most this many characters.
FRAGMENT = 4096


def properties(server_dir):
    values = {}
    for line in (Path(server_dir) / "server.properties").read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.lstrip().startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            values[key.strip()] = value.strip()
    return values


def listener(port, host="127.0.0.1"):
    """The id of the process listening on host:port, or None. Uses netstat on Windows and lsof elsewhere."""
    try:
        if sys.platform == "win32":
            lines = subprocess.run(["netstat", "-ano", "-p", "TCP"], capture_output=True, text=True, timeout=30).stdout
            for fields in (line.split() for line in lines.splitlines()):
                if len(fields) == 5 and fields[3] == "LISTENING" and fields[1] == f"{host}:{port}":
                    return int(fields[4])
            return None
        out = subprocess.run(["lsof", "-nP", f"-iTCP@{host}:{port}", "-sTCP:LISTEN", "-t"],
                             capture_output=True, text=True, timeout=30).stdout.split()
        return int(out[0]) if out else None
    except (OSError, subprocess.SubprocessError, ValueError):
        return None


def server_process(server_dir):
    """The process that listens on both this folder's game port and its RCON port, on loopback, or None.
    Holding both ports from a disposable folder's server.properties is what identifies the folder's own server."""
    values = properties(server_dir)
    host = values.get("server-ip") or ""
    if host not in ("127.0.0.1", "localhost"):
        return None
    game = listener(values.get("server-port", "25565"))
    return game if game is not None and game == listener(values.get("rcon.port", "25575")) else None


def packet(request_id, kind, text):
    body = struct.pack("<ii", request_id, kind) + text.encode("utf-8") + b"\x00\x00"
    return struct.pack("<i", len(body)) + body


class Rcon:
    def __init__(self, port, password, host="127.0.0.1", timeout=60):
        if host not in LOOPBACK:
            raise SystemExit(f"refusing a non-loopback RCON host: {host}")
        self.address = (host, int(port))
        self._password = password
        self.timeout = timeout
        self.sock = None
        self.next_id = 1

    @classmethod
    def for_server(cls, server_dir, timeout=60):
        values = properties(server_dir)
        if values.get("enable-rcon") != "true" or not values.get("rcon.password"):
            raise SystemExit(f"{server_dir} has no RCON enabled")
        host = values.get("server-ip") or ""
        if host not in LOOPBACK:
            raise SystemExit(f"refusing a server that does not listen on loopback only: server-ip={host!r}")
        return cls(values.get("rcon.port", "25575"), values["rcon.password"], host, timeout)

    def _read(self, timeout):
        self.sock.settimeout(timeout)
        size = struct.unpack("<i", self._exactly(4))[0]
        data = self._exactly(size)
        request_id, kind = struct.unpack("<ii", data[:8])
        return request_id, kind, data[8:-2].decode("utf-8", "replace")

    def _exactly(self, count):
        data = b""
        while len(data) < count:
            chunk = self.sock.recv(count - len(data))
            if not chunk:
                raise ConnectionError("RCON connection closed")
            data += chunk
        return data

    def connect(self):
        self.close()
        self.sock = socket.create_connection(self.address, timeout=self.timeout)
        self.sock.sendall(packet(self.next_id, LOGIN, self._password))
        request_id, _, _ = self._read(self.timeout)
        if request_id == -1:
            self.close()
            raise SystemExit("RCON refused the password in server.properties")
        self.next_id += 1

    def close(self):
        if self.sock is not None:
            try:
                self.sock.close()
            finally:
                self.sock = None

    def command(self, text):
        """Run one command and return its reply. If the server restarted since the last call, the stale connection
        fails before the command is sent, so it reconnects and sends it once."""
        for attempt in (0, 1):
            parts, sent = [], False
            try:
                if self.sock is None:
                    self.connect()
                request_id = self.next_id
                self.next_id += 1
                self.sock.sendall(packet(request_id, COMMAND, text))
                sent = True
                while True:
                    reply_id, _, part = self._read(self.timeout if not parts else 1.0)
                    if reply_id != request_id:
                        continue
                    parts.append(part)
                    if len(part) < FRAGMENT:
                        return "".join(parts)
            except socket.timeout:
                if parts:
                    return "".join(parts)
                raise
            except (ConnectionError, OSError):
                self.close()
                if sent or attempt:
                    raise

    def stop(self, timeout=180):
        """Send stop, which may close the connection before it replies, and wait until the server is gone."""
        try:
            self.command("stop")
        except (ConnectionError, OSError):
            pass
        self.close()
        return self.wait_stopped(timeout)

    def wait_ready(self, timeout=600):
        """Wait until the server answers RCON, which it does once the world has loaded."""
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            try:
                self.connect()
                return True
            except (ConnectionError, OSError):
                time.sleep(3)
        raise SystemExit("the server did not answer RCON in time")

    def wait_stopped(self, timeout=180):
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            try:
                socket.create_connection(self.address, timeout=2).close()
            except OSError:
                return True
            time.sleep(2)
        raise TimeoutError("the server still answers after stop")


def main(argv):
    parser = argparse.ArgumentParser(prog="rcon")
    parser.add_argument("--server-dir", required=True)
    parser.add_argument("--wait", action="store_true", help="wait for the server to answer first")
    parser.add_argument("command", nargs="+")
    args = parser.parse_args(argv)
    rcon = Rcon.for_server(args.server_dir)
    if args.wait:
        rcon.wait_ready()
    print(rcon.command(" ".join(args.command)))
    rcon.close()
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
