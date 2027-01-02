"""#998: both guns against End Crystals and the real Ender Dragon, solar rays, belt charging, and firing crouched in flight.

python scenarios/firearm_bosses.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR --phase ground|pillar|perched|flying|fitting|belts|charging|solar|guidance|strafing|flight
Use a new disposable client at the title screen. Run ground first: it makes a Creative Superflat world, seed 998. Later
phases rejoin it. Guns, rounds and the spring charge are supplied by command. The player fires in Survival through
the real use key, and every gun is loaded by holding it.
  ground  a fresh pistol and shotgun each load one iron round and shoot an End Crystal; a pistol shoots a large, still
          husk from 90 blocks, beyond the old limit of 64
  pillar  in the End: the same two guns break a crystal on a real pillar
  perched a developed shotgun's double pulls at a perched dragon, at the head's own box and at its visible eyes
  flying  a developed pistol shoots the dragon in flight until it dies, with the game frozen while the script aims
  fitting a Solar Focus and a Double Barrel go on a shotgun at the Equipment bench, and a belt takes its socket, refinery,
          Master Solar Hearth and Solar Coupler by crouch-using each on that table. Leaves the belt worn. Run before charging
  belts   with that belt worn, a second one in the offhand: its Coupler fitted through Equipment's Off hand, then both guns
          charging with both belts, with the two swapped, and with none worn. Leaves no belt worn; run fitting again after
  charging  in the End: how fast both guns charge with the worn belt, then with the glowstone core alone
  solar   one barrel and both barrels of rays at a husk, loaded by holding use. The wheel chooses solar fire. Needs the
          client's Particles option at All
  guidance  tooltips and JEI pages for the gun, the Focus and the Coupler
  strafing  sideways speed with each gun, free and while loading, at Marksmanship ranks 0, 5 and 10. It writes the rank into the
          closed world's save, so the player needs one earlier hit on a hostile
  flight  a developed shotgun with both barrels loaded is fired with crouch held, on foot, on the Clockwork Chopper and
          with the Rotor Harness engaged. Aloft it then reloads, holds crouch without firing and lets go, and the
          chopper repeats with bare hands. --solar loads it from a charged Solar Focus instead of cartridges. --sneak-key is the key crouch is bound to, for a client with it rebound
Every reading is in report-PHASE.json. The flight phase records what happens; it doesn't judge it.
"""
import argparse
import gzip
import json
import math
import re
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import belt_reach  # noqa: E402
import equipment_change as bench  # noqa: E402
import mcbotty  # noqa: E402
import ui  # noqa: E402
from origin_waypoint import quit_to_title  # noqa: E402
from origin_waypoint import join_latest, quit_to_title  # noqa: E402

PISTOL, SHOTGUN = "coppermine:flintlock_pistol", "coppermine:clockwork_shotgun"
IRON, NETHERITE = "coppermine:flintlock_cartridge", "coppermine:netherite_cartridge"
DRAGON = "@e[type=ender_dragon,limit=1]"
NUMBER = r"(-?[\d.]+(?:E-?\d+)?)"


