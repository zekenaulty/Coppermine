# Finding the optional Refinery Hall

[Assignment](https://github.com/zekenaulty/Coppermine/issues/704) · [Before the change, all four profiles](https://github.com/zekenaulty/Coppermine/blob/6cc1f452bd693cf110d95c3600f6f36467a81eb4/docs/evidence/hall-discovery-613/README.md) · [How to run the Hall](../../refinery-hall.md) · [Frame ticks and digests](frames.csv)

## The first screen

![At 854 × 480, the title, reward, bedplate shortcut, Draw 32, Repeat and Stop fit before the first scroll.](normal-small.png)

1. Open The Quarry Works from the quest book rail and read **Two springs, one works**. Take a Twin-source Refinery Works from the Project Table. With the other prerequisites complete, [the card to its right appears](normal-next-map.png).
2. On Normal, press Ctrl + F. [Advanced Refinery](normal-find-advanced.png) and [Refinery Hall](normal-find-hall.png) each give one result. [Selecting the result opens the same lesson](normal-from-search.png). Taking the Works unlocks the card. The team earns its drawer by fabricating the Advanced Refinery. The Hall is optional.
3. In JEI, hover a One-Piece Bedplate and [press U](normal-plate-uses.png). Or press [R on a conduit](normal-wire-r.png) then [Shift + Page Down](normal-wire-next.png). Compare the bill for 32 with four batches of eight. With the Hall fitted, Normal uses 14 Copper Sheets instead of 16. Easy, Expert and Extreme use 6 instead of 8. The saving excludes the cost of installing the Hall.

**Already built a refinery?** Look for the full lesson title. [On Easy](easy-find-advanced.png) the earlier fabrication had unlocked a shop offer. The lesson was the second row under “Advanced Refinery”. Searching for “Refinery Hall” put it first.

## The next order

Open the [revised setup instructions](normal-drive.png). A rear drive leaves both gaps free to fit the bedplate. Refine shows seven mesh slots. Open **More… → Item sides** to route Products. The [last paragraph](normal-end.png) explains what to do if the collector still shows the first order.

- [Claims and searches](claims.csv) record the game ticks for each action and the loose drawer counts. Take the crafted Advanced Refinery, claim the reward, then reopen the same card by search and click the reward a second time. [One Packed Barrel Drawer](normal-claimed2.png) remained after the second click. No belt was equipped.
- [Server readbacks](orders.csv) follow the paid lot, travel, Repeat flag, drawer contents and receiver. Draw 32 shipped one lot. Then two fresh bills arrived. Choosing Repeat paid for one lot. Stop cleared the flag while the second lot was still in flight. [The collector reached 64](normal-shipped.png) and a full third bill stayed in the drawer. Each final check waited at least 90 game ticks after seeing 64, longer than another four turns at 64 RPM.
- [Screen comparisons](comparison.csv) list the rectangle and SHA-256 of decoded pixels, row by row, in each 1280 × 720 frame. The matched areas cover the prior and new quest titles, both query strings, their matching lesson rows and the two JEI category headings. The lesson can appear on a different row. The recipes themselves differ by profile.

## What changed

The [source card](../../../coppermine/content/chapters/07-quarryworks.json) changed title, subtitle and text. The four generated Quarry Works chapter files are byte-for-byte identical to those at [528e365c](https://github.com/zekenaulty/Coppermine/commit/528e365cc0eb60598c62a6e1b0413b058992447f), SHA-256 `340113db7d88ded808bcbcab12b3910cfcde5d426f777d9de49a2940ed399516`. Each English bundle changed only the same three fields for `3385D580B3540820`. The journal and reward table changed only the title. The team still gets one Packed Barrel Drawer.

## Setup and limits

This was an informed McBotty check with known prerequisites and map positions. English, GUI scale 2, 1280 × 720 except the 854 × 480 check, disposable flat seed 704, Survival, Peaceful, loopback dedicated server. No card was opened by ID. The player used the book key, rail, map and search. The bridge copied each query from unsent chat. The search check measures whether a named result appears. It cannot predict which words a new player will try.

Normal began at [de15fd09](https://github.com/zekenaulty/Coppermine/commit/de15fd093307f2ce04c992b0325620d9fd1f6478). We supplied five earlier quest completions, mill, roll, crusher grit and quarry fines trials, a Project Table and six loose Works ingredients. Taking the real output by Shift-click at tick 4143 changed the Works receipt from false to true. The Advanced Refinery receipt stayed false. The map, small view and both search screens above are from that session.

[6d84d0bd](https://github.com/zekenaulty/Coppermine/commit/6d84d0bd57ab114cfd385fee1e74bd82ef96cfb1) directs the drive into the back so the bedplate fits. Only the lower setup paragraph changed. Both builds produced play JAR SHA-256 `151eac6d469894d7972f8a62dd9e86ca7c08c5aa24b1f637f239d103283b15a8`. The server loads the quest text separately.

The server restarted on 6d84d0bd with the same Works and player. A search reopened the updated card. We then restarted in Easy, Expert and Extreme in sequence, checked the server bundle against source, revoked both fabrication receipts, reset the two cards, re-established the earlier prerequisites and supplied loose parts. Other masteries and previously unlocked offers could persist. Each run followed the visible predecessor, crafted both machines and reopened the reward by searching for “Refinery Hall”. These were repeated checks on one disposable world. Only Normal began fresh.

| Profile and JEI bill | Loose parts for Works | Lesson row for Hall / Advanced | Drawers before / claim / retry | Travel at first read after Stop | Collector |
| --- | ---: | --- | --- | ---: | ---: |
| [Normal](normal-plate-uses.png) | 6 | 1 / 1 | 0 / 1 / 1 | 3392 of 4800 | 64 |
| [Easy](easy-plate-uses.png) | 6 | 1 / 2 | 0 / 1 / 1 | 3136 of 4800 | 64 |
| [Expert](expert-plate-uses.png) | 8 | 1 / 2 | 0 / 1 / 1 | 3520 of 4800 | 64 |
| [Extreme](extreme-plate-uses.png) | 9 | 1 / 2 | 0 / 1 / 1 | 3264 of 4800 | 64 |

We supplied a conduit and bedplate for JEI, removed those examples, granted the water and lava trials and added the four components to combine with the crafted Works. The player placed the actual refinery. Each site received a Solar Hearth, 64 RPM rear drive, two supports, a bedplate, barrels, conduit plumbing and three bills. Commands disabled automatic stone production and set the item sides and filters. The player seated the plate, used the right support with both hands empty, chose Form, waited for the dry turn, then used Draw 32, Repeat and Stop. All four final readbacks had Repeat off, no paid draw and exactly one complete bill left. The trial measured the Hall order and reward, excluding resource gathering, casting and route construction.
