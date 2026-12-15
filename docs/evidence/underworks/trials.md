# Underworks living-trials review

This pass builds on the existing Dungeon World, Hold, native structure pool and finite Survey Vault ledger. The [player and author guide](../../dungeon-world.md) describes the resulting behavior; the [design lineage](../../dungeon-design-sources.md) records the MazeEdit, Maze Battle and Magic Redstone ideas carried forward.

## Native visual review

These images were captured directly in Minecraft 1.21.1 / NeoForge 21.1.268 in the disposable integrated world **Underworks Trial Review**, seed **716492**, on Normal difficulty. Exterior and interior camera images use Spectator mode. No structures were placed by commands, no player save was used, and the screenshots have no image-generation or postprocessing step.

The source for these architecture captures was local commit `50e56f0`; the subsequent compass compatibility and sign-line fixes do not change geometry. The later native sign check is recorded separately below. Before visiting these courts, a read-only check of the saved region headers found **zero saved chunk entries in each complete 4 × 4 chunk cell**. These are newly generated courts, rather than a rebuild of the first test court.

| Court | Center | Rotation | Chunk range checked before visiting |
| --- | --- | --- | --- |
| Tide Pump | 3616, 65, 160 | None | X 224–227, Z 8–11 |
| Relay Archive | 4384, 65, 544 | 180 degrees | X 272–275, Z 32–35 |
| Lost Foundry | 4384, 65, −544 | None | X 272–275, Z −36–−33 |

### Tide Pump

![Native Tide Pump court with copper tanks and recessed cyan windows](trial-tide-court.png)

The weathered copper and prismarine works have two roof-level header tanks, delivery lines, dry internal crossings and separate valve rooms. The common court surrounds them with attached supports, stepped cornices and anchored hanging lights.

### Relay Archive

![Native Relay Archive court with amber glazing and roof lanterns](trial-archive-court.png)

![Native Archive reading room and adjoining passage](trial-archive-interior.png)

The Archive uses warm masonry, bookshelves, reading desks, a mezzanine and stepped glazed roof lanterns. Its side room holds the native READ, INDEX and SEAL controls. The structure contains a service loop and cover; furnishings are tied to its purpose.

### Lost Foundry

![Native Lost Foundry court with exhaust stacks and copper roof monitor](trial-foundry-court.png)

![Native Foundry furnace wall and side route](trial-foundry-interior.png)

The Foundry has basalt and blackstone flues, a furnace wall across the direct route, a draft bench, and a protected side passage past the slag works. Its signal requires three full seconds of loaded simulation with the draft held on.

## Native encounter, restart and cache review

The player entered through the real Hub Dungeon Gate using the native server item-use path. The existing team allocation produced a claimed Hold at **4133, 65, 37**. The naturally generated first court at **4192, 65, 32** was a clockwise-rotated Relay Archive, with its seal at **4193, 67, 47**.

The review supplied marked QA iron armor, an iron sword, shield, food, a Hearthstone and a Survey Compass. Camera and position teleports were used during inspection and combat. This is a native-system qualification, not a claim that the equipment was earned in a fresh Survival progression run or that every corridor was walked unaided.

The survival player crossed the entry region with their whole body, saw the first warning, operated the native buttons in READ → INDEX → SEAL order, and defeated the first two guardians through client sword attacks. The world was saved and the client process stopped while the final wave's warning was still pending. No encounter flags, guardian death flags or puzzle state were injected.

| Observation | Before stopping the first client | After starting the second client |
| --- | --- | --- |
| Mechanism | Solved; sequence counter 3 | Still solved |
| First wave | Both guardians defeated | Neither returned |
| Final wave | Warning pending; no final guardians issued | Exactly three final guardians issued |
| Shared state | `Issued=3`, `Fallen=3`, `Won=false` | `Issued=31`, `Fallen=3`, `Won=false` |

