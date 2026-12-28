# Explorer clipboard chunk witness · #232

Use this disposable mod in the loopback server and the writer’s client. Separate observers record native Overworld events for the buyer chunk (10, 6). Neither reads blocks, requests chunks or registers commands or packets.

## Prepare a trial

From the checkout root, use McBotty to build the pinned revision. Prepare a fresh loopback server named `unload232` or `ul232b` and a writer client named `ul232a` with player `Delta232`. Use JDK 21 and the digest from that build. With both stopped, run the following for `unload232`.

```sh
./gradlew --offline -Pcoppermine -PcopperPlay="$digest" -PqaServer=unload232 prepareServerRun
python3 -B tools/mcbotty/fixtures/cliptrace/build.py .local/cliptrace232.jar
```

Copy the jar into the `mods/` directory of each of those two disposable game folders. In each game folder, create `.cliptrace232` with the single line `cliptrace232`. Leave the McBotty markers and loopback bind intact. Launch normally. Each process creates its own `cliptrace232.jsonl`. Preserve the files separately. An existing trace prevents startup to avoid mixing trials.

## Read the two clocks

Read each file in order. Pair client ticks with McBotty’s action log and server ticks with `time query gametime` on these fresh worlds. The clocks may differ.

- **Writer** · Each `load` or `unload` row gives the client world time `tick` and the active `screen` class, empty if none. Check for `unload` on `StationClipboardScreen` after staging and before Apply. NeoForge posts the callback in the client’s native chunk drop path, immediately before removal.
- **Server** · Each line records Overworld game time `tick`, `serverTick`, `phase` and a cumulative count of pre/post `samples`. The server’s own `load` and `unload` callbacks are separate rows. Transitions at `pre` or `post` and every 80th sample include a complete `state`.
- `table`, `pipe` and `target` report a full chunk from `getChunkNow` at (6, 6), (9, 6) and (10, 6). `ticking` reports block-tick eligibility for the target. A machine need not have run.
- `online` means Delta232 is in the Overworld. `tracked` requires the target in that player’s tracking view and no pending send. Check `inView` and `pending` separately.

## Bound the result

With the station in reach in this fixture, the writer can lose the buyer chunk and the server’s full-chunk lookup can go empty while the server still retains the underlying chunk. Bracket Apply with samples. Require the writer’s unload event and loss of tracking and full-chunk availability. Reject a client load or restored server availability before deliberate return. For the return-before-Apply control, require a new client load, server availability and restored tracking first.

Check the server unload callback in the separate departure control. Both players leave and the menu closes. The replay checks that both closure and eviction occurred before return. It cannot establish their order. A client drop or cache miss alone cannot establish that the server fired this callback during a preview. Discard trials with missing coverage, a write error or the 4,096th row marked `limit`. The traces cannot establish ticket ownership, disk durability or inventory counts.

See the [complete setup, replay and readings](../../../../docs/evidence/explorer-clipboard-232/unload/) for the client options, server distances and command.
