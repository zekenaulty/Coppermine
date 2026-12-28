# When a refused material becomes useful again

[Dispatch question](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8148102970) · [#740](https://github.com/zekenaulty/Coppermine/issues/740) · [#764 candidate](https://github.com/zekenaulty/Coppermine/commit/a607e38341687f962033e92a75f461be3734326a)

**Retry a refused material after another payment changes the piece.** In the recorded order, 14 previously refused next payments became useful later. The reverse also had 14. Once a whole pass of all 14 materials bought nothing, two further passes in opposite orders after serialization found no additional purchase. This holds for these fixed inputs. A later rank, gear or configuration change warrants another check.

For example, [the sixth quartz payment](receipts/turns.rows#L615-L629) on the reverse route cost nothing on sweep 6. Adding it would have moved the enchantability bonus from 77.11745024 to 77.44513024, both rounding to 77. Other payments moved the starting point to 81.366280192. On sweep 7 that same step reached 81.693960192 and bought one whole enchantability point for four quartz. Refusal consumed no position. [All renewed offers](renewed.csv) report one-based payment positions.

## Order, cost and effect

All pieces are rank-12 Clockwork chestplates with no damage, fittings or enchantments. The figures below include prior payments. Cost is equivalent loose material count at default prices, excluding crafting. Different materials have different acquisition costs. The counts alone cannot identify the cheapest route in play.

| Starting history, sweep order | Turn | Paid / stat credits | Additional loose | Total loose | Capacity | Enchantability | Renewed |
|---|---|---:|---:|---:|---:|---:|---:|
| Mixed 32, forward | Single | 227 / 227 | 1,173 | 1,233 | 2,774 | 105 | 14 |
| Mixed 32, reverse | Single | 231 / 231 | 1,192 | 1,252 | 2,775 | 106 | 14 |
| Mixed 32, forward | Shift | 217 / 217 | 1,098 | 1,158 | 2,771 | 103 | 1 |
| Mixed 32, reverse | Shift | 215 / 215 | 1,080 | 1,140 | 2,770 | 102 | 1 |
| Diamond prepaid, forward | Single | 234 / 231 | 1,185 | 1,294 | 2,581 | 106 | 16 |
| Diamond prepaid, forward | Shift | 215 / 212 | 1,039 | 1,148 | 2,575 | 102 | 1 |
| Iron and diamond prepaid, forward | Single | 239 / 235 | 1,233 | 1,345 | 2,568 | 106 | 18 |
| Iron and diamond prepaid, forward | Shift | 214 / 210 | 1,024 | 1,136 | 2,559 | 102 | 1 |

* **Reversing the ordinary order** bought one extra capacity and one extra enchantability point for 19 extra loose items. All routes ended with capped bonuses of 2 armor and 2 toughness, giving 7 applied armor and 2 toughness from the chestplate alone. For the first two rows raw metal armor/toughness were 3.713357/2.727864 and 3.712725/2.729709 approximately. Those small raw differences disappear at the caps. The rounded integer improvements remain. [Full precision and totals](totals.csv) include two additional controls reversing the Mixed 32 prefix itself. They reach the same endpoints as the corresponding reverse sweeps.
* **Shift matched consecutive ordinary purchases** from the same starting stack and 64 loose items on all 2,432 offers. This includes 1,131 multi-step quotes and 1,112 free refusals. Taking a whole Shift batch before rotating to the next material changes the interleaving. In the forward case this spent 75 fewer loose items and ended three capacity and two enchantability points lower. No extra fee or different benefit rule was observed.
* **Every new step in these paths improved a rounded integer stat.** The replay checked 2,096 purchases along the paths and modeled all 9,334 ordinary steps behind their batch quotes, including copies of the same prefix. No charge relied on numerical noise, an increase lost to the caps or core progress alone. Other cases can legitimately depend on fractional armor or core eligibility. See [two metals](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8144108165) and [the earlier armor threshold](../armor-threshold-740).
* **Old core payments stayed separate.** The [prepaid](../armor-history-740/receipts/items/prepaid.snbt) and [both](../armor-history-740/receipts/items/both.snbt) saves start at 35/32 and 36/32. Injected practice advances rank through 2, 4 and 12. The first promotes copper to diamond at rank 4. The second promotes through iron at rank 2 then diamond at rank 4. Neither promotion charges or retroactively grants stat credits. The [next diamond](receipts/turns.rows#L1518) still costs three at position four. The [next iron after prepayment](receipts/turns.rows#L1982) costs three at position five. At the end the 3- or 4-position gap remains. Compare [per-metal history](history.csv) and [exact saved components](receipts/states.tsv).

## What ran

Two independent clean exports of `a607e38341687f962033e92a75f461be3734326a` used the same unshipped [GameTest overlay](Order740.java), cached dependencies, Java 21 and default material map. Each ran exactly one required test, passing in 79 and 83 seconds including Gradle startup, compilation and shutdown. Exports measured 283,088 and 282,876 KiB. All three receipt files were byte-identical between runs. No live clients or played saves. This measures actual server plan and Shift quote logic, including exact returned components and uniform loose tender. It does not exercise input gestures, delivery, compressed denominations or a physical station. [Earlier settlement checks](../armor-quote-740) cover a different boundary.

The [Mixed 32 prefix](../armor-candidate-740/route.py) costs 60 in the recorded order. Sweeps start from the same paid ledger for forward and reverse. The two full-reverse controls also reverse the prefix. A single turn advances only the first accepted payment. A Shift turn advances the whole quote. Each turn first quotes from 64, independently buys singles from that exact stock until the next refusal or lack of funds, compares the full stack and price, and checks inputs for mutation. Each sweep reloads the item through the game codec. The only historical input changes are controlled experience grants before the first sweep. Historical spend is reconstructed from the paid positions.

[Offline replay](replay.py) checks the raw material sums, promotion, per-payment prices, credit intervals, effective caps and each turn. It uses exact integer arithmetic for the 4/5 falloff check of the two rounded outputs and reconstructs the game's single-precision coefficients for armor and toughness. The first four raw totals in [totals.csv](totals.csv) are metal contributions before rank, core and caps. The base is 320 durability plus 144 from rank, 12 enchantability, 5 armor plus 0.6 from rank and 1.2 toughness from the final netherite core. Per-material spend for n paid positions is n + floor(n² / 4).

The [turn log](receipts/turns.rows) fields are path, sweep (0 prefix, positive main, negative terminal checks), zero-based [material index](receipts/materials.txt), prior payments, quoted Shift steps, quoted Shift cost, cost taken, resulting stat steps, maximum damage, enchantability, raw metal armor and toughness, capped armor and toughness bonuses, and core tier. In the history table `old_credits` and `historic_paid` describe frozen pre-migration counts. New intervals are zero-based, end-exclusive. `steps` includes Mixed 32 preparation where applicable. `shadow_steps` counts the ordinary steps on copies used for Shift parity. Counts describe one run.

## Repeat

Use Python 3.11+ in the evidence checkout with the pinned candidate Git object or matching local material map.

```sh
cd docs/evidence/armor-order-740
sha256sum -c SHA256SUMS
python3 -B replay.py
python3 -B -m unittest test_replay
```

For a fresh, authorized offline GameTest, start at a repository root with the pinned revision, locked dependencies and mod cache available. Use a new empty export per run. Set `proof` to this evidence directory's absolute path.

```sh
set -eu
d=$(mktemp -d)
git archive a607e38341687f962033e92a75f461be3734326a -- . ':!art-and-assets' ':!docs/evidence' > "$d/export.tar"
mkdir "$d/work"
tar xf "$d/export.tar" -C "$d/work"
mkdir "$d/work/.local"
cp -R .local/mod-cache "$d/work/.local/"
cd "$d/work"
cp "$proof/Order740.java" coppermine/src/testmod/java/dev/zythis/coppermine/
export COPPERMINE_OFFLINE=1
mkdir -p runs/coppermine-gametest/order740
sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests -Pcoppermine -PcopperTests --console=plain -q runGameTestServer -PgameTests=foundry_armor_order
for f in materials.txt states.tsv turns.rows
do
    cmp "$proof/receipts/$f" "runs/coppermine-gametest/order740/$f"
done
```

Require one required test passed. Verify the GameTest server stopped and retire only that disposable export.
