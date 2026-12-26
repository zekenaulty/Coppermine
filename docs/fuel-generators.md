# Fuel generators

A Fuel Generator converts ordinary coal, charcoal or coal blocks into Forge Energy (FE). It gives a small factory power after dark and can cover a shortfall on an existing line. For steady operation, a turning dynamo or a glowstone core has no continuing coal cost. Fuel generators produce no shaft power.

## Build and use

Craft one with a furnace in the middle, a copper sheet on either side, an electron tube above and Red Alloy Wire below. The sheets and wire form the winding. There is no separate coil item.

- Use plain fuel on the generator or feed it from the top. One slot holds up to a stack of one kind. Take unburned stock from below or crouch and use an empty hand. Inspect with an empty hand or goggles.
- Attach wire, a conduit or a load to a horizontal face. The four sides share one output budget every five ticks. A comparator reads the output buffer.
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
