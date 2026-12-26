"""Iron worksheet for #484. The three quantities are raw piles, washed piles and ingots.

Only plain iron stock is permitted here. A fresh, unskilled refinery with no cog cores
takes one fines pile, reserves two washed piles, then cooks both into ingots. The
operating fluid charges and the heat source are not ingredients. See industrial_endurance.
"""
from collections import Counter
import re

RAW = "coppermine:iron_fines_pile"
WASHED = "coppermine:washed_iron_grain_pile"
IRON = "minecraft:iron_ingot"
TYPES = (RAW, WASHED, IRON)
LANES = (100, 104)
TABLE = "102 100 102"
SINKS = ("100 100 102", "104 100 102")
PLANT = "coppermine:advanced_refinery"
MILL = "coppermine:industrial_heavy_water_mill"
SHAFT = "create:shaft[axis=z]"


def require(test, message):
    if not test:
        raise RuntimeError(message)


def stocks(text):
    """Project Table type samples are keys. Count Quantity only once, regardless of field order."""
    require(text.count("{") == text.count("}") and text.count("[") == text.count("]"), "truncated inventory")
    result = Counter()
    for entry in re.findall(r'\{[^{}]*Type: \{[^{}]*\}[^{}]*\}', text):
        item = re.search(r'id: "([^"]+)"', entry)
        quantity = re.search(r'Quantity: (\d+)(?=[L]?[},])', entry)
        require(item and quantity, f"Malformed drawer group: {entry}")
        if item[1] in TYPES:
            result[item[1]] += int(quantity[1])
        text = text.replace(entry, "", 1)
    require("Quantity:" not in text, "Unsupported drawer data")
    seen = 0
    for entry in re.findall(r'\{[^{}]*\}', text):
        item = re.search(r'id: "([^"]+)"', entry)
        require(item or "count:" not in entry, "missing stock id")
        if item and item[1] in TYPES:
            seen += 1
            count = re.search(r'count: (\d+)(?=[},])', entry)
            require(count, f"Missing stack quantity: {entry}")
            result[item[1]] += int(count[1])
    require(seen == sum(text.count(f'"{item}"') for item in TYPES), "Unexpected nested iron stack")
    return result


def units(stock):
    return 2 * stock.get(RAW, 0) + stock.get(WASHED, 0) + stock.get(IRON, 0)


def read(cmd, pos, key=""):
    data = cmd(f"data get block {pos} {key}".rstrip())
    prefix = f"{pos.replace(' ', ', ')} has the following block data: "
    require(data.startswith(prefix), f"Unavailable {pos} {key}: {data[:120]}")
    return data[len(prefix):]


def put(cmd, pos, block, previous="air"):
    require("Test passed" in cmd(f"execute if block {pos} {previous}"), f"Unexpected block at {pos}")
    require("Changed the block" in cmd(f"setblock {pos} {block}"), f"Cannot place {block} at {pos}")


def gate(cmd, pos, closed):
    signal = "minecraft:redstone_block"
    put(cmd, pos, signal if closed else "air", "air" if closed else signal)


def route(cmd, pos, source, dest, rate, product=False):
    # Speed is an index in ConduitPort.ITEM_RATES. Each run is one physical conduit.
    sample = ',ExtractFilter:{Items:[{Slot:0b,id:"minecraft:iron_ingot",count:1}]}' if product else ""
    ports = ("{item:{" + source + ":{Extract:1b,Insert:0b,Speed:" + str(rate) + "b" + sample
             + "}," + dest + ":{Insert:1b,Extract:0b}}}")
    put(cmd, pos, "coppermine:copperline_conduit")
    require("Modified block data" in cmd(f"data modify block {pos} Ports set value {ports}"), pos)


