# Progression trees — design record (#281)

[Owner decision](https://github.com/zekenaulty/Coppermine/issues/281#issuecomment-7858705770) approves independent branches while retaining fabrication, mastery and operational requirements. See the [implemented graph and remaining validation](quest-281-current-inventory.md) for the current state. The proposal and branch counts below describe the earlier review.

## Original proposal

Working revision a9e7f4c8036f911ca7bce5426e1750185749d229. Proposal, not approved structural changes. Arrows below represent teaching sequence unless explicitly marked as a real gate. Keep existing chapter and quest IDs.

| Shared trunk | Independent branches | Preserve genuine convergence |
|---|---|---|
| Starting resources, mesh, first sift | Tool practice; belt/drawer; pinned table; crops | Actual material acquisition, not sibling quest claims |
| First rotation, speed and stress | Generation; transmission; processing | Milling and crushing receipts for refinery integration |
| Heat and electrical fundamentals | Hydro/dynamo; solar; wiring; storage; thermal | Fan wash/blast and physical components for advanced refinery |
| Equipment acquisition and practice | Tool grades; armor; pistol/shotgun; fittings | Actual bench and mastery requirements |
| Worker deployment and output | Gardener; assembly; press/mixer; companion | Gardener discovery where integration explicitly requires golemwork |
| Food, water, timber | Compost; irrigation; pots; automation | Kiln and pots for gardener fabrication |
| Settlement orientation | Canopy; garden; depot; industrial commissions | Local reputation and contract stage counters |
| Station registration and tuning | Freight; passenger; postmarks | Actual freight/return receipts and registered endpoints |
| Expedition access | Underworks; Wilds; End | Actual entry, mechanism and return witnesses |

## Opening visual prototype

```mermaid
graph TD
  A[Starting resources] --> B[Mesh and first sift]
  A --> C[Project Table practice]
  A --> D[Work Belt]
  C -. existing copper and nugget rewards .-> E[Barrel Drawer]
  D --> E
  E --> F[Fit and collect]
  B --> G[First powered processing]
  G --> H[Refinery output]
```

## Review decisions

1. Approve independent compost and spring visibility; preserve actual recipe requirements. Gardener: retain pots guidance, remove timber dependency only after verifying runtime gates.
2. Approve independent assembly and shotgun visibility after checking current recipes and runtime gates. Preserve shared ammo and worker teaching.
3. Approve independent dynamo, wire, battery and refinery generator-rack visibility; retain genuine solar integration prerequisites. Concentrated solar: replace misleading light prerequisite with verified acquisition guidance, not an arbitrary root.
4. Defer Wild Gate dependency removal until runtime access checks are verified.
5. Keep Foldstone as separate #270 design; no speculative early gate or retroactive charge.
6. Keep deterministic rewards, no new early lootboxes. Preserve all saved task/reward IDs.

## Implementation and validation

Batch A/B already isolated on working branch. Before structural changes, reconcile main (currently 16 commits ahead of common base, working branch 24). Village Works and generated localization changed concurrently; regenerate from merged authoritative sources, never overwrite the concurrent noticeboard. Run compiler, authoring suites, clean generated diff, headless GameTests, fresh and existing saves, multiplayer visibility/reward tests. Inspect visual spacing in actual FTB UI; exact coordinate uniqueness is insufficient. No broad changes before owner review.

Sources: [manifest](quest-281-change-manifest.json), [mechanical](quest-281-mechanical.md), [energy](quest-281-energy.md), [equipment](quest-281-equipment-workers.md), [settlements](quest-281-settlements.md), [expeditions](quest-281-expeditions.md), [pacing](quest-281-pacing.md), [rewards](quest-281-rewards.json), [Foldstone](quest-281-foldstone.md).
