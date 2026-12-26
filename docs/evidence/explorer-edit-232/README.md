# One channel, two viewers

[Network Explorer #232](https://github.com/zekenaulty/Coppermine/issues/232) · [Player guide](../../factory/network-explorer.md) · [Scenario](../../../tools/mcbotty/scenarios/explorer_edit.py)

## Reproduce the connection

Use a disposable, loopback-only dedicated server, flat Overworld, seed `232`, with English McBotty clients at 960 × 720 and GUI scales 2 and 3. Put both players in Survival near (40, −59, 43) before placement. Use the server console or RCON for the long command. Start with air above a solid platform at y = −60.

```mcfunction
setblock 40 -59 40 coppermine:project_table[facing=south]
setblock 42 -59 39 minecraft:barrel
setblock 42 -59 41 minecraft:barrel
setblock 43 -59 40 create:fluid_tank
setblock 41 -59 40 coppermine:copperline_conduit{Ports:{item:{west:{Insert:1b,InsertChannel:12b}}}}
setblock 42 -59 40 coppermine:copperline_conduit{Ports:{item:{north:{Extract:1b,ExtractChannel:4b,RoundRobin:0b},south:{Insert:1b,InsertChannel:2b}},fluid:{east:{Extract:1b,ExtractChannel:13b}}},BlockFaces:[{Arm:"south",Domain:"item",Target:"up",Rule:3,Insert:1b,InsertChannel:3b,Extract:1b,ExtractChannel:11b,Priority:7,Speed:3b,InsertFilter:{Items:[{id:"minecraft:copper_ingot",count:1,Slot:0b}]}}]}
item replace block 42 -59 39 container.0 with minecraft:copper_ingot 12
item replace block 42 -59 39 container.1 with minecraft:iron_ingot 5
```

The north barrel offers yellow. The south barrel's north face touches the conduit, but its **Items · Rule 4** targets the top face. The copper-only insertion starts on light blue. The reverse direction uses blue. The first rule, station connection and fluid tank use other colors.

On both clients open the table with an empty hand, select **Item sides**, the east exit and **Explore**. Use the block arrows to select the barrel at (42, −59, 41). Select **N** and cycle to **Items · Rule 4**. Leave other RCON readers idle during the scenario.

```sh
python3 tools/mcbotty/scenarios/explorer_edit.py \
  --server-dir "$SERVER" --writer "$SCALE2" --peer "$SCALE3" --evidence "$OUTPUT"
```
