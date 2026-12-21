"""Read the Minecraft clock and witnessed Copperline milestones from one saved local world."""
import argparse
import json
from datetime import datetime
from pathlib import Path
from uuid import UUID


def recap(world, requested=None):
    adv = world / "advancements"
    ids = sorted(p.stem for p in adv.glob("*.json"))
    if requested:
        who = str(UUID(requested))
        if who not in ids:
            raise ValueError("This save has no advancements file for that player.")
    elif len(ids) == 1:
        who = ids[0]
    elif not ids:
        raise ValueError("No player advancement file yet. Save and quit the world once, then retry.")
    else:
        raise ValueError("Choose one player with --player UUID. This save contains " + ", ".join(ids))
    advancement = json.loads((adv/(who+".json")).read_text(encoding="utf-8-sig"))
    events = []
    for key, record in advancement.items():
        if key.startswith("coppermine:") and record.get("done"):
            date = record.get("criteria",{}).get("witnessed")
            if date:
                events.append((datetime.strptime(date,"%Y-%m-%d %H:%M:%S %z"),key.removeprefix("coppermine:")))
    stats_file = world/"stats"/(who+".json")
    ticks = None
    if stats_file.is_file():
        stats = json.loads(stats_file.read_text(encoding="utf-8-sig"))
        ticks = stats.get("stats",{}).get("minecraft:custom",{}).get("minecraft:play_time")
    return sorted(events), ticks


def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("world", type=Path, help="One world folder containing advancements and stats")
    p.add_argument("--player",help="Player UUID for a multiplayer save")
    args=p.parse_args()
    events,ticks=recap(args.world,args.player)
    print(args.world.name)
    if ticks is not None:
        print(f"Minecraft play-time statistic in this world: {ticks:,} game ticks (~{ticks/1200:.1f} minutes at 20 TPS, including idle time).")
    if not events:
        print("No Copperline milestones recorded yet.")
    for date, key in events:
        print(f"{date:%Y-%m-%d %H:%M:%S %z}  {key}")
    if len(events)>1:
        span=(events[-1][0]-events[0][0]).total_seconds()/60
        print(f"{span:.1f} wall-clock minutes between first and last recorded milestones. This can include time offline.")
    print("Minecraft timestamps have one-second resolution. Events in the same second have no measured order.")
    print("This read-only recap cannot distinguish play, waiting, fixtures or commands.")


if __name__=="__main__":
    try:
        main()
    except (ValueError,OSError) as e:
        raise SystemExit(str(e)) from e