class Run:
    def __init__(self, session, sneak_key, solar=False):
        self.s, self.sneak_key, self.solar, self.report = session, sneak_key, solar, {}

    def do(self, *commands):
        for command in commands:
            self.s.act("setup", "command", command)
            time.sleep(.15)

    def ask(self, command, timeout=6):
        """Run a command and return its chat reply."""
        mark = self.s.chat_mark()
        self.s.act("read", "command", command)
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            lines = self.s.chat_since(mark)
            if lines:
                return lines[-1]
            time.sleep(.05)
        return ""

    def numbers(self, target, path):
        line = self.ask(f"data get entity {target} {path}")
        return [float(n) for n in re.findall(NUMBER + r"[dfbLs]?", line.split("entity data:", 1)[1])] if "entity data:" in line else []

    def health(self, target):
        found = self.numbers(target, "Health")
        return found[0] if found else None

    def exists(self, selector):
        return "Test passed" in self.ask(f"execute if entity {selector}")

    def rounds(self):
        line = self.ask('data get entity @s SelectedItem.components."minecraft:charged_projectiles"')
        return len(re.findall(r'id: "coppermine:', line)) if "entity data:" in line else 0

    def charge(self):
        found = self.numbers("@s", 'SelectedItem.components."minecraft:custom_data".FlintlockProgress.Charge')
        return int(found[0]) if found else 0

    def gun(self, item, practice=0, core=None, fittings="", charge=0, solar=False):
        """Put a clean gun in hand. Practice, core and fittings stand in for a developed one."""
        tag = f"Practice:{practice}L" + (f',Core:"{core}"' if core else "") + (f",Fittings:{{{fittings}}}" if fittings else "")
        tag += f",Charge:{charge}L" + (',Round:"solar"' if solar else "")
        self.do(f"item replace entity @s weapon.mainhand with {item}[custom_data={{FlintlockProgress:{{{tag}}}}}]")

    def load(self, ticks, sneak=False):
        """Hold use for the gun's real reload. A part-filled magazine needs crouch as well."""
        before = self.rounds()
        if sneak:
            self.crouch(True)
        self.s.act("load", "key", "key.use", "down")
        self.s.act("load", "settle", ticks + 8)
        self.s.act("load", "key", "key.use", "up")
        if sneak:
            self.crouch(False)
        time.sleep(.3)
        after = self.rounds()
        if after != before + 1:
            raise SystemExit(f"the reload seated {after - before} rounds")
        self.s.act("load", "settle", 12)

    def crouch(self, down):
        self.s.act("crouch", "raw-key", self.sneak_key, "down" if down else "up")
        self.s.act("crouch", "settle", 4)

    def fire(self):
        self.s.act("fire", "key", "key.use", "click")

    def look(self, eye, target):
        dx, dy, dz = (target[i] - eye[i] for i in range(3))
        self.s.act("aim", "look", math.degrees(math.atan2(-dx, dz)), -math.degrees(math.atan2(dy, math.hypot(dx, dz))))

    def credit(self):
        kills = self.ask('data get entity @s SelectedItem.components."minecraft:custom_data".FlintlockMastery.Kills')
        marks = self.numbers("@s", "NeoForgeData.PlayerPersisted.CoppermineCopperline.Combat.Marks")
        return {"kills": kills.split("entity data: ", 1)[-1] if "entity data:" in kills else None,
                "combat_marks": marks[0] if marks else 0}

    def supplies(self):
        self.do("gamemode survival", "clear @s", f"item replace entity @s hotbar.1 with {IRON} 16",
                f"item replace entity @s hotbar.2 with {NETHERITE} 32",
                "effect give @s minecraft:resistance infinite 4 true", "effect give @s minecraft:regeneration infinite 4 true")

    def crystals(self, name, at, stand):
        """Each fresh gun breaks one crystal with one iron round."""
        for label, item, ticks in (("pistol", PISTOL, 50), ("shotgun", SHOTGUN, 70)):
            tag = f"qa_{name}_{label}"
            x, y, z = at
            self.do("clear @s", f"item replace entity @s hotbar.1 with {IRON} 4", f"tp @s {stand[0]} {stand[1]} {stand[2]} 0 0",
                    f"execute unless entity @e[type=end_crystal,distance=..12] run summon end_crystal {x} {y} {z}",
                    f"tag @e[type=end_crystal,sort=nearest,limit=1] add {tag}")
            self.gun(item)
            self.load(ticks)
            self.look((stand[0], stand[1] + 1.62, stand[2]), (x, y + 1, z))
            self.s.frame(f"{name}-{label}-before", 4)
            before = self.exists(f"@e[tag={tag}]")
            self.fire()
            self.s.act("fire", "settle", 15)
            self.report[f"{name}_{label}"] = {"standing_before": before, "standing_after": self.exists(f"@e[tag={tag}]"),
                                              "rounds_left": self.rounds()}
            self.s.frame(f"{name}-{label}-after")


DEVELOPED = {"practice": 1600, "core": "minecraft:netherite_ingot"}


def ground(run):
    if not run.s.status().get("in_world"):
        run.s.create_world("998")
    run.do("gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule mobGriefing false", "time set noon",
           "gamerule sendCommandFeedback true", "gamerule keepInventory true", "difficulty easy", "tp @s 0.5 -60 0.5 0 0")
    time.sleep(3)
    run.supplies()
    run.crystals("ground", (.5, -58, 9.5), (.5, -60, .5))
    # The target is scaled up so that the barrel's own spread can't decide the result.
    run.do("fill -1 -60 -1 1 -52 1 stone", "tp @s 0.5 -51 0.5 0 0", "forceload add 0 0 0 100",
           "summon husk 0.5 -60 90.5 {NoAI:1b,Silent:1b,Tags:[far],Health:1000f,PersistenceRequired:1b,"
           "attributes:[{id:'generic.max_health',base:1000d},{id:'generic.scale',base:10d}]}")
    run.supplies()
    run.gun(PISTOL)
    run.load(50)
    run.look((.5, -49.38, .5), (.5, -49, 90.5))
    before = run.health("@e[tag=far,limit=1]")
    run.s.frame("range-before", 4)
    run.fire()
    run.s.act("fire", "settle", 30)
    run.report["range_90"] = {"before": before, "after": run.health("@e[tag=far,limit=1]")}
    run.do("kill @e[tag=far]", "forceload remove all")


def enter_end(run):
    join_latest(run.s)
    run.do("gamerule sendCommandFeedback true", "tick rate 20", "gamemode creative", "execute in minecraft:the_end run tp @s 12.5 90 12.5")
    time.sleep(6)
    run.report["dragon_present"] = run.exists(DRAGON)


