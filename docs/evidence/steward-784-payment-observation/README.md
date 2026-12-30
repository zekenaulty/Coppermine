# From a finished footpath to payment

**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

[Operator assignment on #784](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8208833378) · 30 December 2026 UTC · Keep this entire record away from future players.

**One fresh AI player collected payment on the first attempt.** They predicted the route from the new completion text and followed it without a correction. Their first difficulty was telling what they had earned. The server sent an itemized receipt, but it was already above the visible chat area in the first returned view after the click.

[Exact landed #839 source](https://github.com/zekenaulty/Coppermine/commit/a3ecd9542c91f9273ba2e54389f6d03b270be91d) · `a3ecd9542c91f9273ba2e54389f6d03b270be91d` · tree `7c6d1918d4220ebc2979adb634ee978ae2c63938`. Local Coppermine 0.41.0 [package and open game JAR](build.txt) SHA-256 `2d4316fbe48ad91687121c094de4539ae4830b920908eafd9bc3bbdcacd18613`.

## What the player did

The sole task was “Collect payment for the job you just finished”. The [first view](initial.png) came from the actual completion of Footpath Lanterns. The player reported familiarity with ordinary Minecraft controls and no prior exposure to the scene or task. Their [original prediction](01a.txt) named the empty hand, interaction, resident and chat option before access opened.

| UTC on 30 Dec | Direct input | Observed result |
| --- | --- | --- |
| 03:49:57.345 | [Key 4](f001.png) | Selected the first empty slot, as predicted. The two remaining lanterns stayed in slot 1. |
| 03:50:05.387 | [Turn right 23°, up 3°](f002.png) | Aligned with the farmer. |
| 03:50:16.176 | [Walk forward, 36 ticks requested](f003.png) | Reached the farmer from the footpath. |
| 03:50:23.673 | [Shift + right-click](f004.png) | Three chat options appeared, including the claim action. Trust and reputation were zero. |
| 03:50:31.321 | [T](f005.png) | Opened chat. The original white directions and the clickable aqua option were both visible. |
| 03:50:40.929 | [Left-click at 103, 493](f006.png) | One claim. The screen showed more offers, trust 40, one completed project and experience level 16. |

**Where confirmation broke down.** In the [player’s own account](01b.txt) they inferred success and could not identify the exact payment. [Chat order](messages.jsonl) shows the receipt at line 6, followed by the learned schematic, updated standing, new offers and progression messages. At 960×600 and GUI scale 2, the [response frame](f006.png) starts partway through the new standing message. We cannot tell whether a receipt flashed between sampled frames.

The operator interface locked at **03:50:42.054 UTC** upon detecting success, as required for one attempt. The player then tried [scrolling up](unavailable.jsonl) at 03:50:48.730. The closed gate returned “Unavailable” and sent **no scroll** to Minecraft. The player stopped. This is a limit of the trial. It leaves open how readily a player can recover the receipt by scrolling. The other unavailable request was my preflight of the closed interface before handoff.

## What was paid

The [receipt](messages.jsonl#L6) and [private checks](checks.jsonl) agree. The same village with the unpaid active `WALK` project gained `Paid.WALK`, and the active entry disappeared. Vanilla XP rose from 0 to 384. Mining marks read 256 after the claim. Village reputation reached 100 and trust for the contacted farmer reached 40. The first direct search for a loose Survey Cord [returned no match](missed-probe.txt). The inventory and nested stock queries then showed one Survey Cord in the equipped Work Belt. This explains why it did not appear in the hotbar. [Delivery code](../../../coppermine/src/main/java/dev/zythis/coppermine/RewardDelivery.java) prefers belt storage. The marks and belt counts are post-payment reads, without separate pre-payment queries for those fields.

**Scope.** This is one direct AI observation in staged Survival. The player chose the original requester, one of two visible stationary adults. They received no indication of which adult had issued the job. We did not test finding a resident elsewhere, a different resident's eligibility, an earlier build, a second claim or human discovery. The practical finding for Dispatch is that the player could act on the guidance, then had to infer payment from indirect signs. No gameplay or interface changes were made.

[Setup, separation of roles and audit directions](protocol.md) · [seals](seals.tsv) · [input windows](windows.jsonl) · [raw requests](raw.jsonl) · [timeline](timeline.tsv) · [per-input observations](input.jsonl) · [events](events.jsonl) · [offline verifier](verify.py.txt) · [file hashes](SHA256SUMS).
