# Quest inventory and branch changes for #281

The [approved rule](https://github.com/zekenaulty/Coppermine/issues/281#issuecomment-7858705770) lets a player start a specialization without completing its siblings. A visible card can describe a route before the player has the materials or skills to take it.

The comparison uses the [synchronized starting tree](https://github.com/zekenaulty/Coppermine/commit/66700ed83bf1c95aed9e179860c8ec3e1163b194) and [implementation](https://github.com/zekenaulty/Coppermine/commit/1abdce0414838a13233530b7b18742fe6bcb98f0). This includes the three opening cards, which were already present in the starting tree. Compared to main at `77588aa4de83a607f0c9b416a8b8cec015a6dd25`, they are the only additions.

| Chapter | Cards |
|---|---:|
| homestead | 12 |
| fieldwork | 16 |
| resonance | 14 |
| postmarks | 4 |
| assay | 7 |
| hydraulics | 10 |
| fanworks | 4 |
| quarryworks | 28 |
| toolmaking | 30 |
| end_journey | 7 |
| underworks | 6 |
| village_works | 6 |
| village_industry | 15 |
| power_line | 10 |
| supply_shelf | 107 |

Across 14 authored chapters there are 169 quests, 138 optional. The generated chapter adds 8 signs and 99 offers, 90 initially invisible. The combined book has 276 cards, 277 tasks, 28 rewards and 97 journal entries.

| Authored graph | Before | After |
|---|---:|---:|
| Direct links | 156 | 129 |
| Roots | 32 | 55 |
| Leaves | 85 | 101 |
| Maximum prerequisite depth | 8 | 7 |
| Links across chapters | 9 | 9 |
| Within-chapter straight-line crossings | 34 | 0 |
| Lines through another card center | 6 | 0 |

## Reproduce

Use a checkout containing the two commits. The audit reads committed files directly. For the latest branch state substitute `HEAD` for the second revision.

```sh
python scripts/audit_quest_graph.py --ref 66700ed83bf1c95aed9e179860c8ec3e1163b194 > before.json
python scripts/audit_quest_graph.py --ref 1abdce0414838a13233530b7b18742fe6bcb98f0 --preserve-from 66700ed83bf1c95aed9e179860c8ec3e1163b194 > after.json
python scripts/quests.py check
python scripts/quests_test.py
python scripts/quest_context_test.py
```

Join nodes by qualified source key and verify generated identity. The inventory includes direct prerequisites, reverse links, coordinates, tasks, rewards, personal journal conditions and shop stock. The comparison checks saved identity, task and reward definitions, journal requirements and new prerequisites across the full chain. It lists additions, moved cards and every prerequisite change. Roots have depth zero. Crossings use straight segments between centers within a chapter. The metric excludes client routing, zoom, hover text and hidden cards.

36 cards changed prerequisites and 102 moved. Each card's new transitive prerequisites are a subset of its previous ones. All chapter and card IDs, task and reward definitions, optional flags, journal membership and required facts match. All 107 generated shelf nodes match, including IDs and stock conditions.

## What the player can do

* **Homestead and Fieldwork.** Start compost, spring water or pots with available supplies. Hammering through sand to loam remains a taught production line. The gardener follows the pot lesson and requires kiln mastery at the Project Table. Starter flax seeds and kelp support the belt route.
* **Samples.** [Hand sifting](../../demo/src/main/java/dev/mycraft/copperline/HandSifting.java) uses the same [recipes](../../demo/src/main/resources/data/mycraft/recipe/sifting) as installed meshes. Four sand yield two chips by hand, four gravel yield one. [Quartz credit](../../demo/src/main/resources/data/mycraft/advancement/assay/first_quartz_chips.json) checks inventory. That opens the grit and lapis lessons independently. The copper sheet and subsequent redstone can now be claimed earlier. Each keeps its original team limit, item count and required sample. A belt payout may need moving to the main inventory.
* **Quarry and workers.** Keep both milling and crushing trials before the refinery. Taking the gardener opens press and mixer work. Assembly has its own crafting route. Artisan still requires all three specialist golems.
* **Tools and firearms.** Tool practice, grades, investment and treatments share the tool. Shotgun ownership works independently of pistol ownership. Shared fittings follow their materials, and the Double Barrel keeps its shotgun, bronze and module prerequisites.
* **Power.** Water, storage, wiring and the solar line each have an entry. Reinforced batteries require foundry mastery. Concentrated solar requires both that mastery and the base generator.
* **End travel.** Players can reach an existing portal, search for a stronghold in the Wilds or prepare Eyes. A return through a shared exit requires End entry without a personal dragon kill. Keep Nether and local acquisition options. Easier Nether access is deferred.
* **Settlements and transport.** Keep the charter as the local anchor for industrial work. Reputation, commissioned production and actual transport receipts still govern their own routes. Geometry changes do not grant them.
* **Ada’s shelf.** The book tracks team completion. The chat shelf shows personal eligibility and the server rechecks the buyer, XP and space on every purchase.

## Evidence boundaries

The server fixtures exercise FTB visibility, task readiness, completion and purchase refusal with supplied inputs. They do not exercise two client screens or earn an entire start. Check the [native test matrix](https://github.com/zekenaulty/Coppermine/issues/281#issuecomment-7858471447) for fresh starts, a copied older save, party clients, actual UI scales, reward delivery and deployed processing rates. Preserve the original save and record revision, world, measurements and receipts for each trial.
