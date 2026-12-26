# Fuel generators

A Fuel Generator converts ordinary coal, charcoal or coal blocks into Forge Energy (FE). It gives a small factory power after dark and can cover a shortfall on an existing line. For steady operation, a turning dynamo or a glowstone core has no continuing coal cost. Fuel generators produce no shaft power.

## Build and use

Craft one with a furnace in the middle, a copper sheet on either side, an electron tube above and Red Alloy Wire below. The sheets and wire form the winding. There is no separate coil item.

- Use plain fuel on the generator or feed it from the top. One slot holds up to a stack of one kind. Take unburned stock from below or crouch and use an empty hand. Inspect with an empty hand or goggles.
- Attach wire, a conduit or a load to a horizontal face. The four sides share one output budget every five ticks. Moving a loaded generator preserves the remaining allowance for those ticks. A comparator reads the output buffer.
- Apply a redstone signal to hold both generation and discharge. You can still retrieve unburned stock. When the buffer fills, the generator stops using fuel. A generator connected to an empty Battery will try to charge it.
- Once a piece starts burning it becomes an FE balance. Every FE added to the buffer costs one FE of this credit. One coal or charcoal buys 64,000 FE and one coal block buys 640,000 FE. No partially spent piece comes back as fuel. Mining returns the unburned stock, unused credit, buffered FE and name with the machine.

| Tier | FE/t | Five-tick limit | Buffer | Coal in 80 seconds under full demand |
|---|---:|---:|---:|---:|
| Fuel Generator | 40 | 200 | 800 | 1 |
| Concentrated | 160 | 800 | 3,200 | 4 |
| Radiant | 640 | 3,200 | 12,800 | 16 |
| Master | 2,560 | 12,800 | 51,200 | 64 |

After the kiln and press lessons, combine four of a tier at the Project Table. The next machine keeps their combined credit and stored energy. Use matching names and a combined physical stock of at most one stack of a single fuel. Empty or rename conflicting parts before combining. Higher tiers increase throughput at the same FE per coal.

An **Advanced Refinery** can use preloaded generators in its 16-place rack. It draws from the solar and glowstone buffer first. Eject the last fitted generator to recover its own fuel and charge or to refill it. The station pause holds the fuel units. Remove them before mounting a refinery on a mobile workshop.

## Choosing a supply

The [kiln trials](audits/kiln-measurements-311.md) measured 128 FE/t peak and 9,792 FE per reference batch. A single 40 FE/t generator is backup for a pair of 60 FE/t cores. A Concentrated unit can meet a kiln's entire peak on its own. A generator with just one coal can pay for six whole batches and 82 progress units in a seventh, regardless of batch size. With one glass per cycle this is worse than eight glass from furnace coal. At 64 glass per cycle it is much better. Use the heater's redstone hold and Mech only to wait until enough stock is ready.

## What the trial measured

A disposable NeoForge server ran the [heater protocol](audits/kiln-measurements-311.md) at local build `a126cc01` before the transfer-limit follow-up, Normal, with immediate refill unless stated. Over world ticks 48–1,687, 1,640 stepped production ticks, the final server sample averaged 10.6 ms per tick. The temporary counter reported no wrong-size glass stacks. The recorded opening buffers were empty.

| Supply | Delivered | Progress into next cycle | Fuel and electricity left |
|---|---:|---:|---|
| Base, one coal, one sand per cycle | 6 | 82 | Empty |
| Base, one coal, 64 sand per cycle | 384 | 82 | Empty |
| Concentrated, five charcoal | 1,344 | 38 | One charcoal, 43,360 credit, 3,040 buffered and 1,536 in the heater |
| Same, 40 ticks between loads | 896 | 0 | Two charcoal, 35,328 credit, 3,200 buffered and 16,384 in the heater |
| Two glowstone cores plus one base burner | 1,344 | 38 | One of two coal, 49,960 credit, 800 buffered and 1,616 in the heater |
| Base with a coal block via floor wire | 384 | 105 | 574,400 credit, 80 buffered and 48 in the heater |

The concentrated unit completed 20 full stacks in 1,544 ticks. Four consumed charcoal bought 256,000 FE. Subtract 43,360 unused, 3,040 buffered and 1,536 in the heater to get 208,064 FE, exactly 21 × 9,792 + 38 × 64. With the two cores, the base unit matched the concentrated unit's timing and exported only 13,240 FE. The full line had previously taken 1,635 ticks with the two cores alone. Each ongoing stack costs about 0.0086 coal-equivalents to cover the two cores' mean deficit, excluding starting buffers and other loads.

After applying redstone for 28 ticks, the four nonempty generators retained their exact three balances through a clean dedicated-server restart. Releasing the first concentrated unit for 40 ticks reduced its credit to 39,840 and its buffer to 2,720. It still held one charcoal.
