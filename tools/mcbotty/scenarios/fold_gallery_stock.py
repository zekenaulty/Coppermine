"""#478. Check stock in a live gallery with an already running disposable superflat server and client(s).

python tools/mcbotty/scenarios/fold_gallery_stock.py --evidence NEW_DIR --digest BUILD [--phase gravel]
Add --bravo runs/qa-client-visit478b for two visitors. Repeat --phase to select cases. Without phases,
run dirt, quarry, gravel and either automation (solo) or pair (two visitors). Gravel turns Ada on once
if needed and leaves that preference on for this QA player. Use --phase walk for the two lit exits. The server and clients stay running.

The ordinary gallery scenario supplies an external chunk ticket, the player's inventory ledger, the
real invitation and the return checks. The hopper control runs under that same ticket. Compare the
labelled client frames to the expected entry views in report.json. Server counts cannot prove rendering.
"""
import argparse
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from fold_gallery import BLOCK, GALLERY, WORLD, Gallery, require  # noqa: E402

DIRT, COBBLE, GRAVEL = "minecraft:dirt", "minecraft:cobblestone", "minecraft:gravel"
MARKED = COBBLE + "[minecraft:custom_data={sample:478}]"
ADA = "NeoForgeData.PlayerPersisted.CoppermineCopperline.FoldGalleryAda"
CONTROL = "268 80 264"
# A hopper east of each barrel feeds west. The power sources above both can be removed in one fill.
LINES = ((BLOCK, "265 80 264", "265 81 264"), (CONTROL, "269 80 264", "269 81 264"))
SCENES = {"dirt": (DIRT, 1, 1), "quarry": (COBBLE, 64, 45), "gravel": (GRAVEL, 64, 1)}


