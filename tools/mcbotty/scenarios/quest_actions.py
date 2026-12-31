"""#905: can a player act on a quest card with its paragraphs covered?

python tools/mcbotty/scenarios/quest_actions.py --game-dir runs/qa-client-NAME --world --evidence DIR
    [--difficulties expert extreme easy] [--cards-only]
Start a fresh disposable client at the title, 1280x720. Repeat with guiScale:3 in options.txt and --cards-only.
Run it on the old jar and the new one with separate evidence folders to compare.

It drives The Shed with Two Wheels with a real Millstone. A placeholder mill with no owner, like a village's, must
not earn Create's credit. Nine fines finish one half while the card is open. A mill the player places, feeds and
empties by hand finishes the other half. Then it frames compound, machine, crafting and non-item cards.
report.json holds the server's own criteria after each step. The bridge can't read FTB's card, so read the frames:
cover everything below the summary and name the action, the input, the quantity and what is left.
"""
import argparse
import json
import sys
import time
from pathlib import Path

sys.path[:0] = [str(Path(__file__).resolve().parents[1]), str(Path(__file__).resolve().parent)]
from field_manual import say  # noqa: E402
from quest_glance_cards import close, open_card  # noqa: E402
from quest_live import SoloSession  # noqa: E402
from storage_kit_repaint import rejoin  # noqa: E402

SHED = "06FD7FC8832ACC72"
SAMPLE = "5CD6DAA72FC8191E"
MILL_BATCH = "coppermine:assay/mill_batch"
CREDIT = "create:millstone"
# Card, quest id, prerequisites to complete first, and advancements to grant to reach a half-finished state.
CARDS = [
    ("wash-receipt", "11B82FC4E645093B", ("48EA8E87289AAF48",), ("coppermine:assay/wash_receipt handled_two_grains",)),
    ("return-address", "45A14EF6A8911FBA", ("136082F3977102DD", "1F1ADBC5533325F2"), ("coppermine:postmark/copper",)),
    ("age-two", "2B7622FE2C028996", ("565BA1DB129C5F0C", "52B79795A7F5FAD1"), ("coppermine:field/kiln",)),
    ("two-pots", "05E3BF85D332779F", ("51754600DE6D680D",), ()),
    ("gravel", "51754600DE6D680D", (), ()),
    ("made-crusher", "6C09A45D41FA7D81", ("35CACCA8DFA659DF",), ()),
    ("fiber-mesh", "117A40B5081AAB4F", (), ()),
    ("first-supper", "535F444C38DA8051", (), ()),
    ("water-wheel", "696BF1B9CCD63E67", (), ()),
    ("landing", "500F5A6C51D9FA91", ("52B79795A7F5FAD1",), ()),
    ("village-mill", "56068FAD0637D1DD", ("3A61DACE27ACD560",), ()),
    ("lumber-mill", "7CF97DA212276CB6", ("28D108F07E208851",), ()),
]
WILD, OWN = 40, 46  # x of the ownerless mill and of the player's own, on the flat world's grass at y -60


def held(session, advancement, criterion):
    """Whether the player has this criterion, asked through a selector so nothing changes."""
    lines = say(session, "criteria", f"execute if entity @s[advancements={{{advancement}={{{criterion}=true}}}}]")
    return any("Test passed" in line for line in lines)


def criteria(session):
    return {"create_credit": held(session, CREDIT, "0"),
            **{c: held(session, MILL_BATCH, c) for c in ("mill_credited", "held_nine_together", "held_dry_pile")}}


def card(session, quest, name):
    open_card(session, quest)
    session.act(name, "mouse", "move", "--x", 4, "--y", 4)
    session.frame(name, 6)


def mill(session, name, x, by_hand):
    """Feed one gravel to a powered Millstone and take the output with an empty hand."""
    # The step has to stand before the player does. "tp ... facing" aims from the feet, so give the angles.
    session.act(name, "command", f"setblock {x + 2} -60 40 stone")
    session.act(name, "command", f"setblock {x} -59 40 air")
    session.act(name, "command", f"setblock {x} -60 40 create:creative_motor[facing=up]")
    session.act(name, "command", f"tp @s {x + 2}.5 -59 40.5 90 41")  # the motor's top face
    session.act(name, "settle", 30)
    if by_hand:
        session.act(name, "command", "item replace entity @s weapon.mainhand with create:millstone")
        session.act(name, "settle", 10)
        session.act(name, "key", "key.use", "click")
    else:
        session.act(name, "command", f"setblock {x} -59 40 create:millstone")
    session.act(name, "settle", 20)
    session.act(name, "command", "item replace entity @s weapon.mainhand with air")
    session.act(name, "command", f'summon item {x}.5 -57.8 40.5 {{Item:{{id:"minecraft:gravel",count:1}}}}')
    for _ in range(60):
        if any("iron_fines" in line for line in say(session, name, f"data get block {x} -59 40 OutputInventory")):
            break
        time.sleep(1)
    else:
        session.frame(f"{name}-stuck")
        raise SystemExit(f"{name}: the Millstone never finished its gravel")
    session.act(name, "command", f"tp @s {x + 2}.5 -59 40.5 90 29")
    session.act(name, "settle", 10)
    session.act(name, "key", "key.use", "click")
    session.act(name, "settle", 20)
    session.frame(f"{name}-emptied")


