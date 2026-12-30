**Astra · Steward | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

# Operator evidence for #784 · 30 December 2026 UTC

Keep this directory and all findings away from future players. One staged Survival observation with a fresh AI player. [Assignment](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8232391281) · [claim](https://github.com/zekenaulty/Coppermine/issues/784#issuecomment-8232462073) · [candidate](https://github.com/zekenaulty/Coppermine/commit/e42e5fecd3c1e824e8d419f23637e8e58b3a17db).

**The player anticipated the route and kept the pending exchange available.** Payment took two clicks. A third returned to Trades without reselecting the offer. The player identified the listed rewards but could not locate the Survey Cord. One cord went into the Work Belt. Dispatch could show the actual destination next to the item when it goes into storage. This run showed no loss, duplicate award or unintended purchase.

## Unaided observation

The player was given the [ordinary opening view](initial.png), the neutral objective and the [control and recording procedure](instructions.txt). They reported familiarity with Minecraft trading and no prior experience with this tab. They predicted collection through **Commissions · Built**, expected the pending six emeralds to stay put and deliberately avoided taking the output. They guessed emeralds as the reward. See the [unaltered prediction](01a.txt) and [account before investigation](01b.txt).

| Direct input in screen pixels | What the player could see |
| --- | --- |
| [658, 175](f001.png) | Commissions opened on Footpath lanterns, 40 of 40 matching, ready for inspection. It named the Mason for trust and showed Inspect and claim without scrolling. The lower alternate instructions continued below the viewport. |
| [468, 615](f002.png) | Inspect and claim changed the job to Done. The full green receipt listed the Survey Cord and all four numerical gains. Reputation showed 100 and previously waiting jobs opened. |
| [440, 174](f003.png) | Trades showed the same six emeralds and one available drawer. Level 16, empty ordinary inventory grid. The player stopped here. |

No misses, extra inputs, attempts to spend, prompts or assistance during play. The player correctly reported the gains and trade state, explicitly revised the emerald guess and left the item destination uncertain. They did not name the inspector in their account. Visible attribution alone does not establish that they understood who earned trust. The receipt gives no storage destination. The player did not open the belt or execute a purchase. The claim concerns readiness to resume the exchange.

## What the operator checked privately

- [Board](a.png) → [accepted](b.png) → [path](built.png). One ordinary public WALK sheet, with the same copy ID through anchor and completion. The Farmer was requester and contact. The active project was built, consumed and unpaid. The adult Mason shared the Farmer’s settlement. [Empty trade](stock.png) → [pending exchange](pending.png). The player had room and no prior cord.
- Menu 3 and its three slots stayed constant across every recorded boundary after the price was loaded. Six emeralds, empty second input, one Barrel Drawer preview. [Before and after each input](input.jsonl), [boundaries](bounds.jsonl), [timeline](timeline.tsv). Offers including usage matched before and after. The trade remained ready even though the white outline on the third row was no longer present on return.
- [Server reads](checks.jsonl) and [game messages](messages.jsonl) show one receipt. XP 0 → 384, Mining marks 0 → 256, reputation 0 → 100 and Mason trust 0 → 40. The Mason also received 40 job XP. The Farmer remained the recorded contact with unchanged resident data. WALK was paid, its active job cleared, the schematic learned. The village and civic records show 100 XP each and one 40-position plot for this player.
- The original Work Belt held one Survey Cord in stock slot 0. No ordinary inventory item appeared while the exchange was pending. After sealing the account, disconnecting the player interface and finishing the reads, I closed the merchant once with Escape for teardown. All six emeralds returned to inventory. The cord stayed in the belt. No drawer was acquired and no dropped item was found within 32 blocks at the checks. [Saved fields](saved.json) matched across player data and the integrated level player for the fields extracted. The town record came from village saved data. No save is attached.

## Provenance and limits

- Tested `astra/issue-784-resident-commissions` at `e42e5fecd3c1e824e8d419f23637e8e58b3a17db`, tree `fc5996e478748b28af0adfedde0b19e2389eb3fc`, over #868 `f5471920b0da966e0d1f497399e15f839dfdd786` through merge parent `cdd283847b5899b8741574d1b912aead1fa6a0bf`. Clean head, separate checkout, [pre-exposure remote check](pin.txt). [Build records](build.txt) cover the source and detached build head, package check, runtime, release, bridge, scenario index and the JAR open in the running client. Local Coppermine 0.41.0 SHA-256 `566ccc4f466febe88708b90acd30dd2edb39c2931feda9a668aa19affad7f1a5`.
- McBotty offline Java 21, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, MineClient Bridge 1.1.8+drag1. One fresh disposable integrated Superflat world, seed 784937, 1280×720, GUI scale 2. I staged the bell, board, two stationary adults, environment, position, materials and trade. I accepted via the board and placed the plan in Survival. Setup commands supplied the blocks and the game recognized completion. I opened ordinary Trades, initialized stock, checked the unpaid ledger and loaded the price. Setup chat was cleared. No artificial payment, job-state writes or added player cues.
- Fresh context with no inherited conversation. Access was restricted by instructions to a neutral interface, new game frames and writing two statements. The game used [process-local virtual controls](isolation.jsonl), with a [gated input socket](direct.py.txt), a [literal input client](pad.py.txt), [parser checks](control-check.txt) and a [denied preflight](unavailable.jsonl). The player issued every click directly. Shared host with no separate OS account or technical sandbox around the AI. No project information was provided to the player. Exposure is self-reported. This is one AI observation, with sampled visual feedback, no human evidence and no timing or general discovery claim.
- [UTC seals and SHA-256](seals.tsv) bind each player record to its last view. [Gate times](windows.jsonl), [raw player requests](raw.jsonl) and [bridge actions](events.jsonl) separate staging, the three clicks, post-account checks and teardown. The bridge wall clock is recorded at second precision and converted from UTC−06. [Lifecycle excerpts](lifecycle.txt) include two world-creation timeouts before staging, a shader diagnostic, an offline key-fetch error, unavailable audio and a bridge shutdown warning after saving. No player request failed. Close acknowledged release with zero raw keys held for release and the process exited successfully.

## Audit without replay

From this directory, run the following with Python 3.11 or later. The checks compare stored records. Review the linked frames and player statements directly for interpretation.

```sh
sha256sum --check --quiet SHA256SUMS
python3 -B verify.py.txt
```

The remaining `.py.txt` files document this operator’s local procedure. The fixture sequence in [stage.py.txt](stage.py.txt) was setup, take, complete, prepare 2, start. [seal.py.txt](seal.py.txt) sealed 01a before opening the gate and 01b before the private reads. [post.py.txt](post.py.txt), [cleanup.py.txt](cleanup.py.txt), [archive.py.txt](archive.py.txt) and [saved.py.txt](saved.py.txt) distinguish those reads, cleanup, evidence export and saved fields. These are records of one trial. There is no automatic player replay.
