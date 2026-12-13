# Villages as the next progression loop

12 December 2026 · additive audit and implementation proposal

## Scope and recommendation

Keep every existing quest, stable ID, recipe, trade, drawing, reward and earned skill. Add a village commission system that turns a productive factory into places people use: waterworks, farms, housing, workshops and freight connections. Pay the player for design, commissioning and completing those projects while their golems gain practice doing the work. This gives automated materials a destination without making surplus turn-ins the main game.

The recommended first cap increase is **player trade ranks 10 → 15**, after commission-based earning exists. Keep **Omni-Tool functions at 10** and **golem disciplines at 10** for the first village release. A golem extension to 20 is a later, modest speed progression, contingent on measured time to cap. Increasing all caps and multipliers together would obscure whether the new loop works. No increase is required merely because the player automates: automation reduces the earning actions, which a higher cap alone makes worse.

This branch contains the audit, reproducible source inventory and proposed catalogs. **It implements no gameplay changes.** No player save, running client, release artifact or peer checkout was changed. All values below marked proposed are starting playtest values, not a claim of proven balance.

Baseline: remote `main` fetched on 12 December, commit `03f3bab30b0f71b6a7f1f75d3edf644b36ae5d3a`, including the merged Hub and Emberspring changes. Branch: `codex/village-progression-audit`. Other unmerged worktrees were not treated as installed or merged features. The earlier [refinement audit](copperline-refinement-2026-12-12.md) remains intact; its historical inventory describes a different revision.

## Quest and story audit

The [source inventory](village-progression-2026-12-12/source-inventory.json) and [108-card export](village-progression-2026-12-12/quests.csv) include dependencies, full brief, journal text, items and native milestone rewards. Reproduce with:

```powershell
python scripts/audit_village_progression.py --ref 03f3bab30b0f71b6a7f1f75d3edf644b36ae5d3a --out docs/audits/village-progression-2026-12-12
```

| Chapter | Cards | Cards with named item rewards | Cards with Building milestones | Cards with journal entries |
| --- | ---: | ---: | ---: | ---: |
| Homestead | 10 | 0 | 0 | 0 |
| Fieldwork | 16 | 4 | 6 | 8 |
| Resonance | 13 | 2 | 3 | 5 |
| Postmarks | 4 | 0 | 0 | 1 |
| Assay | 7 | 4 | 2 | 7 |
| Hydraulics | 10 | 1 | 10 | 6 |
| Fanworks | 4 | 2 | 4 | 4 |
| Quarryworks | 27 | 6 | 20 | 17 |
| Toolmaking | 17 | 0 | 3 | 9 |
| **Total** | **108** | **19** | **48 card occurrences** | **57** |

There are 26 named physical reward definitions and 40 Ada shop offers. The 109 tasks are 83 advancement tasks, 16 item-possession tasks and 10 checkmarks; one card has two tasks. Those tasks reference 78 distinct advancements. Several cards share the same advancement, so their rewards must not be counted twice.

Only three distinct referenced advancements contain vanilla XP in JSON: first hand sift (+4), mill trial (+12) and roll trial (+20). **That does not mean the other quests have no reward.** `BuilderSkill` separately recognizes 45 distinct witnessed milestones, totaling 846 Building marks, with a one-time 10/16 XP event payout where the advancement itself grants no XP and a possible workshop dividend. Login backfills missing Building marks without replaying that XP or dividend. Mining/Harvest finds, exploration, tools, machines and drawing unlocks provide other value. All 45 Building milestones appear somewhere in the authored book; 846 marks alone reaches rank 4, before marks from ordinary play.

The strongest existing pattern is already correct: perform useful work, earn the drawing, receive parts for the next installation, retain the old machine. Preserve the wheel instruments, second-kiln materials, first fares and wash fittings. Extend that pattern into the later chapters rather than replacing it with general loot boxes.

The largest gaps are:

1. **Homestead is entirely possession-based.** Having wheat or an oak log does not establish growing or harvesting it, and gives no authored journal payoff. Add companion witnesses for a grown crop, replanted tree, irrigation and a productive gardener. Keep every original card and its credit.
2. **Toolmaking describes personal investment but offers no named physical rewards.** Reward the next repair, treatment or crew station with matching materials. Never substitute a fresh tool for the player's trained one.
3. **Late Quarryworks expands machinery faster than story.** Heat storage tiers and integrated works need a village-facing purpose: a warm greenhouse, a bathhouse, a foundry and an overnight service demonstration.
4. **Freight ends before it has regular customers.** Give Ada's two addresses residents, requests and a completed destination that remembers the first delivery. Leave existing addresses, fares and passenger service intact.
5. **Postmarks has a promising optional mystery and little resolution.** A surveyor can recognize the ticket marks and send the player to an existing archive/vault, then recognize what they actually found. Keep the mystery optional; it must not become a prerequisite for ordinary village trade or the current ages.
6. **Exploration rewards first arrivals, not settlement improvement.** Current landmark discovery pays 8 XP, or 10 with a lens. A working public project should be worth substantially more than arriving at its site.

### Matching rewards to existing progress

The following are **additional** rewards; existing payouts remain. A shared fact gets one supplement entitlement per player, even when represented by multiple cards. Physical construction supplies are once per crew. Item-possession/checkmark cards need an adjacent server-witnessed companion before paying skill marks or a large reward. Do not infer the action from the item.

