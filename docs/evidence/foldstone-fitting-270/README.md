# From the stream to a Work Belt (#270)

McBotty used one Survival player in a fresh disposable Superflat world, seed 270, at 1280 × 720 and GUI scale 2. The release JAR was built from `a694008d5f88963d7bbf66024ed7c28b7277a33a` with SHA-256 `ded5df4f780c32126dec7322536dcc8884f5ad9e3e413e5d2810f979537f6a40`. This run used NeoForge 21.1.268, JEI 19.76.1.484 and the patched MineClient Bridge 1.1.8+drag1.

## A gift and a personal find

A plain Work Belt in the offhand refused a spare Project Table. At the same placed station, crouch-use with two gifted fittings consumed one. [A second attempt kept the other fitting](01-gift.webp). The server confirmed the socket advancement and the absence of both the workshop and the grain advancements.

The scenario cleared the gift fixture, supplied a Fiber Mesh and 12 cobblestone and cut a channel with one water source. The player used the mesh in moving water one block downstream. The first rinse left eight cobblestone and the reusable mesh, plus one grain, one andesite, one iron nugget and four copper nuggets. The personal discovery and recipe-book advancement both passed the server check.

![Ada notices two threads through one grain while both quests complete](03-find.webp)

[The completed quest](04-quest.webp) describes the automatic first-find parcel. The reward panel says “No rewards” because there is no claim button for that payment. [The grain tooltip](05-grain.webp) gives both binders and the crouched replacement route.

## Crafting

The player pressed U over the earned grain and clicked [the JEI transfer button](06-recipe.webp). The client reported a grain, andesite, iron nugget and one empty cell in the personal 2×2 grid. Shift-clicking [the result](07-craft.webp) consumed exactly those three parts for one Stabilized Foldstone Fitting. The four nuggets, eight cobblestone and mesh remained.

[JEI Information](09-notes.webp) opened from R over the fitting. Its last line about flowing water needed scrolling. The screenshot predates the shorter wording in `f55dabf7`. The later wording was not checked in this client.

## Equipment

The new fixture supplied a plain Work Belt and one loose Project Table. The placed table had no Toolmaking Module. Taking each result returned exactly one Work Belt and emptied both the input and output slots.

| First payment | Second payment |
| --- | --- |
| ![Fit permanent workshop socket with the crafted fitting](10-socket-preview.webp) | ![Fit Project Table with the loose table](11-donor-preview.webp) |
| The fitting left the bag and the spare table stayed. | The spare table left the bag. The belt, four copper nuggets, mesh and eight cobblestone remained. |

A server selector checked the discovery, fitting recipe, belt socket and workshop advancements together after both operations.

## Save and rejoin

[The reopened belt](12-rejoined.webp) showed its permanent socket and 27 storage groups. The server reported `BeltSocket: 1b`, a `BeltTable` with empty item storage, and one page. All four advancements and the complete item counts matched the previous session.

The next ordinary rinse left four cobblestone and gave one andesite and one iron nugget. After the shared cooldown, [a crouched rinse](13-replace.webp) spent the last four cobblestone and added one grain, one andesite and one iron nugget. The belt, mesh and four copper nuggets stayed. Ada did not repeat her message.

## Reproduction and limits

Run the [scenario](../../../tools/mcbotty/scenarios/foldstone_fitting.py) from the title screen in a disposable McBotty client with the JEI and input patches. [Read the 17 checks](report.json) or [match these lossless captures to their game ticks](frames.json).

```sh
python3 tools/mcbotty/scenarios/foldstone_fitting.py --game-dir runs/qa-client-sift270 --evidence .local/mcbotty/sift270
```

This was a single integrated-server run, resumed through the same scenario functions. An early crouch aimed at grass and placed an extra table. The fixture removed it and moved one block closer before testing the gift. The bridge timed out during cold loading, quest-map closure and JEI navigation. The world continued running. The operator waited for each destination and used Shift + Page Down to reach JEI Information. An initial inventory sample came before both fixture items appeared. The socket check used the recorded crafting stock plus those two additions and reread the result without a second payment. The script now waits for those transitions and checks both binders on each repeat. The revised script has not been replayed end to end.

The client closed after the integrated server saved all dimensions. The bridge logged a timeout while releasing input on shutdown after its close command had already reported release. The client process exited successfully.
