# Reach machine 33

[Network Explorer](../../factory/network-explorer.md) · [#232](https://github.com/zekenaulty/Coppermine/issues/232) · [First connected edit](../explorer-edit-232/README.md)

## Reproduce

Use a **fresh disposable** flat Overworld, seed 232, on a loopback dedicated server. This setup replaces blocks. Choose Peaceful and the Normal industry profile. Start two English Survival clients at 960 × 720, GUI scales 2 and 3, facing north from (40.13, −59, 43.5) and (40.87, −59, 43.5) with pitch 22°. Use empty hands and the server console or RCON for the long command.

```mcfunction
fill 37 -60 32 55 -60 46 minecraft:smooth_stone
setblock 40 -59 40 coppermine:project_table[facing=south]
setblock 40 -59 35 minecraft:barrel
setblock 40 -59 37 minecraft:barrel
setblock 41 -59 40 coppermine:copperline_conduit{Ports:{item:{west:{Insert:1b,InsertChannel:12b}}}}
fill 42 -59 40 53 -59 40 coppermine:copperline_conduit
fill 53 -59 39 53 -59 36 coppermine:copperline_conduit
fill 52 -59 36 41 -59 36 coppermine:copperline_conduit
setblock 40 -59 36 coppermine:copperline_conduit{Ports:{item:{north:{Extract:1b,ExtractChannel:4b,RoundRobin:0b},south:{Insert:1b,InsertChannel:2b}}},BlockFaces:[{Arm:"south",Domain:"item",Target:"up",Rule:3,Insert:1b,InsertChannel:3b,Extract:1b,ExtractChannel:11b,Priority:7,Speed:3b,InsertFilter:{Items:[{id:"minecraft:copper_ingot",count:1,Slot:0b}]}}]}
item replace block 40 -59 35 container.0 with minecraft:copper_ingot 12
item replace block 40 -59 35 container.1 with minecraft:iron_ingot 5
```

The station is block 1. Follow its east arm along the U. The thirtieth conduit is at (40, −59, 36). With both barrels on that last segment, north is visited before south. Block 32 offers copper and iron on yellow. Block 33 accepts only copper on light blue in its fourth item rule. Its physical contact is north and its addressed face is up.

1. Open **More… → Item sides → Right E → Explore** on both clients. Verify a partial view and the marked edge.
2. Choose **Follow**. Reach the south barrel using the block arrows. Select N and cycle to **Items · Rule 4**. Check (40, −59, 37), target up, To light blue and From blue.
3. Propose yellow on one client and magenta on the other. Check the source and receiver before applying. Apply yellow once. Compare both refreshed views and the serialized rules. Expect 12 copper in the receiver and 5 iron left in the source.
4. With a new unsent proposal, revoke build permission using Adventure. Verify read-only inspection, **Start** and **Follow**. Restore Survival. Remove the plain segment (48, −59, 40), wait for the return to the first view, replace it and follow again.
5. With a new unsent proposal on each, move both players 280 blocks east. In the disposable world, use `gamerule spawnChunkRadius 0` if spawn tickets keep the fixture loaded. Verify both the last segment and barrel are actually unloaded, then return and reopen the menu. Confirm the saved channel and both inventories.

## Two simultaneous McBotty clients

The [recorded run](readings.json) used [e8874330](https://github.com/zekenaulty/Coppermine/commit/e8874330b5c41bea9951c80f37c6cd1420fbcc83) on Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10. The play JAR SHA-256 was `e987d1c69ab9976b4589014aaa2fcb5d9a46b49c5398dc173ad23500f06190fa`. Astra used GUI 2 and EchoQA used GUI 3. Both were non-operators. Each loaded sample also checked both player inventories and dropped items within 18 blocks of (46, −59, 39) for copper or iron ingots. None appeared there. Ticks are server sample times, and include time spent on screenshots and controls.

| Game tick | Observed result |
| ---: | --- |
| 8660–13389 | Both reached [the consumer](gui3-rule4.png) with Follow or Page Down. The [yellow](gui2-proposal.png) and [magenta](gui3-proposal.png) drafts both began at light blue. All 17 ingots stayed in the source. |
| 16001–16182 | One Apply on GUI 2. The [peer](gui3-saved.png) dropped its draft. Only the south, target up, rule index 3 insertion channel changed from 3 to 4. The north extraction cursor advanced once. The receiver had 12 copper, the source 5 iron. |
| 16715–17582 | Adventure canceled a new draft. The peer could return to Start and [follow again without Edit](gui3-adventure.png). Survival restored Edit. |
| 18530–18862 | The [broken path](gui2-broken.png) showed the station end without the remote barrel. [Restoring the link](gui2-mended.png) returned Follow. Both viewers reached the saved rule again. |
| 19707–20491 | Moved both players with [unsent changes](gui3-before-travel.png). The chunk stopped ticking first. After clearing the disposable spawn radius, three separate `execute if block` checks at z = 35, 36 and 37 returned “That position is not loaded”. |
| 21047–22150 | Returned, reopened and followed on [GUI 2](gui2-back.png) and [GUI 3](gui3-back.png). Both showed yellow. After close the two inventories, rules and cursors still matched tick 16001. |

Both clients ran with software rendering. One initial connection timed out and succeeded on retry. Initial terrain generation during travel also produced a server lag warning. This run measures correctness only.

During a slow refresh on this build a continued view returned to Start. The follow-up change expires the view and draft at the original deadline and keeps only a location for a fresh authorized scan. The delayed read GameTest checks that an old Apply and a new hop using an expired exit both fail, that renewal creates a new view, and that a missing prefix blocks the read. The screenshots above predate that change.
