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

## Regression coverage

* `GolemCraftingRegressionGameTests.changedProfileReplansUnpaidNestedDemandBeforeSpending` restores a saved preparation with another profile stamp and replaces the parent's stick demand with diamond demand. The log must remain intact. The nearby same-profile control must still make four planks.
* `CoordinatorGameTests.unloadedPaidWorkerReservesOnlyItsFiniteOrderAfterReload` serializes a station with two identical finite requests and one off-chunk paid promise. A real powered press must spend one ingot on the second request only. The original delivery must finish the first. The fixture also exercises an older lease without order metadata.
* These fixtures simulate the changed save stamp and an unloaded worker. They do not simulate an unclean process exit, conflicting world backups or deliberate removal of a paid worker.