def shed(session, scale, report):
    session.act("shed", "command", f"ftbquests change_progress @s complete {SAMPLE}")
    card(session, SHED, f"shed-s{scale}-1-start")
    report["start"] = criteria(session)
    close(session)
    mill(session, "ownerless", WILD, False)
    report["ownerless_mill"] = criteria(session)
    card(session, SHED, f"shed-s{scale}-2-ownerless-mill")
    session.act("fines", "command", "give @s coppermine:iron_fines 9")
    session.frame(f"shed-s{scale}-3-nine-fines-live", 40)
    close(session)
    report["nine_fines"] = criteria(session)
    # Spend the fines. The server keeps the weigh-in, and the card must agree.
    session.act("fines", "command", "clear @s coppermine:iron_fines")
    card(session, SHED, f"shed-s{scale}-4-fines-spent")
    close(session)
    mill(session, "own", OWN, True)
    report["own_mill"] = criteria(session)
    time.sleep(1)
    card(session, SHED, f"shed-s{scale}-5-complete")
    close(session)


def other_order(session, scale, report):
    """Mill credit first, with the card open."""
    session.act("again", "command", f"advancement revoke @s only {MILL_BATCH}")
    session.act("again", "command", "clear @s")
    session.act("again", "command", f"ftbquests change_progress @s reset {SHED}")
    session.act("again", "settle", 30)
    session.act("again", "command", "give @s minecraft:gravel 1")
    session.act("again", "settle", 20)
    card(session, SHED, f"shed-s{scale}-6-mill-first")
    close(session)
    report["mill_first"] = criteria(session)
    card(session, SHED, f"shed-s{scale}-7-before-pile")
    session.act("again", "command", "give @s coppermine:iron_fines_pile")
    session.frame(f"shed-s{scale}-8-pile-live", 40)
    close(session)
    report["pile"] = criteria(session)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--game-dir", required=True)
    parser.add_argument("--evidence", required=True)
    parser.add_argument("--world", action="store_true", help="make a Superflat world from the title screen first")
    parser.add_argument("--cards-only", action="store_true", help="skip the milling; frame the cards")
    parser.add_argument("--difficulties", nargs="*", default=(), choices=("easy", "normal", "expert", "extreme"))
    args = parser.parse_args()
    s = SoloSession(args.game_dir, args.evidence)
    if args.world:
        s.create_world("905")
    scale = int(s.status()["window"]["gui_scale"])
    report = {"scale": scale}
    # Clear an earlier run in the same world. The revokes say nothing on a new one.
    for command in ("gamerule sendCommandFeedback false", "gamemode survival", "difficulty peaceful", "clear @s",
                    "curios clear @s", "time set 6000", "gamerule doDaylightCycle false",
                    "tp @s 43.5 -60 44.5", f"advancement revoke @s only {CREDIT}", f"advancement revoke @s only {MILL_BATCH}",
                    f"ftbquests change_progress @s reset {SHED}"):
        s.act("setup", "command", command)
    if args.cards_only:
        s.act("shed", "command", f"ftbquests change_progress @s complete {SAMPLE}")
        card(s, SHED, f"shed-s{scale}-1-start")
        close(s)
    else:
        shed(s, scale, report)
        other_order(s, scale, report)
    for slug, quest, needs, grants in CARDS:
        for need in needs:
            s.act(slug, "command", f"ftbquests change_progress @s complete {need}")
        s.act(slug, "command", f"ftbquests change_progress @s reset {quest}")
        s.act(slug, "settle", 25)
        card(s, quest, f"{slug}-s{scale}")
        for grant in grants:
            s.act(slug, "command", f"advancement grant @s only {grant}")
        if grants:
            s.frame(f"{slug}-s{scale}-half-live", 30)
        close(s)
    for mode in args.difficulties:
        s.act(mode, "command", f"coppermine difficulty set {mode}")
        time.sleep(1)
        rejoin(s)
        for command in (f"advancement revoke @s only {CREDIT}", f"advancement revoke @s only {MILL_BATCH}",
                        "clear @s", f"ftbquests change_progress @s reset {SHED}"):
            s.act(mode, "command", command)
        s.act(mode, "settle", 25)
        report[f"{mode}_active"] = [line for line in say(s, mode, "coppermine difficulty") if "Industry" in line]
        card(s, SHED, f"shed-s{scale}-{mode}")
        close(s)
    (Path(args.evidence) / f"report-s{scale}.json").write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n",
                                                            encoding="utf-8")
    print(json.dumps(report, indent=2))
    if not args.cards_only:
        got = [tuple(report[k][c] for c in ("mill_credited", "held_nine_together")) for k in ("ownerless_mill", "nine_fines", "own_mill")]
        if got != [(False, False), (False, True), (True, True)] or not report["pile"]["held_dry_pile"]:
            raise SystemExit(f"The server's record differs from the card's two requirements: {got}")
    print("scenario complete")


if __name__ == "__main__":
    main()