def pillar(run):
    """A crystal on a real pillar: read one, then stand in a small walled stall beside it."""
    enter_end(run)
    line = run.ask("data get entity @e[type=end_crystal,sort=nearest,limit=1] Pos")
    x, y, z = (float(n) for n in re.findall(NUMBER + "d", line))
    run.report["pillar_crystal"] = [x, y, z]
    gx, gy, gz = math.floor(x), math.floor(y), math.floor(z) - 9
    run.do(f"tp @s {gx + .5} {gy + 1} {gz + .5} 0 0")
    time.sleep(3)
    run.do(f"fill {gx - 1} {gy - 1} {gz - 1} {gx + 1} {gy + 2} {gz + 1} obsidian",
           f"fill {gx} {gy} {gz} {gx} {gy + 2} {gz + 1} air")
    run.supplies()
    run.crystals("pillar", (x, y, z), (gx + .5, gy, gz + .5))


def perched(run):
    """Two double pulls at a perched dragon: one at the head's own box, one at the eyes a player sees.

    The server turns a dragon's boxes by its turning speed, which clients never learn and a perched dragon can keep from
    its landing. Reloading the world while it sits clears it, so the first pull meets the box where the client draws it.
    """
    enter_end(run)
    run.do("kill @e[type=end_crystal]", f"data merge entity {DRAGON} {{DragonPhase:3,Health:200f}}", "fill 11 89 11 13 89 13 obsidian",
           "tp @s 12.5 90 12.5")
    run.s.act("hitboxes", "raw-key", "key.keyboard.f3", "down")
    run.s.act("hitboxes", "raw-key", "key.keyboard.b", "click")
    run.s.act("hitboxes", "raw-key", "key.keyboard.f3", "up")
    for name, height in (("head_box", -.5), ("eyes", 1)):
        run.supplies()
        run.do(f"clear @s {IRON}")
        run.gun(SHOTGUN, fittings="barrel:1b,double:1b", **DEVELOPED)
        run.load(35)
        run.load(35, sneak=True)
        for _ in range(60):
            phase = run.numbers(DRAGON, "DragonPhase")
            if phase and phase[0] in (5, 6, 7):
                break
            if phase and phase[0] not in (2, 3):
                run.do(f"data merge entity {DRAGON} {{DragonPhase:3}}")
            time.sleep(1)
        else:
            raise SystemExit("the dragon never perched")
        run.do("tick freeze")
        px, py, pz = run.numbers(DRAGON, "Pos")
        yaw = math.radians(run.numbers(DRAGON, "Rotation")[0])
        # A dragon's head lies opposite its yaw, 6.5 blocks out.
        hx, hz = math.sin(yaw), -math.cos(yaw)
        sx, sy, sz = px + hx * 11, math.floor(py), pz + hz * 11
        run.do(f"fill {math.floor(sx) - 1} {sy - 1} {math.floor(sz) - 1} {math.floor(sx) + 1} {sy - 1} {math.floor(sz) + 1} obsidian",
               f"tp @s {sx:.2f} {sy} {sz:.2f}")
        if name == "head_box":
            quit_to_title(run.s)
            join_latest(run.s)
        run.do("tick unfreeze", "tick rate 5", f"data merge entity {DRAGON} {{DragonPhase:6}}")
        run.s.act("slow", "settle", 3)
        px, py, pz = run.numbers(DRAGON, "Pos")
        yaw = math.radians(run.numbers(DRAGON, "Rotation")[0])
        hx, hz = math.sin(yaw), -math.cos(yaw)
        run.look((sx, sy + 1.27, sz), (px + hx * 6.5, py + height, pz + hz * 6.5))
        run.crouch(True)
        before, loaded = run.health(DRAGON), run.rounds()
        run.s.frame(f"perched-{name}-before")
        run.fire()
        run.s.act("fire", "settle", 2)
        run.report[f"perched_{name}"] = {"before": before, "after": run.health(DRAGON), "rounds_before": loaded, "rounds_after": run.rounds()}
        run.s.frame(f"perched-{name}-after")
        run.crouch(False)
        run.do("tick unfreeze", "tick rate 20", "tp @s 12.5 90 12.5")