| Existing anchor | Additional matching reward | Additional vanilla XP | Additional relevant marks | Evidence needed |
| --- | --- | ---: | --- | --- |
| `homestead.wheat` | 4 wheat seeds + 2 bread | 32 | Harvest 32 | Actually harvest a ripe crop |
| `homestead.timber` | 2 oak saplings | 32 | Harvest 32 | Grown-tree harvest and replant witness |
| `homestead.spring` | 4 fluid pipes | 48 | Building 32 | Installed working water supply |
| `homestead.pots` | 4 clay balls + 4 bone meal | 48 | Harvest 32 | Complete a pot growth cycle |
| `homestead.gardener` | 1 Barrel Drawer | 96 | Harvest 64 | Gardener delivers its first retained crop |
| `fieldwork.first_supper` | 2 bread | 24 | Harvest 16 | Existing supper fact; no invented harvest history |
| `fieldwork.made_kiln` | 8 coal | 64 | Building 32 | Existing fabrication fact |
| `fieldwork.survey` | 1 Field Bag | 64 | Building 16 | Existing survey fact; compass reward remains |
| `resonance.delivery` | 1 comparator | 96 | Building 64 | Existing successful delivery fact |
| `resonance.return_trip` | 4 redstone | 128 | Building 64 | Existing freight both ways |
| `resonance.passage` | 8 paper | 128 | Building 64 | Existing actual passenger arrival |
| `postmarks.return_address` | 1 Field Bag + written archive lead | 256 | Building 64 | Existing signal fact; new lead bound to a real site |
| `assay.wash_receipt` | 2 fluid pipes | 64 | Mining 64 | Existing assay fact, counted once |
| `hydraulics.geared_line` | 4 cogwheels | 64 | Building 64 | Existing measured drive fact |
| `hydraulics.heavy_mill` | 2 large cogwheels | 128 | Building 96 | Existing fabrication fact |
| `fanworks.made_chamber` | 4 fluid pipes | 96 | Building 64 | Existing fabrication fact |
| `fanworks.made_exchanger` | 8 Copperline Conduits | 96 | Building 64 | Existing fabrication fact |
| `quarryworks.blue_sample` | 4 lapis | 96 | Mining 64 | Existing first lapis fact |
| `quarryworks.carbon_sample` | 4 carbon pellets | 128 | Mining 96 | Existing fired-carbon fact |
| `quarryworks.solar_reserve` | 8 Copperline Conduits | 128 | Building 96 | Existing cell fabrication; overnight service is a separate contract |
| `quarryworks.advanced_refinery` | 1 andesite Storage Matrix | 256 | Building 128 | Existing fabrication; Packed Drawer reward remains |
| `quarryworks.master_cell` | 1 spring cell | 512 | Building 256 | Existing master-cell fact |
| `toolmaking.omni_tool` | 2 copper ingots | 48 | Building 32 | New first-craft witness, preserving the possession card |
| `toolmaking.invested` | 2 matching core-material repair units | 64 | Building 32 | Existing investment fact; resolve compatible material from actual tool |
| `toolmaking.treated` | Choice of 16 redstone / 4 powdered obsidian / 2 polished rose quartz | 96 | Building 64 | Existing treatment fact; show only treatments the actual tool can still accept |
| `toolmaking.mixer_golem` | 1 Basin | 128 | Building 96 | Existing fabrication; production is a new witness |
| `toolmaking.press_golem` | 1 Depot | 128 | Building 96 | Existing fabrication |
| `toolmaking.assembly_golem` | 4 iron sheets | 192 | Building 128 | Existing fabrication |
| `toolmaking.artisan_golem` | 1 Packed Barrel Drawer | 256 | Building 128 | Existing fabrication |

The treatment quantities match `data/mycraft/data_maps/item/omni_treatment.json`; the player chooses one compatible parcel, not all three. A tool with no remaining compatible treatment can bank that entitlement or take the displayed compatible core-repair material instead. A one-time raw-material reward may provide a useful sample, but recipes and manufacturing lessons remain the way to obtain later supplies.

### Add a village story after the first two addresses

```mermaid
flowchart LR
  A[Existing homestead and workshop] --> B[Existing two addresses and freight]
  B --> C[Meet a real Line Fitter]
  C --> D[Restore the village water line]
  D --> E[Market garden and crew workshop]
  E --> F[Freight stop serving actual residents]
  F --> G[Regional foundry and heat service]
  G --> H[Alliance between settlements]
  M[Optional Postmarks mystery] --> N[Surveyor recognizes a real clue]
  N --> O[Archive visit and village memorial]
```

Each commission should leave a visible change and a journal callback: the gardener names the crop that first succeeded, the fitter recognizes the commissioned mill, and the freight clerk remembers the destination. Author a finite set of real branches; no provider integration or generated dialogue is required. Existing factories can qualify through a fresh service test or an explicitly donated, bounded installation, without being dismantled and rebuilt.

## Automation, skill caps and coefficients

### Four different kinds of progression