class StockGallery(Gallery):
    arrival_frame = "stock-aisle"

    def tick(self):
        return int(re.search(r"\d+", self.run("time query gametime")).group())

    def count(self, pos, item):
        # A copper barrel has 45 slots. All fit inside the vanilla container.* range.
        reply = self.run(f"execute if items block {pos} container.* {item}")
        if reply.startswith("Test failed"):
            return 0
        match = re.search(r"count: (\d+)", reply)
        require(match and reply.startswith("Test passed"), f"could not count {item} in {pos}: {reply}")
        return int(match[1])

    def contents(self, pos, expected):
        """Count every unit and each requested subset. Keep the serialized slot layout for exact comparisons."""
        actual = {item: self.count(pos, item) for item in expected}
        self.record("counts", block=pos, expected=expected, actual=actual)
        require(actual == expected, f"{pos} expected {expected}, found {actual}")
        if not actual["*"]:
            return "[]"
        reply = self.run(f"data get block {pos} Items")
        items = reply.partition("block data: ")[2].strip()
        require(items.startswith("[") and items.endswith("]"), f"incomplete Items at {pos}: {reply}")
        return items

    def no_drops(self, *visitors):
        require(self.check(f"in {WORLD} positioned 264 80 264 unless entity @e[type=minecraft:item,distance=..16]"),
                "a drop appeared beside the outside fixtures")
        for key in visitors:
            player = self.players[key].name
            self.world(player, GALLERY, timeout=0)
            require(self.check(f"at {player} unless entity @e[type=minecraft:item,distance=..32]"),
                    f"a drop appeared in {player}'s cell")
        self.record("no-drops", visitors=visitors)

    def empty(self, pos):
        # Reset only after capturing the preceding case. Never break a stocked barrel.
        self.run(f"data modify block {pos} Items set value []")
        self.contents(pos, {"*": 0})

    def put(self, pos, slot, item, quantity):
        self.run(f"item replace block {pos} container.{slot} with {item} {quantity}")

    def captions(self):
        player = self.pair.alpha
        self.world(player.name, WORLD, timeout=0)

        def enabled():
            present = self.run(f"execute if data entity {player.name} {ADA}")
            if present.startswith("Test failed"):
                return False
            require(present.startswith("Test passed"), f"uncertain Ada setting, refusing to toggle: {present}")
            reply = self.run(f"data get entity {player.name} {ADA}")
            value = re.search(r"([01])b\s*$", reply)
            require(value, f"uncertain Ada setting, refusing to toggle: {reply}")
            return value[1] == "1"

        already = enabled()
        mark = player.chat_mark()
        if not already:
            player.act(self.phase, "command", "coppermine fold ada")
            time.sleep(.6)
            require(enabled(), "Ada did not turn on")
        self.record("captions", already_on=already, chat=player.chat_since(mark))

    def gravel(self, landing):
        player = self.pair.alpha
        name = player.name

        def footing():
            require(self.server.pos(name) == landing, "gravel moved the player")
            require(self.check(f"at {name} if block ~ ~-1 ~ minecraft:polished_deepslate"),
                    "missing physical aisle floor")
            return {key: self.run(f"data get entity {name} {key}") for key in ("Health", "FallDistance")}

        before = footing()
        # The look and frame calls themselves can take seconds. Log actual ticks and skip a missed cue.
        player.act(self.phase, "look", 0, 65)
        start = self.tick()
        for target, label in ((0, "first-look"), (47, "floor"), (127, "after-pause")):
            elapsed = self.tick() - start
            if label == "floor" and elapsed >= 80:
                continue
            if elapsed < target:
                player.act(self.phase, "settle", target - elapsed)
            at = self.tick()
            file = player.frame(f"gravel-{label}")
            self.record(label, frame=str(file), tick_window=[at - start, self.tick() - start])
        rotation = self.run(f"data get entity {name} Rotation")
        pitch = re.search(r",\s*([-\d.]+)f\]", rotation)
        require(pitch and float(pitch[1]) >= 40, f"camera never looked down: {rotation}")
        after = footing()
        self.record("footing", before=before, after=after, position=landing, rotation=rotation)
        require(before == after, "gravel changed health or fall distance")

    def walk(self):
        """Walk to the far light. Check a second visit by leaving through the near one."""
        s = self.pair.alpha
        self.empty(BLOCK)
        self.put(BLOCK, 0, GRAVEL, 64)
        expected = {"*": 64, GRAVEL: 64}
        original = self.contents(BLOCK, expected)
        self.captions()
        for key, direction in (("key.forward", 1), ("key.back", -1)):
            if direction < 0:
                self.phase = "walk-near"
            start = self.enter()
            if direction > 0:
                s.act(self.phase, "look", 0, 62)
                s.act(self.phase, "settle", 128)
                self.frame("alpha", "reply")
                s.act(self.phase, "look", 0, 0)
            began = self.tick()
            farthest = 0
            try:
                s.act(self.phase, "key", key, "down")
                while True:
                    pos = self.server.pos(s.name)
                    if abs(pos[0] - start[0]) > 1:  # both return tiles lie outside the aisle
                        break
                    farthest = max(farthest, (pos[2] - start[2]) * direction)
                    require(self.tick() - began < 900, "walk stalled")
                    time.sleep(.12)
            finally:
                s.act(self.phase, "key", key, "up")
            self.record("walked", key=key, distance=farthest, ticks=self.tick() - began)
            require(farthest > (16 if direction > 0 else 0), "did not walk toward the exit")
            self.returned()
            require(self.contents(BLOCK, expected) == original, "walking changed stock")
            self.no_drops()
        self.phase = "walk"
        self.empty(BLOCK)

    def solo(self):
        if self.phase == "walk":
            self.walk()
            return
        if self.phase == "automation":
            self.hoppers(paired=False)
            return
        item, count, slots = SCENES[self.phase]
        self.empty(BLOCK)
        for slot in range(slots):
            self.put(BLOCK, slot, item, count)
        expected = {"*": slots * count, item: slots * count}
        original = self.contents(BLOCK, expected)
        if self.phase == "gravel":
            self.captions()
        self.record("entry-view", player=self.pair.alpha.name, expected={item: slots * count})
        landing = self.enter()
        if self.phase == "gravel":
            self.gravel(landing)
        self.no_drops("alpha")
        self.exit()
        self.returned()
        require(self.contents(BLOCK, expected) == original, "the visit changed a stack or slot")
        self.no_drops()
        self.empty(BLOCK)

    def paired(self):
        self.hoppers(paired=True)

    def hoppers(self, paired):
        self.run(f"setblock {CONTROL} coppermine:copper_barrel[facing=north]")
        original = {"*": 1, DIRT: 1}
        feed = {"*": 10, COBBLE: 10, MARKED: 4}
        final = {"*": 11, DIRT: 1, COBBLE: 10, MARKED: 4}
        old_view = {"Dirt": 1}
        new_view = {"Dirt": 1, "Cobblestone": 6, "Cobblestone #1": 4}
        for barrel, hopper, power in LINES:
            self.empty(barrel)
            self.put(barrel, 0, DIRT, 1)
            self.run(f"setblock {power} minecraft:redstone_block")
            self.run(f"setblock {hopper} minecraft:hopper[facing=west,enabled=false]")
            require(self.check(f"if block {hopper} minecraft:hopper[facing=west,enabled=false]"), "unlocked feed")
            self.put(hopper, 0, COBBLE, 6)
            self.put(hopper, 1, MARKED, 4)

        def ledger(moved):
            stock, cargo = (final, {"*": 0}) if moved else (original, feed)
            lines = [(self.contents(barrel, stock), self.contents(hopper, cargo)) for barrel, hopper, _ in LINES]
            require(lines[0] == lines[1], "the visited and untouched lines differ in slots or components")
            return lines[0]

        ledger(False)
        self.no_drops()
        self.record("entry-view", player=self.pair.alpha.name, expected=old_view)
        first = self.enter()
        began = self.tick()
        self.run("fill 265 81 264 269 81 264 minecraft:air replace minecraft:redstone_block")
        deadline = time.monotonic() + 15
        while True:
            # These reads are sequential. Compare final contents exactly, not instantaneous transfer speeds.
            remaining = [self.count(hopper, "*") for _, hopper, _ in LINES]
            self.record("hopper-progress", ticks=self.tick() - began, visited=remaining[0], control=remaining[1])
            if not any(remaining):
                break
            require(time.monotonic() < deadline, "an outside hopper stalled")
            time.sleep(.4)
        result = ledger(True)
        self.no_drops("alpha")
        if paired:
            self.record("entry-view", player=self.pair.bravo.name, expected=new_view)
            second = self.enter("bravo")
            require(math.dist(first, second) >= 2048, "the visitors share a cell")
            self.record("simultaneous", alpha=first, bravo=second, old_view=old_view, new_view=new_view)
            self.no_drops("alpha", "bravo")
        self.frame("alpha", "original-after-hoppers")
        self.exit()
        self.returned()
        if paired:
            self.world(self.pair.bravo.name, GALLERY, timeout=0)
            require(self.server.pos(self.pair.bravo.name) == second, "Alpha's exit moved Bravo")
            self.exit("bravo")
            self.returned("bravo")

        # A new invitation, receipt and view for the original visitor. Keep its frames separate.
        phase = self.phase
        self.phase = f"{phase}-reentry"
        self.record("entry-view", player=self.pair.alpha.name, expected=new_view)
        self.enter()
        self.no_drops("alpha")
        self.exit()
        self.returned()
        self.phase = phase
        require(result == ledger(True), "a later visit changed the controlled transfer")
        self.no_drops()
        for barrel, _, _ in LINES:
            self.empty(barrel)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--alpha", default="runs/qa-client-visit478")
    parser.add_argument("--bravo", help="second running client, e.g. runs/qa-client-visit478b")
    parser.add_argument("--server", default="runs/qa-server-visit478")
    parser.add_argument("--digest", help="build under test")
    parser.add_argument("--evidence", required=True, type=Path)
    parser.add_argument("--phase", action="append", choices=(*SCENES, "walk", "automation", "pair"))
    args = parser.parse_args()
    args.heap = None
    phases = args.phase or [*SCENES, "pair" if args.bravo else "automation"]
    if not Path(args.server).name.startswith("qa-server-"):
        parser.error("use a disposable qa-server folder")
    if (args.evidence / "report.json").exists() or len(set(phases)) != len(phases):
        parser.error("use a fresh evidence folder for each run and select each phase once")
    if "pair" in phases and not args.bravo:
        parser.error("--phase pair requires --bravo")
    gallery = StockGallery(args)
    try:
        gallery.execute(phases)
    except (Exception, SystemExit) as error:
        gallery.record("failed", error=str(error))
        raise
    finally:
        try:
            if gallery.pinned:
                gallery.run("forceload remove 264 264")
        finally:
            gallery.server.rcon.close()


if __name__ == "__main__":
    main()
