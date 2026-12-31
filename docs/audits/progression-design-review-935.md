# What still feels worth earning? Progression review for #935

Research and recommendations only. Nothing in the game changed.

- **Revision:** source read at main `b5b096f`. Live checks ran on `916379af`; skill, shop, forge and travel code is identical in both. #934 (firearm stats, for #899) merged during the review. It doesn't touch those systems, and I didn't retest firearms.
- **Builds on:** [skill value and production](skill-value-and-production.md) (#896, #897) and the #879 audit.
- **Reproduce:** `python3 scripts/progression_model.py`. Saved output: [model.md](../evidence/progression-935/model.md). Live results: [live.json](../evidence/progression-935/live.json).
- **Labels:** **[Live]** seen in the running game. **[Code]** read from source or data. **[Estimate]** calculated from stated assumptions. **[Judgment]** my design opinion.

## 1. Verdict

1. **The strongest travel powers are free, and weak ones cost XP.** Going home from anywhere and random teleport cost nothing from the first minute. Gather, Familiar, Trail and Wayback cost 3,072 XP, a third of General, and equipment or the map already does most of their work.
2. **`/back` doesn't exist.** It is the best new purchase available: you already want it, it is typed once per expedition, and Wayback's buyers can be given it.
3. **Leave the shop alone.** I tested Zeke's question, "what harm would a restriction prevent?", and found none worth a rule on Easy or Normal. A player who mines all day and spends it all at Ada's skips no required discovery. Expert has one open question about raw materials. Section 6 withdraws the restriction I had drafted.
4. **General runs out quickly because XP income grows about 18-fold while its prices stay fixed.** More perks would only postpone that. XP needs one use that stays interesting, and my candidate is choosing enchantments you have already earned.
5. **The wand's lesson is visible steps, not "use it more".** It has three sizes and you see each one. Nineteen masteries in the skill trees do the opposite: endless ranks, each smaller than the last, and most too small to notice.

**A correction to my own report.** In #896 I called General "the best-designed tree" and rated Gather, Trail and Wayback Good. I had checked that they visibly work, not whether anyone would choose to use them. By that test they fail. In #879 and #897 I also treated the shop's high rate as a problem in itself. That alone isn't harm.

## 2. What should you keep if you lose everything?

**[Judgment]** One rule sorts nearly every feature: **you keep what you know, your equipment holds what you've trained, and your town does what you no longer want to do.**

| | Belongs to you | Belongs to equipment | Belongs to your settlement |
|---|---|---|---|
| Test | Would losing it feel like forgetting? | Would you be proud to show it? | Does it work while you're away? |
| Today **[Code]** | Practice ranks and talents, General perks, plans, shop discoveries, production records | Omni-Tool levels, metals and treatments; armor training; wand size; belt storage and magnet; enchantments; weapon mastery | Homes and claims, workshops, workers' practice, stored goods, village levels |
| After losing all your gear | Kept | Lost if not recovered | Kept |
| After leaving town | Kept | Kept | Only what you carry |
| Planned, not shipped | | | Building skills (#917), freight between worlds (#920) |

Personal travel (#913) is also planned: it would make leaving the starting world something you earn. Travel is open today.

Three places break the rule:

- **Unlimited breathing is a permanent personal power**, although Create's copper diving helmet and backtank do that job as equipment. Together they need about 17 copper plus glass and andesite parts **[Code]**.
- **Gather is a personal power that competes with your own belt.** It refuses to run while the belt magnet is on **[Live]**.
- **Losing a trained wand loses the skill as well.** Section 7 suggests a small fix.

**Unspent XP is the least safe thing you own.** Under vanilla rules a death at 1,536 XP leaves at most 100 to pick up **[Estimate]**. That gives permanent perks real value as a safe place for XP. I would keep it.

## 3. Growth through use: where the wand's approach fits

The wand places lines of 5, then 9 after 500 blocks, then 16 after 2,000. Surfaces go 9, 25, 49 **[Code]**. It works because building is already the goal, each step is obvious in the next click, and progress stays on an object you chose. Growth through use suits a mechanic only when all three are true.

| Mechanic | Fits? | Reason |
|---|---|---|
| Long Breath | **Yes, best candidate** | Diving is the goal, extra seconds are obvious, and you can't leave it running: you must surface or drown |
| Omni-Tool, armor, worker practice | Already do it | Keep |
| Scaffolder's reach | Yes, as steps | Replace rank fractions with "the 5th block", "the 6th block" |
| Work Belt magnet | No | Already grows by crafting better magnets. Counting pickups would reward dropping items |
| Quick Meal, Conditioning, High Step | No | Eating or walking more is not something to encourage |
| Combat damage | No | It would reward farming weak monsters |
| Settlement buildings (#917) | Yes, carefully | Good fit if credit comes from finished orders, not running time |

**The known failure:** when use is the only route to power, players do odd things to raise numbers. Player discussions of Oblivion's levelling describe grinding skills they didn't want (I found this only in search summaries). So keep growth through use to steps that end, on things people already do.

## 4. Every purchase

**[Judgment]**, resting on #896's measurements. Retiring a discipline talent is painless because a reset already refunds everything. General has no refund, so each change there needs the migration in section 9.

### General (13 perks, 9,216 XP)

| Perk | XP | What you'd notice | Useful life and overlap | Verdict |
|---|---|---|---|---|
| Long Breath | 384 | 15 s of air becomes 26 s **[Live]** | About one minute to 19 minutes of forge work, if you save straight for Water Breathing | **Revise**: buy once for 64, grows as you dive |
| Water Breathing | 1,536 | Never surface | Permanent. Replaces Long Breath; overlaps diving gear | **Retain**, but stop requiring Long Breath |
| Clear Water | 384 | See much farther | Permanent, no overlap found | **Retain** |
| Conditioning | 576 | Nothing directly | 5% a rank off movement hunger only | **Retire**, or fold into Quick Meal |
| Gentle Steps | 128 | Crops survive you | Permanent | **Retain**, a model perk |
| Quick Meal | 576 | Meals 30% shorter | Permanent | **Retain** |
| Trail Meal | 1,024 | Eat on the move | Permanent | **Retain** |
| High Step | 1,024 | Walk up full blocks | Permanent. Spring Anklets overlap; the better one counts | **Retain**, the best perk here |
| Ladder Grip | 512 | 2.3 blocks a second becomes 2.9 **[Live]** | Saves under 2 seconds on a 20-block ladder | **Consolidate** into High Step |
| Gather | 1,152 | Type a command to pick up drops | Ends when you wear a belt with a drawer and use an Omni-Tool | **Retire** |
| Familiar | 384 | Limits Gather | Ends with Gather. Belt filters do the job | **Retire** |
| Trail | 512 | Bearing to your last thrown item | The map already shows deaths, waypoints and coordinates | **Retire** |
| Wayback | 1,024 | Bearing to one saved spot | A map waypoint does the same, and you can have many | **Replace** with Return |

**Long Breath in detail.** Saving straight for Water Breathing takes 19 forge minutes at Mining 1, 7 at Mining 4 and under 3 at Mining 6. If a tenth of that time is spent diving, you use the full 26 seconds about four times, twice and once **[Estimate]**. Your complaint is right, and the cause is the prerequisite: you must buy the thing you're about to discard.

**Gather in detail.** With an Omni-Tool and a belt drawer, mined blocks went into the belt with nothing on the ground **[Live]**. With an iron pickaxe and no belt, rank 1 Gather collected neither of two drops, because its two-block range is shorter than mining reach **[Live]**. A belt takes four copper, three leather and a string, or 48 XP at Ada's, plus a drawer **[Code]**. Someone who never wears a belt would miss Gather, and they can still walk to the drops.

### The eight disciplines (62 purchases)

| Verdict | Purchases |
|---|---|
| **Retain** (27) | Prospector, Deep Work, Rich Seams, Mineral Discoveries, Quarry Mastery; Gleaner, Timbercraft, Field Bounty, Harvest Discoveries, Second Sowing, Woodland Mastery; Workshop Insight, Builder's Eye, Workshop Reserve, Architect's Mastery; Field Survey, Cartographer's Mastery; Battle Guard, Sword Guard, Steady Guard, Bracing; Critical Instinct, Extra Hearts, Watch Your Flanks, Riposte, Deflection, Careful Maintenance |
| **Revise**: say when a rank matters, or sell only ranks that do (17) | Quarry Rhythm, Woodland Rhythm, Scaffolder, Trail Stride, Sure Footing, Monster Slayer, Tempered Edge, Ballistics, Finishing Blow, Measured Strike, Longshot, Opening Shot, Sword Tempo, Second Wind, Plated Poise, Cartridge Care, Heart Strength |
| **Consolidate** into the tree's main mastery (13) | Prospecting, Streamcraft; Forester's, Fieldkeeper's; Workshop, Scaffold; Trailcraft; Finisher's, Battle Endurance; Precision, Tempo, and Swordmaster's Reach as one Sword mastery; River Crossing into Trail Stride |
| **Move** (1) | Survey Bearing: its last surveyed site should become a map waypoint, not a command |
| **Replace** the endless curve with a few named steps (4) | Wayfarer's, Marksman's, Bulwark, Skirmisher |

First useful ranks for each are in [the #896 table](skill-value-and-production.md#3-every-purchase). Two warnings:

- Merged masteries must not hand out several effects for one price. Set the combined value to what the same practice buys now.
- Companions buy Prospecting Mastery automatically, so that merge changes metal output and needs #897's model rerun.

## 5. Commands

**[Judgment] The rule:** a command is fine when you stop to make a decision. It is wrong when your hands are busy. Repeated actions belong on the action itself, choices on a screen or key, and journeys may be typed.

**FTB Essentials is not installed.** `/home`, `/back`, `/sethome`, `/rtp`, `/spawn` and `/tpa` are all unknown commands **[Live]**. FTB Chunks, Teams, Quests and Ultimine are installed. Map teleporting is switched off in the server settings **[Code]**.

| Player command (no operator needed **[Code]**) | Today | Best place |
| --- | --- | --- |
| `/coppermine home <sky, ocean, stone, wilds>` | Free, any distance, any world, no cooldown, only to a base you've founded | Keep typed. Add short `/home`, meaning the last home you visited |
| `/coppermine home set`, `check`, `cancel` | Free | Keep typed |
| `/coppermine rtp`, `cancel` | Free, 256 to 2,048 blocks, 5-second cooldown. 922 blocks in 1.2 s **[Live]** | Keep as it is. I found no harm a longer cooldown would prevent |
| `/coppermine gather` | Costs 192 to 1,152 XP | **Remove.** Belongs on the belt |
| `/coppermine trail`, `trail mark`, `trail back`, `survey back` | XP or practice | **Remove.** Use map waypoints |
| `/coppermine harvest replant on`, `mining focus <item>` | Practice | Move to a button on the talent in the K screen |
| `/coppermine shop`, `shop buy` | Free to open | Keep, mostly reached by clicking. Best improvement: show the price beside a missing part at the Project Table |
| `/coppermine waypoint` | Passenger ride between your two stations; one paper, Hearthstone in hand | Keep the click on the station; the command is a spare |
| `/coppermine village …`, `skills`, `mining`, `build`, `combat` and other summaries | Free | Keep as spares. The board, K screen and quest book lead |
| `/coppermine companion reclaim`, `monster arena …`, `fold`, `unfold`, `name`, `release`, `entry`, `journal`, `guide` | Free, rare | Keep typed |
| `/coppermine rtp home move`, `revert`, `preview` | Operators only | Keep operators only |

The Hearthstone also returns you to your Dungeon Hold from any world for a compass, a copper ingot and an amethyst shard.

### Compared with FTB Essentials

| | FTB Essentials defaults ([docs](https://docs.feed-the-beast.com/mod-docs/mods/suite/Essentials/Warmups_Cooldowns/), 26.1 pages; 1.21.1 may differ) | Coppermine |
|---|---|---|
| Home | One named home anywhere, 10-second cooldown | One per founded world, no cooldown |
| Back | Previous locations, 30-second cooldown | None |
| Random teleport | 600-second cooldown | 5-second cooldown |
| Others | Warps, spawn, teleport to players | None |

**Don't install it.** It would add homes anywhere, warps and player teleports, all of which cut across #913, and it would duplicate commands Coppermine already checks for safety. Only `/back` is worth having.

### Return, the replacement for Wayback

- **What:** after travelling home, go back once to where you left. 1,024 XP, Wayback's price. Usable as `/back` or a button in the home message.
- **Limits, and what each protects:** it remembers one place, so it stays a single command with nothing to manage. It refuses arenas, Underworks and the fold gallery, because leaving and returning would skip an encounter. It uses the existing safe-landing check.
- **After a death:** I'd leave it out at first, because the walk back is part of what death costs. That is taste, not proven harm, so it's your call.
- **For players who dislike commands:** the clickable message is enough.

### Does travel displace freight?

Yes, already. One trip home with a full inventory and a belt holding one base drawer page carries 9,216 items. The fastest conduit setting needs 19 minutes to move that **[Estimate]**. A cooldown wouldn't help: even one trip every ten minutes beats a conduit.

Valheim blocks metal from portals, and players are split over it ([report](https://www.gamepressure.com/newsroom/valheim-devs-said-no-to-metal-teleportation/z02f3e)). I would not copy that. **Freight's real product is that it runs without you.** Build #920 for standing orders, supplies for workshops and deliveries while you're elsewhere, not to win a race against your backpack. Return makes hauling slightly easier, so test it before #920's prices are set.

### Moving a whole home

**Keep it operator-only.** It swaps two 48 by 48 areas, works only in the Wilds, and undoing it discards every later change at both sites. Crash recovery is unverified (`docs/home-relocation.md`). It also shouldn't be an XP purchase: XP can't repair a mistake that size. If players need it, the best version is a rare settlement project with a preview, once #285 closes. Moving the arrival point with `home set` already covers the common need.

## 6. Earning and spending

### How fast XP arrives [Estimate]

Forge income alone, with a quarter of play at the forge and equipment that keeps pace:

| Play time | XP earned | What it means |
|---|---|---|
| 30 minutes | 1,250 | First real choice: perks or supplies |
| 2 hours | 10,000 | Every General perk is affordable |
| 5 hours | 42,000 | Powered workshop. The choice is gone |
| 10 hours | 121,000 | Automation running. XP is no longer scarce |
| 20 hours | 325,000 | Mature settlement |

**How far to trust this.** The rate model holds up against the one live reading I have: 236 XP a minute at Mining 5 with an iron pickaxe and no talents (#879 audit, revision `2b731895`), where the same formula gives 224. The table assumes better tools and talents, about 390 at that rank. A player still on an iron pickaxe should expect nearly double the times. At a tenth of play rather than a quarter, two hours earn 2,200. Contracts, harvests and building are left out and would add XP.

Earning is manual. Workers' mining gives you no XP, and overflow recycling pays at most 12 a minute **[Code]**.

### Five ways to play [Estimate]

"Useful set" is the breathing pair, Clear Water, Gentle Steps, High Step and both meal perks: 5,056 XP. That is my guess at a wanted set, not your list.

| Style | Useful set | All General | Spent at Ada's in 10 hours |
|---|---|---|---|
| Never uses the shop | 1.3 h | 1.9 h | 0 |
| Occasional: 10 casings an hour | 1.3 h | 1.9 h | 100 casings |
| Repeated: 50 casings an hour | 1.4 h | 2.0 h | 500 casings |
| Bulk: half of all XP | 2.0 h | 3.0 h | about 6,700 casings |
| Skips ahead: first 2,000 XP on machines | 1.6 h | 2.1 h | 2,000 XP of machines |

**The choice you enjoy between perks and supplies is real for one to three hours, then disappears.** Practice is separate throughout: shopping never lowers Mining marks. The indirect cost is only the forge time you spend earning XP, and that time also earns practice.

### Casings: fifty by hand, by XP, by machine

- **By hand:** 50 stripped logs, 100 andesite, 100 iron nuggets, then 50 applications. Perhaps 5 to 10 minutes with materials ready to gather; not timed.
- **From Ada, Normal:** 450 XP. About 6 forge minutes at Mining 1, 2 at Mining 4, 20 seconds at Mining 10 **[Estimate]**. Casings need Building 3 and one you've obtained.
- **By machine:** mixing alloy takes half the andesite and iron **[Code]**, and it runs without you after setup.
- **Difficulty:** Expert asks for 8 made and 675 XP. Extreme asks for 256 made and 900 XP.

**A machine: a second Integrated Kiln.** 128 XP on Normal, after building one. Its metal alone would cost 132 XP at Ada's ingot prices. So the shop sells it for less than its iron and copper, in about 36 seconds of forge work at Mining 4. Expert and Extreme don't sell it. This can't skip progression, since you need the first one.

### What harm would a restriction prevent?

Take a player who mines at the Cobbleforge all day and spends everything at Ada's. These are the ways it could go wrong:

| Possible harm | What I found | Real? |
|---|---|---|
| Skipping a required discovery | Coppermine's own machines unlock only after you've made that machine **[Code]**. A few basic Create parts, such as the Drill and Saw, unlock from an earlier step or skill rank. Casings need Building 3 and one you've held. Expert and Extreme also demand personal production, and don't sell most machines | **No** |
| A loop that funds itself | One exists: buy cobblestone, sift it by hand, earn back more than it cost. It nets at most 88 XP a minute at Mining 10; the forge pays 1,429 **[Estimate]** | **Exists, harmless.** It pays a sixteenth of ordinary mining |
| XP without playing | Workers' mining pays you nothing. Overflow recycling pays at most 12 a minute **[Code]**. But holding one button at a forge earned 2,444 XP in 15 minutes **[Live, #879, with an unbreakable test pickaxe]** | **Partly open.** It needs a player present, but perhaps not a player watching. A normal tool wears out; how soon that ends it is untested |
| Undercutting Expert's own goals | Expert holds back personal diamond finds until Mining 15, yet Ada sells unlimited diamonds and raw metals after the first one, for 72 XP a diamond **[Live, #879]** | **The one real conflict.** See below |
| Goods with no use | Ada doesn't buy anything back. The stockpile becomes machines, gear, buildings or gifts | **No** |
| Spoiling it for others on a server | A rank 6 miner could supply about 3,800 casings an hour. That helps a settlement. It might disappoint someone whose pride is the casing line | **Possible, unobserved.** For players to settle, not a price rule |
| Friends skipping discovery | On Easy and Normal, being handed an item counts as obtaining it, so it unlocks Ada's offer | Ordinary cooperation. Expert and Extreme still require their own production |

**The Expert question.** In #879 I suggested that Expert ask for some personal production before selling raw metals and diamonds, as it already does for casings. By your test I no longer recommend it by default. The player has already made the discovery; what they skip is running the line again. It matters only if Expert is meant to promise "your factory supplies your metal". If it is, that is a rule for Expert alone and should be stated to players. Easy and Normal need nothing.

**And where would we send them?** If they never wanted machines, a higher price doesn't lead to a factory. It leads to the same forge for longer. That adds repetition, which is what the shop exists to remove.

### The same attention, spent two ways [Estimate]

Assume 45 minutes to build and stock a line making 10 casings a minute, then five hours of play in all:

| | Mines all five hours | Builds the line, then does something else | Builds the line, then mines |
|---|---|---|---|
| Mining 4 | 7,200 casings | 2,550, **and 4¼ hours free** | 8,700 |
| Mining 6 | 19,000 | 2,550, and 4¼ hours free | 18,700 |
| Mining 10 | 47,600 | 2,550, and 4¼ hours free | 43,100 |

A skilled miner wins on casings, by a lot. The builder wins the afternoon: while the line runs, they can explore, fight, decorate, build the next line, or mine too. The line also keeps going next session. **The shop pays for the time you spend. Automation gives time back.** That difference survives at any price, so the two don't need balancing against each other.

What keeps automation attractive is having somewhere worthwhile to spend the freed time. That argues for effort on settlements, expeditions and building, not on Ada's prices.

### Three options

| | A. Leave everything | B. Small redesign (**recommended**) | C. Ambitious |
|---|---|---|---|
| Change | None | Return, growing breath, retire four command perks, short `/home`, prices shown at the Project Table | B, plus known enchantments (section 7) |
| Shop prices | Unchanged | Unchanged | Unchanged |
| Example | 50 casings: 450 XP | 50 casings: 450 XP, shown where you ran short | Rebuy an enchantment you've had: about 300 to 3,000 XP |
| Risk | General still runs out in hours | Someone misses a retired perk | A new system to audit, especially Mending |

**A restriction I drafted and withdrew.** Each part would keep today's price for the first 64 plus one for every one you'd made, then double. Your 50 casings would still cost 450 XP. But 1,000 casings for someone without a line would rise from 9,000 to about 16,800 XP. The only person affected is the dedicated miner, and the only effect is more mining. It fails your test.

**Reopen this only if** someone finds a loop that beats ordinary mining, a way to earn XP while away, or an offer that unlocks before its discovery. Fix that specific fault, not the prices. I would also reject daily limits, random stock, climbing prices and a general XP cut.

## 7. New uses for XP

1. **Return (`/back`)**, 1,024 XP. Section 5. Do this first.
2. **Enchantments you already know.** Once an enchantment level has been on your own gear, buy that exact one again at the Project Table. This is Ada's rule applied to enchanting: find it once by luck, never gamble for it again. It is optional, lasts for hundreds of hours because gear changes, and gives players who dislike commands somewhere to spend. A starting price is about 300 XP for a low level and 1,500 to 3,000 for a top one; a level-30 table enchantment costs 306 points today. Needs an audit of books, Mending and the Omni-Tool first.
3. **A remembered hand**, free. A new wand starts one size below the best you've ever trained. You lose the object but not the skill. It copies a size, never a block count, so crafting spares gains nothing.

Not recommended: buying settlement levels, building skills, practice or random crates with XP. The first three would let forge work replace the thing being practised.

## 8. Other games

| Source | The decision it creates | When it fails | For Coppermine |
|---|---|---|---|
| StoneBlock 2 ([forum, 2019](https://forum.feed-the-beast.com/threads/stoneblock-2.299906/)) | None: rewards are drawn for you | A player 10 to 15 quests deep got "another stupid invar hammer that I didn't need", and asked for a currency "at the decision of the player" | Matches your view. Keep the shop predictable |
| FTB Sky Adventures 1.5.0, Minecraft 1.12.2 ([page](https://www.curseforge.com/minecraft/modpacks/ftb-sky-adventures)) | Save or spend quest money in a reward store | The page gives no prices or complaints | **This is the nearest thing to Ada's shop, yet it disappointed you.** Choice alone isn't enough. My guess is that Ada works because you proved the item and earned the XP by playing |
| Satisfactory ([shop](https://satisfactory.wiki.gg/wiki/AWESOME_Shop), [sink](https://satisfactory.wiki.gg/wiki/AWESOME_Sink)) | Feed surplus to a sink, buy parts whose recipe you've unlocked | Coupon cost climbs steeply: 500 points at first, 211,250 by the 88th | Closest success outside Minecraft. The factory funds the shop there. Here your own play does, and I found no need to change that. Avoid the rising price |
| Factorio ([personal roboport](https://wiki.factorio.com/Personal_roboport), [mining research](https://wiki.factorio.com/Mining_productivity_(research))) | Build robots so you never place by hand again; endless research for surplus | Endless levels cost more for the same 10% | Convenience is made by the factory and worn. Endless ranks work there because +10% is noticeable across a whole factory |
| Tinkers' Tool Leveling, 1.10 to 1.12 ([page](https://www.curseforge.com/minecraft/mc-mods/tinkers-tool-leveling)) | Which modifier to add when a used tool levels up | Each level needs twice the XP of the last | Use earns the slot, you choose the effect. Supports the wand's few clear steps |
| Waystones ([rules](https://mods.twelveiterations.com/minecraft/waystones/guides/warp-rules), 26.4 docs) | Pay by distance: 0.01 XP a block, at most 27; 27 between worlds | 27 XP is about 20 seconds of forge work at Mining 1 and one second at Mining 10 | Don't charge XP per trip. It would be a nuisance early and nothing later |

mcMMO readies its mining ability with a right-click and a hit, not a command, according to a search summary of its wiki. The wiki page itself didn't load.

**Please confirm two things:** which StoneBlock you mean (there are at least four), and whether Sky Adventures is the 1.12.2 pack.

## 9. If you go ahead

**Saves**

- Keep every perk's internal ID so old saves still load. Hide retired perks; don't delete them.
- Wayback owners receive Return. Long Breath owners keep the ranks they bought.
- Refund the exact XP paid for Gather, Familiar, Trail, Ladder Grip and Conditioning. Hold it as a claim the player collects, since XP dropped into the bar can be lost on death. Pay it once per player, even after a restored backup.
- A full owner would collect 3,136 XP.
- Merged discipline masteries refund their practice, as a reset does now.

**Likely side effects**

- General becomes smaller, so it finishes sooner. That is acceptable only if known enchantments or something like it follows.
- Return makes hauling by hand easier. Home is already free, so the change is small; watch it when #920 is designed.
- Showing shop prices at the Project Table will raise shop use. That is the point of it.
- Retiring Gather leaves nothing for players without a belt.

**Leave alone:** shop prices and unlock rules, free and unlimited `home`, open travel between worlds until #913, separate practice and Minecraft XP, free discipline resets, wand sizes, High Step, Gentle Steps and XP loss on death.

## 10. Smallest test for each idea

| Idea | Test | Drop it if |
|---|---|---|
| Return | One evening of normal expeditions with Return in a test build | You use it on fewer than half your trips home, or mainly to haul |
| Mining without watching | Hold the button at a forge with an ordinary Omni-Tool and see when wear or hunger stops it | Not a feature test: if it runs for an hour untended, treat unattended XP as its own fault and leave prices alone |
| Growing breath | One Ocean start, first two hours | You buy Water Breathing before the second step |
| Retiring Gather and Trail | Turn them off for three sessions, note each time you miss them | You miss either twice |
| The shop needs no restriction | Play as a dedicated miner for one evening, spending everything. Note what you did with the goods and when you stopped enjoying it | You find a loop, a skipped discovery, or a server-mate whose work lost its point |
| Prices at the Project Table | Show the price without a buy button for one session | You ignore it |
| Known enchantments | A paper list: note each time you'd have paid, and how much | Fewer than two wishes in five hours |
| Fewer, clearer masteries | Mock up Building only and ask which rank you'd buy next | The choice still isn't obvious |

## 11. Not tested

- No long Survival playthrough. Hours are modelled; "enjoyable" is judgment throughout.
- Commands were tried by one single-player owner with cheats on. That ordinary players may use them comes from code. No second player or server.
- `home` was tried only without a founded home, where it refused. No real trip home or freight run was timed.
- Create's diving gear was read from recipes, not worn.
- Hand-crafting time for casings is a guess. Known enchantments are an untested idea with starting prices.
- The 45 minutes to build a line is an assumption. No line was built or timed.
- Installed mods' own player commands were not listed one by one.
- FTB, Waystones and wiki pages may describe other versions than 1.21.1. No source was found for Sky Adventures' prices or player opinion.
- #899's fix merged as #934 near the end. It changes metal demand, not these findings.

## 12. Handoff for Lumina

- **State:** research complete. Branch `claude/kind-cori-chj5pp`, no PR. No gameplay file changed.
- **Read first:** sections 1, 5 and 6. Then settle the decisions on #935 with Zeke.
- **Open conflict:** Expert's raw materials at Ada's (section 6). It needs Zeke's intent, not a calculation.
- **Challenge me on:** retiring Gather (his frustration may be with the command, not the ability), keeping unlimited breathing as a personal power, and my finding that the shop needs no restriction. The strongest counterargument would be an observed player whose enjoyment it damaged.
- **If approved, smallest first:** short `/home`; Return with Wayback's migration; retire the command perks with refunds; growing breath; prices at the Project Table. Each stands alone.
- **Don't start from this:** any shop restriction, home relocation, freight or enchanting. Each still needs a decision or an audit.
- **Related:** #913 and #920 for travel, #917 for building skills, #168 for buying shortages from a work order, #285 for relocation, #895 for wand repair.
