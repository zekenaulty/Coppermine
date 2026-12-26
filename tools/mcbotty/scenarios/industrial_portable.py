"""#484. Compare an equipped and placed Advanced Refinery through removal, death and recovery.

Run last on a fresh disposable flat server. Reserve x=106..124, z=80..92 on the
stone platform at y=99. Use one Survival client with empty bag and offhand and
only the standard empty starter Belt. Pass its McBotty ui.Session for actual
hand swaps.
Leave both machines and their finished trays available for inspection.
"""
import re
import time

PLANT = "121 100 86"
BELT = "coppermine:work_belt"
MILL = "coppermine:industrial_heavy_water_mill"
RAW, DONE = "minecraft:kelp", "minecraft:dried_kelp"
MARKER = "minecraft:amethyst_shard"
BOX = "type=item,x=106,y=99,z=80,dx=18,dy=6,dz=12"
DROP = BOX + ',nbt={Item:{id:"' + BELT + '"}}'
ID = (484, 106, 100, 86)
PORTABLE, STATIONARY = 13, 29


def _module(count):
    # Fixed trays avoid source rolls. Unlike the belt's internal fan, the placed
    # refinery needs a separately supplied heat source directly below the block.
    return ('{NoCobble:1b,NoDeepslate:1b,NoRefining:1b,'
            'Water:{Fluid:{id:"minecraft:water",amount:1000}},'
            'Lava:{Fluid:{id:"minecraft:lava",amount:1000}},'
            'WaterEngines:{Rpm:16,Mills:[{id:"' + MILL + '",count:1}]},'
            'TrayIn:{Size:9,Items:[{Slot:0,id:"' + RAW + '",count:' + str(count) + '}]}}')


def _require(ok, message):
    if not ok:
        raise RuntimeError("Portable refinery: " + message)


def _wait(read, ready, what, seconds=20):
    deadline = time.monotonic() + seconds
    while True:
        value = read()
        if ready(value):
            return value
        _require(time.monotonic() < deadline, f"{what} timed out, last observation {value!r}")
        time.sleep(.25)


def _count(text, item, key="count"):
    """Only plain stacks are seeded. Reject unfamiliar or truncated stack layouts."""
    needle = f'id: "{item}"'
    entries = [s for s in re.findall(r"\{[^{}]*\}", text) if needle in s]
    amounts = [re.search(rf"\b{key}: (\d+)(?=[,}}])", s) for s in entries]
    _require(len(entries) == text.count(needle) and all(amounts), f"unreadable {item} in {text}")
    return sum(int(match[1]) for match in amounts)


def _sample(text, portable):
    """One server snapshot covers the tray, paid kiln bay, products and stock."""
    expected = PORTABLE if portable else STATIONARY
    _require(text.startswith("{") and text.endswith("}"), f"incomplete snapshot {text}")
    _require(_count(text, MILL) == 1 and re.search(r"\bRpm: 16(?=[,}])", text), f"engine missing or changed {text}")
    for fluid in ("water", "lava"):
        _require(_count(text, "minecraft:" + fluid, "amount") == 1000, f"lost {fluid}: {text}")
    row = {"raw": _count(text, RAW), "dried": _count(text, DONE), "rpm": 16, "mills": 1,
           "water_mb": 1000, "lava_mb": 1000}
    _require(row["raw"] + row["dried"] == expected, f"tray ledger {row}, expected {expected}: {text}")
    timer = re.search(r"\bHeatWork: ([\d.]+)f", text)
    row["work"] = float(timer[1]) if timer else 0
    if row["work"]:
        _require(row["raw"] == expected and "TrayBay:" in text and "KilnBay:" in text,
                 f"heat without a paid tray {text}")
    if row["dried"]:
        tray = re.search(r"TrayOut: (\{(?:[^{}]|\{[^{}]*\})*\})", text)
        _require(tray and _count(tray[1], DONE) == expected and not row["work"],
                 f"cooked items did not reach the output tray {text}")
    if portable:
        identity = re.search(r"BeltId: \[I;\s*([0-9, ]+)\]", text)
        _require(identity and tuple(map(int, identity[1].split(","))) == ID and "BeltRunning: 1b" in text,
                 f"wrong belt or missing run setting {text}")
        # The one-item Type sample is a key. Quantity is the real balance.
        _require(re.findall(r"Quantity: (\d+)", text) == ["137"] and _count(text, MARKER) == 1,
                 f"unexpected counted supplies {text}")
        row.update(belt_id=list(ID), running=True, shards=137)
    return row


