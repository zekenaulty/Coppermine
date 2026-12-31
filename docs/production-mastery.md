# Earning access to replacement parts

The Supply Shelf measures production in **finished items**. Making eight shafts from two andesite alloys adds eight to your shaft count. The server keeps separate counts for each player, item and industrial profile in the world. Switching back to a profile resumes your progress there.

## How to earn credit

- Craft parts in a crafting grid, Project Table or Work Belt. Shift-clicking counts every paid batch.
- Apply alloy, copper or brass to stripped logs or wood by hand. Create must actually consume the material.
- Give a compatible golem an order. An Artisan can apply ingots to stripped logs for you. For example, a finite order for 256 brass casings takes 256 stripped logs and 256 brass ingots. The Artisan can strip the logs if you provide a suitable tool. Supply power and leave space for the output.
- A shared Workshop Coordinator credits the player who issued the order, including for qualifying intermediate parts made by helpers. A personal companion credits its operator.

The server records who paid for a golem batch and the active profile when the inputs are consumed. Credit arrives on delivery. If the output is full, make room in storage. Saving, reloading or changing the order while a paid batch waits leaves its original attribution intact.

## One-time records

The same ledger keeps three demonstrations for each player: a furnace emptied by automation, a working press and a completed pressing. They hold in every profile. Credit reaches an owner who is offline at their next login. A golem or companion pressing order credits whoever issued it, on delivery.

## What the counter excludes

Receiving an item from a friend, the shop, a quest or an existing inventory never adds to the count. Placing a casing, rotating a gearbox and unpacking alloy blocks give no credit. A saw cutting alloy into shafts is a supported single-input production recipe.

The server requires an identifiable player. Creative crafting, simulated players, anonymous automation ports and standalone Create deployers cannot establish personal production. For automated casing credit use a commissioned Artisan. Older worlds start with zero proven production. Reissue legacy orders that have no saved author to earn credit on future batches.

## Pack maintenance

Supply Shelf parts, machines and golems are eligible for tracking. Review new recipes that return their own ingredients or make a round trip between existing items before setting a volume requirement. Golem orders qualify when the workshop recognizes a single guaranteed product and the production step consumes multiple inputs or uses the supported saw recipe.

The world stores the ledger in `data/coppermine_production_mastery.dat`. The casing hook targets the paid branch of Create 6.0.10's manual application recipe. Recheck that branch and run `ProductionMasteryGameTests` when updating Create.
