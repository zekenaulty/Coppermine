"""#389: server_profile_jei.py's phases against a server unpacked from the exported pack, not the dev server.

python scenarios/exported_pack_modes.py --run runs/export-NAME --client runs/qa-client-NAME --digest DIGEST
                                        --evidence EVIDENCE_DIR [--phases normal,expert,easy,extreme,back]
First build and check the pack: scripts/guidance.py build, then scripts/check_demo_export.py --eula-file FILE. The check
unpacks the ZIP into a new runs/export-* folder. Copy that folder to runs/export-NAME without its world, and put a QA
server's server.properties in it for the flat world, loopback ports and RCON. RUN may be in another checkout; the server
starts from the checkout that holds it, on the plain MDK, with only the packed jar and the pack's pinned mods.
DIGEST is the client's staged jar; build it from the commit the pack was built from. Stop the server afterwards through
rcon.py.
"""
import argparse
import subprocess
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import server_profile_jei  # noqa: E402
from two_players import Server  # noqa: E402


def launch(self):
    self.launches += 1
    run = self.dir.resolve()
    wrapper = ["cmd", "/c", "gradlew.bat"] if sys.platform == "win32" else ["sh", "gradlew"]
    with open(self.evidence.parent / f"{self.evidence.name}-server-{self.launches}.log", "w", encoding="utf-8") as out:
        subprocess.Popen(wrapper + ["--offline", "--project-cache-dir", ".gradle/export-check", "runServer",
                                    f"-PcopperExportRun={run.name}", "--console=plain"],
                         cwd=run.parents[1], stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL)
    time.sleep(10)
    self.rcon.wait_ready(900)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    for name in ("run", "client", "digest", "evidence"):
        parser.add_argument(f"--{name}", required=True)
    parser.add_argument("--phases", default="normal,expert,easy,extreme,back")
    args = parser.parse_args()
    Server.launch = launch
    for phase in args.phases.split(","):
        server_profile_jei.run(argparse.Namespace(client=args.client, server=args.run, digest=args.digest, heap=None,
                                                  evidence=args.evidence, phase=phase))
        print("PHASE", phase, "done", flush=True)