| System today | Cap and threshold | Effect | Consequence for this proposal |
| --- | --- | --- | --- |
| Mining / Harvesting / Building | Rank 10 at 24,576 marks; identical threshold arrays | Better matching finds/dividends and ordinary XP; Building also earns installation/milestone marks | Farming belongs to Harvesting; crafting belongs to Building. Keep these identities. Add direct relevant marks for commissions. |
| Omni-Tool, per function | Level 10 at 14,000 XP | +8% speed and +4 percentage points wear avoidance per function level; separate grade/treatment rules; action-specific golem-tool bonus | Keep level 10 mastery stable. Quest marks must not silently train a tool that was not used. |
| Golem, per discipline | Level 10 at 14,000 practice | Default +4% work speed per level, capped at +40%; tool bonus is separate | Workers already retain their own learning; they do not give the player trade marks. |
| Exploration | Rank 5 at 1,024 distinct charted chunks | Charting XP, first-site XP and equipment travel practice | Village reputation is a separate local relationship, not another name for chunk count. |

Sources: `MiningSkill`, `HarvestSkill`, `BuilderSkill`, `OmniTool`, `GolemSkills`, `ExplorationSkill` and `CopperlineConfig` under `demo/src/main/java/dev/mycraft/copperline/`. Current mark thresholds and drop arrays are exported verbatim. Player ranks are not currently controlled by a shared XP coefficient; tool and golem XP rates have their own server settings.

There is already a useful bridge from personal tool development to automation: a Gardener's real hoe/shears work and an Artisan's real woodcutting can use the actual trained Omni-Tool. At level 10, the worker's default 1.4× practice speed and the matching tool's 1.5× function bonus combine to **2.1× the untrained work rate** for that supported action, excluding traits and drive upgrades. This is a work-rate formula, not a promise of 2.1× whole-factory throughput: crop growth, inputs and storage can still dominate. It is a reason to preserve the tool's identity and useful training, even while the player's trade ledger needs a new earning path.

### Why a cap increase alone is the wrong first adjustment

For remaining marks `D`, old marks/hour `R` and retained manual work fraction `f`, time becomes `D / (R × f)`. With 12,288 marks remaining and an **illustrative**, unmeasured 600 marks/hour, the original path is 20.48 hours. At 20%, 10% or 5% remaining manual work it becomes 102.4, 204.8 or 409.6 hours. A multiplier of 5×, 10× or 20× would restore that particular rate but would also overpay the player who still enjoys manual work. An increased cap adds further distance.

The replacement earning loop should be **survey → design → craft or delegate → install → prove service → earn marks, XP, items and reputation → receive a harder project**. It pays for the player's new role after automation. A useful optional order can consume excess stock, but raw quantities should not dominate advancement.

### Proposed first-release tuning

| Setting | Proposal | Rationale |
| --- | --- | --- |
| Player cap | 15; append thresholds **36,864 / 53,248 / 73,728 / 98,304 / 131,072** for ranks 11–15 | Preserve all ranks 1–10 and stored marks. Extra headroom supports regional projects. Do not demand rank 11 to access existing content. |
| Existing action-mark coefficient | Keep 1.0 | Two playthroughs already felt good; preserve that evidence. Commission grants are an additional source. |
| Existing rank 1–10 odds, yields and payouts | Preserve exactly | A longer progression must not undo the established opening. |
| Rank 11–15 manual finds | Initially retain rank-10 odds and payout; add contract benefits | Current best odds are already 1/5 mining and 1/4 harvest/build, with bench dividends down to 1/2. More generous automatic yields risk trivializing factories. |
| Rank 11–15 contract bonus | +3% per relevant rank above 10, maximum +15% on XP and marks | Small useful benefit to engineering/stewardship; calculate once on base grant. No multiplicative recursion and no stackable co-op bonus. |
| New conveniences at ranks 11 / 13 / 15 | Project material reservation / two concurrent local projects / regional project choices | Scope these to new contracts. Existing quest access, recipes and building remain available at their current requirements. |
| Omni-Tool cap and coefficient | Keep 10 and current coefficients | A higher cap affects mastery relief, grades, treatment slots, speed and wear simultaneously. At 15, three functions could satisfy the old 35-total-level Legendary gate without a fourth; preserve that design until explicitly revised. |
| Golem cap and coefficient | Keep 10 and current defaults for the first release | Measure capped-time and project usefulness before adding more autonomous speed. |
| Optional later golem extension | Level 20 at thresholds **22k / 34k / 50k / 72k / 100k / 136k / 180k / 234k / 300k / 380k** for levels 11–20; +1% per level after 10, total skill-speed cap +50% | Only +10 percentage points beyond current mastery. Extending 4% per level would either do nothing under the existing +40% cap or double the current bonus if that cap is raised. |

The rank-15 threshold is a **playtest hypothesis**, not a necessary number. Current saves retain cumulative marks, so migration must inspect players above the old cap and report any immediate new ranks. Append arrays, preserve names/thresholds 1–10 and use explicit effective-rank clamps for every old lookup; `NAMES[r-1]` and `ODDS[r-1]` will otherwise fail. Audit config bounds that currently assume ranks ≤10. Set a distinct mastery milestone instead of deriving an old mastery reward from a new maximum.

Target first-release cadence: a new useful early service can reach ranks 2–4 alongside ordinary work; several commissioned installations can sustain ranks 5–10; a regional specialty chain should let an already skilled automated player continue into ranks 11–12. Ranks 13–15 are proposed headroom for later content and continued meaningful work, not an advertised reward of the first village arc. Measure actual marks/hour and rank at first golem/refinery before enabling the extension. Do not promise a fixed number of hours from source formulas alone or require repetitive material turn-ins to reach the new ceiling.

### Shared player and golem credit

Prefer **project completion credit** over always-on per-output player XP:

- Commission a worker to a specific project and output budget. Its ordinary discipline practice remains unchanged, including successful recursive subcrafts and assembly steps.
- On verified project acceptance, the participating player receives the advertised trade marks. Output beyond the accepted budget, stock transfers, failed work and retries cannot earn more player credit. Do not reward both the producer and every subsequent hopper transfer.
- Record worker identity, project, discipline, completed units and retained delivery. Ownership alone is insufficient: the credited player must be an accepted contributor to that project. A dock lease identifies station access, not a player entitlement.
- First pilot: grant **all player marks at project acceptance**, independent of recipe-run count. A later mentorship experiment may allocate **up to 25% of that same advertised mark budget** to verified golem contributions; subtract it from the acceptance remainder, never add another unbounded income stream. Splitting payment is optional, not a requirement for co-op or automation.
- Give Mining marks for a witnessed extraction/survey service, Harvest marks for crop/tree stewardship, and Building marks for fabrication/installation. Existing golems do not have a mining discipline or an implemented world-mining action; do not invent mining credit for crafting cobble. The Gardener's real supported work can qualify for Harvest credit.

### Useful destinations for production

Prefer materials becoming an installation to disappearing at a counter. The existing pot garden, Storage Matrices, tool investment/repair and thermal tiers are already ways to turn output into capacity. Let village projects request those real installations and inspect them in use. Repairs must operate on the actual developed tool and preserve all its components.

Three optional new crafting lines could support later village arcs: an **irrigation manifold** made from pipes and copper fittings for a public garden, an **insulated service cassette** made from existing heat fittings for a greenhouse or foundry, and a **bridge bearing assembly** made from metal fittings and structural material for an approved span. These are new-item concepts requiring recipes/assets, not currently registered items. Their purpose is to build a visible part of a project and open a new service. Keep the original direct-build route available wherever it already works; avoid requiring every player to manufacture civic assemblies just to retain existing machine access.

Finite requests can also put crops into the village kitchen, replacement parts into a service cabinet and freight into a named receiving store. Let the destination actually use or retain the goods under an explicit bounded budget. Offer these as optional service work. The main skill path should remain completing distinct useful projects, with no mandatory escalating cobble, crop or ingot quota.

## Shop audit and proposed additions

Ada has three shelves and 40 offers in `data/mycraft/copperline/shop.json`. Prices are **spendable vanilla XP points**, not levels or trade marks. The shop already supports per-player Mining/Harvest/Building ranks and fact gates. Its resource is loaded by Java at startup; do not promise live datapack reload. `scripts/quests.py` derives the FTB shelf from the same catalog.

Retain every existing offer and price. Add practical repair, logistics, gardening and storage purchases before making another route to whole late-game factories. The [proposed shop catalog](village-progression-2026-12-12/proposed-shop.json) lists 24 concrete existing-item parcels, tentative prices and required evidence. It is design data outside the game's resource directory.

| Added shelf group | Proposed contents | Purpose |
| --- | --- | --- |
| Field kit | Survey Cord, Fiber Mesh, Mess Tin, Field Bag, flax seeds | Supplies that support leaving home and starting a new site |
| Garden | Crop Pot, Tree Pot | Replacement/expansion after first fabrication, not replacement for the opening lessons |
| Workshop | Basin, Depot, Chute, Andesite Funnel, Precision Funnel, Gearbox | Exact pieces players repeatedly need to commission the next machine |
| Storage | Packed Barrel Drawer, andesite and brass Storage Matrices | An immediately useful reward for a larger factory |
| Crew service | Gardener, Mixer, Press and Artisan Golems | Replacements/expansion after fabricating and witnessing that role |
| Power and tooling | Spring Cell, Toolmaking Module | Maintain the player's actual developed equipment and crew |
| Integrated works | Advanced Refinery, Refinery Works | Late expansion after first fabrication; retain all learned constituent-machine conditions |

Every proposed `mycraft:` item has a matching checked-in item model; that checks spelling, not runtime registration. First-fabrication/first-service gates absent from the current fact catalog require a new witnessed fact. Never use mere possession, a purchasable item, or a portable blueprint token as proof of mastery. Prices are starting values: expand the actual recipe and include assembly margin before publishing, then compare against all purchase/reprocessing paths.

**Economy consequence of massive XP:** 1,024 XP can currently buy four mastered Quarry Refineries at 256 XP each; 4,096 can buy sixteen. A 512-XP grant buys 336 cobble (21 parcels at 24 XP/16), with 8 XP left. This may be a good expansion reward, but it is a deliberate change in purchasing power. Keep existing prices, introduce costly optional civic projects and service/repair choices, and measure purchases rather than silently devaluing old XP. Do not add a fixed emerald↔XP conversion or permit an XP-purchased item to sell back for greater XP. Native emerald trades and Ada's XP economy need separate arbitrage review.

## Villages and native villager integration

### What already exists

`LineFitter.java` registers a normal `VillagerProfession`, a real `PoiType` and the craftable Fitter's Vise. Its seven offers span native merchant levels 1–5. The novice sells 4 shafts for 1 emerald and buys 12 flint for 1; an apprentice buys 12 copper for 1 emerald and sells 4 cogwheels for 2. Later levels sell a gearbox, vise and Counterweighted Grip. The `xp` argument on these offers is **merchant leveling XP**, not player skill marks. Keep all seven offers.

