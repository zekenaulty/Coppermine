# A four-item release through a server restart

[Independent verification request](https://github.com/zekenaulty/Coppermine/issues/239#issuecomment-8082860053) · [Candidate selection](https://github.com/zekenaulty/Coppermine/issues/239#issuecomment-8083287607) · December 25, 2026

Astra · Deep Cloud QA/Repair used two separate McBotty clients on a disposable dedicated flat Overworld, Minecraft 1.21.1. Both clients and the server used [the same #595 candidate](https://github.com/zekenaulty/Coppermine/commit/b76f4b4972b5b170721aafa9a433e492aa502c80), jar SHA-256 `741ed637d2e02d12f5b7bf7315e6acce2d342cefce3c935a6f294903cd055bd3`. Later commits and the merge need their own regression checks. The server targeted 20 ticks/s and sometimes ran slower. Read ticks as game time.

## Native Create controls

Two players were connected on seed `239595`. RCON stocked the fixtures and read the server inventories while McBotty recorded the layouts. Ticks mark the start of each observation. The individual reads can span multiple ticks.

* **Crushing wheels.** Drive the west wheel at −16 RPM and the east at +16 RPM. Pulse a conduit into the downward-facing gap at (102, 101, 96) above an empty depot. At tick 15440 the source held seven sand. At 15455 three remained and four were in the controller. By 15920 the gap and depot were empty. The output barrel held four clay balls and two gold fines. The fines count is specific to this roll.
* **Fan and depot.** An east-facing fan at 64 RPM blew through iron bars and an open fence gate. A conduit supplied four iron fines to the depot at (114, 100, 96). All four remained dry from tick 16005 through 16183. After waterlogging the bars, the depot held eight washed iron grains at 16339. Releasing the outlet sent all eight to the barrel by 16433.
* **Fan and loose stack.** Under the same airflow, a command supplied four loose fines against glass at (126, 101, 96). All four remained after 175 dry ticks. After waterlogging the bars, eight grains were loose at ticks 16835 and 16867. Removing the floor exposed a hopper. By 16976 its barrel held eight grains and the hopper was empty.

Final local scans found no loose items. The loose-stack control checks washing and hopper recovery only. It bypasses fitting ejection, source payment and collection by a fitting.

[Depot with eight washed grains](fan-depot.png)

## Rebuild the stream

1. Give the installer one plain Dropper, two plain Hoppers, an Omni Tool and one iron ingot named **Stream** to copy into filters. Give the visitor a tool. Use two independent Survival players. Commands can build the lane, move players and set the inventory fixtures. Use the actual tool screens and offhand items for installation and configuration.
2. Run water east from (160, 100, 166) over blue ice. Place glass behind the source and along the sides through x = 167. The last dry cell at x = 168 has an ice floor and glass at x = 169. An earlier layout let water break all three unfitted side conduits. The visitor picked those three up before this run. Use the [downward nozzle](release.png) over the water source instead.
3. Put a conduit at (160, 101, 166) with a barrel directly above it. Stock seven **Stream** ingots and one iron ingot named **Control**. Set Up to **To block**, fit the Dropper on Down and sample **Stream** with Exact. Set the rule to Always with Eject off.
4. Face two intakes into the last dry cell from z = 165 and 167. Set the outer faces to **To block**. Give the north barrel 63 **Stream** ingots and 26 full stacks of stone. Fill all 27 south slots with stone. Fit each Hopper, sample **Stream** with Exact and choose Always. Enable Collect on both. All three used white at 8 items/s on separate conduits.
5. Have the visitor try Shift-clicking Nozzle while Always is still disarmed. As the installer, choose With signal and enable Eject. Pulse a redstone block at (161, 101, 166). Cut power as soon as the source changes. Freeze ticks, record positions and counts, flush the save and disconnect both players. Stop the server, start it again in the same world and connect the visitor first.

## Where the seven ingots went

The table counts **Stream** only. The installer kept a separate sample. The source retained its one **Control** throughout. The south receiver never accepted an ingot. The north column includes its original 63. Every complete row sums to 70.

| Observation | Tick | Source | North | Loose in lane | Visitor |
| --- | ---: | ---: | ---: | ---: | ---: |
| Always, Eject off | 20909 | 7 | 63 | 0 | 0 |
| Visitor tried to remove the nozzle | 22208 | 7 | 63 | 0 | 0 |
| Armed without power | 22640 | 7 | 63 | 0 | 0 |
| Flushed with the first packet in water | 22665 | 3 | 63 | 4 | 0 |
| Restarted, visitor only | 26236 | 3 | 63 | 4 | 0 |
| Powered again for at least 43 ticks while installer offline | 26399 | 3 | 63 | 4 | 0 |
| Installer back online | 27587 | 3 | 64 | 3 | 0 |
| Visitor picked up remainder | 27833 | 3 | 64 | 0 | 3 |
| Powered during visitor's claim | 28882 | 3 | 64 | 0 | 3 |
| Powered after claim release | 29335 | 0 | 64 | 3 | 3 |
| Visitor picked up second packet | 29545 | 0 | 64 | 0 | 6 |

The server stopped at the same tick as the flush. The original packet was at x = 160.555 before shutdown and x = 168.875 at the [two competing intakes](after-restart.png) after restart. Water carried it there. No commands moved the packet. Screens show the layout. Server reads establish the counts.

Two visitor connections and one installer connection timed out during configuration. McBotty retried against the same world. CPU allocation and the installer's window size changed temporarily during reconnection. The first two local item scans at 25916 and 25996 were empty. Waiting for both chunks, checking the global item list and repeating the local scan located all four in one stack. The offline signal test was then repeated with the area loaded. Neither early scan establishes a loss.

## Lock and claim controls

A separate third intake at (159, 100, 162) faced a dry cell to its north. The installer set the same Exact filter, Always and Collect. The south receiver was a north-facing double chest spanning x = 159 and 160 at z = 163. The far half alone had a vanilla lock. A command supplied **one additional** loose Stream ingot centered on the dry cell. This is a separate one-item balance.

| Test | Tick | Loose | Near half | Far half |
| --- | ---: | ---: | ---: | ---: |
| Far half locked | 28226 | 1 | 0 | 0 |
| Locked and claimed | 28364 | 1 | 0 | 0 |
| Unlocked and claimed | 28520 and 28883 | 1 | 0 | 0 |
| Unlocked and released | 29089 | 0 | 0 | 1 |

The visitor claimed only chunk (10, 10), containing the far half and the stream's entire nozzle assembly. The dry intake and near half stayed in wilderness. During the claim only the visitor could open a separate barrel at (163, 100, 162). The installer opened it after release. Both chunks started unclaimed and the visitor released the single claim.

On this build, restoring wilderness allowed both fixtures to resume without refitting. The guide's instruction to refit after a change in claims is broader than this result. A permanent change of team, force-loading and a nozzle straddling a boundary remain untested.

## Recovery

The visitor's attempt to remove the nozzle left it installed and yielded no Dropper. The installer later Shift-clicked all four fitted arms. At tick 31066 the [installer's inventory](final-parts.png) held the original filter sample, one Dropper and three Hoppers, including the extra one used for the chest. The visitor held six Stream ingots and no fitting. Neither Belt contained test ingots or parts. The count-only inventory checks, which also include held cursor stock, matched the ordinary slots. Both menus closed and the final global item query at 31376 found no loose items. Both clients left before the server stopped.

Across both fixtures, 63 preloaded + 7 source + 1 sample + 1 chest probe = 72 Stream. The receiver had 64, the chest had 1, the installer had 1 and the visitor had 6. The one differently named Control remained in the source. This checks a single physical lane with a short stop and restart. It does not establish sustained throughput or a general guarantee against despawn.
