# Author a Coppermine quest

Edit the JSON chapters in [coppermine/content/chapters](../coppermine/content/chapters). One authored card can produce a node in the FTB quest book and an entry in the player's signed field journal. The quest book belongs to the FTB team. The native journal reads that **individual player's** Minecraft advancements. Both books use the same authored words and prerequisites where appropriate, but maintain their own audiences.

## A working example

In [Fieldwork](../coppermine/content/chapters/01-fieldwork.json), the survey quest watches the `coppermine:field/survey` advancement. Its optional follow-up `fieldwork.landing` links to the survey quest and includes that advancement in `facts`. When the crew has completed the prerequisite, FTB exposes the follow-up. The optional checkbox acknowledges reading it. The personal journal includes the player's own station entry as soon as that player earns the survey advancement. Reading the quest, claiming the optional compass and filing the note have no effect on the survey milestone.

The author chooses what the prose may say. Invented history about Ada Pike belongs to the fiction. A statement that the player reached a station requires the appropriate world event. An inventory task can prove that the team presented a component. A checkbox records an acknowledgment. Neither supplies evidence that machinery processed or transported anything.

## Authoring an integration plan

Start with a working assembly and an event that proves what it did. For example, a measured batch of stone leaving the furnace through a hopper opens the [kiln fabrication plan](../coppermine/src/main/resources/data/coppermine/recipe/integration/integrated_kiln.json). Crafting a hopper or reading a quest card cannot open it.

The `coppermine:integration` recipe type takes a vanilla shaped recipe in `assembly`, a list of personal mastery requirements in `requires`, and a completion advancement ID in `receipt`. The server checks every requirement for the player taking the item, including pinned and shift-click crafts on shared benches. JEI displays the plan under **Machine Integration**. A vanilla crafting table or crafter cannot fabricate it. To introduce a new kind of demonstration, add its witnessed advancement and a translated entry to [IntegrationPlan.Mastery](../coppermine/src/main/java/dev/zythis/coppermine/IntegrationPlan.java). A plan using existing demonstrations needs only data. Place it in the recipe directory and give its receipt a `witnessed` criterion, as in [made_kiln](../coppermine/src/main/resources/data/coppermine/advancement/integration/made_kiln.json). An optional quest can consume that receipt.

For each new machine, write down which recipe, rate, inventory, remainder and external connections it inherits. Account for the hopper slots in an assembly's storage. Test an actual material moving between the new machine and a different one, a blocked output, and a save/reload with stock in it. Name any intentional change and the advancement or component that pays for it.

