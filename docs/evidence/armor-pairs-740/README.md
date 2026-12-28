# Saved armor pairs for #740

For the [visual handoff](https://github.com/zekenaulty/Coppermine/issues/740#issuecomment-8143638562) on [#764](https://github.com/zekenaulty/Coppermine/pull/764). [Before](https://github.com/zekenaulty/Coppermine/tree/56e08900f3fded630d75123a1a8d1ae7bbd13421) wrote 440 whole item records on the old rules. [After](https://github.com/zekenaulty/Coppermine/tree/aec15cf17af48ec82f23392a6a6c5c346f35622b) loaded each record unchanged, made one bench purchase, saved and loaded again. The overlay ran as one filtered GameTest on each side in separate fresh archives. Both passed. It ships in neither game build.

* 432 synthetic cases cover four slots, rank 2/4/6/9/12 (Marks I–V), every reachable core color at each rank, with or without fittings, and 17 damage or worn out. Ranks are injected. Core payments and fitting installation use the game plans. The fitted cases use laminate, then lining and a damper as slots open.
* Seven [old chestplates](../armor-history-740/receipts/items) include six reachable payment histories and one synthetic generic remainder. `history-iron` has four paid and three stat-credited iron steps. `history-legacy` carries a generic remainder and typed offset.
* All 439 add one gold payment worth four enchantability. Slot, rank, Mark, core, tint, model parts, texture, absolute damage, maximum durability and worn state matched. No assertion about pixels or animation follows from those fields.
* The positive control `promotion` trains a copy of `unpaid` to rank 2. A fourth iron payment costs three iron and promotes copper to iron. Core tint changes from `ffe07a4a` to `ffd8d8d8`. Maximum durability rises from 629 to 645. Mark I, layer parts, atlas and zero damage match. An ordinary payment without promotion should never change the tint.

## Use in a capture

```sh
python3 -B verify_pairs.py
python3 -B verify_pairs.py --sample history-iron
python3 -B verify_pairs.py --sample r12-netherite-fit-worn-clockwork_helmet
python3 -B verify_pairs.py --sample promotion
```

The tab-delimited files have no header. Columns are key, item, rank, Mark, core, ARGB, comma-separated parts, texture, damage, capacity and complete typed SNBT. The last column parses with `TagParser.parseTag` then `ItemStack.parse` with the world's registry access. Use one side at a time in fresh, isolated QA. The two sides intentionally share the item's identity. Never import into played saves. For a suit select all four suffixes of a common prefix. Record the key, build SHA, exact pack ZIP digest and pack order. Compare baseline and candidate under the same pack in separate profiles. Keep the previous pack comparison separate from the verified 64× pair. Capture inventory sprites independently from equipped views. Match light, camera, model pose, animation phase and wear. Compare the intended armor pixels separately from tooltip and stat differences.

## Rebuild from a repository worktree

These steps assume the repository Java 21 offline toolchain and its verified mod cache, Linux and an unused private tmpfs workspace. The cross-build bridge is a local experiment outside the normal CI job. Only the fixture overlay and old item input cross into the new export. A failed test must leave its directory available for investigation.

```sh
set -eu
here="$PWD/docs/evidence/armor-pairs-740"
items="$PWD/docs/evidence/armor-history-740/receipts/items"
d=$(mktemp -d /dev/shm/armor740.XXXXXXXX)
export COPPERMINE_OFFLINE=1
for side in baseline candidate
do
    revision=56e08900f3fded630d75123a1a8d1ae7bbd13421
    if test "$side" = candidate; then revision=aec15cf17af48ec82f23392a6a6c5c346f35622b; fi
    work="$d/$side"
    mkdir "$work"
    git archive "$revision" -- . ':!art-and-assets' ':!docs/evidence' > "$d/$side.tar"
    tar -xf "$d/$side.tar" -C "$work"
    mkdir "$work/.local"
    cp -R .local/mod-cache "$work/.local/"
    cp "$here/ArmorPairs740.java" "$work/coppermine/src/testmod/java/dev/zythis/coppermine/"
    fixture="$work/runs/coppermine-gametest/pairs740"
    mkdir -p "$fixture"
    cp "$items"/*.snbt "$fixture/"
    if test "$side" = candidate; then cp "$d/baseline.tsv" "$fixture/"; fi
    (cd "$work" && sh gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
        -Pcoppermine -PcopperTests --console=plain -q runGameTestServer -PgameTests=foundry_armor_pairs)
    cp "$fixture/pairs.tsv" "$d/$side.tsv"
    cmp "$here/$side.tsv" "$d/$side.tsv"
done
python3 -B "$here/verify_pairs.py" "$d"
```

Check that exactly one required test passed per side, then retire only those private exports. The fixture uses stable synthetic IDs. Neither pack, a network listener nor a live player is needed for the comparison.
