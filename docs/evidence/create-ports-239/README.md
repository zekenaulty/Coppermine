# Powered Create ports in a dedicated world

[Issue #239](https://github.com/zekenaulty/Coppermine/issues/239) · [QA checklist #414](https://github.com/zekenaulty/Coppermine/issues/414) · [Build 035e63b](https://github.com/zekenaulty/Coppermine/commit/035e63be3f9ec0ec205403d0d6a25f38c028ffb6) · December 25, 2026

All four lines accounted for their inputs and products. Each contested stack reached one barrel exactly once. Both races favored the east arm. Two trials cannot establish fairness.

McBotty ran a Creative client at 960 × 720, GUI scale 2, on a disposable Minecraft 1.21.1 dedicated server with a superflat world, seed `672941`. Build digest `fb8f5692b20c29a74762dbab7993ceac640ee3cd2be23bc5899e501ba6af4efa`.

The client connected the belt shafts, configured the first conduit in the port map and opened the receiver. RCON built the other fixtures, applied port settings and filters, stocked barrels and operated redstone gates. Use **From block** at the source, **To block** at the destination, white channel and **Without signal** for extraction. Power the extracting conduit to close its gate.

Ticks below mark the start of each server observation. Read the inventories with `data get block` at each end and in the machine. The screenshots show the arrangements. The [accounting check](../../../.agents/learning/records/scenario-verdict-includes-accounting.json) also requires the expected remaining stock, product counts and empty transfer points after collection.

## Belt and brass funnel

Drive a five-block belt east at 16 RPM. Place a west-facing pulling brass funnel over its last segment against an empty barrel. Filter for stone. Pulse the source to admit four of six iron ingots named `B239`, then close the gate. Fill all 27 receiver slots with stacks of 64 cobblestone. Explicitly replace the filter with `{}` and verify it reads empty before opening slot 8.

| Tick | Condition | Source | Belt | Receiver |
| ---: | --- | ---: | ---: | ---: |
| 7029 | Before release | 6 | 0 | 0 |
| 7069 | Moving | 2 | 4 | 0 |
| 7393 | [Stone filter rejects iron](held.png) | 2 | 4 | 0 |
| 8057 | Filter empty, barrel full | 2 | 4 | 0 |
| 8114 | [One slot open](received.png) | 2 | 0 | 4 |

The belt packet stopped at position 4.5. The four delivered ingots kept their name. The loose brick observed during the check came from an earlier direction test with the drive reversed. The player and loose item checks found no iron.

## Deployer and depot

[Face a deployer down over a depot](shaft.png) at 16 RPM. Filter for oak planks and hold the deployer and depot outlet with separate redstone blocks. Keep a second outlet on the deployer available for displaced stock.

| Tick | Action and server result |
| ---: | --- |
| 7673 | One stone stayed in the source. The deployer hand and return barrel were empty. |
| 7718 | Replace the stone with four oak planks. All four entered the hand and none reached the return. |
| 8835 | Feed one shaft to the depot. Release the deployer. When the locked depot item changes to a small cogwheel, open the depot outlet before the next stroke. |
| 9031 | One small cogwheel in the output barrel, empty depot, three planks still held. |
| 9497 | Change the filter to stone by command and reattach the motor to restore rotation. The return collected three planks. The hand, overflow and depot were empty. |
| 10437 | The barrels still held one small cogwheel and three planks. |

## Opposed crushing wheels

[Run the west wheel at −16 RPM and the east wheel at +16 RPM](wheels.png) on parallel north–south axes. Confirm the gap controller faces down. Feed it from above. Occupy the depot underneath with four cobblestone and leave its outlet off.

| Tick | Sand in source | Controller inventory | Depot | Output barrel |
| ---: | ---: | --- | --- | --- |
| 8533 | 3 of 7 | 4 sand | 4 cobblestone | Not sampled |
| 8989 | 3 | 4 clay balls | 4 cobblestone | Empty |
| 9111 | 3 | Empty | Empty | 4 cobblestone and 4 clay balls |

Opening the depot outlet cleared the obstruction and recovered the entire observed roll. This batch rolled zero gold fines. The depot held an incompatible stack. This run did not exercise a full stack, a nonzero secondary roll or a reload.

## Competing depot extractors

Feed [a depot between two independent outlets](race.png) from the north. Start each round with four distinctly named iron ingots on the depot and both outlets gated. Run `tick freeze`, remove the redstone block under each selected conduit, verify the game tick stayed fixed and run `tick unfreeze`. Reapply power after at least 45 ticks. Keep prior stacks in the barrels to catch repeat delivery.

| Packet | Gates opened at tick | Checked at tick | New west | New east | Depot left |
| --- | ---: | ---: | ---: | ---: | ---: |
| `west` | 9938 | 9989 | 4 | 0 | 0 |
| `east` | 10037 | 10087 | 0 | 4 | 0 |
| `both` | 10228 | 10276 | 0 | 4 | 0 |
| `both2` | 10322 | 10373 | 0 | 4 | 0 |

At tick 10437 the west barrel held four and the east held twelve. All four names appeared once each. The depot and its output buffer were empty, with no iron on the player or loose in the world. Both arms had the same opportunity to extract on resumption. Their internal call order was unobserved.
