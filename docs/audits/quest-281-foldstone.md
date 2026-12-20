# Foldstone relationship to quest progression — issue 281

## Authority and evidence
- [Owning design issue #270](https://github.com/zekenaulty/Coppermine/issues/270).
- [Owner refinement](https://github.com/zekenaulty/Coppermine/issues/270#issuecomment-7831681306) supersedes provisional name in issue body: Foldstone approved, very early discovery, real crafted component consumed for compression, first belt table must not require pearls or Eyes. One-time fitting consumption is a proposed interpretation pending review.
- Prior design conversation on 2026-12-18 around 05:46–05:52 UTC corroborates staged compression, compaction and spatial folding. No direct conversation permalink recovered; GitHub refinement is the durable public authority.
- [BeltWorkshop.java](https://github.com/zekenaulty/Coppermine/blob/07640c14cbec076a9ef1fb82cce92be188136744/demo/src/main/java/dev/mycraft/copperline/BeltWorkshop.java#L101-L145) exposes existing fitting/preview paths. No Foldstone-named paths found in inspected main tree; this does not establish absence of all related code.

## Candidate shared trunk
Early guided sift -> reliable anomalous grain discovery -> early stabilization -> crafted compression fitting.
Branches:
1. Portable workshop: fitting + existing Project Table + Work Belt -> belt-mounted table. Plain table and basic belt/drawer remain usable before Foldstone.
2. Industrial compaction: stabilized material -> candidate compression core -> compact refinery/gearbox integrations where justified by actual fabrication. Do not require portable workshop completion.
3. Spatial technology: stabilized material + ender pearl -> candidate Enderbound Foldstone -> Eye of Ender -> candidate Spatial Anchor -> persistent folded-space interior. Do not require End access for early fitting. Do not make advanced spatial technology a prerequisite of its own pearl/Eye supply.

Names other than Foldstone, exact recipes, rates, costs, unlocks and spatial implementation are provisional. No new hard quest dependencies until #270 approves actual mechanics. Ordinary compression, machine compaction and accessible spatial interiors are distinct capabilities.

## Quest implications
- Introduce discovery alongside first sifting; guarantee early access without requiring a rare random roll. An optional lootbox must not be the sole source.
- Teach one practical use immediately: fitting the portable table. A concise graphic can show ordinary table + fitting + belt -> portable workshop, with the component visibly consumed. Use actual item art after assets exist.
- Later branch cards teach practical operation, not merely possession. Journal facts require real advancements; don't promise a folded room before implementation.
- Preserve existing fitted equipment and saved IDs; never charge a retroactive fitting cost. Coordinate migration and preview/commit atomicity with #270.
- Candidate acceptance checks: fresh peaceful start, no circular material gates, reliable first fitting, preview consumes nothing, paid fit consumes exactly once, failed fit consumes nothing, old equipment remains usable, independent industrial and portable branches.
- Keep the opening prototype's basic Work Belt and drawer lessons independent of Foldstone. Add a future portable-table specialization only when its owning implementation is ready.

## Scope
Research and integration notes only. #270 owns material/recipe/spatial design; #281 owns instructional graph and quest presentation. No implementation, balance changes, new locks or runtime validation performed. Next audit generated Supply Shelf and existing industrial/energy trunks while #270 design matures.
