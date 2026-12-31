**Astra · Deep (Deep Cloud QA/Repair) | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

# Directed workshop checks for #883

For engineering review only. These checks give away the interaction. Independent Survival discovery remains open.

I used the McBotty bridge in an isolated Survival client at 1280×800, GUI scale 2, and loopback dedicated servers with Minecraft 1.21.1, NeoForge 21.1.268 and Create 6.0.10. The flat worlds, bell, farmer, machine blocks, wheel drive, supplies and player positions were staged. Claim, printing, guide controls, trial input and completion used the actual client and server. No registration, progress or production credit was injected.

* Tested [`58ce20be019f09ab49449cca54b1d6410cab8fa3`](https://github.com/zekenaulty/Coppermine/commit/58ce20be019f09ab49449cca54b1d6410cab8fa3) on #878. Local jar SHA-256 `e27e9d22c50377e79a535bc8a70703b39a8d12381afe21c2a0b5d3788fd4bcc0`.
* Older save made with published [#878](https://github.com/zekenaulty/Coppermine/commit/ac484b6546afc23cc6fc327470c9c9ed428d5b31) on both sides. Jar SHA-256 `6bb60d88f9587136115fe82ea24fd4129b713b1cacf4e5d0662415cc514c1346` matched its build manifest.

## Fresh claim, personal copy and paid production

1. Accept a Pressing house on the Noticeboard. Anchor the plan facing south at ground corner (32, −60, 32) with the village board start command. Build the starter with a Depot and claim on the board. [The earned tier and full reward fit together](first-claim.png).
2. Point at the original press (31, −57, 34). [The workshop and next step persist](hint.png). Inspect with the Omni-Tool, then back out.
3. Print the learned design on a Schematic Table with one paper and one ink sac. Use the copy at (43, −60, 32) facing south. Complete the second build and [check its message and target](personal-earned.png).
4. Return to [the commissioned press](commission-preview.png), choose Guide layer and then Guide all. Replace the crank with the water drive. Leave the press and Depot in place. The press measured −8 RPM. Start Test and use one copper ingot on top of the Depot. The server reported one copper ingot changing to one Create copper sheet on that Depot. [Finish became available](new-finish.png). Select it and [check Tier II and the next benefit](new-tier.png). No plain book was supplied in this world. Inventory checks before and after found none.
5. Reopen [the personal copy](separate.png). It still offers the water drive. Its ID is distinct from the upgraded press.

## Upgrade an older save, then interrupt a trial

On #878, anchor and claim another Pressing house with the same layout in a separate world. [Use a plain book](base-book.png), start Guide all, remove the book and fit the water drive. Stop the server. Load its save on the candidate. With the Omni-Tool, [reopen the active guide](old-resumed.png) and start Test. Disconnect, stop the dedicated server, restart it and reconnect. [The same press is testing](resumed-test.png). Without rearming the test, place one copper ingot on the Depot. A fresh copper sheet [enables Finish](finish-enabled.png). [The completed tier and barrel upgrade are visible](completed.png).

## Focused regression

From the candidate root, use a fresh disposable GameTest world.

```sh
bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain compileJava runGameTestServer -PgameTests=workshop_upgrades,adrivablepressleaves,theomnitoolreadsthegravel,mill_upgrade,workshop_tiers,mill_routes,oldworkshopscarry,assistingonepress
PYTHONPATH=scripts python3 -m unittest scripts/check_gametest_log_test.py
```

81 required GameTests and five validator tests passed. Three new tests cover the six starter anchors, explicit wrench and ordinary use, visitors, lost eligibility on hand change, the mill lesson, book shortcut, receipt and route guidance, and a personal press through real water production. The existing paid press check also requires the upgrade directions and XP together. Other families, visitor denial and loose-machine controls were covered in GameTests. The in-client demonstrations here used presses.

## Refreshed on #889

Final directed check on [`901864a417810be4a703de32267548ebd59a0966`](https://github.com/zekenaulty/Coppermine/commit/901864a417810be4a703de32267548ebd59a0966), tree `0a0379581d2e7a34359ef48f44a63b4af58901a9` on `77720e8afb6e5706e3548330b419ecd866b74dba`. Local packaged SHA-256 `ab1c63eeeb6305fcee1690c13a1a40bca484f7801f873302c85eaba935f502c7`. Same client and dedicated setup, fresh flat world, no plain book. Added `construction_golem,construction_workshops,construction_blueprints` to the filter above. All 105 required GameTests and the five validator tests passed.

1. [Refreshed first claim](refresh-claim.png) shows the instructions and the last reward line together.
2. [Earlier directed frame](guide.png) shows the occlusion reported independently. [Refreshed targeting with Guide all active](refresh-guide.png) shows all six Jade lines and both guide lines together, crosshair on the original press. The guide begins at screen pixel 196, below Jade at approximately 136. The check used 1280×800 and GUI scale 2. Customized Jade placements and fonts remain untested.
3. After Test, the server held one copper ingot and then one copper sheet on the Depot. [Finish recorded Tier II](refresh-tier.png). This is the pre-#887 behavior. The earlier independent observation was not repeated.