`ExplorationSettlements` guarantees a fitter, farm and two homes even in a small survey settlement. It uses plains village pieces and a custom rigid composition so roads fit sky islands, ocean shelves and stone clearances. The custom survey generator recognizes the pack's flat environments and team home dimensions. It does not inject the fitter workshop into all normal village styles. There is no checked-in vanilla village pool override, no second custom villager profession, and no village contract/reputation/blueprint acceptance system in the inspected code.

The normal merchant should remain responsible for ordinary trade. A separate **Commissions** interaction on a real villager offers projects and displays reputation; normal interaction still opens native trading. Quest-givers are villagers with persistent identities and roles, not immobile substitutes for village residents. Use the villager's work schedule and reachable workstation when scheduling inspection; do not require the player to wait through several days just to claim a finished project.

### Coverage matrix: all worlds and village types

| World or village family | Current source coverage | Required addition |
| --- | --- | --- |
| Standard Overworld | Native villages; no fitter-pool injection found | Additive trade content on relevant existing professions plus deterministic access to a fitter and contract steward at each discovered village |
| Wilds | Normal Overworld-style noise dimension | Same five village-style adapters and resident/contract discovery; do not assume survey-compass custom-site lookup sees native villages |
| Plains / desert / savanna / taiga / snowy villages | Custom pieces currently reuse plains assets | Five architecture palettes and compatible sockets/workstations; retain native homes, inhabitants and offers |
| Swamp / jungle villager appearances | Distinct resident appearances, no separate natural village structure family being asserted | Profession overlays must render for all resident types and zombie counterparts; player-founded settlements supported in any biome |
| Sky Island and `home_sky` | Fitter survey settlements and foundations | Add project roles, supported civic plots, safe access and inspected foundation clearance |
| Ocean World and `home_ocean` | Fitter settlements on shelves | Add docks/waterworks contracts and safe dry work/inspection paths |
| Stone Block and `home_stone` | Fitter settlements with lit farms; revised starting hollow | Add cavern-appropriate project envelopes, farm lighting and safe headroom |
| Hub plaza | Gates and protected shared start; no village service claimed here | Add a public liaison and protected service building in a designed extension; do not turn team plots into global shared reputation |
| Nether | No Copperline villager settlement generator identified | Add a designed sealed expedition enclave and civic charter path; keep native difficulty and prove survival, job-site access and work/rest schedules |
| End | No Copperline villager settlement generator on this baseline | Add protected end-route outpost contracts after existing travel progression; coordinate with the unmerged End work before implementation |
| Existing/player-founded villages | New terrain cannot retrofit them | Explicit village charter/noticeboard registration, safe resident recruitment and missing-role placement on a player-selected plot; never overwrite a home or force-convert a traded villager |