def run(cmd, name, note, session):
    """cmd returns one English RCON reply. Serialize all reads across the entire QA server."""
    def expect(command, prefix):
        reply = cmd(command)
        _require(reply.startswith(prefix), f"{command} returned {reply!r}")
        return reply[len(prefix):].strip()

    def player(path):
        return expect(f"data get entity {name} {path}", f"{name} has the following entity data: ")

    def carried(item):
        reply = cmd(f"clear {name} {item} 0")
        if "No items were found" in reply:
            return 0
        found = re.match(r"Found (\d+) ", reply)
        _require(found, f"unknown count of {item}: {reply}")
        return int(found[1])

    def placed():
        return _sample(expect(f"data get block {PLANT} CopperlineRefiner",
                              f"{PLANT.replace(' ', ', ')} has the following block data: "), False)

    path = 'Inventory[{id:"' + BELT + '"}]'

    def slot():
        return int(player(path + ".Slot").removesuffix("b"))

    def belt():
        return _sample(player(path + '.components."minecraft:custom_data"'), True)

    def compare(phase):
        record = {"tick": int(expect("time query gametime", "The time is ")), "slot": slot(),
                  "belt": belt(), "placed": placed(), "belts": carried(BELT)}
        note("portable_" + phase, record)
        _require(record["belts"] == 1 and not any(carried(i) for i in (RAW, DONE, MARKER, MILL)),
                 f"{phase}: loose materials or unexpected belt count {record}")
        expect(f"execute if entity @e[{BOX}]", "Test failed")
        return record

    def switch(to_offhand):
        index = slot()
        _require(0 <= index < 9 if to_offhand else index == -106, f"unexpected belt slot {index}")
        _require(not session.screen_class(), f"close {session.screen_class()} before swapping")
        if to_offhand:
            session.act("select-refinery", "key", f"key.hotbar.{index + 1}", "click")
            _wait(lambda: player("SelectedItemSlot"), lambda v: v == str(index), "select belt")
        session.act("swap-refinery", "key", "key.swapOffhand", "click")
        _wait(slot, lambda v: v == -106 if to_offhand else 0 <= v < 9, "move refinery belt")

    def death():
        previous = {}
        for rule in ("keepInventory", "doImmediateRespawn"):
            reply = cmd("gamerule " + rule)
            value = re.search(r"\b(true|false)$", reply)
            _require(value and rule in reply, f"cannot read {rule}: {reply}")
            previous[rule] = value[1]
        try:
            for rule, value in (("keepInventory", "false"), ("doImmediateRespawn", "true")):
                cmd(f"gamerule {rule} {value}")
                _require(cmd(f"gamerule {rule}").endswith(value), f"cannot set {rule}")
            time.sleep(.4)
            expect(f"kill {name}", "Killed ")
            _wait(lambda: cmd(f"data get entity {name} Health"),
                  lambda v: v.startswith(name + " has the following entity data: ") and
                  float(v.rsplit(" ", 1)[1].removesuffix("f")) > 0, "Survival respawn", 45)
            expect(f"tp {name} 119.5 100 81.5", "Teleported ")
            _wait(lambda: cmd(f"execute if entity @e[{DROP}]"), lambda v: v.startswith("Test passed"),
                  "recoverable belt drop")
            ground = cmd(f"execute as @e[{BOX}] run data get entity @s Item.id")
            _require(ground.count(f'"{BELT}"') == 1 and not any(f'"{item}"' in ground for item in
                     (RAW, DONE, MARKER, MILL)) and carried(BELT) == 0, f"death ledger {ground!r}")
            dropped = cmd(f'data get entity @e[{DROP},limit=1] Item.components."minecraft:custom_data"')
            _require(" has the following entity data: " in dropped, f"missing dropped belt {dropped}")
            result = _sample(dropped.split(" has the following entity data: ", 1)[1], True)
            note("portable_death", {"ground_belts": 1, "carried_belts": 0, "belt": result, "placed": placed()})
            # Recover the belt first so it lands in the hotbar even if the armor also fell.
            cmd(f"tp @e[{DROP}] {name}")
            _wait(lambda: carried(BELT), lambda n: n == 1, "real belt pickup")
            cmd(f"tp @e[{BOX}] {name}")
            _wait(lambda: cmd(f"execute if entity @e[{BOX}]"), lambda v: v.startswith("Test failed"),
                  "remaining drops picked up")
            return result
        finally:
            for rule, value in previous.items():
                cmd(f"gamerule {rule} {value}")

    _require(re.fullmatch(r"[A-Za-z0-9_]{1,16}", name), "expected a single named client")
    expect(f"execute if entity @a[name={name},gamemode=survival]", "Test passed")
    expect(f"tp {name} 111.5 104 86.5", "Teleported ")
    _wait(lambda: cmd(f"execute if loaded {PLANT}"), lambda v: v.startswith("Test passed"), "load platform")
    cmd("fill 106 98 80 124 99 92 minecraft:stone keep")
    expect(f"tp {name} 111.5 100 86.5", "Teleported ")
    expect(f"execute if block {PLANT} minecraft:air", "Test passed")
    expect(f"execute if entity @e[{BOX}]", "Test failed")
    # Separate the death drops from the refinery's automatic item intake.
    for edge in ("108 100 83 114 102 83", "108 100 89 114 102 89",
                 "108 100 84 108 102 88", "114 100 84 114 102 88"):
        cmd(f"fill {edge} minecraft:glass keep")
    _require(not any(carried(i) for i in (RAW, DONE, MARKER, MILL)), "use an empty bag")
    if carried(BELT):
        starter = player(path)
        _require(slot() == -106 and re.search(r"Pages: 1\b", starter) and "Quantity:" not in starter
                 and "BeltRefinery" not in starter and "BeltTable" not in starter, "need empty starter offhand")
    else:
        cmd(f"curios replace belt 0 {name} with minecraft:air")
    note("portable_seed", {"client": name, "hand_swap": "McBotty",
                           "input_kelp": [PORTABLE, STATIONARY], "shards": 137, "mill": MILL, "placed": PLANT})
    expect("setblock 121 99 86 minecraft:lava", "Changed the block")
    expect(f"setblock {PLANT} coppermine:advanced_refinery", "Changed the block")
    expect(f"data modify block {PLANT} CopperlineRefiner set value " + _module(STATIONARY), "Modified block data")
    data = ('{BeltFormat:1,Pages:1,BeltId:[I;' + ",".join(map(str, ID)) + '],BeltRunning:1b,'
            'Stock:[{Slot:0,Quantity:137,Type:{id:"' + MARKER + '",count:1}}],'
            'BeltRefinery:' + _module(PORTABLE) + '}')
    cmd(f"item replace entity {name} weapon.offhand with {BELT}[minecraft:custom_data={data}]")
    _wait(placed, lambda s: s["work"] > 0, "placed kiln boarding")
    _wait(belt, lambda s: s["work"] > 0, "offhand kiln boarding")
    active = compare("active")
    switch(False)
    paused = compare("removed")
    _wait(placed, lambda s: s["work"] < paused["placed"]["work"] - 5, "placed-only progress")
    held = compare("held")
    _require(active["slot"] == -106 and paused["belt"] == held["belt"] and
             0 < held["belt"]["work"] <= active["belt"]["work"], "inactive belt continued working")
    switch(True)
    _wait(belt, lambda s: 0 < s["work"] < held["belt"]["work"], "resumed paid heat")
    resumed = compare("resumed")
    dropped = death()
    recovered = compare("recovered")
    _require(0 < dropped["work"] <= resumed["belt"]["work"] and dropped == recovered["belt"],
             "death reset or changed paid work")
    switch(True)
    _wait(belt, lambda s: 0 < s["work"] < dropped["work"], "recovered kiln progress")
    _wait(belt, lambda s: s["dried"] == PORTABLE, "finished portable tray", 90)
    _wait(placed, lambda s: s["dried"] == STATIONARY, "finished placed tray", 90)
    return compare("finished")
