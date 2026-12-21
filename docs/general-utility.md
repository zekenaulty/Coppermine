# General field skills

Learn and enable these perks in General. Their commands work in Survival and Adventure without operator permissions. You can turn each perk off independently.

| Perk | Command | Result |
| --- | --- | --- |
| Gather | `/copperline gather` | Pick up your nearby block drops once. Ranks 1, 2 and 3 reach 2, 3 and 4 blocks. |
| Familiar | Use Gather with Familiar enabled | Only collect items matching a stack already in your inventory or equipped work belt, including its components. |
| Trail | `/copperline trail` | Get a bearing to where you stood at your most recent item toss, for five minutes of game time. |
| Wayback | `/copperline trail mark` | Save your current position, replacing your previous point. |
| Wayback | `/copperline trail back` | Get a bearing to your saved point. |

## Gathering a harvest

Break blocks yourself with Gather enabled. After the usual pickup delay, look for a clear line to the drops and run the command. Gather checks the last 32 eligible drops from the past 30 seconds of this session. It runs at most once every 10 ticks. The range is a straight-line distance from your position.

Gather uses ordinary inventory pickup. Leave room in your inventory and turn off belt magnet pickup first. Belt filters still apply. Familiar can match stock in a belt drawer, but the collected items go into your inventory. Full inventories and partial pickups leave the excess on the ground.

Only unchanged, stackable, transferable drops from ordinary blocks qualify. Gather skips block entities such as chests, items tossed by players, other players’ harvests, reserved drops, changed stack sizes, and items behind solid blocks or in protected areas. It never searches unloaded chunks. Merged stacks and partial remainders can still be picked up normally.

## Reading a bearing

The answer gives horizontal distance, compass direction, height difference and coordinates in your current dimension. North is negative Z and east is positive X. A positive height difference means the point is above you. Return to the original dimension to read a bearing there.

Only you can see your points. Trail remembers your position when you tossed an item, even if it has since moved or disappeared. Wayback keeps its own point until you replace it. Neither command follows an item or player, loads terrain, or teleports you.
