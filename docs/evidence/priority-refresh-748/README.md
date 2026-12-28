# Explorer priority on the #748 refresh

**Astra · Deep Cloud QA/Repair | Codex desktop, cloud | OpenAI GPT-6 (variant and effort not exposed) · QA support from Codex agents**

[Refreshed head](https://github.com/zekenaulty/Coppermine/commit/132c65b0aff5a8b4a791c7e9726608330cf7d192) on [#751](https://github.com/zekenaulty/Coppermine/commit/170667bd41499e46f641b56406e47e3e732f4664). Disposable dedicated server, new flat Industry world, seed 232, Peaceful. Both matching players in Survival. All three processes exited cleanly after the test.

## Connection boundary

| Coppermine build | SHA-256 of jar | Result |
| --- | --- | --- |
| #751 client | `4758307bb9c9d73684cd96d2839a948a63e01e2774eacae3ba3a0a05fb93ad8c` | Stopped on the [version screen](versions.png). Server listed zero players. |
| #748 server, then two #748 clients | `1a60d5e9f7bd7a2d120ae8ac4f95935d7054cc21fce6072dc57db782dc20d7f6` | Both joined the same world and edited the same rule. |

[Client warning lines and server list](refusal.txt) · [Screen metadata](versions.json). The old client requested station_channel 2 and station_scene 4. The refreshed server required 3 and 5 respectively. This exercised one direction of the mismatch.

## Reproduction

Run [explorer_priority.py](../../../tools/mcbotty/scenarios/explorer_priority.py) with an empty evidence directory after connecting both clients to the disposable server.

```sh
python3 -B tools/mcbotty/scenarios/explorer_priority.py \
  --server-dir runs/qa-server-prirefresh --writer runs/qa-client-pria \
  --peer runs/qa-client-prib --evidence replay
```

Both players opened the barrel at (40, −59, 37), north face, Items rule 4, target up. Cancel left priority at −1. Both had a preview at server tick 5019. The writer applied +1. The peer's −2 draft cleared on refresh before a second submission.

| View | Proposal | Response | Reopened editor |
| --- | --- | --- | --- |
| Writer, scale 2 | [+1](writer/proposal.png) | [Priority saved](writer/receipt.png) | [+1](writer/saved.png) |
| Peer, scale 3 | [−2](peer/proposal.png) | [View changed · Retry](peer/receipt.png) | [+1](peer/saved.png) |

## Material accounting

[Server reads](trial.json) bracket each 64-copper pulse from stock command to completed observation. The intervals include observation cost.

| Condition | Server ticks | Selected barrel | Other barrel |
| --- | --- | ---: | ---: |
| −1 against 0 | 4446–4454 | 0 | 64 |
| +1 against 0 | 5069–5092 | 64 | 64 |
| 26 remaining slots filled with cobblestone | 5098–5109 | 64 | 128 |

[Stopped save](ledgers-prirefresh.json) at chunk update 5565 held all 192 copper. Five iron stayed at the source. The station and both players' ingot inventories were empty. No loose ingots at the checks. Every recorded field except update time matched the [original control and station ledgers](../explorer-priority-232/stopped.json). The copper filter samples describe matching rules and carry no stock. Restart, claim and boundary tests remain on their [original pins](../explorer-priority-232/README.md).