def flying(run):
    """Shots at the dragon in the air, aimed by reading where it is and how it moves, until it dies."""
    enter_end(run)
    run.do("kill @e[type=end_crystal]", "fill 10 89 10 14 89 14 obsidian", "tp @s 12.5 90 12.5", f"data merge entity {DRAGON} {{DragonPhase:0,Health:30f}}")
    run.supplies()
    run.do(f"clear @s {IRON}")
    run.gun(PISTOL, fittings="barrel:1b,magazine:1b,sight:1b", **DEVELOPED)
    run.report["before"] = dict(run.credit(), health=run.health(DRAGON))
    eye, shots = (12.5, 91.62, 12.5), []
    run.report["shots"] = shots
    while len(shots) < 12 and not (shots and shots[-1]["phase"] == [9.0]):
        if not run.rounds():
            run.do("tick rate 20")
            run.load(30)
        run.do("tp @s 12.5 90 12.5")
        before = run.health(DRAGON)
        # Freeze the game once it comes close, so that reading and aiming take no game time. The player still moves and fires.
        for _ in range(200):
            if math.dist(run.numbers(DRAGON, "Pos"), eye) < 40:
                break
        run.do("tick freeze")
        pos, motion = run.numbers(DRAGON, "Pos"), run.numbers(DRAGON, "Motion")
        distance = math.dist(pos, eye)
        # Lead by the shot's flight and allow for its drop.
        ticks = distance / 3.8
        run.look(eye, [pos[0] + motion[0] * ticks, pos[1] + 1 + motion[1] * ticks + .01 * ticks * ticks, pos[2] + motion[2] * ticks])
        run.s.frame(f"flying-{len(shots)}")
        run.fire()
        time.sleep(.3)
        run.do("tick unfreeze")
        run.s.act("fire", "settle", math.ceil(ticks) + 4)
        shots.append({"distance": round(distance, 1), "before": before, "after": run.health(DRAGON), "phase": run.numbers(DRAGON, "DragonPhase")})
    run.do("tick rate 20")
    run.report["credit_in_death_flight"] = run.credit()
    run.s.frame("flying-killed")
    for _ in range(50):
        if not run.exists(DRAGON):
            break
        time.sleep(1)
    run.report["after_death"] = dict(run.credit(), dragon_gone=not run.exists(DRAGON))
    run.s.frame("dragon-dead")


FOCUSED = {"practice": 1600, "core": "minecraft:diamond", "fittings": "barrel:1b,double:1b,focus:1b"}


def fit_held(run, *parts):
    """A new Work Belt in the offhand, and what crouch-using each part on the table said."""
    s, said = run.s, {}
    run.do("clear @s", "item replace entity @s weapon.offhand with coppermine:work_belt", "tp @s 0.5 -60 3.5 0 15")
    s.act("slot", "key", "key.hotbar.1", "click")
    for part in parts:
        run.do(f"item replace entity @s hotbar.0 with coppermine:{part}")
        time.sleep(.4)
        mark = s.chat_mark()
        run.crouch(True)
        s.act("fit", "key", "key.use", "click")
        s.act("fit", "settle", 6)
        run.crouch(False)
        said[f"{len(said) + 1} {part}"] = [line[-120:] for line in s.chat_since(mark)]
    return said


def wear_held(run):
    """Put the offhand belt in the belt slot through the table's Worn gear card. A belt worn before goes to the offhand."""
    s = run.s
    run.do("item replace entity @s hotbar.0 from entity @s weapon.offhand", "item replace entity @s weapon.offhand with air")
    s.act("wear", "key", "key.hotbar.9", "click")
    belt_reach.use(s)
    spot = belt_reach.slot_at(s, belt_reach.holding(s, "coppermine:work_belt")[0])
    belt_reach.click(s, *spot)
    insert = next(w for w in s.widgets() if mcbotty.label_of(w) == "+ Belt")
    belt_reach.click(s, insert["x"] + 23, insert["y"] - 46)
    belt_reach.click(s, *spot)
    bench.close(s)
    run.do("item replace entity @s weapon.offhand from entity @s hotbar.0", "item replace entity @s hotbar.0 with air")


def fitting(run):
    s = run.s
    join_latest(s)
    run.do("gamerule sendCommandFeedback true", "tick rate 20", "gamemode survival",
           "execute in minecraft:overworld run tp @s 0.5 -60 3.5 0 30", "fill -6 -60 -6 6 -50 14 air",
           "fill -6 -63 -6 6 -61 14 smooth_stone",
           'setblock 0 -60 6 coppermine:project_table{StationModules:[{id:"coppermine:toolmaking_module",count:1}]}')
    time.sleep(3)
    for part, name in (("coppermine:flintlock_solar_focus", "focus"), ("coppermine:shotgun_double_barrel", "double")):
        if part.endswith("focus"):
            run.do("clear @s")
            run.gun(SHOTGUN, practice=1600, core="minecraft:diamond", fittings="barrel:1b")
        run.do(f"item replace entity @s hotbar.1 with {part}")
        time.sleep(.5)
        bench.open_bench(s)
        corner = bench.origin(s)
        bench.load(s, corner, SHOTGUN, part)
        s.frame(f"fitting-{name}-quoted", 6)
        quoted = bench.bench(s)
        bench.click(s, 2, corner, shift=True)
        run.report[f"bench_{name}"] = {"quoted": quoted, "left": bench.bench(s)}
        bench.close(s)
        line = run.ask('data get entity @s Inventory[{id:"%s"}].components."minecraft:custom_data".FlintlockProgress.Fittings' % SHOTGUN)
        run.report[f"bench_{name}"]["fittings"] = line.split("entity data: ", 1)[-1]
    run.report["belt"] = fit_held(run, "solar_coupler", "foldstone_fitting", "advanced_refinery", "solar_coupler", "master_solar_hearth")
    s.frame("fitting-belt", 4)
    wear_held(run)
    s.frame("fitting-belt-worn", 4)
    run.report["belt_left_in_hand"] = belt_reach.holding(s, "coppermine:work_belt")
    bench.close(s)