For every integration, compaction or upgrade, enumerate the persistent fields of each real constituent. Transfer stock with its item components, indivisible tools with their identities, fluids with their components, and work or experience already earned. Specify how settings and outstanding jobs map to the recipient. Stage the entire result against the recipient’s real limits before spending any ingredient. If two fluids cannot share a tank, or a receiving machine cannot resume a paid order, explain how to resolve that condition. A failed preview and a failed take must leave all donors untouched. Exercise the same recipe through the Project Table and any worker that can commission it, including packing and replacing the result. The current policies are in [the machine integration design](design.md#what-a-composite-inherits).

## Authoring commands

The Coppermine Gradle profile compiles approved sources before packaging the runtime or staging a client or server. FTB can rewrite a file even when no author changes it. On an ordinary Coppermine launch, Gradle activates the approved file and keeps a verified copy of any divergent local version under the run directory’s `.coppermine-quest-backups`. To keep a divergent in-game edit active during an editing session, launch with `-Pcoppermine -PkeepQuestEdits`. Review editor changes and move the intended changes back to the authored chapter before release.

Run from the workspace root using Python 3.11 or later. These commands have no runtime dependencies or network requirements.

| Command | Result |
| --- | --- |
| `py -3 scripts/quests.py build` | Validate the approved chapters and render quest and journal assets. |
| `py -3 scripts/quests.py check` | Compare a fresh rendering with the files on disk. A missing file or stale output fails. |
| `py -3 scripts/quests.py preview` | Print the native journal in reading order, with the facts required to see each entry. |
| `py -3 scripts/quest_context.py --around resonance.delivery` | Give a future writer the accepted freight card, its neighbors, earned facts available for reference, the named reward catalog and draft format. Omit `--around` for the whole book. |
| `py -3 scripts/quest_context.py --out dist/coppermine-author-context.json` | Save a UTF-8 context file for local authoring or review. It reads approved story sources only. Personal notes and saved worlds are excluded. Its fingerprint changes with the approved chapters, schema, named rewards or available advancement IDs. |
| `py -3 scripts/quests_test.py` | Run offline compiler and intake tests. |
| `py -3 scripts/quests.py review-draft coppermine/schema/examples/terra-draft.json` | Rehearse the candidate alongside the approved graph without writing or publishing anything. |
| `py -3 scripts/quests.py export dist/coppermine-author-resources.zip` | Export compiled FTB config files and the native journal data file for pack assembly. This ZIP is an authoring artifact. Use the full Coppermine package for launcher import. |

FTB reads [the generated chapter SNBT and English text](../coppermine/overrides/config/ftbquests/quests). The compiler writes one such bundle per industrial profile: Normal in `quests/` and the others in `quests-easy/`, `quests-expert/` and `quests-extreme/` beside it. Each world's server reads its own profile's bundle (#432). [The reward inventory](quest-rewards.md) lists what every card pays in each profile. The custom mod reads [the generated native journal](../coppermine/src/main/resources/data/coppermine/copperline/journal.json). A player receives the native journal on login and can request another with `/coppermine journal`. In an existing world, use the same logical IDs so previously recorded progress still addresses the same tasks. Compare the generated outputs before deploying changes to a played save.

## Content contract

The [chapter schema](../coppermine/schema/chapter.schema.json) describes every accepted field. To start another chapter, copy an existing JSON file and give its chapter and quests new stable slugs. The file name is for the author. The slug is permanent save identity. `requires` takes qualified links such as `fieldwork.survey` across any chapter. The compiler rejects absent links, cycles, duplicate IDs and overlapping node centers. Icon and item IDs must exist in the pack that ships the content.

| Field | Meaning |
| --- | --- |
| `tasks` | All listed tasks are required for the node. `advancement` watches the named Minecraft advancement. `item` observes the named inventory item and can require a `count`. `checkmark` records a player's choice or observation. Every task `title` is part of the card's **Do** line; see [Do lines](#do-lines). A checkmark's title ends with “then tick this card”. |
| `needs` | On an `advancement` task whose check has several separate parts (#905). Each entry has a `title` and either `criteria`, any one of which is enough, or `advancement`, another achievement the game checks first. The open card marks each part done or still needed for the player reading it. The compiler requires one entry for every requirement group. It adds no FTB task and changes no saved ID. |
| `text`, `hints` | Paragraphs and inline hints appear in team quest details. A hint in this list is readable when the card opens. Put major spoilers on a separate optional quest. In Resonance, the worked score depends on the earlier hint card, so opening the main puzzle never displays the solution. |
| `optional`, `requires` | Optional cards can be skipped. Dependent nodes are hidden and their details stay locked until the prerequisite quests are complete. All Resonance roots depend on the first age. |
| `hidden` | Set to `true` on an optional discovery with only advancement tasks. FTB reveals it to the **team** on completion. Give players a hint on a visible card first. For a personal find such as a Foldstone Grain, let the server pay the finder at delivery, describe it in `glance.gains` and keep the card free of claims. |
| `journal`, `facts` | One short personal passage and its required advancements. All listed facts must be available from advancement tasks on the card or its prerequisite chain. The compiler checks the source definition of each advancement. Supply a mod jar or datapack ZIP with `--advancement-pack PATH` before the subcommand for external advancement tasks. Only the game can attest that a particular player earned it. Use `facts: []` for welcome text that assumes no earned history. |
| `profiles` | Optional changes for one industrial profile, keyed `easy`, `normal`, `expert` or `extreme`: the card's `text`, `subtitle`, `hints`, `rewards` or `glance` wording. The card, its tasks and its prerequisites stay the same in every profile, so progress carries across a profile change. To change how much a reward pays in a profile, give its catalog entry `profiles` with a `count` or `title`; the reward keeps its claim key, so a team that claimed it never claims it again. A different reward needs a new catalog name, which is a new claim. |
| `glance` | Optional at-a-glance summary (#434), generated above the story in each profile's bundle, read from that profile's data. **Do** lists the task titles, with the live progress line right below it. **Rewards** lists what the card actually pays, and whether once per team or once per player; a card that pays nothing has no such line. The compiler adds an achievement’s builder marks, XP and engineering dividend from the game’s own milestone table. `builds` names a Project Table plan file. The card shows which of its parts the rewards cover, what is still to supply and what that recipe doesn't use. `lesson` names the plan lesson the card's advancement teaches; **Opens for you** lists the plans that need only that lesson. `gains` lists automatic gains earned by the activity itself, kept apart from claims. `info: true` marks a guidance-only card. `benefit` is one short sentence on why it matters. A profile can reword its glance but not change its lesson. `QuestGlanceGameTests` checks each lesson against the game's lesson table and the card's task. |
| `rewards` | Optional named references to [the pack-owned rewards catalog](../coppermine/schema/rewards.json). The current `survey_compass` gives one Ada’s Survey Compass, claimable once per FTB team directly on the survey advancement. It opens the optional Lost Postmark kit immediately. Ordinary compasses still work for rubbings. The survey lesson unlocks the replacement exploration compass at the Project Table. Authors cannot inject commands, arbitrary items, currency, or advancement grants through chapter JSON. |

The native reader gets a JSON array of `id`, `requires`, `title` and `text`. Entries follow chapter order and the author's quest order within each chapter, independently of screen coordinates. Use plain sentences and short titles. A new personal journal projects only the entries whose facts the player has earned. Do not use team completion as a substitute for these personal checks.

### Do lines

A player should be able to act on a card with its paragraphs covered (#905). The **Do** line comes first and is made from the task titles, so write each title as an instruction:

- Start with a verb the player performs, then name the input or target: “Mill gravel to collect 9 Iron Fines”. “Hear the tuned line answer” and “Inspect a hub” don't say what to press.
- Use the item's name as the game shows it. Give a number when the check has one, and leave out the 1 only when it is obvious.
- Read the actual check first: the advancement's criteria, or the Java that awards it. Name crouching, empty hands or a required tool, because players miss those most.
- Suggest the normal route without excluding others. If stock from a chest also counts, don't say that it must be freshly made.
- Keep it under 100 characters with no final full stop. Recipes, alternatives, reasons and Ada's voice stay in `text`.

If one task checks several things, wording alone can't show which part is missing. List them in `needs`. When Java awards an advancement after two others, the compiler can't see that, so list those by `advancement` yourself. `quests_test.py` checks the opening verb, the length and any item count. `QuestGlanceGameTests` checks that every listed part exists and that together they finish the task. Neither can tell whether an instruction is true. Try it in a client with [quest_actions.py](../tools/mcbotty/scenarios/quest_actions.py).

### The supply shelf chapter

The compiler also writes **Ada’s Supply Shelf** (`chapters/supply_shelf.snbt`) from [the shop data](../coppermine/src/main/resources/data/coppermine/copperline/shop.json), not from a chapter file. Each shelf is a row: a sign quest, then one quest per parcel with the item as its icon and a JSON text component line of **[Buy]**, **[×4]** and **[Stack]** links that run `/coppermine shop buy <id>` (with `4` or `stack`). A gated parcel's quest is `invisible` until the team completes the generated advancement task `coppermine:shop/offer/<id>`. A teammate can reveal the card. The buyer must personally meet the unlock conditions, which the chat shelf displays. `build` writes those advancements from the shop file and refuses stale ones. That is the same server command as the chat shelf, and the server checks the unlock, the price and inventory room on every click.

* **Completion.** Each page's only task is `coppermine:shop/open`, an advancement every player earns on their first tick. The pages are optional and their toasts are off.
* **Order.** The shelf is always the last chapter.
* **Editing prices.** Change `shop.json` and run `build`. The game and the book read the same file.

Chapter JSON still can't carry commands. Only this pack-owned file produces command links.

### Pay for a player's next project

Start with the next recipe and count the actual parts. After their first self-emptying kiln, the crew can claim three chests, three hoppers, a furnace and two copper ingots. That is exactly one Integrated Kiln. A player who learned the process still has to make the machine at the Project Table. They can leave the original rig running and install the compact one somewhere else.

Keep craft ingredients plain so the player can combine them with existing stocks. Give each physical reward a stable identity, say whether a claim is shared, and say what the player still needs to supply. For an already released chapter, a new optional commission can use the same earned milestone. Preserve the original card, tasks and claims so an existing crew can open the commission without repeating its fieldwork.

An ID is a positive 63-bit value derived from the logical chapter, quest, task or reward key. Moving an icon, renaming its title, changing prose or reordering tasks preserves its ID. By default a task key combines its type and target. Set an explicit task `id` for two checkmarks on the same quest or when an authored task needs a permanent name. Renaming a chapter or quest slug changes its saved identity and needs a deliberate migration decision.

## A future Terra writing session

The [offline Terra draft](../coppermine/schema/examples/terra-draft.json) offers a short field note after the survey. Terra could create a packet like this with a proposed destination and a named author. The review command compiles a temporary copy and rejects unsupported facts, broken links and unapproved rewards. It cannot grant anything, modify a world, or add the draft to the pack.

A pack author reads the proposal, checks that a real player could perform the task, and copies the accepted card into the approved chapter if it belongs there. Then run `build` and `check`, preview the journal, and try both the pre-unlock and post-unlock views with fresh player progress. Schema validation cannot establish that a route is fun or that the server observed it. No writer, editor service, or provider account is needed to author locally.

The runtime field names follow FTB Quests [Quest](https://github.com/FTBTeam/FTB-Quests/blob/v2101.1.39/common/src/main/java/dev/ftb/mods/ftbquests/quest/Quest.java), [Chapter](https://github.com/FTBTeam/FTB-Quests/blob/v2101.1.39/common/src/main/java/dev/ftb/mods/ftbquests/quest/Chapter.java), [AdvancementTask](https://github.com/FTBTeam/FTB-Quests/blob/v2101.1.39/common/src/main/java/dev/ftb/mods/ftbquests/quest/task/AdvancementTask.java) and [ItemReward](https://github.com/FTBTeam/FTB-Quests/blob/v2101.1.39/common/src/main/java/dev/ftb/mods/ftbquests/quest/reward/ItemReward.java) for the pilot's pinned 1.21.1 release.

## Workshop supply reserves

Use `physicalSupply(stack)` to display exact drawer stock. For automated payments, use `transformSupply`, `tryConsumeSupplyIngredient`, or `GolemSupplies` for multi-store plans. Simulations and commits use the same component-sensitive stack floor. Worker code that takes an item from a particular address must use `automationCount` and `withdrawAutomated`. Manual inventory and transport ports use the physical drawer API. Preserve `SupplyReserves` whenever the owning station is packed or converted.
## Worker production contracts

Persistent equipment uses the [clockwork equipment standard](clockwork-equipment.md#implementation-and-authoring). Use its state-preserving shaped serializer for charged constituent recipes and keep investment, discipline experience, fittings and enchantments distinct.

[Mobile golems](mobile-golems.md#runtime-contract) keep worker identity, equipment and cargo on the dock. A walking entity holds a revocable trip identity. Extend tagged storage, conveyors and fluid sources through explicit role adapters; an arbitrary inventory capability does not grant permission to take its contents. Recheck claims, registered sides, protected stock and capacity at arrival. Do not award work or tool experience for moving an already-produced item. Mobile production pauses while the same worker is away, and paid batches finish before departure. Spring drive units and thermal joules remain separate energy domains.

The [End journey](end-journey.md) connects the factory's supplies, Wilds exploration and ordinary End lifecycle. Its advancement-backed journal distinguishes making an Eye supply, entering the End, defeating the dragon and returning. Keep its optional progression guidance separate from the native portal's activation rules. Return changes must cover first-completion credits, death and repeat exits; those use different native call paths.

Use `ProductionSettings.physical` for units of the selected item in the shared drawer and `pending` for output already claimed by attached workers. Continuous orders contribute their paid items to this count too. Admission and payment run on the server thread. Limit additional paid runs by the remaining unit deficit and check the deficit before preparing unpaid intermediates. A single indivisible recipe can exceed the target. Apply the worker's native roll, heat, tool and learning rules through delivery.

Workers publish paid outputs on their lease when a batch starts, changes its roll, or finishes. The worker owns the items. The lease stores counts for a temporarily unloaded neighbor and is cleared when the worker disconnects. Snapshots carry no material and award no experience. A keep-stock charge delivers to the shared drawer even if the player changes the policy halfway through. The ration reserve independently controls what can be spent from the drawer.
