# Workshop commissions in fresh and existing saves

The two [commission GameTests](../../demo/src/testmod/java/dev/mycraft/copperline/CommissionRewardGameTests.java) run the authored FTB graph on Minecraft 1.21.1 with NeoForge 21.1.268, FTB Quests 2101.1.39 and FTB Teams 2101.1.12. The tests use ordinary server players with local packet sinks. They call the same serverbound claim handler used by the FTB screen, deliver the player post-tick event for FTB detection, and inspect actual inventory changes. They do not send anything to an external player or grant completion through an FTB administrator command. For rendered client evidence, see [Workshop parts commissions](workshop-rewards.md).

On December 6, 2026 the 0.7.1 server loaded three chapters and 31 quests. All 34 required GameTests passed, including both cases below. The local run log is `.local/integrated-qa/commission-suite-3.log`.

| Case | What the test checks |
|---|---|
| First visit | The Project Table card is visible and startable immediately. The three commissions refuse early claim attempts. Registering a real barrel station earns one barrel and one copper ingot, enough fittings to craft a Project Table with two planks and a spare crafting table. |
| First kiln | A real furnace smelts four stone into a hopper and chest. Its commission awards three chests, three hoppers, one furnace and two copper ingots. The player spends those exact nine parts through the Project Table and receives their first Integrated Kiln. Their original furnace, hopper and chest remain in place. |
| Previously completed save | The test loads the old native milestones and FTB team record into the current quest graph. The existing compass receipt prevents a second compass. FTB picks up the new origin, kiln and press tasks from the already-earned advancements. The three new note blocks and both materials bundles can be claimed without repeating those demonstrations. |
| Two players and a save | FTB Teams places two distinct players in one party. A second click by the claimant and a claim from the teammate give no further items. FTB's team NBT writer and reader retain the old compass receipt and all seven new claimed stack IDs. |

## Origin of the migration fixture

The [test-only records](../../demo/src/testmod/resources/commissions) come from the earlier dedicated loopback playtest described in [the server evidence](demo-server.md). At the time, Dev used the real client to claim Ada's Survey Compass. The saved FTB record includes reward ID `526FF64504FD033A` and team-wide claimant `00000000000000000000000000000000`. The fixture removes the original test player's name and ID. Its native advancement file retains only the eight Copperline facts and Minecraft data version. The test assigns a new random player ID and uses FTB's own team deserializer.

This covers a team whose original witness still has the personal advancements, including a returning solo player. It does not establish eligibility for a teammate who never demonstrated the milestone if no original witness returns. The regression runs in a disposable GameTest world. No player world is opened or converted.

Run from the workspace with `gradlew.bat --offline --project-cache-dir .gradle/copper-tests -Pdemo -PcopperTests runGameTestServer`. The same generated quest files used by the client and dedicated server are staged into the isolated GameTest directory before startup.
