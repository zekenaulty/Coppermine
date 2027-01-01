# Pressing House service · directed integration evidence for #971

These checks use McBotty in three isolated Survival clients, 960 × 720 at GUI scale 3. Keep the evidence separate from first encounters. The probes use screen and key input on the normal client and server. Commands supplied the buildings, registered the initial sites, positioned and aimed the player, removed a plan to simulate loss, introduced two faults, and supplied or read stock. No earned progression, construction cost, human discovery, or loaded work outside the test area is inferred.

## Reproduce the sources

Use Dispatch’s [conduit candidate](https://github.com/zekenaulty/Coppermine/commit/6440994e6093d2a3f4dc5638a2563403eba3d773), which already includes Foundry efd65d98 on 76249915. The commits above it carry only Dispatch’s screens, cues, quest text and guide. They require the server and layout patches below. Start a fresh worktree at each Dispatch pin, then apply the following production sources in order using the matching Deep pin. All three branches use main 76249915 as their common starting point.

```sh
J=coppermine/src/main/java/dev/zythis/coppermine
git diff 76249915 "$DEEP" -- "$J" | git apply -
git diff 76249915 29fa156d5a3be9a06c7884730924b2918e0b1466 -- "$J" | git apply -
python3 scripts/quests.py check
bash gradlew --offline -Pcoppermine -PcopperRelease jar
python3 scripts/publish_builds.py check build/copper-release/libs/coppermine-0.41.0.jar
```

For the disposable probes only, the files in the fixture folder were added to the client source set through an external Gradle init script. Never package the probe with the mod. The clean builds were checked separately. No staging helper is part of either development branch. The attached server extracts include the shop and port readings from the fixture, without the rest of the game logs. Run `python3 verify.py` here to check the recorded counts and settings.

## Press, loss, repair and job change

Session qa3 uses [6828bff0](https://github.com/zekenaulty/Coppermine/commit/6828bff02a18b8224a568bbc33bb7acc48a0cc7d) and Deep 3f75746eed4d0d08e2bf315448a028d5cbdbff0c. The reconstructed production tree is `1bcb9942c2138b5a414aa7ef54ac121ce05425c9`. The probe jar was `e692850d8dbfcca4445a5c5d12bee2eda2a93bc0757a2fb1de9649d42de1c021`. The clean jar was `643a91323905513a5b639d9c6ed040af65a81fd13dced203ce5a74eb4504d175`.

1. In a fresh flat world, seed 971805, place a stone apron at Y 79 on the street side. Run the stage command near (4,79,4). It places a south-facing II water press from the layout and records the lot. Wait for water power to settle. The initial stage reading predates that. The discovery items were removed before commissioning. The player held only the journal. The empty-handed approach to the plaque was from (4.5,80,2.5).
2. Open [Overview](qa3/overview.png) and [Workshop → Clockmaker](qa3/look.png) to view the optional bench bill. Reopen the plaque and select [Service](qa3/first.png). Choose Paste connection on the marked target. [Status at 1/4](qa3/partial.png) offers reissue. Remove the copy in hotbar slot two and reopen Service → Status → Reissue plan. The [replacement](qa3/replacement.png) resumes at 1/4. Use the plan in air, then paste the next three targets individually. The [receipt](qa3/set4.png) has only Close. Reopen the plaque for [service after filing](qa3/recorded.png) and return to Overview.
3. The fault command sets both sheet source channels to internal index 4. [Fault](qa3/fault.png) shows 2/4. [Repair](qa3/repair.png) → [preview](qa3/fix0.png) → Confirm changes restores one face to 3/4. The other channel is byte-for-byte unchanged in the port readback. Review [page one](qa3/reset0.png) and [page two](qa3/reset1.png) before confirming the whole shop. The four original port tags match afterward.
4. Supply two copper ingots and three unrelated iron ingots to (2,80,6). [Refresh](qa3/sample.png) saw a delivery during the observation window. A quest toast temporarily covers the header. The [barrel and empty Depot](qa3/copper.txt) show two sheets and all three iron. Open [Jobs](qa3/gold.png), choose Golden Sheets, [preview](qa3/preview.png), [cancel](qa3/kept.png), then choose again and confirm. A new gold ingot became [one Golden Sheet](qa3/goldDone.txt) in the same barrel. The previous copper sheets and iron remained. No per-face job edits were made.

## Add a Clockmaker

On the same qa3 site, stage only the optional bench from the installed bench plan. The setup commands are in [bench setup](bench.txt). No intermediate samples were issued. The current job was Golden Sheets. [Service opened at target 5](qa3/extension.png) with 4/12 already set. The upper three hands need a mechanical connection and parts. The lower connections carry the work and returns.

During a camera setup I positioned the character beyond the street apron and the character fell to their death. I respawned, returned to the same plaque with an empty inventory and used [Reissue plan](qa3/afterfall.png). One copy was present. No statement about the location of any dropped item. I used the plaque for four individual pastes, stopped at [8/12](qa3/halfBench.png), then [resumed](qa3/resumedBench.png). The whole-shop reset was unavailable during the extension. No wall, floor, cover or press was moved.

The last four individual pastes reached [12/12](qa3/clock12.png). The plan was gone and all four press connections still matched their pre-bench settings. I staged two Golden Sheets, ten Cogwheels, ten Large Cogwheels and ten Iron Nuggets directly in the parts barrel at (−2,81,9). These two sheets were supplied separately from the one pressed above. Nothing was manually routed or provided between assembly steps.

The [first sample](qa3/startHands.txt) has one sheet on the first Depot and one workpiece on the second at step 1. In [the later sample](qa3/inflight.txt) two workpieces were at steps 12 and 14. The [output](qa3/results.txt) was two Precision Mechanisms in the rear barrel at (−2,80,11), input barrel empty, three empty Depots and three empty hands. These reads come from successive commands, without pausing the integrated server. Both rolls succeeded. No probability, salvage or throughput claim. This demonstrates a stocked, loaded side bench. Automatic supply from the other press was outside this check.

[Inventory samples](qa3/inventory.txt) · [Server extracts](qa3/server.txt) · [Summary counts](qa3/counts.json)

## Compact guidance and neighboring shop

Session qa4c uses [f8a04d34](https://github.com/zekenaulty/Coppermine/commit/f8a04d34451bb2891fdcf808772f9c6f37cd6f38) and Deep 541e579e9150eb8cd6657c1aaa5804e1cb05f1a2. The reconstructed production tree is `62a9e07720adce8c34a9d42bb75d72635d7ef366`. Probe jar `05555861a421392ee32d6fb2fc3ae798ba1417b7221b677ef2a85a2181e67d23`. Clean jar `83f25e54efe0d91702cc4b61fa213693b4923bcda748ad2591dfe1b23cea3723`. This revision changes the symbol over obscured connections, shortens discovery and receipt text and consumes Deep’s updated stock guidance.

Stage the same press and a Tier I starter nine blocks away at (13,79,4). The second probe supplies the starter from the current preset and registers it separately. The stocked hotbar items in this session are for checking tooltips. Neither site was built as a normal player. Sound was unavailable in this disposable client.

- [Artisan](qa4c/artisan.png) · [Mechanical Assembly Golem](qa4c/assembly.png) · [Mechanical Arm](qa4c/arm.png) · [Precision Mechanism](qa4c/mechanism.png). Hold Shift on the supplied item. The optional bench appears along the ingredient path. In the [starter overview](qa4c/starter.png) it is prospective. [Upgrades](qa4c/ii.png) offers the [read-only bill](qa4c/previewII.png). The preview has no Clockmaker or start action. Back out without starting an upgrade.
- Open [Service](qa4c/first.png) on the neighboring II press. [Locate](qa4c/marker.png) shows a temporary amber question mark at the connection behind the barrel. [Shift](qa4c/shift.png) with the plan shows other pending targets in view. The crosshair read Barrel, so use the plan in air or go through the plaque. The target was applied via the plaque with the barrel and the entire shelter in place. The remaining three were applied from the held plan in air. [Receipt](qa4c/set4.png) · [same starter after filing](qa4c/neighbor.png). The second view was taken from farther back, so edits there are out of reach.
- [Status](qa4c/where.png) now points to the supply barrel at (2,80,6). The next job test used the same installed line. No stock was supplied on this second site test.

I selected [Cobbled Deepslate](qa4c/cold.png) and read three pages of actual settings ([first](qa4c/stone0.png), [second](qa4c/stone1.png), [last](qa4c/stone2.png)). After confirmation, [reopening Service](qa4c/coldBill.png) pointed to (5,80,8) and reported no observed delivery. This checks the cold Basin selection and changed supply location only.

[Hotbar and controls](qa4c/records.txt) · [Site readings](qa4c/server.txt)

## Last wording change

Machinist’s combined checks caught two lost cues. [88c8e75c](https://github.com/zekenaulty/Coppermine/commit/88c8e75c96ea157f06fa77505c5eee32ac43a2d1) changes only three benefit strings on the preceding revision. The server and layout pins are the same as qa4c. Production tree `e6988fcc1d8289490d2f39d2f489d2705b52b00f`. Clean build `baa9a3479da790ff6a698b506aea872c27f8a7e79a62c6453d0cd7b9c0c53f95`. Probe `25c2244d3265fe2f2090363abb87ab9914c1ead96268c9b09896dd9127cd4c53`.

[Both registration receipts](qa5/receipts.txt) · [Starter and crank](qa5/starter.png) · [Tier II upgrade](qa5/ii.png) · [Preview](qa5/previewII.png) · [Installed II](qa5/tierII.png) · [Tier III benefit](qa5/next.png) · [Workshop](qa5/manage.png) · [Optional bench](qa5/clockmaker.png) · [Covered target](qa5/marker.png)

The registration method returned the two strings directly. These are staged readings. The earlier job, repair and bench results remain on the pins above. Recheck against the landed server, the corrected Tier III doorway layout and the actual combined GameTests before delivery. No Tier III construction, unaided build, salvage, multiplayer, throughput, profile-by-profile client run or generalization to other families here.
