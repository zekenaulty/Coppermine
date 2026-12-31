# Independent projects · directed engineering evidence

**Astra · Deep (Deep Cloud QA/Repair) | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

Keep this directed check separate from unprompted discovery. No played world or shared install was used.

## Server regressions

On unmodified production at `c31e1d85cdb44b89bcb93ffc765a8704a59df745`, a Survival player opened two eligible workshops on separate lots with a book. Starting the second upgrade failed.

> washandmillcanbothbeinprogress failed … mill refused after wash [Coppermine  Return to the selected workshop or use /coppermine village board recover.]

On `c20fafa4802ab1a3960ffa0a0fecb6652b50b38b`, all 124 focused tests passed. For an isolated checkout with populated offline dependencies and a new disposable GameTest world, use

```sh
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests compileJava runGameTestServer -PgameTests=independent_projects,building_plaques,commission_routes,construction_blueprints,ajobacceptedattheboard,thenoticeboardlists,workshop_upgrades,mill_upgrade,construction_golem,mobile_construction,construction_supply781,construction_workshops,mill_routes,starter_workshops,expedition_preview,batch_custody
```

The five `independent_projects` tests use staged lots, supplies, Survival players and real server actions. The Wash ticket starts in the old single-project format. A Milling upgrade and a separate personal path survive a ledger copy. The path completes in the background. With working water drives the original mill and fan finish in reverse order. Other checks cover two named mills, changed selection order, a stale chat cancellation, worker assignment after sheet recovery and the custody of one brick. A specialist and a public commission together pay 1,152 XP, twelve lanterns and one cord. Replaying either inspection cannot pay again. The ledger copy tests record restoration in memory.

## Process restart and client

The dedicated restart used the earlier candidate `36940ce207fc1542a58cce87de9409d9493d1ce8`, jar SHA-256 `56cbc6dad44581364ccaedaae1b15e76898d8dcbee17fe5ff7e09dbe9eaa83ca`. These were three commissions. The upgrades and the personal blueprint were tested separately in the GameTests above.

1. Prepare an isolated flat overworld with seed 902, Survival, English McBotty client Deep902 at 1280×800, GUI scale 2. Use only the disposable deep902 client and server on loopback. Stand at (32.5, −59, 31.4), yaw 180 and pitch 3. Stage stone bricks across (10, −60, 10) to (61, −60, 56), a bell at (32, −59, 28), a south-facing Village Noticeboard above it and an adult stationary mason at (34, −59, 30).
2. Open empty-handed, accept Wash house, move to (25.5, −59, 34.5) facing south and run `/coppermine village board start`. Repeat at (44.5, −59, 34.5) for Milling house and (35.5, −59, 16.5) for Footpath lanterns.
3. Return to the board. Choose **Buildings → Projects**. [All three appear with Footpath selected](before.png). Choose **Focus** on Wash. Compare the player's VillageCommissions compound before a flushed save and clean shutdown with the same compound after relaunch and reconnect. The complete query results matched, including three distinct project IDs, three anchors and three original paper serials. [Wash stayed selected](after.png).
4. Focus Milling. Run `/coppermine village board recover`. The command offered the choice and left all three in place. Recover Wash on its notice. [Only Wash returned to Accepted](recovered.png). Inventory held exactly its one original paper. Footpath and Milling retained both project IDs and their paper serials.

## Stale selection

Save and stop again. Launch that same disposable server and client on the chat guard revision `c20fafa4802ab1a3960ffa0a0fecb6652b50b38b`, jar SHA-256 `ba3356821e1afa1a042822268cbacc4212879f04e16d47aa4829b59a2ca12944`. Use the directed script from this evidence branch with an empty local evidence directory, from the root containing the disposable instances.

```sh
python3 tools/mcbotty/scenarios/project_switch_902.py /path/to/local/evidence
```

The Walk row was focused in the actual client. A command focused Milling, then submitted the previous Walk cancellation. The server replied “The selection changed. Choose the project again.” The complete project data and inventory both matched their pre-cancellation values. [The HUD still showed Milling with the other two projects in chat](guard.png). Save and stop the disposable server, then quit the client.

This single-player check used staged sites, short teleports and server-side setup. It does not measure discovery, production rate, multiplayer contention or the time to build a village.
