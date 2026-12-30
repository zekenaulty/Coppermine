**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

# Operator evidence for #784 · one returning builder

Keep this directory away from new players. [Assignment](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8220410780) · [Pickup](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8220465389) · 30 December 2026 UTC

**One direct AI player identified the saved requester before moving and anchored on the first use.** Both adults were in range. A legal placement alone could not distinguish them. The stronger evidence is the [zero-input prediction](01a.txt) paired with the player's [own account](01b.txt) and the route they took. This was a staged Survival observation. Human discovery remains open.

## What the player understood

The [initial view](initial.png) showed Accepted, “Place near Farmer (6 blocks from this board).” and the instruction to face into the plot and use the blueprint on the ground corner. These lines fit at 1280×720, GUI scale 2. The full title appeared in the detail pane despite the shortened list label.

Before control, the player recognized the plan in the offhand, predicted finding the Farmer about six blocks from the board and using the sheet on fresh ground nearby. They intended Escape and were unsure whether the blue outlines showed a preview or an existing placement. They had no prior exposure by self-report and recognized the Minecraft-style controls. They did not name the nearer resident or describe how issuing works.

| Direct input | Result and interpretation |
| --- | --- |
| [Escape](f001.png) | The moving preview covered the board. Both adults were visible. The HUD showed “Use to anchor”. |
| [Left 19 ticks](f002.png) | The player moved toward the straw hat on their left and brought that resident to the center of the view. They later identified the hat as their reason for believing this was the Farmer. |
| [Turn left 90°, down 20°](f003.png) | Eastward preview over grass, with a red outline near what the player called a sign. They chose to move past it. They did not click there. |
| [Forward and right 16 ticks](f004.png) | The visible outline at the aimed corner was clear of red. |
| [Use once](f005.png) | Chat said “Plan anchored.” and explained the Artisan and recovery. The HUD changed to “23 left”. The ghost path remained visible. Control ended here. |

The [unprompted interpretation of the cues in the account](01b.txt) separates readiness to start the next step from having materials and labor. The player had considered placing the floor personally before seeing the Artisan instruction. They remained unsure of the exact range, clearance beyond the frame and availability of paper and an idle Artisan. No placement rejection, coaching, construction, inspection or payment. The preview uncertainty resolved during play. No defect demonstrated by this run.

## What the server recorded

One [open offer](a.png), one ordinary [Accept](b.png) on Footpath lanterns. Both boards listed the same village at 31, 48. The operator used [readbacks](checks.jsonl) to compare the same unanchored BoardJob, copy, owner, contact and settlement before handoff. Adult IDs and positions agreed before and after. Distances below use the center of each block and the resident's position, as in [VillageBoard](https://github.com/zekenaulty/Coppermine/blob/89985ea5afbebb6aa75c770c75f2bd2cc701a1d4/coppermine/src/main/java/dev/zythis/coppermine/VillageBoard.java#L97-L110).

| Adult | Position | Accept board (37, −60, 40) | Return board (30, −60, 40) | First ground used (40, −61, 40) |
| --- | --- | ---: | ---: | ---: |
| Saved Farmer, left on exit | 35.5, −60, 43.5 | 3.640 | 5.852 | 5.852 |
| Potential Mason issuer, right | 27.5, −60, 42.5 | 10.210 | 3.640 | 13.162 |

The Mason was closer at the return board. Potential issuer follows the nearest eligible adult logic and measured identities. No replacement was requested. The first and only use targeted the **top face of grass (40, −61, 40)** from (38.726, −60, 40.164), yaw −90°, pitch 39.5°. The server stored **WALK, east, anchor (40, −60, 40)**. Packed position 10995116445636 decodes to the block above that grass. The block check found air above unchanged grass. The HUD reports ground height.

One physical sheet before, zero after. The single ActiveProject retained the original requester, board, copy and one OriginalSheet with matching owner for recovery. The pending job cleared. The belt was unchanged. See [inputs with targets](input.jsonl), [chat](messages.jsonl) and [server reads](checks.jsonl). These records cover the player and project only.

## Staging and separation

* Informed operator in one disposable McBotty world, Superflat seed 85513. Synthetic bell, two boards, fixed unlabelled adult villagers, grass, peaceful daylight, no mob spawning. Switched to Survival before accepting. Positioned the character at the second board. This isolates interpreting the notice from travel and rediscovering a village.
* A main-hand sheet intercepts block use. During private setup I dropped and picked up the same sheet while opening the second board. The [menu view](check.png) still showed an empty slot. I closed it, verified the restored identical copy and pending job, used the normal swap key and opened the board with the sheet [visible in the offhand](held.png). I cleared diagnostic chat before opening. No second acceptance, replacement, anchor or player exposure during setup. The final bridge snapshot includes the separate offhand field, which the earlier inventory-only snapshots omit.
* One fresh AI session with no inherited conversation. Only [neutral messages](instructions.txt), its own live frames, literal input requests and its two records. No issue, source, private readback, other trial, hints, scripted route or operator actions during control. The agent followed a restricted tool protocol in the shared host environment. This was context and interface isolation, without a separate OS account. The client used process-local virtual input. The player chose every input. The pad returned each actual screen after a short settling interval. No human or proxy play.
* The locked pad rejected two operator screen probes, one before and one after restarting the listener to log offhand state. The [first seal](seals.tsv) at 12:21:27.363 UTC preceded [enablement](windows.jsonl) at 12:21:27.379 and the [first request](raw.jsonl) at 12:21:39.820. Automatic lock followed the first anchor at 12:22:15.508. The account was sealed at 12:22:36.192, before private post-play queries. The digests are local integrity records, without third-party timestamping.

## Pin and audit

[PR #855](https://github.com/zekenaulty/Coppermine/pull/855) head `89985ea5afbebb6aa75c770c75f2bd2cc701a1d4`, tree `41e04900fa249457d00bc0076d0647367bdc9baa`, sole parent `1feb4e3cb95a413e051424214e21f77056b2f8c7`. [Pre-exposure recheck](pin.txt) found the unchanged head landed at `e8a7c37fdf31caa650326941bc4892ab93953faa` with identical tree and parent. Stayed on the requested head.

[Offline build and package](build.txt) with Java 21 and McBotty pinned to that head. Coppermine 0.41.0 JAR SHA-256 `d9cbf53e502520610f943b43afeb745b30b853a8cd29765bd841561eef1fcb5d` matched the build output, runtime copy and open game file descriptor. This differs from [Dispatch’s build](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8220161574) (`75d32b1f613aae4269d5a02947a7e3ee8d556ec550bb2c35bd8600263ad3f366`). Cause undetermined. The [compiled methods](bytecode.txt), live listing and exact source tree verify the tested change. Binary reproducibility is unresolved.

Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, MineClient Bridge 1.1.8+drag1 SHA-256 `fe8f3b3a0a7a829c2b8c157d8f44b192c27be51660317b68f19770364e34aa6a`. [Lifecycle](lifecycle.txt) records disabled sound, two timeouts during world creation before staging and a bridge release warning after save. Close acknowledged release with zero raw keys held and the process exited successfully.

Run locally from this directory with Python 3.11 or later.

```sh
sha256sum -c --quiet SHA256SUMS
python3 -B verify.py.txt
```

[Timeline](timeline.tsv) gives requested durations. [Bridge events](events.jsonl) retain actual tick boundaries, which include dispatch overhead. [Bounds](bounds.jsonl) separate operator staging from play. The archived Python text records the operator procedure and input adapter. The offline check reads the records only. No client, saved world, authentication files or executable test changes are included.
