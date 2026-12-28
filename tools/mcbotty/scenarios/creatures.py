"""#504: Coppermine's creatures in a row, for the pack's creature materials (scripts/art/creature_materials.py).

python scenarios/creatures.py --game-dir runs/qa-client-NAME --evidence EVIDENCE_DIR [--name PREFIX]
Joins the most recently played world at noon on the superflat floor at X 250, Y -60, Z -200, away from the other
scenarios' sites. It summons, frozen and facing the player: the rivet goblin, rivet axeman, ratchet marksman and
slag warden (the bestiary's palette and liveries), the clockwork chopper and an armour stand in the clockwork
armour, and sets a mechanical assembly golem block, which draws the bench golem's texture (a mobile golem
summoned alone removes itself). It frames the row
(PREFIX-row) and each one close (PREFIX-NAME), then the escapement colossus on its own (PREFIX-colossus), and removes
everything it placed. The work belt is drawn only on a player wearing it, so it isn't shown.
"""
import argparse
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import ui  # noqa: E402
from origin_waypoint import join_latest  # noqa: E402
from seal_hint import close  # noqa: E402

TAG = "creatures"
FROZEN = f'{{NoAI:1b,Silent:1b,PersistenceRequired:1b,Invulnerable:1b,Tags:["{TAG}"],Rotation:[180f,0f]}}'
# (name, x) along Z -194, facing north toward the player at Z -200.
ROW = [("rivet_goblin", 244), ("rivet_axeman", 246.5), ("ratchet_marksman", 249), ("slag_warden", 252),
       ("clockwork_chopper", 258)]
STAND_X, GOLEM_BLOCK_X, Z = 241, 238, -194
ARMOUR = (("head", "helmet"), ("chest", "chestplate"), ("legs", "leggings"), ("feet", "boots"))


def command(session, *texts):
    for text in texts:
        session.act("cmd", "command", text)
        time.sleep(0.4)


def look(session, name, x, distance, height=0.0, pitch=10):
    command(session, f"tp @s {x} {-60 + height} {Z - distance} 0 {pitch}")
    time.sleep(1.5)
    session.frame(name, 2)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--name", default="creatures", help="the frames' name prefix")
    args = parser.parse_args()
    session = ui.Session(args.game_dir, args.evidence)
    join_latest(session)
    time.sleep(3)
    for _ in range(3):
        if session.screen_class():
            close(session)
    command(session, "gamemode creative", "difficulty easy", "time set noon", "weather clear", "clear @s",
            f"kill @e[tag={TAG}]", "tp @s 250 -60 -200 0 10")
    time.sleep(2.0)
    for name, x in ROW:
        command(session, f"summon coppermine:{name} {x} -60 {Z} {FROZEN}")
    command(session, f"summon minecraft:armor_stand {STAND_X} -60 {Z} "
                     f'{{ShowArms:1b,Tags:["{TAG}","clockwork"],Rotation:[180f,0f]}}')
    for slot, piece in ARMOUR:
        command(session, f"item replace entity @e[tag=clockwork,limit=1] armor.{slot} with coppermine:clockwork_{piece}")
    command(session, f"setblock {GOLEM_BLOCK_X} -60 {Z} coppermine:mechanical_assembly_golem replace")
    time.sleep(3.0)
    look(session, f"{args.name}-row", 248.5, 11, pitch=8)
    for name, x in ROW:
        look(session, f"{args.name}-{name}", x, 3.2 if name not in ("slag_warden", "clockwork_chopper") else 5)
    look(session, f"{args.name}-clockwork_armour", STAND_X, 2.6)
    look(session, f"{args.name}-assembly_golem", GOLEM_BLOCK_X + 0.5, 2.8)
    command(session, f"kill @e[tag={TAG}]", f"setblock {GOLEM_BLOCK_X} -60 {Z} minecraft:air replace",
            f"summon coppermine:escapement_colossus 250 -60 -188 {FROZEN}")
    time.sleep(3.0)
    look(session, f"{args.name}-colossus", 250, 8, height=2, pitch=4)
    command(session, f"kill @e[tag={TAG}]", "kill @e[type=minecraft:item,distance=..40]")
    session.act("done", "release-all")
    print("RESULT", args.name)


if __name__ == "__main__":
    main()
