# Operator only · after the prediction is sealed

Do not show these notes during the first reading. Confirm the player has saved their prediction, intended input and expected later outcome. Keep their first record, including prior exposure. Leave the choice and all workshop controls to them. For an untouched control trial or another reader, stage a new world separately.

Use the same checkout, the prepared client name and the `qa818` function in the operator notes. Use a new evidence directory for each run. Keep the whole site loaded. Let the reader finish their inputs, then close the menu without changing settings. Do not open the pause screen. The observation commands give feedback in the in-game chat and in the client's local log. They never tell the player what should have happened.

## One supply event

Before **each** event, record the prediction and the starting observations below. Only proceed with slot 0 alone holding exactly 64 plain stone bricks, no loose stone, no outstanding production or traveling goods, and an empty slot 1. Allow outstanding work to finish. Stop and record any other state. Never force work through by resetting inventory, charge or controls.

Run this single command once at the agreed time. It adds exactly four **stone** to the home table. Do not repeat it if the reply is uncertain. Check the log and both tables first.

```bash
qa818 command 'data modify block 41 80 129 TableDrawerGroups append value {Slot:1,Type:{id:"minecraft:stone",count:1},Quantity:4}'
```

## Observe without choosing

Watch the workshop and path. Use the same observations before supply, during movement if any, and after activity settles. Read the player-visible counts at the two tables separately. These are additional operator checks in world view.

```bash
qa818 command 'data get block 41 80 129 TableDrawerGroups'
qa818 command 'data get block 41 80 129 SupplyReserves'
qa818 command 'data get block 47 80 129 TableDrawerGroups'
qa818 command 'data get block 42 80 129 Mobility.Phase'
qa818 command 'data get block 42 80 129 Mobility.Cargo'
qa818 command 'data get block 42 80 129 Mobility.Fittings.Items[0].components."minecraft:custom_data".DriveCharge'
for x in 26 27 28 29; do
  qa818 command "execute if block $x 80 134 stone_bricks"
  qa818 command "execute if block $x 80 134 air"
done
qa818 settle 5
grep -F '[CHAT]' "$game/logs/latest.log" | tail -n 24
```

Record each drawer's Quantity, the protected amount, actual cargo, charge, number of stone-brick cells and number of air cells. A missing drawer or cargo field on a confirmed table or dock can mean empty. A negative block test means that particular block type was absent. Check the blocks directly if a reply is missing. Sampling is sequential. Compare two settled observations at least 40 ticks apart, allowing for production and any full return trip. If the state never settles, report that and stop.

Only give another batch on a new prediction and an explicit request for another supply event. Record any interventions between observations. Keep judgments and footage private until the independent reader seals their results. No save transfer.
