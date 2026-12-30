# Operator record

**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

## Separation of roles

I knew the interaction under test. One new AI player started without conversation history (`fork_turns="none"`). Their permitted inputs were the new first-person frame, their own two records and a basic input interface returning unmodified first-person or menu images from that live client. They were given no repository content, earlier footage, links, strategy, player feedback, operator diagnostics or suggested route. Isolation used fresh context and explicit tool restrictions on a shared executor. There was no separate OS sandbox. Prior exposure was self-reported. This was a live, direct player choosing individual inputs, with setup by an informed operator. No human took part.

Before input, the player received the objective “Collect payment for the job you just finished”, the first view and directions to record prior exposure, raw prediction and first intended input, then stop for sealing. The player had no second view at that stage. [01a](01a.txt) was hashed against the [initial screen](initial.png) at 03:49:44.324 UTC and the gate opened at 03:49:44.343. [01b](01b.txt) preserves their post-attempt account. Both files include the original text as written. File times and SHA-256 values were recorded locally, without an external time authority.

After sealing I repeated the objective, gave the stop conditions, isolation and safety limits and this control reference.

> Basic inputs: screen | look DX DY (relative degrees right and down, negatives allowed) | hold K T (w a s d wa wd sa sd shift space for 1–42 ticks, right for 1–180 ticks, about 20 ticks/sec) | left | right | shift left/right/q (one of those) | key K (1–9, q, e, f, t, space, escape, tab, enter, backspace) | move X Y | click X Y | rclick X Y | scroll X Y N (±8) | text STRING (limited). World clicks use the crosshair. Screen coordinates in pixels from top left.

The [pad](pad.py.txt) accepts one literal input per request. The [private adapter](direct.py.txt) maps basic inputs into native events. It neither finds targets nor selects an action or route. A held key or chord produces key-down, wait and release events. The player chose the actual combination and coordinates. Screen coordinates are divided by two for GUI scale. Time passes between requests, so the completion text had faded from the HUD by the first response. The initial image and the reopened chat preserve it. A private receipt check locks input after the first success. The player saw only the resulting game image and a generic refusal of their later request.

## Staging and verification

The clean checkout and the detached McBotty build worktree both resolved to landed #839. I compiled offline in a private Gradle cache and checked the local JAR, the managed runtime copy and the open game process JAR. The digest is specific to this local build. I did not use a played installation, a previous client or a release download.

```sh
PIN=a3ecd9542c91f9273ba2e54389f6d03b270be91d
dig=2d4316fbe48ad91687121c094de4539ae4830b920908eafd9bc3bbdcacd18613
client=tools/mcbotty/coppermine_client.py
python3 "$client" build "$PIN" --offline
python3 scripts/publish_builds.py check ".local/play-runtime/$dig/coppermine-0.41.0.jar"
python3 "$client" prepare ticketqa784 --bridge-jar "$BRIDGE" --port 27357
python3 "$client" launch ticketqa784 "$dig" --offline --window 960x600 --heap 4G --log "$S/client.log"
python3 tools/mcbotty/scenario_index.py --strict
```

These are the run's commands. The local paths and bridge artifact are prerequisites. A rebuild must use its own verified digest. Java 21, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, private display, process-local [virtual input](isolation.jsonl) and MineClient Bridge 1.1.8+drag1, SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`. Control preflight accepted 16 basic cases, rejected 15 malformed or restricted cases and denied a screen request while locked.

1. [Bootstrap](common.py.txt) created a new Superflat world with seed 78439. [Staging](stage.py.txt) used commands for a flat, quiet daytime site, bell, farmer and mason with movement disabled. The villagers were within the bell's range. I switched into Survival and obtained the normal resident offer from the farmer. I used the game's board acceptance command for Footpath Lanterns, then used the issued blueprint on the ground. The ledger recorded an ordinary public project with no specialist origin.
2. I placed the stone bricks, fences and three lanterns by command, staged supplies and positioned the operator for the fourth. I verified the unpaid ledger, XP, missing final lantern and identities. I cleared setup chat and right-clicked the fence with the selected stack of three lanterns in Survival. The game's [completion check](../../../coppermine/src/main/java/dev/zythis/coppermine/Blueprints.java#L290-L337) produced the message. No simulated chat or payment was inserted. I took the starting frame and checked that the [player state](bounds.jsonl) stayed unchanged through [sealing](seal.py.txt). The player then controlled the visit alone.
3. After the last frame, lock and player record, I saved the private [message sequence](messages.jsonl) and ran [post checks](post.py.txt). A loose item probe missed the belt contents. I followed up with full inventory, Survival and block checks and the belt's stock query. [Events](events.jsonl) include the failed lookup and the follow-up. The [lifecycle excerpt](lifecycle.txt) records two world-creation transition timeouts handled by screen waits, unavailable sound and a bridge shutdown warning after acknowledged release and world save. The launcher exited successfully. All six player actions reached the game. No extra trial was run.
4. The [archive exporter](archive.py.txt) matched all seven images against the local player copies. Event timestamps are bridge wall time converted from UTC−06 with second precision. The request, seal and gate clocks use UTC milliseconds. Setup and private queries are outside the direct play interval. World creation screens were omitted. The separate readiness log and lifecycle excerpt cover startup and shutdown. No save, executable mod or credentials are included.

## Offline check

From this evidence directory run `sha256sum -c --quiet SHA256SUMS` and `python3 verify.py.txt`. The latter reads only these files. It checks record and frame hashes, timing, each input against its game events, the one rejected scroll after lock, and the post-payment facts against the earlier project and receipt. Compare the final image with the player's account to assess what was visible. Only the verifier is intended to run from this archive. The other Python attachments document the isolated live setup and depend on its temporary directories.