def setup(cmd, wait):
    put(cmd, TABLE, "coppermine:project_table[facing=north]")
    for sink in SINKS:
        put(cmd, sink, "barrel")
    # Both output arms contend for the same drawer at four units/s each.
    route(cmd, "101 100 102", "east", "west", 1)
    route(cmd, "103 100 102", "west", "east", 1)
    for z in LANES:
        put(cmd, f"100 99 {z}", "lava", "stone")
        put(cmd, f"98 100 {z}", "barrel")
        put(cmd, f"102 100 {z}", "barrel")
        motor = ('WaterEngines:{Rpm:128,Mills:[{id:"' + MILL + '",count:1}]},'
                 'InstalledGenerator:{Items:[{id:"coppermine:glowstone_core_generator",count:1}]},'
                 'InstalledBatteries:[{Item:{id:"coppermine:industrial_battery",count:1}}],')
        tag = ('{CopperlineRefiner:{' + (motor if z == 100 else "") +
               'NoCobble:1b,NoDeepslate:1b,Overflow:"STOP",'
               'FluidPool:[{id:"minecraft:water",amount:1000},{id:"minecraft:lava",amount:1000}],'
               'SharedTable:{TableItemSides:{left:"input",right:"products"}}}}')
        put(cmd, f"100 100 {z}", PLANT + "[facing=north]" + tag)
        route(cmd, f"99 100 {z}", "west", "east", 1)
        route(cmd, f"101 100 {z}", "west", "east", 2, True)
    route(cmd, "102 100 101", "north", "south", 2, True)
    route(cmd, "102 100 103", "south", "north", 2, True)
    put(cmd, "100 100 106", MILL + "[axis=z]{MillOutputRpm:128}")
    put(cmd, "100 100 105", SHAFT)
    wait(80)


def feed(cmd, z, piles):
    require(z in LANES and 0 < piles <= 1728, "bad charge")
    pos = f"98 100 {z}"
    require(read(cmd, pos, "Items") == "[]", "never overwrite a feed")
    for i in range((piles + 63) // 64):
        n = min(piles - 64*i, 64)
        reply = cmd(f"item replace block {pos} container.{i} with {RAW} {n}")
        require("Replaced a slot" in reply, f"failed charge {i}: {reply}")


def mechanism(cmd, z):
    pos = f"100 100 {z}"
    text = read(cmd, pos)
    require(PLANT in text and "NoCobble: 1b" in text and "NoDeepslate: 1b" in text, "wrong plant")
    def number(key):
        match = re.search(rf'\b{key}: (-?[0-9.]+)', text)
        return float(match[1]) if match else 0
    return {"rpm": number("Speed"), "wash": number("WashWork"), "heat": number("HeatWork"),
            "bay": "KilnBay:" in text, "held": "HeatProducts:" in text and not number("HeatWork"),
            "fe": sum(map(int, re.findall(r'\bEnergy: (\d+)', text))), "stock": stocks(text)}


def scan(cmd):
    # Call only with game ticks frozen. No command queues a player gesture during the scan.
    machines = [mechanism(cmd, z) for z in LANES]
    feeds = [stocks(read(cmd, f"98 100 {z}", "Items")) for z in LANES]
    buffers = [stocks(read(cmd, f"102 100 {z}", "Items")) for z in LANES]
    table = stocks(read(cmd, TABLE))
    outputs = [stocks(read(cmd, sink, "Items")) for sink in SINKS]
    loose = cmd("execute as @e[type=item,x=96,y=96,z=97,dx=10,dy=10,dz=10] run data get entity @s Item")
    require(not loose, f"Unexpected loose stock by refinery: {loose[:200]}")
    total = sum([*feeds, *buffers, table, *outputs, *(m["stock"] for m in machines)], Counter())
    return {"machines": machines, "feeds": feeds, "buffers": buffers, "shared": table, "sinks": outputs,
            "total": total, "units": units(total)}


def blockers(cmd, fill):
    for z in LANES:
        pos = f"102 100 {z}"
        if fill:
            require(read(cmd, pos, "Items") == "[]", "nonempty buffer")
            for i in range(27):
                reply = cmd(f"item replace block {pos} container.{i} with stone 64")
                require("Replaced a slot" in reply, reply)
        items = read(cmd, pos, "Items")
        require(items.count('id: "minecraft:stone"') == items.count("count: 64") == items.count("Slot:") == 27,
                f"unexpected blocker stock at {pos}")
        if not fill:
            require("Modified block data" in cmd(f"data modify block {pos} Items set value []"), pos)
            require(read(cmd, pos, "Items") == "[]", f"still blocked at {pos}")