def watch_charge(run, source, watch, only=None, kind=None):
    """Each gun from empty: the rate between the first and last rise seen while watching."""
    for label, item in ((only, kind),) if only else (("pistol", PISTOL), ("shotgun", SHOTGUN)):
        run.gun(item, practice=1600, core="minecraft:diamond", fittings="focus:1b" + (",double:1b" if label == "shotgun" else ""), solar=True)
        rises, last, until = [], 0, time.monotonic() + watch
        while time.monotonic() < until and last < 380_000:
            tick, now = re.search(r"(\d+)\s*$", run.ask("time query gametime")), run.charge()
            if tick and now > last:
                rises.append((int(tick[1]), now))
            last = max(last, now)
        ticks, joules = rises[-1][0] - rises[0][0], rises[-1][1] - rises[0][1]
        rate = joules / max(1, ticks) * 20
        run.report.setdefault("charging", {})[f"{label}_{source}"] = {
            "first": rises[0], "last": rises[-1], "watts": round(rate),
            "one_charge_s": round(20_000 / rate, 2), "two_charges_s": round(40_000 / rate, 2)}
        run.s.frame(f"solar-charging-{label}-{source}")


def charging(run):
    s = run.s
    join_latest(s)
    run.do("gamerule sendCommandFeedback true", "tick rate 20", "gamemode survival", "kill @e[tag=rays]",
           "execute in minecraft:the_end run forceload add 297 297 303 312")
    time.sleep(3)
    run.do("execute in minecraft:the_end run fill 297 119 297 303 119 312 minecraft:obsidian",
           "execute in minecraft:the_end run fill 297 120 312 303 126 312 minecraft:obsidian",
           "execute in minecraft:the_end run tp @s 300.5 120 300.5 0 0")
    time.sleep(4)
    run.do("effect give @s minecraft:resistance infinite 4 true")
    watch_charge(run, "belt", 3)
    run.do("curios replace belt 0 @s with minecraft:air")
    watch_charge(run, "glowstone", 8)


def heat(run):
    """Joules in the worn and the held belt's Hearths, and whether each has its Coupler."""
    out = {}
    for name, path in (("worn", '"neoforge:attachments"."curios:inventory"'), ("held", "Inventory[{Slot:-106b}]")):
        text = run.ask(f"data get entity @s {path}")
        joules = re.search(r"Joules: (\d+)L", text)
        out[name] = {"joules": int(joules[1]) if joules else None, "coupler": "SolarCoupler: 1b" in text}
    return out


def belts(run):
    """Two belts at once (#998): fit the held one at the bench, then charge with both, swapped, and with none worn."""
    s = run.s
    join_latest(s)
    run.do("gamerule sendCommandFeedback true", "tick rate 20", "gamemode survival", "execute in minecraft:overworld run tp @s 0.5 -60 3.5 0 15")
    time.sleep(3)
    run.do("fill -6 -55 -6 6 -55 14 black_concrete")  # Roofed: the guns keep only their 1 kW core.
    run.report["held_belt"] = fit_held(run, "foldstone_fitting", "advanced_refinery", "master_solar_hearth")
    run.report["before_bench"] = heat(run)
    run.do("item replace entity @s hotbar.0 with coppermine:solar_coupler 2")
    bench.open_bench(s)
    s.click("bench", "Equipped item")
    time.sleep(.6)
    for _ in range(12):
        shown = [mcbotty.label_of(w) for _, w in mcbotty.walk(s.screen()) if w.get("visible")]
        if any((label or "").startswith("Off hand") for label in shown):
            break
        s.click("bench", "Next equipped slot")
        time.sleep(.5)
    index = next(i for i, slot in bench.slots(s).items() if i >= 3 and slot["item"]["id"] == "coppermine:solar_coupler")
    bench.click(s, index, bench.origin(s), shift=True)
    s.frame("belts-off-hand-quoted", 6)
    run.report["bench_labels"] = [mcbotty.label_of(w) for _, w in mcbotty.walk(s.screen()) if w.get("visible") and mcbotty.label_of(w)][:40]
    s.click("bench", "Apply")
    time.sleep(.8)
    s.frame("belts-off-hand-fitted", 4)
    run.report["bench_left"] = bench.bench(s)
    bench.close(s)
    run.report["after_bench"] = heat(run)
    run.report["charging"] = {}
    for case in ("held_too", "swapped", "none_worn"):
        if case == "swapped":
            wear_held(run)
        elif case == "none_worn":
            run.do("curios replace belt 0 @s with minecraft:air")
        for label, item in (("pistol", PISTOL), ("shotgun", SHOTGUN)):
            before = heat(run)
            watch_charge(run, case, 4, label, item)
            run.report["charging"][f"{label}_{case}"]["belts"] = [before, heat(run)]


