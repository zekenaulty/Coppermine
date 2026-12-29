# A fresh click for a changed drawer group · #775

Delta and Echo used separate Survival clients on a disposable loopback server with a placed Project Table. The same slot held two groups of sand, one after the other. The original error balanced the inventory by quantity while giving Delta a stack excluded by the search.

| Build | Game commit | McBotty jar SHA-256 |
| --- | --- | --- |
| Before, with the separate #773 JEI change | `a90b4bc62d784f5bd3fde55ebfe10f63749f20d9` | `77224c769680330c1df5e61048d8b1098a167a7d13fbdf5375f63fe16767c578` |
| After, isolated #775 branch | `20e24c781145290b87159dcb28c9deb4ad71bfc7` | `6e16a7a859d367897563dc088fb2ea2ebb88598883b6e86fd21185a7576af4f9` |

Both topics started this comparison from main `81c166bc`. Before any production edits a separate packet check at `925ce05f` also predicted six Red28 but collected four Blue29. The two client captures here exercise each topic separately. The combined revision needs its own GameTests.

## Reproduction

Use the [#484 layout](https://github.com/zekenaulty/Coppermine/tree/ca812a47e4e85179b07495846cd90f51d6ee897b/docs/evidence/workshop-continuity-484/replacement), [#775 group definitions](https://github.com/zekenaulty/Coppermine/tree/bae72ff2128d153ad82f1c30c78a90117de7bdda/docs/evidence/filtered-pickup-775) and the [#587 one-way hold](https://github.com/zekenaulty/Coppermine/blob/263fc77f3da723d9f378f3414e1f237d44057947/docs/evidence/jei-stale-587/relay.py). Use a fresh flat seed 232 server per build, both clients at GUI scale 2, 960 × 720. The players face the table at (6, −60, 3) from opposite sides. No observer mod.

1. Install a second drawer page. Put three gold in group 0, Red1 through Red27 in groups 1 through 27 and six Red28 with custom Case 1 in group 53. Keep one gold in Delta's hotbar slot 3. Echo opens page two. Delta types `red` in Find and presses Enter. The first visible result on page two is menu slot 108.
2. Hold updates to Delta only. Echo swaps four Blue29 Case 3 into 108 and retains the six. Check server stock and [Delta's visible six](after/delta775/outside-exchanged.png). Delta left-clicks. On the repaired branch also click Delta’s occupied gold slot while updates are still held. Restore delivery.
3. Compare both players, cursors, drawer and nearby drops. After refusal search for `blue` and click once more. Stow the two cursors in the second hotbar slots, close, disconnect both, rejoin and reopen. Quit, verify saves and lock release, then read the stopped world. The fixture reseeds only between completed, banked cases.

| Case | What happened |
| --- | --- |
| Before, 2.351 s | [First click](before/outside-first.png) at tick 2192 paid four Blue29. Echo held six Red28. |
| No intervention | Delta received the selected six. |
| Count only, 1.744 s | Echo took half. Delta received the other three. |
| Same name and size, 1.566 s | Case 4 replaced Case 1. First click left Case 4 in place. A new click took it. |
| Outside Find, 2.790 s | Click at 3415, queued bag click by 3436. [Delta's cursor stayed empty, gold stayed in place and 27 red results remained](after/delta775/outside-first.png). [Echo kept six](after/echo775/outside-first.png). Only the [new blue search](after/delta775/outside-updated.png) and [deliberate click](after/delta775/outside-retry.png) took four. |

Run `python3 -B docs/evidence/filtered-selection-775/verify.py`. It compares identity, components, quantities, delivery order, 7 before and 25 after paired readings and both stopped saves. The final scenario has 37 sand and four gold. Slot 94 mirrors the worn Belt. The verifier checks that identity once per player and excludes it from loose stock. The server also checked for drops within 16 blocks at every reading. No claim about typical latency or frequency.
