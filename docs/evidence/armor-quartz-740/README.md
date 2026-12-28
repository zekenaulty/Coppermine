# Quartz payment six at the Equipment bench

[Dispatch scope](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8149012176) · [Prior order comparison](../armor-order-740) · [#764 candidate](https://github.com/zekenaulty/Coppermine/commit/a607e38341687f962033e92a75f461be3734326a)

**Both ordinary and Shift clicks preserved the refused input and later bought exactly one useful step.** Each paid four loose quartz in equivalent value. No extra purchase, item loss or unpaid change was observed through return, stale replay and shutdown.

## What changed on the same gear

* **Before reload** · [Six click attempts](receipts/live/0.inputs), [menu and custody](receipts/live/0.rows), [stopped inventory](receipts/live/0.json). At the sixth reverse sweep the material contribution to enchantability would round 77 → 77. The 102-credit piece kept enchantability 89 and capacity 2,311. Neither mode offered a result or a charge. Each click was on the empty result square. The [client gate](https://github.com/zekenaulty/Coppermine/blob/a607e38341687f962033e92a75f461be3734326a/coppermine/src/main/java/dev/zythis/coppermine/client/ToolmakingClient.java#L204-L211) prevents confirmation of an empty preview. No claim that a rejection packet was sent.
* **Between cases** · The test stopped and reopened the same world and matched every piece before further setup. It applied exactly the [13 intervening singles](../armor-order-740/receipts/turns.rows#L616-L628) by plan to the six saved pieces. These setup plans represent 67 additional loose items per piece. They were supplied by the fixture. Each piece reached 115 credits, enchantability 93 and capacity 2,409 with five quartz payments intact.
* **After reload** · [Six paid clicks](receipts/live/1.inputs), [menu and custody](receipts/live/1.rows), [stopped inventory](receipts/live/1.json). The same four-quartz step now moved the contribution from rounded 81 to 82. All six reached 116 credits and enchantability 94. Capacity stayed 2,409. The exact original item IDs, Protection 2304, netherite core, other 13 paid histories and credit intervals matched. Quartz alone advanced from position five to six. Each ordinary click put one piece on the cursor. Each Shift click put one in the bag with the cursor empty.

| Payment offered per click | Charged | Still in input | Change received | Nugget change |
|---|---:|---:|---:|---:|
| 8 loose quartz | 4 | 4 loose | 0 | 0 |
| 2 ordinary quartz blocks | 1 block worth 4 | 1 block | 0 | 0 |
| 2 tier-one compressed quartz | 1 compressed worth 9 | 1 compressed | 5 loose | 0 |

Each row ran once in each mode after the six refusals. Starting stock was 16 loose, four blocks and four compressed (68 loose equivalents). The final save held 18 loose, two blocks and two compressed (44). All five replacement netherite ingots were retained. Six payments account for the 24-unit difference. The [material resolver](https://github.com/zekenaulty/Coppermine/blob/a607e38341687f962033e92a75f461be3734326a/coppermine/src/main/java/dev/zythis/coppermine/Metalwork.java#L24-L61) and [registered family](https://github.com/zekenaulty/Coppermine/blob/a607e38341687f962033e92a75f461be3734326a/coppermine/content/compression.json#L70) distinguish compressed quartz from quartz blocks.

## Stale click and control limits

The observer captured the menu ID, quote revision and versioned action before each click. After each payment, it returned the exact output from cursor or bag to the input in that same open menu. Enough quartz remained to fund payment seven. With no further gain both previews refused it. The observer encoded and decoded the spent action using the native button packet codec and submitted it to the server listener. It then returned the remaining quartz to inventory and put five netherite ingots in the material slot. [The next valid purchase](../armor-order-740/receipts/turns.rows#L630) had a fresh, payable quote with both cursors empty. Replaying the old action again consumed neither that quote nor its material. This tests the server handler directly, without claiming a duplicate transport packet or measuring network latency.

The [temporary observer](Quartz740.java) provided a reachable physical Project Table with the Toolmaking Module, opened its menu and staged inputs. The [McBotty driver](trial.py) sent the real mouse and Shift actions on the placed result slot. Setup, returning the result for the next probe, changing the tender and server replay were controlled actions. One non-op Survival actor, one personal team and no belt, arena, effects or purchased stock. Inventory checks cover both inputs, cursors, bag, equipment, offhand, pending recovery and nearby item entities. Quote mirrors have no physical custody. This is a six-piece placed-workpiece check on one purchase, without claims about other denominations, equipped work, a full bag or rollback after a crash.

## Verify or repeat

Run from this directory. Python 3.11+ and the adjacent original order receipts suffice for offline verification.

```sh
sha256sum -c SHA256SUMS
python3 -B verify.py
python3 -B -m unittest test_verify
```

The verifier derives expected payment positions from the original order and matches both stopped inventories. In each server stream, a custody row gives label, zero-based case, piece location, material still in the input, total loose, blocks, compressed, netherite, number settled, focused piece credits, quartz payments, enchantability and capacity. A quote row gives case, menu, revision, button, Shift flag, item, status, two costs, two loose change amounts, selected nugget change and output enchantability. A tokens row gives case, menu, original, refused and replacement revisions, stale and live buttons. Client rows give case, gesture, logical slot center, item, count and before/after preview.

For live verification use **only an authorized disposable export**. Follow the [wear check's private environment setup](../armor-wear-740/method.md) on `a607e38341687f962033e92a75f461be3734326a`, substituting only this overlay `Quartz740.java` for `Wear740.java`. Keep the named QA actor, isolated display, Java 21, bridge, mod lock, flat preset, seed 740801, Normal difficulty check, disabled kit configuration and unused loopback ports. Name the two profiles `quartz` instead of `wear`. After preparing both profiles, skip the wear-specific input generator and use these inputs from the evidence checkout. Set `Q` to this directory's absolute path.

```sh
d=runs/qa-server-quartz/quartz740
mkdir "$d"
cp "$Q/../armor-order-740/receipts/turns.rows" "$Q/../armor-order-740/receipts/materials.txt" "$d/"
echo candidate > "$d/build"
```

Use the newly computed digest for both launches. Keep one client open for phases 0 and 1 only. Launch the server separately before each `python3 -B "$Q/trial.py" "$phase"`. Require success and a stopped server before proceeding. A marker guards against repeating a phase. Preserve the state and inspect any interruption before continuing. Finish with `python3 -B "$Q/trial.py" 1 quit`. Only the two numbered rows files from the fixture directory and the two numbered inputs and JSON files from `observations` belong in the comparison. Validate the outputs before disposing of the private profiles. Never ship the overlay.

The build took 36 seconds. Instrumented JAR SHA-256 `366b6cc02a638a1e5084787dc235ba9d0af66374d9ae544633c09cb6f4858f6c`. The two launch-to-stopped intervals took 194 and 103 seconds, including a preflight correction for a trailing newline in the candidate marker before fixture access. The stopped server profile measured 25,568 then 25,764 KiB. Both server launches and the client exited successfully. The three listeners and isolated display were gone before disposal.
