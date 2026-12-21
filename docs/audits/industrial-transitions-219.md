# Industrial profiles and work already underway (#219)

These checks cover a normal server save and reopen. Changing a profile changes future recipes. It does not exchange existing machines, reclaim rewards or recalculate the products of an already paid batch.

## What survives a restart

| State | Source of truth on reopen | Consequence |
| --- | --- | --- |
| Personal target or Coordinator order | Saved recipe ID, target, knowledge, quantity and settings | New payments use the current recipe. Missing ingredients or lessons can stop an unpaid order. Reselect an order if its recorded lessons predate a new requirement. |
| Nested preparation | Worker save or packed worker, including the profile that planned the intermediate | Same profile resumes. A different profile discards the unpaid preparation and its temporary assignment before spending, even if the intermediate recipe still exists. The original order stays available. A save without a profile stamp came from Normal. |
| Paid Artisan, press, mixer or companion | Saved products and work remaining, including process fluids where applicable | Delivery uses the saved stacks. A blocked output waits for space. The next batch looks up the current inputs. |
| Finite order awaiting delivery | Live worker job, or station lease with paid order ID and version while its worker is unloaded | A second worker must wait for that order. Other orders for the same item remain independent. For an older unloaded lease that records only products, the station conservatively waits on matching targets until the worker loads. |
| Pinned Project Table pattern | Buffered paid output first, then a new match against actual stock | A former layout that no longer matches needs repinning. Its items stay in storage. |
| Helper requests and planning caches | Fresh demand and the current recipe catalog | Kiln requests and transient supply jobs are renewed by live workers. Project Auto Craft probes and the workshop planner check catalog identity. |

The supplied overrides replace crafting and integration recipes. Create machine recipes use their existing IDs. The seal and bushing processing routes are present across profiles. Existing sequenced assembly steps, kiln firing rules and running refinery processing paths do not change. A future override of an in-progress sequence needs its own workpiece migration review.

## Quest and shop boundary

Checked the 28 named item rewards in [the reward catalog](../../demo/schema/rewards.json) against the changed recipes. None supplies a finished profile target, pressure frame, regulator, bank, seal or mill bushing. The Copperline advancement files award recipe unlocks and three XP grants of 4, 12 and 20 points. They contain no loot or function rewards.

* The team kiln commission gives three chests, three hoppers, one furnace and two copper ingots after the witnessed kiln batch. Easy leaves one chest and two hoppers spare. Normal uses the entire parcel. Expert still needs a pressure frame and a thermal regulator. Extreme needs a frame bank and a regulator bank. On the last two profiles the two ingots can go toward pressed copper.
* The assay commission gives a team two crushing wheels after the mill batch. Each Paired Roll Crusher takes two wheels. The Works uses one crusher directly and another inside the Quarry Refinery. The gift covers 2 of the required 4 wheels across all four profiles. Buying replacement wheels is unavailable in Expert and Extreme. Ordinary multiplayer sharing between teams remains possible.
* Reward delivery can teach the shop that a player has seen an item. Possession is separate from making a batch. A delivered parcel never counts as production toward a volume gate.

## Reading the existing quest text

The quest book's quantities and example layouts describe **Normal**. Quest IDs, tasks, rewards and claims are unchanged. Use the active server's JEI recipe and the live shop for other profiles.

* Two descriptions in [The Quarry Works](../../demo/content/chapters/07-quarryworks.json) give incomplete unlock instructions even on Normal. `refinery_works` lists milling and crushing, and `advanced_refinery` lists the original five lessons for its constituent plans. Normal, Expert and Extreme also require personal demonstrations of the Paired Roll Crusher delivering redstone grit from cobbled deepslate and an unmeshed Quarry Refinery on Full line delivering all three metal fines from cobblestone. Easy skips these two demonstrations. The quest cards alone do not confer these lessons.
* [Fieldwork](../../demo/content/chapters/01-fieldwork.json) promises every part at `kiln` and gives the Normal grid at `made_kiln`. The commission remains useful on the two harder profiles, but does not cover their additional parts. [Hydraulics](../../demo/content/chapters/05-hydraulics.json) describes Normal gear components, and `made_crusher` and `made_refinery` in The Quarry Works also list Normal parts.
* The Quarry Works' 48 XP Mechanical Drill offer after the Millstone trial applies on Normal. Easy costs 39 XP, Expert costs 72 XP after making one, and Extreme requires factory production. The Obsidian offer in [End Journey](../../demo/content/chapters/09-end-journey.json) and pots and flax in [Homestead](../../demo/content/chapters/00-homestead.json) stay the same.

## Regression coverage

* `GolemCraftingRegressionGameTests.changedProfileReplansUnpaidNestedDemandBeforeSpending` restores a saved preparation with another profile stamp and replaces the parent's stick demand with diamond demand. The log must remain intact. The nearby same-profile control must still make four planks.
* `CoordinatorGameTests.unloadedPaidWorkerReservesOnlyItsFiniteOrderAfterReload` serializes a station with two identical finite requests and one off-chunk paid promise. A real powered press must spend one ingot on the second request only. The original delivery must finish the first. The fixture also exercises an older lease without order metadata.
* These fixtures simulate the changed save stamp and an unloaded worker. They do not simulate an unclean process exit, conflicting world backups or deliberate removal of a paid worker.
