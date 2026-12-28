# #587 · JEI transfer receipt

This disposable server observer records the decision made by JEI for a Project Table menu, including the Workbench of a placed Advanced Refinery. Use it with a controlled, two-player McBotty trial. Keep the observer out of releases and clients.

## Build and use

From the checkout root, use JDK 21 and a prepared McBotty server classpath. The replay uses Coppermine `94c320d7`, release jar SHA-256 `1a60d5e9f7bd7a2d120ae8ac4f95935d7054cc21fce6072dc57db782dc20d7f6`, NeoForge 21.1.268, JEI 19.76.1.484 and MixinExtras 0.5.5. The builder only uses cached artifacts and requires a new output path. Set `W` to the directory holding these three source files.

```sh
python3 -B "$W/build.py" .local/jeitrace587.jar
```

The JDK 21 build used for this observer produced SHA-256 `deb41bcf219b2b49e211a674023aba0b1dd19a9e443cdc74c78b38ad27779596`. A second build produced identical bytes.

With the disposable server stopped, copy that jar to `runs/qa-server-jei587/mods/`. In the server folder create `.jeitrace587` consisting of the single line `jeitrace587`. Leave the McBotty marker and loopback binding intact. Start the prepared server normally. Confirm a fresh `jeitrace587.jsonl` exists and that an unchanged, enabled transfer yields one successful pair. An existing trace prevents startup. Preserve it before repeating a trial.

The witness requires the resolved directory suffix `runs/qa-server-jei587`, the regular files `.mcbotty-disposable`, `.jeitrace587` and `server.properties`, and `127.0.0.1` in both settings and the running server. It records only the server thread and the exact ProjectTableMenu class. It registers no commands, packets or tick listeners.

## Interpret a pair

The dedicated-server mixin wraps JEI's `BasicRecipeTransferHandlerServer.setItemsWithResult`. It records the arguments and current stacks, calls the original exactly once and records the unmodified boolean result with the resulting stacks. It includes early returns from the existing payment and rollback code. It does not change any argument, slot, result, screen or packet.

- Pair `phase=entry` with `phase=return` by `id`, a local sequence number. The return row has `accepted=true` or `false`. The entry row has `accepted=null`. Compare `player`, `menu` (container ID), `state` (container state ID), `tick` (world game time) and `serverTick` (server tick count). `maximum` and `complete` are JEI's maxTransfer and requireCompleteSets flags.
- `operations` retain JEI's order. Each records menu indices `from` and `to`, requested `count`, and the live stacks `source` and `target` at this sampling point. A source can itself be a grid cell. Return rows repeat those observations after JEI resolves the transfer. These are two snapshots of the entire transfer, not an execution log of individual withdrawals.
- Item values are `[registryId,count]` or `null`. Use plain fixture stacks. `grid` uses menu slots 1–9. `bag` omits empty cells and uses vanilla player slots 0–8 for hotbar and 9–35 for backpack. Their menu indices are 64–72 and 37–63 respectively. Check `offhand` and `cursor` separately. Exclude result `preview` from conservation. Check the other player's inventory, item entities, drawer and Belt counts separately through the scenario. A counted slot exposes only its ordinary stack preview here.
- A false return proves a server refusal at this handler. A missing pair alone cannot prove a client refusal. JEI can reject an invalid menu slot list before reaching this method. Pair the trace with the displayed recipe, control state, input log, server inventory, a successful control and both reopened views. The witness does not capture a recipe ID, packet number or arrival time on the network.
- Discard trials with a missing expected pair, interrupted entry, observer failure in the server log or more than 256 calls. The observer flushes each row synchronously. Do not use this trial to measure throughput or latency.