def solar(run):
    s = run.s
    join_latest(s)
    run.do("gamerule sendCommandFeedback true", "tick rate 20", "gamemode survival", "curios replace belt 0 @s with minecraft:air",
           "execute in minecraft:overworld run tp @s 0.5 -60 -3.5 0 0")
    time.sleep(3)
    # The wheel, with Shift held, moves from iron to solar fire.
    run.gun(SHOTGUN, charge=60_000, **FOCUSED)
    run.do(f"item replace entity @s hotbar.1 with {IRON} 4")
    s.act("wheel", "raw-key", "key.keyboard.left.shift", "down")
    chosen = []
    try:
        for _ in range(4):
            s.act("wheel", "mouse", "scroll", "--scroll", -1)
            s.act("wheel", "settle", 4)
            chosen.append(run.ask('data get entity @s SelectedItem.components."minecraft:custom_data".FlintlockProgress.Round')[-10:])
            if "solar" in chosen[-1]:
                break
    except Exception as refused:  # The bridge may only scroll on an open screen; say so rather than guess.
        chosen.append(f"not driven: {refused}"[:200])
    finally:
        s.act("wheel", "raw-key", "key.keyboard.left.shift", "up")
    run.report["wheel"] = chosen
    s.frame("solar-wheel", 2)
    # Rays over a dark floor and wall. They are particles, so the client's Particles option must be All.
    run.do("fill -6 -60 -6 6 -50 14 air", "fill -6 -61 -6 6 -61 14 black_concrete", "fill -6 -60 14 6 -52 14 black_concrete",
           # A roof over the shooter leaves the gun its 1 kW core, so the charge spent can be read.
           "fill -6 -55 -6 6 -55 0 black_concrete", "time set noon")
    for name, barrels in (("single", 1), ("double", 2)):
        run.do("kill @e[tag=rays]", "summon husk 0.5 -60 8.5 {NoAI:1b,Silent:1b,Tags:[rays],Health:1000f,PersistenceRequired:1b,"
               "attributes:[{id:'generic.max_health',base:1000d}]}", "tp @s 0.5 -60 -3.5 0 0")
        run.gun(SHOTGUN, charge=20_000 * barrels, solar=True, **FOCUSED)
        before = run.charge()
        for barrel in range(barrels):
            run.load(40, sneak=barrel > 0)
        seated, stored = run.rounds(), run.charge()
        run.look((.5, -58.38, -3.5), (.5, -59, 8.5))
        if barrels > 1:
            run.crouch(True)
        health = run.health("@e[tag=rays,limit=1]")
        s.frame(f"solar-{name}-before", 2)
        # Slow motion without the interface.
        s.act("view", "raw-key", "key.keyboard.f1", "click")
        run.do("tick rate 5")
        run.fire()
        for frame in range(3):
            s.frame(f"solar-{name}-rays-{frame}", 1)
        run.do("tick rate 20")
        s.act("view", "raw-key", "key.keyboard.f1", "click")
        s.act("fire", "settle", 6)
        run.report[f"solar_{name}"] = {"charge_before": before, "charge_after_loading": stored, "rounds_seated": seated, "rounds_after": run.rounds(),
                                       "before": health, "after": run.health("@e[tag=rays,limit=1]"),
                                       "cartridges_left": run.ask(f"clear @s {IRON} 0")[-40:]}
        if barrels > 1:
            run.crouch(False)
    run.do("kill @e[tag=rays]")


