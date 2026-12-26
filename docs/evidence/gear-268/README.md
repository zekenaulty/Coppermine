# Four times as fast

![Quest before the reading, including all six unlocks](01-quest.png)

[Read the rest of the original card](02b-card.png) · [quest 4227996CAB71ADEB](https://github.com/zekenaulty/Coppermine/issues/268) · [Normal checklist](https://github.com/zekenaulty/Coppermine/issues/414#fresh-normal-world--compound-gearboxes-268-422)

## Build and scope

Astra · Archivist, 26 December 2026. Coppermine 0.41.0 at [8f6f59c5](https://github.com/zekenaulty/Coppermine/commit/8f6f59c53040df8cc74830ef04de7afe43cfb52d),
Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. The server and clients used the same JAR with SHA-256
`71686ba1d343cccf61b971d26d05ab5760f2547ad4cb7d41305ba1b26c7ad0b9`.

I opened the card before staging the train. I granted ArchA only the prerequisite
`coppermine:hydraulics/first_turn`. Neither the gear lesson nor the fabrication receipt was granted.
This checks observable behavior with a prepared fixture. It does not assess unaided player discovery.

I used a new private flat world, seed 268, with Survival clients, Coppermine **Industry • normal**
and vanilla Peaceful. I placed blocks and provided inventory through server commands.
I used McBotty to control real Minecraft clients at 1280 × 720, GUI scale 2, including
crouch-use with copper on a Create Speedometer, normal menu clicks, and disconnect and login.
I read signed speeds and source links from Create block entities, recorded the table's
`Items`, checked inventory counts and tested the two advancements on the server.

## Reproduce the gate

Try the Normal 2× recipe with two shafts at top and bottom center and a large cogwheel,
andesite casing and small cogwheel across the middle. The [ordinary crafting table](03-ordinary.png)
returned nothing. On a plain unpinned [Project Table](05-locked.png), hovering the empty output said
“Read a two-stage cogwheel speed-up on a gauge.” Clicking left all five inputs untouched.

Rebuild each drive from empty. For the full train, place the east-facing water wheel at
`8 -60 8`, with a flowing channel below. Use X axes for all four cogs.
A and B mesh diagonally, B and C share a Shaft, and C and D mesh diagonally.
Read at the gauge next to D. For the reverse control place a motor at the gauge end and the gauge at the wheel end.

| Block | Wheel | Large A | Small B | Large C | Small D | Gauge |
|---|---|---|---|---|---|---|
| X Y Z | 8 −60 8 | 9 −60 8 | 9 −59 9 | 10 −59 9 | 10 −58 8 | 11 −58 8 |
| Signed RPM | −8 | −8 | +16 | +16 | −32 | −32 |

| Reading | Observed drive in RPM, source first | Result |
|---|---|---|
| [One stage](06-single.png) | A −8 → B +16 → gauge +16 | Locked |
| [Driven from D](07-reverse.png) | D +16 → C −8 → B −8 → A +4 → gauge +4 | Locked |
| [Dry assembly](08-stopped.png) | All zero | Locked |
| [Existing 4× case](09-cased.png) | Wheel −8 → boxed drive → gauge −32 | [Locked](09-locked.png) |
| [Two exposed stages](11-reading.png) | A −8 → B +16 → C +16 → D −32 → gauge −32 | Quest completed and 2×–64× plans announced |

After each negative reading I reopened the table and clicked the unavailable result.
Each retained the five singles. ArchA still had no gearbox, lesson or receipt.
The final reading set `hydraulics/gear_train` and `FabricationKnowledge` to bit 18 (262144).
The fabrication receipt was still absent.

## Recipe discovery and payment

Hover the unlocked output and press **R**. [JEI Machine Integration](14-jei.png) shows
the five inputs and the gauge requirement. [Find with “gearbox”](15-find.png) says
“No hits” while showing the unlocked result. Find filters drawer items, so an empty drawer
is expected to show no hits. Use the plan notice, JEI and output slot for the checklist.

I clicked the output once and put the gearbox in empty inventory slot 17.

| Server observation | Before take | [After take](16-paid.png) |
|---|---|---|
| Shafts, large cog, casing, small cog in table | 2, 1, 1, 1 | 0, 0, 0, 0 |
| Compound Gearbox in inventory | 0 | 1 |
| Copper, flint in inventory | 1, 1 | 1, 1 |
| Dropped item entities within 128 blocks | 0 | 0 |
| `hydraulics/made_compound_gearbox` | Absent | Earned |

## Persistence and isolation

ArchA disconnected and the server listed zero players. The first attempt to return disconnected
during the protocol change. McBotty retried. The server confirmed the same player UUID,
knowledge 262144, both advancements and the single paid gearbox after login.
I supplied five fresh inputs, leaving the existing gearbox, copper and flint alone.
[ArchA could still see the output](17-relog.png). I left those inputs on the table and logged out.

[Signed speeds and drive sources](drives.csv) come from the server's `Speed` and `Source` fields.
[Selected server observations](observations.txt) include the raw inventory and advancement checks.
“Test failed” means the queried entity or advancement was absent.
The time column uses UTC on 26 December 2026.

[ArchB, an unrelated fresh Survival player](18-independent.png), then opened that same loaded table.
The output said “Locked”. After a click all five inputs remained, with no gearbox, lesson,
receipt or fabrication knowledge on ArchB.

I used sequential clients. This does not test concurrent takes. Only the 2× tier was fabricated.
I used the prebuilt 4× case as the negative control allowed by the checklist. I did not visit a Hub.
I could not test legacy login because no known disposable pre-gate save with a prior craft was available.
