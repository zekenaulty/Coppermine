"""Validate the unfiltered NeoForge server log captured by CI, before log upload."""
import json
import re
import sys
from pathlib import Path

import production_benchmark as benchmark

# Reviewed #615 (118447ea), Actions 51901955143/job/160467247667. Keep full names including
# numbered shards. Review both floors when retiring, moving or making tests optional.
# #613 isolates ten Foundry tests and one claim transfer. Preserve the earlier batch floors.
# #285 adds the requester move and undo check in home_move_requester.
# #745 adds three checks for suspended terrain and retained undo in home_terrain.
# #784 adds three processing trials and the sealed grate check.
# #784 adds seven claim, conversion and drive checks in mill_upgrade.
# #781 covers the station supply planner and its kiln and Artisan example.
# #784 adds twenty workshop upgrade and live production checks.
# #786 and #796 add four ocean floor and four village spacing checks.
# #784 adds eleven work surface, assembly bench and recovery tests.
# #784 adds four alternative, shared power and safety checks.
# #781 adds eight placed construction worker checks.
# #775 adds six filtered drawer pickup and queued click checks.
# #784 adds five heat and hopper cases and a full-stack refinery comparison.
# #784 adds four payment cases and a two-workshop shipping trial.
# #784 checks immediate guard loss on washer activation and kiln ignition.
# #784 adds eleven blast heat and recovery cases plus one isolated fire spread check.
# #784 adds six sawmill supply and order checks.
# #784 adds nine wash-house supply, recovery and outlet checks.
# #784 adds seven assisted construction and independent workshop checks.
# #784 adds the Assay upper barrel control and redstone interruption.
# #784 adds eight Mixing House checks including both second-pair bills.
# #784 checks rack loss between the two legs of an Assay charge.
# #784 adds four press and Clockworks delivery, cost and interruption checks.
# #784 adds two mill growth, six recovery comparisons and two interruption checks.
# #807 adds eleven mobile construction, path and refund checks.
# #784 checks the mobile mixer socket, blocked refund and player heater.
# #813 checks packet registration guards and FTB login and preview encoding.
# #811 adds 6 accounting, 3 preview, 3 masonry and 16 courier checks.
# #784 adds five floor mill, legacy sheet and mixed-layout checks.
# #784 adds one fitting shortage check across loose and worn supplies.
# #784 adds two fitting checks for signal polarity and pulse state.
# #784 checks eight resident and noticeboard commission routes.
# #810 adds nine checks for saw and press supplies and safe local overrides.
# #810 adds five plank delivery and competition checks.
# #784 adds three garden checks and one rotated workshop sample check.
# #883 covers six starter machines and a personal press upgrade.
# #891 adds five early rotation, protection and drive checks.
# #887 adds 33 workshop drive and four gearbox checks.
# #810 adds three two-workshop casing and independent supply checks.
# #890 covers five Pavilion plan checks and one Artisan build.
# #884 adds eight checks for building access, placement vetoes, replacement, migration and upgrade previews.
# #784 adds four Crushing House drive, inspection, construction and storage checks.
# #834 adds thirteen conduit reconnect checks.
# #905 adds two quest requirement checks.
# #907 exercises six upgraded storage paths and two heated Basin paths.
# #895 adds four checks for the last wand use, copper service and retained progress.
# #902 checks five independent workshop, blueprint and commission paths.
# #903 checks four legacy Millstone feedback and privacy paths.
# #810 sends only Iron Fines from a mixed Crushing House barrel to the Wash House.
# #810 sends loose Washed Iron Grain between two guarded Tier III workshops.
# #810 runs both connections together and holds the second gravel batch at wash collection.
# #899 checks seven paths through per-material firearm progression and legacy saves.
# #784 keeps the wash feed working around the Tier IV metal barrel.
# #810 checks the Blast House iron reserve through two alloy batches and a hand withdrawal.
# #784 checks the conditional wash feed tip at the Tier IV metal barrel.
# #903 checks six in-place mill recovery, access and continuity paths.
# #944 checks architectural covers, workshop registration and solar heat paths.
# #939 checks straight workshop drives, fan direction, billing and upgrades.
# #935 adds thirteen kiln, press and sheet credit checks.
# #873 covers fresh Milling House prints, both branches and Builder recovery.
# #873 checks private revisions, original sites, utilities, payment and live drive validation.
# #950 checks the workshop directory and remote access limits.
# #873 checks 24 additional standard drawings and cross-family locks.
# #954 checks accessory payments, legacy history and all three equipped effects.
# #873 checks all six private workshop starters and 26 earned drawings.
# #955 compares belt and bag Shift-clicks on 35 menus and covers the switch's clicks, cursor and exclusions.
# #955 fills recipe grids from the worn belt through JEI's plan.
# #952 checks JEI guidance for fabrication and shelf conditions.
# #965 covers nine native precision cases and a shared-barrel press run.
# #971 checks four workshop connection and recipe cases.
# #971 adds six returned commissioning plan cases after Pressing House activation.
# #971 adds seven Mixer order checks and three linked build and Ledger checks.
# #971 adds 16 Sawmill route, supply, building and recovery cases. One existing rotation case moves to sawmill_build.
# #638 adds five kept-route and seven extraction stage checks.
# #971 covers Wash setup, covered connections and site identity, access, split, firing, recovery, delivery and drives.
# #971 adds four Service and five scheduled, hopper and external Assay controls.
# #834 and #638 add two Omni Tool region and two running extraction stage cases.
# #971 checks eight workshop cases with multiple machine faces or rules per arm.
# #971 adds 150 Builder construction, delivery, refusal, upgrade, raised, private and Crushing House cases.
# #781 and #971 add 31 station manufacturing checks and 30 assigned workshop builds and payment checks.
# #998 adds ten damage, dragon part, protection, End Crystal and Wither cases, nine solar and belt charging cases and three reload cases.
# #971 adds Wash V heat, credit, two stocked builds and eight one-barrel manufacture and delivery cases.
# #997 checks that each Rotor Harness refusal names its own next step.
# #971 adds sixteen Sawmill drive choices, installation, recovery and paid delivery checks.
# #1007 adds four armor curve checks: the reported helmet, metal-priced milestones, custom curves and live hits.
MIN_REQUIRED = 3023
BATCHES = json.loads((Path(__file__).parent / "fixtures/gametest_batches.json").read_text(encoding="utf-8"))
BATCH = re.compile(r"Running test batch '([^']+)' \((\d+) tests\)\.\.\.")
# ChunkMap, MinecraftServer, IOWorker and EntityStorage each log their own failed chunk writes.
BROKEN = re.compile(r"java\.lang\.OutOfMemoryError|/ERROR\] \[minecraft/\w+\]: "
                    r"Failed to (?:save chunk|store chunk|store entity chunk|synchronize chunks)")
