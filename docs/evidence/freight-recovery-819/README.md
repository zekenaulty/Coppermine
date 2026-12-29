# Two successful withdrawals can leave one correct balance

[K2 #819](https://github.com/zekenaulty/Coppermine/issues/819) · [base 2ba1df09](https://github.com/zekenaulty/Coppermine/commit/2ba1df09112f5c9a61ac6e2975e1defc776345f7) · [K1 permutations](../freight-replay-812/README.md#why-a-physical-bridge-stays-closed) · [published interface](https://github.com/zekenaulty/Coppermine/blob/ada95b1fd8852fe69445fb148255f8b31e9cd4a2/scripts/k2/README.md)

Count the promises made to competing callers as well as the stock left on disk. Recheck permission, lot, revision and the retained command under the same exclusion that protects publication. Apply that rule to recovery too. A queued repair can become stale while another caller finishes the job.

## Independent replay

From the repository root on Linux, run with Python 3.11 or newer and SQLite with JSON support.

```sh
python3 -I -B -m unittest discover -s docs/evidence/freight-recovery-819 -v
```

These focused checks run locally because the lead owns integration and registration. They use private temporary files. The [expectations](cases.py) contain no service logic. The [file controls](test_cuts.py) use fixed observations on purpose. Only the [rollback control](test_rollback.py) opens an actual K1 fixture book. The optional K2 probe below uses the lead’s implementation. None of these checks establishes live freight behavior or power-loss durability.

| Check | Observation |
| --- | --- |
| [K1 matrix](test_cases.py) | Four coherent combinations and twelve disagreements. Two disagreements still sum to 64. |
| Six transitions, sixteen choices each | With separately versioned files at every step, twelve complete images and 84 mixtures. Hold all mixtures. |
| Interrupted publication and second interruption during recovery | Twelve trials, 24 actual child exits. Both reads in every trial found an incomplete set. After publishing the remaining known file, all twelve matched the intended complete image. |
| Two different callers, same authorization | Serializing only writes allowed two promises of 16 on withdrawal or two of 12 on local spend. Serializing the check and write allowed one. Both controls finished with identical bytes. The promises are simulated. No physical items participate. |
| Obsolete repair | A late West write after a twelve-unit spend shows 16 locally and 16 historically received. The latest complete state allows four. The mismatched generation must block access. |
| K1 SQLite rollback | With 32 home and 16 reserved, the current file rejected the other order. An earlier complete copy accepted it. Each history passed its own audit with one distinct 16-unit receipt at tick 6,000, three stamps left and no booking. The two receipts disagree about who got the only load. |

The two balanced K1 failures are **64 / collected / 0** (the original lot is still at home) and **48 / no trip / 16** (unpaid stock is present at Westgate). Neither location can use the disputed lot. A clean return after recall also looks like the original home balance, but keeps the fare spent.

## Probe the actual K2 fixture

I ran the following on a disposable Linux export of [Foundry’s f22422ed](https://github.com/zekenaulty/Coppermine/tree/f22422ed856dd60193fc58d4bf139df3ef0ef526/scripts/k2) with this evidence directory. The first two commits here are already included there. Use the same commands in an integrated checkout. The Python module search path must include the repository root.

```sh
python3 -B -m unittest discover -s docs/evidence/freight-recovery-819 -p vault_probe.py -v
python3 -B -m unittest -v scripts.k2.matrix_test \
  scripts.k2.seal_test.Seals.test_one_winner_for_the_last_lot \
  scripts.k2.seal_test.Seals.test_process_exit_and_restart_during_repair
```

The [extra probe](vault_probe.py) holds a **pending** witness fixed and varies all three local files across six command boundaries. Both the pre-opened and the fresh client saw no spendable view for all 48 masks. Attempts to take, withdraw, spend or replay the command with either revision failed. The other party could not repair. All files stayed unchanged on refusal.

Interrupting the holder’s repair after its first write left **37** masks still sealed. For the other **11**, the missing reply followed the final witness publication. All 48 ultimately matched the clean command bytes. Two concurrent repairs after interrupted withdrawal and a second interruption gave one success. A later retry after spending 12 left four available. These extra cuts are exceptions at file boundaries, with fresh file reads.

I also reran the four lead checks above. On K2 files the committed-witness matrix had **26 ready and 86 sealed** across 112 cases because five transitions leave a participant unchanged. Some file combinations repeat. The process test used 116 actual child exits, including 50 during repair. These counts are separate from the independent controls above.

## Integration for Foundry

Load `cases.py` with `runpy.run_path` as in [K1](../../../scripts/k1/interruption_test.py). Capture the seven states keyed by `EXPECTED` from one lot, branching at `PAID` for recall. Use a 16-space berth, four stamps, the Ford at tick zero, receipt at 6,000 and a local spend of 12. Each capture maps `north`, `book`, `west` and `witness` to the corresponding whole file bytes.

- `mixed_saves(snapshots)` yields a label, substituted files and the permitted state before repair. For `None`, try both a fresh handle and a previously issued token. No spendable quote or mutation may escape. Compare the files before and after refusal. A protocol that leaves some files byte-identical across a transition can have fewer distinct mixtures.
- For a coherent state compare the individual fields in `EXPECTED`. The original 48 outside the test lot are excluded from `source_lot`. Confirmed account credit and collected stock are successive custodians. A receipt and a booking never add units. Preserve the original identities and fee. A returned lot is back at source, with three stamps remaining.
- For each edge, stop after accepting the command and publishing one local file. Try the book first and the active peer first. Reopen, attempt access, interrupt repair after another publication, reopen again and repeat. A trusted holder may finish the exact outstanding command once. Replaying the command or an old repair after another spend must have no new effect. Count replies as well as file contents.

The exit control publishes a fixed witness, one participant, then another in a fresh process. Each writer exits via `os._exit` after replacement. The reader reopens each file by name. The reference check compares complete bytes against independently fixed generations. It does not reconstruct missing commands, emulate disk writeback or prove that a physical endpoint can exclude other access. If all copies including the witness rewind together, the old image is indistinguishable locally from honest history. Before physical testing, establish both an independent acknowledgment and exclusion of competing access through restart and recovery.
