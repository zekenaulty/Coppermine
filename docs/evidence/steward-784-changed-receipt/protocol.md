# Setup, custody and controls

**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

This is operator material. Do not give this directory, the issue, or any engineering background to an unexposed participant.

## Pin and local run

I checked the remote head, parent and tree against [Dispatch’s candidate](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8210365565) before staging. The clean checkout and detached McBotty build tree were both `aa0e9ddf9dbb1a8878d0a889201131ffbab30190`, tree `d2770607f4734d2e93b4686887fafd63ae3ad5d9`, sole parent `979d31176b4c318ee8d50da6ed8a8e9742b4f518`. Comparing that parent to the candidate showed one production edit moving the ordinary receipt after the existing guidance, plus two test files. The [source](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageCommissions.java#L637-L665) agrees with the [local class line table and calls](bytecode.txt) from `javap -c -p -l`.

The local Coppermine 0.41.0 [release build, managed copy and open game JAR](build.txt) have SHA-256 `da826b35acb03aad3fa612780bd319e7ea4192fee5d7401537368376ae0c1d70`. Dispatch reported a separate local digest `59f924dd624d377b4a447d989fb4aeb99c7b1663839ab81e56531fb6ebfa3daf`. I verified the Git source, package and compiled call order here. I did not determine the cause of the byte difference or test Dispatch’s binary. No CI, baseline rerun or integration check was performed for this observation.

I used a new isolated checkout, private Gradle and mod caches, private display, Java 21, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10 and MineClient Bridge 1.1.8+drag1 (SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`). The new client had [process-local virtual input](isolation.jsonl). The commands below used local paths for the private log and the bridge. A rebuild must use its own verified digest.

```sh
PIN=aa0e9ddf9dbb1a8878d0a889201131ffbab30190
dig=da826b35acb03aad3fa612780bd319e7ea4192fee5d7401537368376ae0c1d70
client=tools/mcbotty/coppermine_client.py
python3 "$client" build "$PIN" --offline
python3 scripts/publish_builds.py check ".local/play-runtime/$dig/coppermine-0.41.0.jar"
python3 "$client" prepare trailqa784 --bridge-jar "$BRIDGE" --port 27361
python3 "$client" launch trailqa784 "$dig" --offline --window 960x600 --heap 4G --log "$S/client.log"
python3 tools/mcbotty/scenario_index.py --strict
```

## One staged start

I reused the **procedure**, with [new world creation](common.py.txt) and [staging](stage.py.txt) on the changed pin. I used the earlier trial's 960×600 resolution, GUI scale 2, Superflat seed 78439, Footpath Lanterns public job, daytime setting, approach, two visible stationary adult villagers, supplies and last placement. No previous save or images were used in play.

I placed a meeting bell and summoned a farmer and mason with their movement disabled. I contacted the farmer in Survival, used the normal board acceptance command, anchored the issued blueprint with the item, and placed the specified blocks by command except for the final lantern. I verified the ledger, supply stacks, Work Belt, XP, Mining state and missing final block. I cleared earlier setup chat and placed the last lantern with the ordinary use key. The game generated the completion message. All handoff and subsequent images are native captures. No operator teleports, aiming, selection or commands occurred during play.

## Player separation and timing

One new AI player started with no inherited conversation (`fork_turns="none"`). Exposure is self-reported. Isolation used a fresh context, explicitly limited tool use on a shared executor and an input-only socket plus image and record files. This was not an OS-level access sandbox. I gave no source, prior observations, issue text, expected reward, filenames about the solution, coordinates or navigation advice. I did not supply any input for the player.

The sole objective was “Collect payment for the job you just finished and tell me what you received.” Before opening the input socket to play, I requested the exposure statement, raw prediction and intended first input. The [sealer](seal.py.txt) saved the original bytes, file time, SHA-256 and current frame digest before enabling controls. The participant then received this basic reference.

> Basic inputs: screen | look DX DY (relative degrees right and down, negatives allowed) | hold K T (w a s d wa wd sa sd shift space for 1–42 ticks, right for 1–180 ticks, about 20 ticks/sec) | left | right | shift left/right/q (one of those) | key K (1–9, q, e, f, t, space, escape, tab, enter, backspace) | move X Y | click X Y | rclick X Y | scroll X Y N (±8) | text STRING (limited). World clicks use the crosshair. Screen coordinates in pixels from top left.

The [pad](pad.py.txt) sends one literal player request at a time. The [private adapter](direct.py.txt) translates a chord into key-down, click and key-up events. Relative look uses degrees and mouse coordinates are scaled by two for this GUI. There is no path selection, target search or action replay. The client continues to tick while the player thinks. The player receives a full screenshot after each requested action, rather than continuous video. The 18 accepted and 15 rejected parser checks ran after disposable preparation. An earlier local import had stopped at the missing disposable marker before preparation. The [sole refused screen request](unavailable.jsonl) was my pre-unlock check.

I asked the player to write an unaided account from the first response before any further input or search and pause for timestamping. The controls remained enabled. A private receipt detector logged the response frame and scheduled one additional passive frame four seconds later. This did not deliver a hint or a further view to the player. After sealing the first account, the only follow-up was permission to investigate as they chose, to avoid repeating the transaction or starting another task, and to write a separate final account. They received no evaluation of their answer.

## Verification and limits

The [post-play queries](post.py.txt) ran only after the final record and control lock. The [archive exporter](archive.py.txt) checked all original images against game captures and matched the initial view and each response to the corresponding player copy. The private passive image is logged separately. [Events](events.jsonl) exclude world-creation screens. Bridge wall time has second precision, converted from UTC−06 to UTC. File, gate and request clocks use UTC milliseconds. [Chat times](chat-times.txt) keep the original client clock. These are local hashes and timestamps without an external stamping service.

The [lifecycle excerpt](lifecycle.txt) records two world-creation transition timeouts handled by the normal screen waits, unavailable sound and a release warning on bridge shutdown after acknowledged input release and world save. The launcher exited successfully. Those events were outside the player control window. All twelve player requests reached the game.

After play I independently checked [#843](https://github.com/zekenaulty/Coppermine/pull/843) at `45d2a70eed1a6ff7afcf0af5cabfe2aaa7f225c7`. Its entire `coppermine/src/main` Git tree and the tested pin's both resolved to `87cdb7f62dee12ac47f6fd7d07a60a85e6d8c0fc`. I did not run a second game.

From the evidence directory run `sha256sum -c --quiet SHA256SUMS` and `python3 verify.py.txt`. The verifier reads only these files. It checks the timestamps and seals, literal inputs against actual bridge events, the receipt order, the later investigation and the state changes. Readability and interpretation require examining the images and original accounts. The other code attachments document this disposable session and depend on its temporary directories. No client, mod binary, save or credentials are included.
