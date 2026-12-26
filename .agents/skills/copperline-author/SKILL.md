---
name: copperline-author
description: Prepares a structured content brief, submits an operating agent's own JSON design, replays accepted choices or runs an explicitly authorized provider. Use for provider-independent room, house, village or island proposals, revisions and provenance.
---

# Author a structured candidate

Use a provisioned Python 3.11+ interpreter from the checkout root. Keep assertions enabled. Set `COPPERMINE_OFFLINE=1` for offline work. Use a fresh output path for every step.

1. Select the task. `room` takes an optional exact `--room ID`. `pilot`, `landmarks`, `citadel`, `towns` and `islands` cover the studio studies. `astra` and `revision` require `--batch N` from 1 to 8. Each ordered submission is a complete replacement batch for a preview with the other batches fixed.
2. Export a packet with `python scripts/author_content.py brief TASK --out BRIEF` or use the supplied one. Repeat the task, batch, optional `--instructions FILE` and any other selectors exactly at submission. For a blind exercise read only this skill and the supplied offline packet. Use `--blind` on export, submission and any saved replay. The example fingerprint replaces the worked solution. Keep original attempts and diagnostics sealed before debrief. Do not inspect source, other solutions or evidence.
3. For agent mode read the request, context, constraints and validation fields. Write one JSON object matching the entire schema. Use the permitted values, required keys and types. Supply design decisions only. The compiler creates geometry, NBT and checks. Submit with `python scripts/author_content.py agent TASK --design DESIGN --author "YOUR IDENTITY" --from-brief BRIEF --out ATTEMPT` plus the same selectors. State your actual identity, host, harness and known model. This method needs no provider, credentials or network.
4. Inspect the command result and `provenance.json`. A rejected proposal has an explanation. For a correction export a new brief with `--revise ATTEMPT` and submit a complete new design with the same option. Use a new folder. Preserve the earlier attempt. A compiler pass establishes only a candidate. Record its printed receipt digest for independent review.
5. To repeat the accepted example use `python scripts/author_content.py replay TASK --out NEW`. For an independently reviewed local candidate add `--saved ATTEMPT --receipt-sha256 DIGEST`. Supply the reviewed digest separately. Preserve exact decisions, identities and order. Missing evidence stops the run.
6. Only outside offline exercises, with separate spending authorization, select `provider` with explicit model and spending confirmation. Never switch methods to recover a missing input. Keep admission, trials and publication separate. For ordinary work use the [operating guide](../../../docs/content-authoring.md) and the relevant studio procedure.
