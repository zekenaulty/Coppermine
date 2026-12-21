# Clockwork transmutation tablet

Design proposal for #168. Start with a late-game convenience for buying an exact shortage with the owner's Minecraft XP. Keep the supply shelf useful and keep the factory making parts. No learned-item bank, salvage button or new currency.

## Audit before pricing

[MiningShop](../coppermine/src/main/java/dev/zythis/coppermine/MiningShop.java) computes spendable points from the current level and bar. Use points and spendPoints with a protected floor. Neither totalExperience nor mining, equipment, worker or tablet mastery is a wallet. Reuse [ShopDiscovery](../coppermine/src/main/java/dev/zythis/coppermine/ShopDiscovery.java) and every current server offer condition. A discovered recipe is not proof of obtaining its result.

The [shop catalog](../coppermine/src/main/resources/data/coppermine/copperline/shop.json) on caa4110 gives the following single-item anchors. Proposed starting prices include a 25% convenience premium rounded up. The final column is a lower bound on cost, never a promise that an offer will be enabled.

| Material | Current XP | Starting XP | Minimum XP | Additional tablet gate |
| --- | ---: | ---: | ---: | --- |
| Iron ingot | 8 | 10 | 8 | Personally obtain and process iron |
| Gold ingot | 24 | 30 | 24 | Personally obtain and process gold |
| Diamond | 48 | 60 | 48 | Obtain a diamond and finish the gem milestone |
| Emerald | 64 | 80 | 64 | Obtain one independently even though the shelf is open |
| Coal | No direct offer | Disabled | Undecided | Audit charcoal, storage blocks, smelting and fuel returns first |

Never infer a coal price from an unrelated fuel. For future multi-item offers, buy whole parcels at the server quote and explicitly show excess. Block any unpriced, component-bearing, container, enchanted, equipment, quest, machine, golem or intermediate product. No tag-wide eligibility. A tag shortage requires an explicit allowed material choice.

[RefineryOverflow.reclaim](../coppermine/src/main/java/dev/zythis/coppermine/RefineryOverflow.java) awards at most one XP per qualifying payment. [AdvancedRefineryEntity](../coppermine/src/main/java/dev/zythis/coppermine/AdvancedRefineryEntity.java) limits this to fresh overflow on an eligible running, worn belt with working engines and reservoirs outside the hub. [Defaults](belt-workshop.md) are 64 lost products per XP and a 100-tick cooldown. Fractional progress belongs to the player. Whole points beyond the cap expire. Placed refineries and arbitrary deposited stacks do not provide an item sale path.

At default settings even an eligible source would require at least 512 losses for 8 XP starting from zero remainder. At the minimum iron price, nine nuggets from one ingot cannot directly be reclaimed at all. A passive source funding purchases over time is existing income. The test for a loop is **additional** yield caused by an exchange compared with that same source running without the purchase.

## Unlock and controls

Require a personal capstone after the final crafting matrix, a running Advanced Refinery, verified production in every core process family and a completed multi-stage golem order. Propose a non-shop assembly using a precision mechanism, a top-tier matrix and a nether star with a final timed processing step. Keep the exact bill open. Require independent completion facts before activation even if someone gifts a tablet.

Use the [existing Equipment flow](refinery-components.md) for a single installed tablet. Show learned materials, blocked reasons, XP floor and per-order ceiling inside the existing workbench request drawer proposed in #165. Quote “Missing 3 iron · 30 XP · 86 remaining”. Default to stock and crafting alone. Require explicit payer confirmation for direct purchase and a separate opt-in for a named order. Show the owner and remaining allowance on that order, never a shared wallet. Begin with placed refineries. A fully upgraded [belt](belt-workshop.md) may later open the same installed module while worn, with no duplicate inventory or second spending authority.

| Personal milestone | Capability |
| --- | --- |
| Commissioned | One learned base metal parcel at a time |
| Verified production across distinct recipes | Reduce premium to 12.5%, rounded up |
| Complete independent gem and trade goals | Allow eligible gems and bounded batches with preview |
| Complete a long mixed work order without tablet funding | Unlock per-order shortage offers, with the shop price as the best possible rate |

Award mastery for distinct verified production milestones. Never award it for buying, recycling, cancellation or repeating the same order. Persist separately from the tradeable item.

## Settlement and failure behavior

1. Let [WorkshopPlanner](../coppermine/src/main/java/dev/zythis/coppermine/WorkshopPlanner.java) plan normally. Only after exhausting stock and permitted producers may a missing leaf produce a quote. A quote cannot be a recipe producer or satisfy a missing machine, skill or worker.
2. Reserve receiving slots and a bounded **spend allowance**, without moving XP. Bind the quote to player, station, order, shortage, recipe revision, price revision and nonce. Expire it on logout, death, equipment change or price reload. Recheck the floor against actual XP after enchanting or other purchases.
3. At the owning server tick, require the payer online and authorized. Serialize across the payer and station. Recompute the shortage, simulate full insertion, then debit exactly once into a player-owned pending delivery record with a unique receipt. Update receipt and player XP in the same durable player snapshot before releasing goods. Refuse automation until this save boundary is proven. The destination must persist receipt ID with insertion. On uncertain acknowledgment, query that ID before resending. Never refund and deliver.
4. Before payment a failure releases the reservation. After payment the player retains a claim to the exact parcel. On cancellation after delivery keep the material in stock. If the destination disappears, reconcile its receipt before allowing personal collection. Block ejection during settlement. No offline debits, negative balance, chunk forcing, team credit or unlimited retries.

## Release gates

* Build a server-side catalog audit over all applicable recipe variants, compression, byproducts, washing, furnace XP, trades, other shop offers and configured reclamation settings. Use maximum returns, minimum prices and checked integer arithmetic. Flag any reachable cycle that returns its seed and earns additional XP or materials without a paid external input. Disable ambiguous paths, including modded salvage, until reviewed. A cooldown alone cannot prove safety.
* Test replayed packets, two stations competing for one balance, a changed item tag, full inventories, ownership transfer, packed belts, death, interrupted saves on each side of delivery and cancellation at each boundary. Assert conservation of XP plus pending receipts, no duplicate goods, and unchanged skill XP.
* Deliver in order: read-only pricing report, gated manual exchange with proven recovery, mastery and batching, planner integration, then optional belt access. Require new implementation approval for each stage.
