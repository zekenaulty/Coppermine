# Finding the Refinery Hall from the quest book

[Assignment](https://github.com/zekenaulty/Coppermine/issues/625#issuecomment-8114522925) · [Earlier fabrication, claim and Products trial](https://github.com/zekenaulty/Coppermine/issues/673#issuecomment-8113100646) · [Frame ticks](frames.csv) · [Normal server checks](normal.jsonl)

**For a player with a One-Piece Bedplate, hover it and press U.** [JEI opens the Hall directly](normal-plate-uses.png). With a Coppermine Conduit, press **R**, then **Shift + Page Down** to go from [eight in Crafting](normal-wire-r.png) to [32 in Refinery Hall](normal-wire-next.png).

## What a player can see on Normal

1. Open **The Quarry Works** from the quest book rail. [Two springs, one works](normal-two-springs.png) asks for the Twin-source Refinery Works. Its text points to the Advanced Refinery. The next card is hidden.
2. Take the finished Works from a Project Table. On returning to the map, [A works beneath one bench](normal-next-map.png) appears immediately to the right. [The top](normal-card.png) explains the Advanced Refinery and its reward. [The last paragraph](normal-bottom.png) gives the installation, two-sheet saving and repair guidance. No card was opened by ID.
3. In the unlocked book, **Ctrl + F** finds the card under [works beneath](normal-find-beneath.png). There were no rows for [Advanced Refinery](normal-find-advanced.png), [Refinery Hall](normal-find-hall.png), [Integrated machinery](normal-find-subtitle.png) or “conduits”. “Refinery” showed a shop entry and the power plant lesson. The title fragment gave no row before taking the Works.
4. The card still describes six Plant slots and Sides. The machine shows [seven slots on Refine](normal-meshes.png), including Netherite, and [More… → Item sides](normal-more-nav.png). The first mention of Repeat on the conduit recipe route is in JEI.
5. One supplied lot ran at 64 RPM. After 32 reached Products and the drawer ran out, the panel said “Ready to draw conduits”. [Hovering Repeat](normal-repeat-help.png) explained when another lot starts and how Stop works. [Draw 32 on the empty drawer](normal-short-next.png) named and highlighted Copper Sheet. No new paid lot and still 32 in the receiver.

**Separate observation.** U on the Advanced Refinery opened Crafting page 1/871 with [a Hall tab](normal-plant-tab.png). The bridge timed out on the key. The screen had opened. The client logged eight caught `IndexOutOfBoundsException` traces in JEI 19.76.1.484, `PlayerRecipeTransferHandler.filterSlots:118`, while preparing transfer states for the vanilla InventoryMenu. No transfer was clicked. U on the Foundry Support opened Block Tags first. The direct Bedplate path worked. The origin of the transfer errors remains unverified.

## Scope of the check

Informed McBotty run on [ff3bfcc8](https://github.com/zekenaulty/Coppermine/commit/ff3bfcc8bcc9b1bf422ea871c289aa01eb053a75), matching play JAR SHA-256 `743f2e6b17bfe9e2244b3fa6095b820027d6f08648c831d062db83fececf343a`, fresh flat seed 673 loopback server, Normal industry, English, Peaceful, Survival, 1280 × 720 at GUI scale 2.

We supplied the visible lesson's two dependencies and the other three dependencies of the Advanced Refinery card. We granted the mill, roll, crusher grit and quarry fines trials and supplied the Project Table and loose Works parts. The player placed the parts and Shift-clicked the real output. The Works receipt changed from false to true. The Advanced Refinery receipt stayed false. Quest checks used the normal book key, rail, map clicks and Ctrl + F. McBotty copied query text from unsent chat on the isolated client, then pasted it into the search field. Source knowledge helped identify the chapter and node. An unfamiliar player's success rate remains unknown.

After the search checks, we supplied JEI examples and a separate powered refinery, supports, plumbing and one bill. The player installed the bedplate and used Form and Draw 32. The first lot tested the controls available before the next one. Use the linked earlier proof for actual Advanced Refinery fabrication, claims and sustained production.