The remaining guardians were defeated through client attacks. Native completion removed the authored cache bars, lit the completion output, showed the secured boss bar, and awarded the witnessed conquest milestone **before cache interaction**.

![Conquest notification and open cache approach before claiming](trial-conquered.png)

The player explicitly used the seal, which became the existing native loot barrel. They opened the barrel and moved its contents through the ordinary inventory UI. A normal Hearthstone use returned to the claimed Hold and recorded the return milestone. After saving, quitting to the menu and reloading that world, the emptied barrel remained empty; no new guardians or reward container appeared.

![The same empty shared cache after save, quit and reload](trial-cache-empty-reloaded.png)

The final saved ledger was read without modification: `Roster=31`, `Issued=31`, `Fallen=31`, `Claimed=true`; `Started=true`, `Solved=true`, `Wave=1`, `Warning=0`, `Won=true`, `EffectsApplied=true`. The masks represent the fixed five-member roster. The one-time effect receipt is also covered by a native test that replaces the bars and outlet after victory and confirms the replacement blocks remain.

The client additionally exercised actual native spawn calls in the Dungeon dimension. NATURAL hostile spawning was blocked at the Hold and authored court, permitted in an ordinary cistern, and explicit SPAWN_EGG spawning remained permitted in the court. The fixture removed only entities it created. Difficulty stayed Normal.

After rebuilding the final source, a third client process revisited the claimed Archive. The player crouch-used the real Survey Compass to select Vaults, then took a bearing beside the emptied cache. Its native lodestone component targeted **4192, 65, 160**, skipping the claimed court at **4192, 65, 32**. The personal bearing milestone was awarded by that use; no compass data or advancement was injected.

## Final clue readability

The final-source client generated another natural Tide Pump at **3552, 65, 1312**, with no saved chunks in its complete X 220–223 / Z 80–83 cell beforehand. Its entrance, Upper Intake and Return Intake signs were inspected at native game scale. All clue lines remained visible. The authoring guard and generated-asset audit cover all **24 signs / 96 lines**; only sign text changed in this final asset revision.

![Final entrance signs with complete native text](trial-signs-final.png)

![Final Return Intake clue beside the native lever](trial-return-clue-final.png)

## Automated and packaging qualification

Final commands, counts, tested source and packaging results are recorded in [validation.txt](validation.txt). The native suite includes all three templates in all four rotations; actual levers, buttons, lamp feedback and button release; sequence and held-input persistence; timed-signal pause and resume; blocked spawn recovery; finite death events, explicit cache use and one-time effects; per-player progress; geometry, shared doorways and stair clearance; and the loaded/partial/missing court distinction used by the compass.

Quest compilation and the two Python authoring suites cover the generated FTB chapter and native journal alongside the existing chapters. The small change to the existing sky-start fire test checks that each original wooden block survives while allowing additional naturally appearing wood; it retains the no-fire, no-obsidian and generator-refill checks.

The review command and player/network fixtures live under `demo/src/testmod`, require the test profile, and are excluded from the ordinary demo jar. The live-review helper additionally requires the integrated-server owner, operator permission and the exact disposable world name.

## Limits and existing worlds

Existing saved terrain is retained. New geometry and sign text appear in newly generated structures. Unconfigured legacy seals keep their previous finite-vault path and the shared cache ledger remains compatible.

The compass does not force-load terrain or maintain a full world index. It can reject a court only after all 16 chunks are available and the current deck has no actual seal. Missing or partial cells retain an unverified layout prediction; claimed barrels and fully loaded old ordinary rooms no longer attract a new bearing.

This review covers one actual client player and the separate automated fixtures. It does not establish production multiplayer load capacity, every possible world seed, every third-party mod combination, a full raw-start Survival playthrough, or combat balance at every equipment tier. Mechanisms sample persistent native inputs every five ticks; arbitrary one-tick pulse capture, a wand-driven editor, animated sliding doors and a general scripting language are not implemented.