Vanilla village architecture follows biome; official Minecraft documentation lists the relevant Overworld biomes ([Village](https://www.minecraft.net/en-us/article/village)). The seven resident appearances and five structure families are separate coverage dimensions. A normal village pool entry gives a chance, **not an every-village guarantee**. Guarantee access with a stable village registration and a steward/fitter recruitment path, or reserve a compatible plot during custom generation. For existing native villages, offer the charter from an existing resident and let the player choose the added plot. For an abandoned village, restoration must recruit residents before claiming that living villagers are present.

For Nether/End, ordinary temperate farms and water-based tasks need environment-specific substitutions. A sealed outpost must be tested for actual villager safety and behavior. The first rollout can land sky/ocean/stone and the five Overworld styles while retaining Nether/End as explicit unfinished coverage, rather than claiming all-world completion prematurely.

### Add professions and expand existing ones

| Resident | Native workstation and ordinary trade | Commission specialty | Example matching payment |
| --- | --- | --- | --- |
| Existing Line Fitter | Existing vise; keep all trades; add chutes, funnels and compatible fittings at later levels | Waterwheel, workshop and freight installation | Shafts, gearing, pipes, storage fittings |
| Existing Farmer | Existing composter and all current offers; append flax/garden supplies with bounded stock | Irrigation, crop diversity, productive greenhouse | Seeds, crop pots, food and Harvest marks |
| Existing Mason / Toolsmith | Existing job sites and trades; append limited pack masonry/tool supplies | Housing, retaining walls, safe access, tool servicing | Matching blocks, compatible repair material |
| New Surveyor | New Survey Desk/POI, craftable and recruitable | Real-site surveys, blueprints, archive leads | Maps, Field Bags, Survey Cords, Mining/Building marks |
| New Village Steward | New Charter Desk/POI, native villager profession | Civic project chain and settlement reputation | Blueprint entitlements, civic fittings, larger project grants |
| New Heatwright | New Heatwright's Bench/POI | Thermal service, greenhouse, foundry, Nether enclave | Conduits, storage/heat fittings, Building marks |

These three new profession/workstation names are proposals. Reuse `LineFitter`'s registration/POI pattern. Do not let the general-purpose Project Table or Advanced Refinery become claimable villager job sites; a villager claiming the player's main machine would be unwanted coupling.

NeoForge's [1.21.1 trade-event source](https://raw.githubusercontent.com/neoforged/NeoForge/1.21.1/src/main/java/net/neoforged/neoforge/event/village/VillagerTradesEvent.java) supports appending to native trade lists and documents the two-trades-per-level selection. A large appended list therefore does not guarantee that each resident stocks each new item. Use a small curated set per role, multiple residents or the contract catalog for guaranteed service. Existing generated villagers also retain offers already saved; adding a source definition is not an automatic migration of every merchant's inventory. Preserve existing offers and traded profession locks; a migration may append tagged missing offers once, with explicit versioning, without rerolling old stock.

**Personal tech gates need transaction-time enforcement.** Native trade lists are generated per profession/merchant, not tailored to each customer's personal fabrication facts. Ordinary `VillagerTradesEvent` offers cannot by themselves enforce a per-player mastery requirement. Initially sell non-gating supplies through native trades and keep mastered-machine purchases in Ada's checked purchase path or the server-validated commission service. Before offering gated machinery through the native merchant UI, prototype a purchase-time validation hook against the pinned version, including shift-click and automated/modified trade paths. Do not replace all villager trading with a custom menu just to avoid that check.

### Reputation that survives village life

Maintain two explicit ledgers: **player↔settlement reputation** and **player↔individual villager trust**. Native villager gossip/discounts may reflect appropriate bounded events, but cannot replace the durable civic ledger. A bell coordinate alone is not identity: bells and villagers can move.

Proposed settlement thresholds: **Visitor 0, Neighbor 100, Contributor 300, Trusted 750, Benefactor 1,500, Founder 3,000**. Individual trust: **Known 0, Reliable 50, Trusted 150, Partner 400, Confidant 800**. Reputation grants in the project table below are additive. Unlock useful new services and optional contracts; do not relock existing trades. Any extra civic discount is bounded to 10% and applied once, with rounding/minimum-price checks and an explicit choice about stacking with vanilla demand, gossip and curing discounts.

Register settlements with a persistent UUID, dimension and bounded membership area; generated structure identity can seed discovery, while a charter registers a player-founded settlement. Persist resident UUID/role bindings, bell/POI references and project plots separately. Migration, rechartering, splitting a village or moving a resident must not regenerate project rewards. Personal trust follows the actual resident; civic project ownership follows the settlement. A replacement steward can administer accepted work if the original dies, without fabricating that villager's personal memories or duplicating rewards. Add data-copy tests for zombification/cure and ordinary entity saving before claiming identity continuity.

## Blueprint and construction commissions

Offer two forms: **exact restoration** against a native structure template, and **functional commission** against bounded requirements. Let players choose materials from an approved palette and change decoration for functional work; an exact replica should be a deliberate restoration challenge. Use the game's structure NBT format as the pack-owned source. A Create schematic can be an optional preview/import adapter after verifying the pinned API, not a required new dependency or proof that construction is finished.

### Proposed project ladder

All XP values are vanilla **points**, never levels. Trade marks name the player skill explicitly. Physical items are once per crew/project; XP and reputation go once to eligible participants. A project's quoted total budget is fixed at acceptance; co-op does not multiply it. Examples below are base solo budgets before the bounded high-rank bonus. Full definitions, builders and exact parcel contents must be authored before release.

| New project | Durable result and acceptance test | XP | Relevant marks | Village rep / villager trust | Matching reward and next use |
| --- | --- | ---: | --- | --- | --- |
| A measure of home | Bind the village charter and survey a safe project plot | 64 | Building 32 | 25 / 10 | Survey Cord; next plot |
| Water to the square | Deliver 1,000 mB through the installed village supply route | 128 | Building 64 | 50 / 20 | 4 pipes; garden branch |
| Beds behind doors | Four safe reachable beds plus usable entrances on a registered new housing plot | 256 | Building 128 | 100 / 40 | 8 lanterns; resident recruitment |
| Market garden | Deliver 16 real produce from a lit, watered three-crop project garden | 256 | Harvest 128 | 100 / 40 | 2 Crop Pots; greenhouse branch |
| The returning orchard | Harvest a grown replacement tree and keep a new sapling planted on its plot | 256 | Harvest 128 | 100 / 40 | 2 Tree Pots; garden supplies |
| Stone for safe footing | Survey a real extraction site, then build a safe signed path/retaining section using its retained sample | 256 | Mining 128 + Building 64 | 100 / 40 | 1 Field Bag; quarry branch |
| The village wheel | Commission shaft power and process four retained workpieces at the public workshop | 512 | Building 256 | 150 / 60 | 1 Gearbox + 4 shafts; crew bay |
| The gardener's round | Commission a Gardener; retain an attributable crop delivery into public storage | 512 | Harvest 256 | 150 / 60 | 1 Packed Barrel Drawer; larger growing plot |
| Fitters at work | Have two distinct appropriate worker roles complete their project tasks and retain delivered parts | 768 | Building 512 | 175 / 75 | 1 Toolmaking Module after its lesson; crew maintenance |
| First public siding | Deliver a signed parcel to the actual village station, then a different parcel back | 1,024 | Building 512 | 200 / 80 | 1 Precision Funnel; regular finite service |
| Green after sundown | Keep one greenhouse growing through a witnessed no-sun heat-service interval without losing its crop | 1,024 | Harvest 512 + Building 256 | 200 / 80 | 1 andesite Storage Matrix; heat reserve |
| The assay annex | Run a measured mine sample through the village's working wash/heat route and retain the matching output | 1,024 | Mining 512 + Building 256 | 200 / 80 | 1 Copper Mesh after its lesson; mineral service |
| A works for the valley | Build a working foundry; complete distinct mixing, pressing and stored-output service tests | 2,048 | Building 2,048 | 300 / 120 | 1 brass Storage Matrix; regional contracts |
| A bridge worth crossing | Approved template or functional bridge; safe route connects distinct registered shores/platforms | 2,048 | Building 2,048 | 300 / 120 | Matching architectural palette parcel; passenger route |
| The regional exchange | Three independently registered settlements exchange distinct accepted project parcels along real routes | 4,096 | Building 4,096 | 400 / 150 per participating village, total disclosed | Regional blueprint entitlement + named decorative plaque |
| A home beyond the gate | Complete a safe environment-specific Nether or End outpost, recruit residents and commission its service | 4,096 | Building 4,096; Mining/Harvest only for real matching tasks | 400 / 150 | Appropriate outpost expansion parcel; no free dimension unlock |
| The village remembers | Finish the finite public-works arc, inspect all surviving services and place an authored memorial | 8,192 | Building 8,192 | 750 / 250 | Unique civic blueprint and permanent visible recognition |

**Budget check:** the 17 base projects above total **26,560 XP, 22,560 Building marks, 1,024 Harvest marks and 640 Mining marks** for a solo participant, before high-rank modifiers and any contract variants. That distribution is heavily architectural and cannot by itself justify promising equal post-automation leveling, or reaching rank 15, in all three trades. Do not ship the cap extension as a substitute for the following parallel specialty content.

| Parallel specialty milestone | Actual useful work | Additional XP / relevant marks | Matching reward |
| --- | --- | --- | --- |
| Mineral atlas | Survey three distinct actual source sites and retain attributed samples | 512 / Mining 512 | Field Bag and mapped source notes |
| The wash-water comparison | Measure dry and washed retained outputs from the same registered sample source | 1,024 / Mining 1,024 | Water fittings and assay display |
| Sources for the works | Commission a source-specific extraction/refining service and deliver its bounded sample | 2,048 / Mining 2,048 | Appropriate mesh after its lesson |
| The deep survey | Reach a distinct real deep/Nether resource site, document safe access and run an attributed assay | 4,096 / Mining 4,096 | Compatible extraction-service fittings |
| A regional mineral charter | Complete the finite source atlas, comparison and service arc across genuinely distinct sites | 8,192 / Mining 8,192 | Mineral archive blueprint and public recognition |
| Seed library | Successfully grow and retain produce/seeds from three distinct appropriate crops | 512 / Harvest 512 | Actual matching seed parcel |
| Working nursery | Grow and replant distinct trees on registered plots, with retained timber delivery | 1,024 / Harvest 1,024 | Tree Pots and matching saplings |
| The public kitchen | Commission a diverse garden and produce a bounded actual meal service from its crops | 2,048 / Harvest 2,048 | Mess Tins and kitchen storage |
| Winter provision | Sustain an environment-appropriate greenhouse/orchard service through its distinct test interval | 4,096 / Harvest 4,096 | Appropriate heat/water fittings |
| The living seedbank | Finish the finite growing/nursery/kitchen arc and populate a real public seed library | 8,192 / Harvest 8,192 | Conservatory blueprint and public recognition |

Each specialty chain adds **15,872 relevant marks and 15,872 XP**. They are separate scopes from the general civic garden/assay projects: use a new sample comparison, crop collection, service or distinct installation and pay only the incremental work. The same greenhouse interval or sample delivery cannot settle both cards. Role-specific quest records need their own quoted local rep/trust grants (use the matching small/major tiers above) and distinct authored callbacks. Mining commissions can reward scientific fieldwork and source-service design; item samples bought from a shelf do not prove extraction. These chains still do not guarantee a fresh rank-1 player reaches 15. The proposal deliberately exposes that gap instead of hiding an endless quota behind a larger cap.

The 2,048–8,192 XP grants are intentionally large compared with the current 10/16 XP milestone events. They belong to first-time substantial infrastructure and chapter endings. Repairs and optional repeat requests should pay 64–256 XP, modest rep and a small fixed mark budget, with a genuine new need and finite local stock. A repair contract cannot be spawned by the beneficiary breaking their just-completed project. Distinct village IDs do not by themselves justify paying the same landmark jackpot indefinitely: full major-arc grants are once per crew per arc version; other villages offer smaller installation/service variants. Do not require the player to run the same seven steps in every village.

### Acceptance contract

1. **Offer:** record template/requirements version, giver/resident, settlement UUID, dimension, plot, rotation, approved material tags, evidence checks, participants, credit shares and exact rewards. Show the materials and reward before acceptance. The server owns these definitions.
2. **Build:** show a ghost/blueprint overlay, progress and exact mismatch positions. Support four horizontal rotations first. Normalize only declared irrelevant state such as incidental leaf distance; facing, connection, waterlogging, doors, supports and required machine identity remain meaningful. Template air is explicitly `must_be_clear`, `ignored` or `preserve`; never clear a volume automatically.
3. **Inspect:** bounded incremental scan of a loaded, authorized plot. Check structural requirements, dry supported standing space, entrances, the villager's path to its worksite, bed/workstation access and the project service. A bed count does not prove reachable housing. Commission tests run against actual connected blocks, fluid/items/power and retained destination contents. A screenshot or possession of the blueprint is insufficient.
4. **Credit:** accept real contributions from manual building, legitimate delegated production and existing infrastructure used for a fresh service test. An unregistered structure cannot become several overlapping paid projects. Store spatial claims and instance identity across project versions/rotations; changing the blueprint or moving its anchor must not re-pay the same structure. A functional contract and an exact-restoration contract cannot both pay for the same fulfilled scope.
5. **Settle:** persist `offered → accepted → evidence_ready → accepted_work → entitled → delivery_pending → delivered`, with cancel/supersede paths before irreversible settlement. Freeze evidence and reward before granting them. Claims use stable `(project instance, reward version, beneficiary)` identities. Full inventory leaves a recoverable entitlement, not a dropped jackpot or a failed completion.
6. **Recover:** after reload or reconnect, reconcile the entitlement and delivery record. A `SavedData` boolean plus a direct `giveExperiencePoints` call is not crash-atomic. Choose an idempotent authoritative quest-XP wallet with controlled redemption, or a durable reconciled XP-delta protocol and define its crash cases before implementation. The same issue applies to physical delivery, marks, trust and civic rep; reserve/deliver against a stable receipt, never blindly retry a partial bundle.
7. **Continue:** add a factual journal callback and reveal the next applicable local project. Destruction later changes current service status, not historical earned credit; it cannot revoke skill progress or enable another jackpot. Work still due and missing evidence remain visible.

For multiplayer, share tangible construction supplies once, divide the fixed XP/mark budget among declared contributors, and credit local relationships only for actual accepted participation. Show the split before acceptance; late joiners need a contribution path, not a second entire payout. Do not use team quest completion as evidence every member personally mined, crafted or travelled.

Recommended initial scan budget: ≤32×32×24 blocks per small project, incremental batches with an explicit per-tick budget, no chunk forcing and no arbitrary world scan. Larger projects compose inspected subplots. Respect claims, team plot custody and unloaded chunks; pause with a visible reason and resume safely. A player can ask the giver to inspect a finished project immediately, but an obstructed or absent villager needs a recoverable administrator path.

## Implementation sequence and acceptance evidence

1. **Reward foundation:** extend the authored reward contract to explicitly distinguish physical items, vanilla XP points, player trade marks, resident trust and settlement reputation. Keep every existing stable reward ID and named item definition. Route native witnesses and FTB claim presentation into one entitlement mechanism; generated shelf buttons remain purchases. Add old-save eligibility without replaying old dividends. Decide whether additive supplements are retroactive; recommended: one recoverable supplement claim for an existing witnessed milestone, without reissuing its original parcel.
2. **One real village loop:** extend the existing Line Fitter with commissions; add charter/settlement identity and one Steward profession/workstation. Implement water line, housing and public wheel, one exact blueprint and one functional contract. Use original villages read-only as content fixtures until copied into disposable test worlds. Add deterministic recruitment for an existing village; do not rely on a lucky new pool piece.
3. **Native integration and broad coverage:** append existing-profession trades, add safe five-style workshop pieces and separate sky/ocean/stone envelopes. Test saved merchant offer migration, work/restock, profession lock, beds, pathing, reputation, death, migration and curing. Land the shared Hub liaison without changing personal/team home ownership.
4. **Crew and learning:** bind projects to real completed work and retained delivery; award player marks on acceptance while workers retain their independent practice. Add Homestead/Toolmaking reward companions and journal callbacks. Then append player ranks 11–15 and their carefully clamped benefits.
5. **Regional story:** freight customers, greenhouses, foundry, archive/memorial and optional finite service. Add gated replacement stock after verifying its economics. Resolve the End branch integration and design/test Nether/End enclaves before claiming every world is covered.

### Quest and story checks

PASS for the unchanged source baseline: `python scripts/quests.py check` reports **9 chapters, 57 native journal entries, 49 generated files**. The audit reads all 108 cards, validates linked quest identities and records hashes of every source it reads. These are authoring/source checks. Future gameplay acceptance must cover a fresh solo start, an advanced automated save and a co-op team, preserving all prior quest/reward credit. An actual continuous playthrough is still needed to validate pacing and the story callbacks.

### Skill and economy checks

Source-confirmed: three player trade caps at 10/24,576, tool and golem levels at 10/14,000, separate practice ledgers and 40 XP-priced offers. Proposed higher ranks and all coefficient changes are **unimplemented and untested**. Compare manual and automated sessions by stage: marks/hour, minutes to next rank, time capped, useful purchases, relevant skill use and waiting time. Test output-full, canceled, recursive, reload and repeated-claim cases before enabling any shared credit. Spendable XP, player marks, tool XP, worker XP and merchant XP must remain distinguishable in UI and receipts.

### Village and blueprint checks

Source-confirmed: one native custom profession and seven trade definitions; existing survey settlements in supported environments. Current repository evidence documents restocking, bed claims and breeding at sampled survey sites, but this audit did not rerun those worlds. New contracts, reputation and construction acceptance are **proposals only**. Required future evidence includes every five village architecture styles, seven resident appearances, sky/ocean/stone and team homes, Wilds, existing villages, a player-founded settlement and eventually Nether/End enclaves. Test exact/functional mismatch feedback, rotations, terrain clearance, vanilla trade behavior, partial reward crashes and the next offered project in a real client.

### Preservation and branch checks

All audit outputs live under a new report directory plus the new read-only audit utility. No authored quest, generated quest, recipe, trade, skill, shop or gameplay asset is changed. The baseline path comparison passed; independent JSON/CSV reproduction was byte-identical, all 107 recorded source hashes matched, and the 24 proposed offer identities, item assets, rank ordering and local report links passed static checks. See the [verification receipt](village-progression-2026-12-12/verification.txt). The audit's revision stays pinned even after its own report is committed; reproduce with the documented baseline rather than substituting the report commit.