def guidance(run):
    """What the player can read: both guns and both parts in the inventory, and JEI's pages for the two parts."""
    s = run.s
    join_latest(s)
    run.do("tick rate 20", "gamemode survival", "clear @s")
    run.gun(SHOTGUN, charge=60_000, solar=True, **FOCUSED)
    run.do("item replace entity @s hotbar.1 with coppermine:solar_coupler", "item replace entity @s hotbar.2 with coppermine:flintlock_solar_focus")
    for name, index in (("shotgun", 8), ("coupler", 1), ("focus", 2)):
        s.act("open", "key", "key.inventory", "click")
        time.sleep(.8)
        x, y = 232 + 8 + index * 18 + 8, 97 + 142 + 8  # the hotbar row of a 176 by 166 inventory at 640 by 360
        s.act("hover", "mouse", "move", "--x", x, "--y", y)
        s.frame(f"guidance-{name}-tooltip", 6)
        if name != "shotgun":
            for page, key in (("recipe", "r"), ("uses", "u")):
                s.act("jei", "mouse", "move", "--x", x, "--y", y)
                s.act("jei", "settle", 4)
                s.act("jei", "raw-key", f"key.keyboard.{key}", "click")
                time.sleep(.8)
                s.frame(f"guidance-{name}-{page}", 4)
                run.report[f"{name}_{page}"] = s.screen_class()
                if "jei" in (s.screen_class() or "").lower():
                    s.act("close", "raw-key", "key.keyboard.escape", "click")
                    time.sleep(.5)
        bench.close(s)


def set_marks(run, marks):
    """Write Marksmanship marks into the closed disposable world: an 8-byte value in the player's saved data."""
    world = max((Path(run.s.game_dir) / "saves").iterdir(), key=lambda path: path.stat().st_mtime)
    saved = world / "level.dat"
    raw = gzip.decompress(saved.read_bytes())
    at = raw.index(b"\x0a\x00\x0cMarksmanship")
    key = raw.index(b"\x04\x00\x05Marks", at + 15) + 8
    saved.write_bytes(gzip.compress(raw[:key] + marks.to_bytes(8, "big") + raw[key + 8:]))


def strafing(run):
    """Sideways blocks a second with each gun: free, while loading, and after a release, a swap and a drop, at two skill ranks."""
    s = run.s

    def speed(ticks=20):
        first = s.state()
        s.act("strafe", "settle", ticks)
        last = s.state()
        gone = last["world"]["game_time"] - first["world"]["game_time"]
        return round(abs(last["player"]["x"] - first["player"]["x"]) / max(1, gone) * 20, 2)

    for rank, marks in ((0, 0), (5, 800), (10, 3200)):
        if s.status().get("in_world"):
            bench.close(s)
            quit_to_title(s)
        set_marks(run, marks)
        join_latest(s)
        run.do("gamerule sendCommandFeedback true", "tick rate 20", "gamemode survival", "effect clear @s", "clear @s")
        mark = s.chat_mark()
        run.do("coppermine marksmanship")
        row = run.report[f"rank_{rank}"] = {"summary": [line for line in s.chat_since(mark) if "Marksmanship" in line][-1:]}
        for label, item in (("pistol", PISTOL), ("shotgun", SHOTGUN)):
            for ending in ("release", "swap", "drop"):
                s.act("slot", "key", "key.hotbar.9", "click")
                run.do("execute in minecraft:overworld run tp @s 0.5 -60 -30.5 0 0", "item replace entity @s hotbar.1 with minecraft:stick",
                       f"item replace entity @s hotbar.2 with {IRON} 16")
                run.gun(item)
                s.act("strafe", "key", "key.left", "down")
                s.act("strafe", "settle", 10)
                free = speed()
                s.act("load", "key", "key.use", "down")
                s.act("load", "settle", 8)
                loading = speed()
                if label == "shotgun" and ending == "release":
                    s.frame(f"strafing-rank-{rank}")
                if ending == "swap":
                    s.act("swap", "key", "key.hotbar.2", "click")
                elif ending == "drop":
                    s.act("drop", "key", "key.drop", "click")
                else:
                    s.act("load", "key", "key.use", "up")
                s.act("strafe", "settle", 10)
                after = speed(10)
                s.act("load", "key", "key.use", "up")
                s.act("strafe", "key", "key.left", "up")
                row[f"{label}_{ending}"] = {"free": free, "loading": loading, "share": round(loading / free, 3), "after": after}
                run.do("kill @e[type=item,distance=..40]")