MARKERS = (
    re.compile(r"(\d+) tests are now running at position "),
    re.compile(r"=+ (\d+) GAME TESTS COMPLETE IN "),
    re.compile(r"All (\d+) required tests passed(?: :\))?$"),
)


def check(lines):
    counts = []
    sizes = {}
    reports = []
    for line in lines:
        # Any logger can report it, and the server can still print its passing summary first.
        if BROKEN.search(line):
            raise ValueError(f"Server ran out of memory or lost a chunk: {line.strip()}")
        prefix, marker, message = line.partition("]: ")
        if not marker:
            continue
        message = message.strip()
        # Keep evidence inside this run. Progress banners and other loggers cannot fill a gap.
        if len(counts) == 1:
            if prefix.endswith("[minecraft/GameTestRunner") and message.startswith("Running test batch "):
                match = BATCH.fullmatch(message)
                if not match or int(match[2]) == 0:
                    raise ValueError(f"Malformed GameTest batch: {message}")
                # A repeat can run a subset (defaultBatch:0 runs 50, then 1 on 80065057).
                name = match[1]
                sizes[name] = max(sizes.get(name, 0), int(match[2]))
            if prefix.endswith(benchmark.LOGGER) and message.startswith(benchmark.MARKER):
                reports.append(line.rstrip())
        if not prefix.endswith("[minecraft/GameTestServer"):
            continue
        if "required tests failed" in message or "Game test server crashed" in message:
            raise ValueError(message)
        for index, pattern in enumerate(MARKERS):
            match = pattern.match(message)
            if match:
                if index != len(counts):
                    raise ValueError(f"Repeated or out-of-order GameTest summary: {message}")
                counts.append(int(match[1]))
                break
    if len(counts) != len(MARKERS) or len(set(counts)) != 1 or counts[0] < MIN_REQUIRED:
        raise ValueError(f"Expected one full run of at least {MIN_REQUIRED} required tests. "
                         f"Observed counts (started, completed, passed): {counts}")
    short = [f"{name} ({sizes.get(name, 0)}/{minimum})" for name, minimum in BATCHES.items()
             if sizes.get(name, 0) < minimum]
    if short:
        raise ValueError("Missing or smaller GameTest batches: " + ", ".join(short))
    if sum(sizes.values()) != counts[0]:
        raise ValueError(f"GameTest batches account for {sum(sizes.values())} of {counts[0]} tests")
    found = benchmark.reports("\n".join(reports), strict=True)
    benchmark.require_scenarios(found, json.loads(benchmark.BASELINE.read_text(encoding="utf-8")))
    return counts[0]


if __name__ == "__main__":
    try:
        with Path(sys.argv[1]).open(encoding="utf-8", errors="replace") as log:
            print(f"Verified {check(log)} required GameTests from start to finish.")
    except ValueError as error:
        sys.exit(str(error))