def flight(run):
    join_latest(run.s)
    run.do("gamerule sendCommandFeedback true", "gamemode creative",
           "execute in minecraft:overworld run tp @s 200.5 -60 0.5 0 0")
    time.sleep(4)
    suffix = run.sneak_key.rsplit("keyboard.", 1)[-1] + ("-solar" if run.solar else "")
    for mount in ("foot", "chopper", "harness"):
        run.do("kill @e[tag=flight]", "kill @e[type=coppermine:clockwork_chopper]", "gamemode survival", "tp @s 200.5 -60 0.5 0 0")
        run.supplies()
        run.do(f"clear @s {IRON}")
        if run.solar:
            run.gun(SHOTGUN, charge=40_000, solar=True, **FOCUSED)
        else:
            run.gun(SHOTGUN, fittings="barrel:1b,double:1b", **DEVELOPED)
        run.load(40)
        run.load(40, sneak=True)
        if mount == "chopper":
            run.do("summon coppermine:clockwork_chopper 200.5 -60 0.5", "ride @s mount @e[type=coppermine:clockwork_chopper,limit=1]")
        if mount == "harness":
            run.do("curios replace back 0 @s with coppermine:rotor_harness[custom_data={DriveCharge:24000}]")
            time.sleep(.5)
            run.s.act("engage", "raw-key", "key.keyboard.h", "click")
        run.s.act("rise", "settle", 5)
        if mount != "foot":
            run.s.act("rise", "key", "key.jump", "down")
            run.s.act("rise", "settle", 30)
            run.s.act("rise", "key", "key.jump", "up")
            run.s.act("rise", "settle", 10)
        px, py, pz = run.numbers("@s", "Pos")
        run.do(f"summon husk {px:.2f} {py:.2f} {pz + 4:.2f} {{NoAI:1b,NoGravity:1b,Silent:1b,Tags:[flight],Health:1000f,"
               "attributes:[{id:'generic.max_health',base:1000d}]}")
        run.look((px, py + 1.62, pz), (px, py + 1, pz + 4))
        state = {"altitude": py, "riding": run.exists("@s[nbt={RootVehicle:{}}]"), "rounds": run.rounds(),
                 "target": run.health("@e[tag=flight,limit=1]")}
        run.crouch(True)
        run.s.frame(f"flight-{suffix}-{mount}-crouched")
        held = {"altitude": run.numbers("@s", "Pos")[1], "riding": run.exists("@s[nbt={RootVehicle:{}}]")}
        run.fire()
        run.s.act("fire", "settle", 4)
        run.report[mount] = {"before": state, "crouch_held": held, "after": {
            "altitude": run.numbers("@s", "Pos")[1], "riding": run.exists("@s[nbt={RootVehicle:{}}]"), "rounds": run.rounds(),
            "target": run.health("@e[tag=flight,limit=1]")}}
        run.s.frame(f"flight-{suffix}-{mount}-fired")
        run.crouch(False)
        run.s.act("fire", "settle", 10)
        report = run.report[mount]
        report["released"] = {"altitude": run.numbers("@s", "Pos")[1], "riding": run.exists("@s[nbt={RootVehicle:{}}]")}
        if mount != "foot":
            # Plain and crouched loading aloft, then a long crouch with nothing fired: the harness must hold its height.
            if not run.solar:
                run.do(f"item replace entity @s hotbar.1 with {IRON} 16")
            run.load(40)
            run.load(40, sneak=True)
            report["reloaded"] = {"altitude": run.numbers("@s", "Pos")[1], "riding": run.exists("@s[nbt={RootVehicle:{}}]"), "rounds": run.rounds()}
            run.crouch(True)
            run.s.act("crouch", "settle", 16)
            run.s.frame(f"flight-{suffix}-{mount}-held")
            report["held"] = {"altitude": run.numbers("@s", "Pos")[1], "riding": run.exists("@s[nbt={RootVehicle:{}}]")}
            run.crouch(False)
            run.s.act("crouch", "settle", 2)
            report["let_go"] = {"riding": run.exists("@s[nbt={RootVehicle:{}}]")}
        if mount == "chopper":
            run.do("tp @s 200.5 -60 0.5 0 0", "item replace entity @s weapon.mainhand with minecraft:air",
                   "ride @s mount @e[type=coppermine:clockwork_chopper,limit=1]")
            run.s.act("rise", "settle", 5)
            boarded = run.exists("@s[nbt={RootVehicle:{}}]")
            run.crouch(True)
            report["bare_hands"] = {"boarded": boarded, "riding_while_held": run.exists("@s[nbt={RootVehicle:{}}]")}
            run.crouch(False)
        if mount == "harness":
            run.s.act("engage", "raw-key", "key.keyboard.h", "click")
            run.do("curios replace back 0 @s with minecraft:air")
    run.do("kill @e[tag=flight]")


PHASES = {"ground": ground, "pillar": pillar, "perched": perched, "flying": flying, "fitting": fitting, "charging": charging, "belts": belts, "solar": solar, "guidance": guidance, "strafing": strafing, "flight": flight}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--phase", choices=tuple(PHASES), required=True)
    parser.add_argument("--sneak-key", default="key.keyboard.left.shift")
    parser.add_argument("--solar", action="store_true", help="flight phase: fire solar rays")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    run = Run(session, args.sneak_key, args.solar)
    try:
        PHASES[args.phase](run)
    finally:
        session.act("done", "release-all")
        variant = ("" if args.sneak_key.endswith("shift") else "-rebound") + ("-solar" if args.solar else "")
        out = session.bridge.evidence / f"report-{args.phase}{variant}.json"
        out.write_text(json.dumps(run.report, indent=1), encoding="utf-8")
        print("REPORT", json.dumps(run.report, indent=1))


if __name__ == "__main__":
    main()
