# Who is the surplus for? Second report on #935

**Research only. Nothing in the game changed.** This answers [Lumina's follow-up](https://github.com/zekenaulty/Coppermine/issues/935#issuecomment-8258988187) and Zeke's question about personal abundance and settlement demand. It builds on the [first report](progression-design-review-935.md). Where the two differ, this one is current.

Labels: **[Live]** seen in a disposable client. **[Code]** read in the source. **[Pack data]** counted from the files FTB publishes for each pack. **[Estimate]** calculated, with assumptions in the script. **[Judgment]** my opinion.

## 1. Short answers

1. **Abundance isn't the problem.** One modest production line outgrows one player's needs, and that is the reward for building it. What's missing is anyone else who wants the output. Residents buy raw materials, never finished parts, and a settlement delivery is eight items **[Code]**.
2. **The free-sheet path is real, but only on Easy.** 96 furnaces gave four copper sheets and unlocked them at Ada. On Normal, 256 furnaces gave none, because an existing filter blocks it **[Live]**.
3. **One small rule would close it without tracking where items came from.** Ada sells sheets once you have held one *and* a press you placed has made one. Create already records the second part **[Live]**.
4. **Use two travel records:** `/back` for the trip and `/back death` for recovery. Recovery is a one-time purchase (Zeke's decision), then free to use.
5. **Long Breath stays finite.** A full backtank is good for about 15 minutes, so diving gear remains the real upgrade.

## 2. Personal abundance and settlement demand

### What the game wants today

| Demand | Items | Time for one line making 600 an hour [Estimate] |
|---|---|---|
| One settlement delivery **[Code]** | 8 | Under 1 min |
| Raw materials for an Advanced Refinery | 213 | 21 min |
| Miller's cobble trade until it restocks **[Code]** | 384 | 38 min |
| A small job house, in blocks | 562 | 56 min |
| A 500-block road, three wide | 1,500 | 2.5 h |
| Dressing works template, in blocks (may include filler) | 6,144 | 10 h |

- The 14 industry contracts can each be claimed once **[Code]**. After that, the settlement never asks again.
- Residents buy cobblestone, gravel, wheat, coal, ingots, logs and saplings. None buys a sheet, shaft or casing **[Code]**. **A player who builds a parts line has made something nobody in the world wants.**
- Construction is already the best sink. Golems use real blocks from a drawer, 16 a trip **[Code]**. It is finite, visible and chosen by the player.

### What makes each step rewarding [Judgment]

| Step | Rewarding when | Goes flat when |
|---|---|---|
| Acquiring | It solves a problem you have now | The reward is random, or for a problem already solved |
| Producing | It gives you time back, and you can see it running | The only result is a larger number in a drawer |
| Spending | You choose between things you want, and the world looks or works differently after | Everything is affordable at once, or the only thing left is a distant trophy |

Personal use covers the first step and half of the second. Settlement demand can cover the rest: **your machine's output becomes somebody's road, workshop or trade.**

### What other games do

- **Anno 1800** separates needs that grow a town from optional luxuries. Its designers wrote that ["you are not forced to provide luxury goods"](https://www.anno-union.com/en/devblog-happiness/). Unhappy workers can strike, though, which I would not copy.
- **OpenTTD** towns ["grow very slowly even if no service is provided"](https://wiki.openttd.org/en/Manual/Towns), and faster with service. Extra deliveries add nothing. This is the closest fit: help speeds growth, neglect costs nothing.
- **Satisfactory** asks for [finished parts in rising amounts](https://satisfactory.wiki.gg/wiki/Space_Elevator), from 50 of one part to thousands of several. Each delivery opens new things to build.
- **MineColonies** residents [request what their jobs need](https://minecolonies.com/wiki/systems/request/), and some always have a request open. When nobody can fill one, they wait for the player. That turns abundance into errands.
- **Vintage Story** traders [restock every seven days](https://wiki.vintagestory.at/Trading) and can run out of money, so no single trader absorbs unlimited surplus.

### Rules I would hold to [Judgment]

1. **Neglect never hurts.** No decay, hunger or strikes. Unmet demand only means no extra growth.
2. **The player picks the project.** The settlement offers two or three, and nothing counts down.
3. **Any source counts:** mined, bought, hand-made or automated. Automation wins because it fills orders while you do something else.
4. **Don't pay XP per item.** At 1 XP each, an unattended line earns 600 XP an hour, 13% of forging at Mining 1. At 8 XP it matches forging **[Estimate]**. That would undercut active play and create the buy-and-sell circle Zeke disliked.
5. **Pay with things the settlement can do:** a new resident, a service, a building, a trade.
6. **Show it.** Goods should arrive and appear as walls, lamps and stock.

### Independent consumers and specialization

- If each resident used two to four finished goods a Minecraft day, 12 residents would take 72 to 144 an hour, 12 to 24% of one line **[Estimate]**. This gives a line a steady customer, but it doesn't use up a large factory. Projects have to do that.
- **Let settlements differ.** A quarry town could want tools and timber and offer stone. A mill town could want grain and shafts and offer casings. Then a second settlement is a new customer, and moving goods between them has a point. That is also the best future reason for freight (#920).
- **In multiplayer,** let players fill different lines of the same project, with each delivery credited to its sender.

### Three sizes

| | What changes | Good | Cost or risk |
|---|---|---|---|
| **Leave it** | Nothing | Safe | Parts lines keep having no customer |
| **Small: residents buy finished goods** | Two or three trades. For example, the Presswright pays one emerald for 10 copper sheets | Existing trades, stock limits and currency | Modest demand; needs a price check |
| **Medium: settlement projects** | Choose a road, house or workshop with a bill of 500 to 6,000 finished items, delivered by hand or from a drawer | Large, visible demand | Needs careful delivery accounting; overlaps #810, #871 and #872 |
| **Large: specialized settlements** | Different wants and offers, standing orders, trade between places | A long-term reason for industry and freight | Belongs in #810, after projects prove fun |

**Decided by Zeke: test one road project first.** I had suggested starting with resident trades; those now come later, if the road shows people want a customer. If they do, on the 10-sheet price: at eight sheets, buying from Ada (8 XP each) and selling for an emerald (64 XP) breaks even, and at six it pays. Ten loses 16 XP, so there is no loop **[Estimate, Normal]**. The other profiles need the same check, and so do any XP orbs the trade gives.

**Kept for later: residents buying from the player.** Zeke wants this possibility remembered, without harming villager trading, though he has never found that trading rewarding. Today Coppermine adds trades only to its own professions and leaves the ordinary ones alone **[Code]**. A later version should keep that boundary. It should also feel different from the trading screen: a resident asks for something they visibly use, and goods can arrive from a drawer instead of click by click **[Judgment]**.

**Smallest playtest:** give a player who already owns a parts line one road project needing 1,500 finished items. Do they redirect the line, build another, or ignore it? If they ignore it, larger demand won't help.

The road belongs with #871, which already plans a dirt path built through the blueprint and builder flow, with a hauler that benefits from it. This test adds one question: does a finished-goods bill give surplus a purpose? A dirt path can't answer that, so the test road needs manufactured materials. It stays optional: #871 says a settlement works before any road exists, and nothing may be gated behind a bridge.

## 3. Travel

**Home already works as you describe [Code].** Each player or team gets one homestead in each founded world: Sky, Stone, Ocean and Wilds. The game already remembers the last one visited, so `/home` can go there and `/home stone` can name one. Skip the short name if another mod already uses it.

### One command or two?

| Design | Problem |
|---|---|
| One record, latest event wins, as `/back` often works | Dying on an expedition erases the way back to it |
| Two commands, `/back` and `/recover` | Clear, but one more word to remember |
| **`/back` and `/back death`, separate records** | None serious; the death message can offer it as a button |

I agree with Lumina that the records must be independent. Minecraft already saves the death location, and it survives respawning **[Live]**.

### Return, `/back`

- **Unlock:** 1,024 XP, once. Wayback owners get it free.
- **Use:** one return for each trip home. Going home again makes a new record. That needs no cooldown or fee.
- **Harm if unlimited:** you could switch between two places forever, a free second home. With one use, you go home again first.

### Recovery, `/back death`

- **Use:** once per death, free, works at zero XP.
- **Unlock: a one-time purchase. Zeke decided this** after the first version of this report, which argued for free. The price is **256 XP**, also his decision: about three minutes of forging at Mining 1 **[Estimate]**.
- **Save the death location before the purchase too.** A player who dies first can then earn the XP, buy recovery and still use it for that death. Minecraft already keeps the location.
- **It replaces the walk, not the danger.** You arrive with what you respawned with, and dropped items keep their normal timer.
- **Unsafe spots:** search nearby for solid ground with headroom and no lava. After a void or deep lava death, offer the nearest safe place, or refuse and keep the record.

### Named destinations

| Way to charge | Effect |
|---|---|
| Free and unlimited | Roads, trains and settlements lose their purpose |
| Cooldown | You wait, with nothing to decide |
| **Buy each destination, rising price** | A real choice about where your second base is |
| Buy, plus a small fee per trip | Adds a decision to repeated trips |

- **Suggested start:** 512, 1,024 and 2,048 XP for three. Marking one means visiting it. Moving one costs half.
- **Test without a fee first.** Add 32 XP a trip only if people commute constantly. That is under half a minute of early forging, and a 1,500-block sprint takes about 4.5 minutes **[Estimate]**.
- **Limits:** the player's own claims or unclaimed land, never dungeons or the fold gallery. Check permission again on arrival.
- **Earned worlds (#913):** a destination must never open a world the player hasn't earned. Check on every trip, not only when it is marked.
- **Freight:** a trip carries at least 2,304 items, and up to 9,216 with a belt. Three free destinations would be a private freight network. **Decided by Zeke: named destinations wait for #913.** Return and Recovery don't depend on it.

Moving a whole home stays separate.

## 4. General skills

- **Retire Gather, and Familiar with it.** Familiar needs Gather rank 1, so it can't stand alone **[Code]**. Refund 1,152 and 384 XP.
- **Who loses something:** players without a belt. A belt costs 4 copper, 3 leather and a string, or 48 XP later. Leather is the hard part in Sky and Stone starts. **Test the first two hours there before removing Gather.**
- **Trail: I'd still retire it** and refund 512 XP. The map covers deaths and waypoints. Trail adds only a bearing to a thrown item, for five minutes. Keep it if anyone in testing buys it twice.
- **Hold refunds as a claim** the player collects, once per player. XP put straight into the bar can be lost on death.

## 5. Breathing

| Setup | Air |
|---|---|
| Nothing | 15 s **[Live, first report]** |
| Long Breath 3 | 26 s **[Live, first report]** |
| Diving helmet and full backtank | About 15 min. It used 24 of 900 units in 23 s, and the player's own air stayed full **[Live]** |

A perk can grow a lot without touching the gear: even 60 seconds is a fifteenth of a tank.

- **Buy Long Breath once, for 64 XP.** It starts at +25% and reaches +50% and +75% through diving.
- **What counts:** a dive that uses at least half your air and ends back at the surface. The first few each day count fully, then less.
- **Idle training:** standing in a pool gives nothing until you surface. A machine could still bob a player up and down, but the cap is 26 seconds, so there is little to win.
- **Show it:** "Long Breath: 19 s, 12 dives to the next step."
- **Existing owners:** keep the Long Breath rank they bought. Refund 1,536 XP to Water Breathing owners when it goes. This replaces my earlier advice to keep that perk.
- **Reason to buy gear:** 26 seconds is a quick salvage. Fifteen minutes is building underwater.

## 6. What the other packs actually do

FTB publishes each pack's files, so I counted instead of relying on reviews. These are the latest listed releases, which may differ from the ones Zeke played.

| Pack | What I found [Pack data] |
|---|---|
| [StoneBlock 3 1.11.7](https://api.feed-the-beast.com/v1/modpacks/public/modpack/100/100638) | **315 of 334 quest rewards are random** |
| [Sky Adventures 1.5.1](https://api.feed-the-beast.com/v1/modpacks/public/modpack/33/100183) | 14 repeatable quests sell goods for cash. The 31-offer store runs from $5 chickens to a $20,000 tome |
| [Sky Odyssey 1.5.2](https://api.feed-the-beast.com/v1/modpacks/public/modpack/8/100103) | **255 of 311 shop offers cost 3,750 coins or less**, about the average of the most common quest payout. Only 35 cost up to 50,000. The other 21 are mostly creative items, up to 500,000 |
| [StoneBlock 4 1.27.0](https://api.feed-the-beast.com/v1/modpacks/public/modpack/130/100694) | Rewards are mostly fixed coins, usually 5 or so. Its 381 shop offers open in stages and cost 23,820 for one of each. Quests outside the creative chapter pay 16,619 |

- **StoneBlock 3 matches Zeke's memory.** One [player's write-up](https://orian34.github.io/travelogues/posts/stoneblock3/) missed rewards "relevant to the quests" and found that random ones "really made progress awkward".
- **Sky Odyssey explains the circular feeling.** One quest can buy a finished endgame armor piece for 2,500 coins, so early choices don't matter. Then the middle is nearly empty until items costing 150,000 or more. Selling fluids pays 20,000 to 150,000 a time, so the loop is: sell, save, buy a trophy.
- **StoneBlock 4 lost Zeke before its shop appeared.** He found the linear story dull and quit when he had to brush blocks by hand. A crude brush is in the pack's Getting Started quests **[Pack data]**. The lesson isn't about currency: **a required chore at the start can end the game for a player, however good the later systems are.** I found no brushing in Coppermine's code, docs or data. Its shop-only items are also worth avoiding.

### What each shop solves

| When | Sky Odyssey | Ada today | What Ada should aim for |
|---|---|---|---|
| First currency | Nearly everything | A part you are missing | Same |
| Middle | Little new | Casings and parts you have already made | Same, shown where you need them |
| Late | Creative items | Little | Known enchantments, a few services, settlement help |

**Ada's strength is being predictable.** You make casings by hand, get tired of it, and buy the next fifty. Keep that. Two additions:

1. **Prices at the Project Table.** Beside a missing part, show "Ada: 9 XP". You buy because you're building, not browsing.
2. **Known enchantments** you have already found, as a lasting use for XP.

No new currency is needed. XP covers personal convenience, and emeralds cover trade with residents.

## 7. Discovery and sheets

### What I reproduced [Live]

| Test | Result |
|---|---|
| Easy, Building from zero, crafting only furnaces | Four free copper sheets within 96 furnaces (768 cobblestone). Ada then sold sheets for 7 XP |
| Normal, Building 14, 256 furnaces | Shafts, cogs, torches and alloy. No sheets; Ada stayed locked |
| Sheet given directly | Unlocks at once |
| Record removed, then rejoined holding a sheet | Unlocks again |
| Sheet only in a chest | Stays locked, even at the shop |
| Sheet taken from the chest | Unlocks |
| Press placed by hand makes a sheet | Create records it for the player who placed it |
| Press placed by command, as in a generated building | Makes the sheet, records nobody |

Each furnace run was done once and gifts are random, so 96 is an example, not an average. My drop test was inconclusive: the unlock had already returned before I picked the sheet up. The code also unlocks on pickup.

**Normal isn't fully closed.** The quest "A glint in the ballast" gives one copper sheet, some loot chests hold sheets, and a Presswright sells them **[Code]**. Any of these unlocks Ada for good. Quest rewards doing so is exactly what Zeke ruled out.

### Two ways to fix it

| | Ignore rewarded items | **Ask for one pressing** |
|---|---|---|
| How | Mark each rewarded sheet and don't count it | Ada needs a sheet held and one made by your own press |
| Relog, chests, dropping | Marks must survive all of them | Doesn't matter |
| Side effects | Marked sheets won't stack with normal ones | None found |
| Gifts, loot, trades | Each needs its own rule | You can use them; they just don't open the shop |
| Shared workshop | Unclear who earned it | Counts for the placer; I'd let the whole team share it |
| Existing saves | Old sheets have no mark | Anyone already unlocked stays unlocked |

**Decided by Zeke: ask for one pressing,** for sheets only. It isn't a workshop test, because the first sheet from your own press counts by itself. Create calls it "Bonk!". Pressing any sheet would cover every sheet you have held.

- **Harm prevented:** a cobblestone gift or quest reward permanently replacing the first machine that matters.
- **What the player does instead:** uses the free sheet, builds a press, makes one sheet, then buys as many as they like.
- **Don't use the existing Resonance quest step alone.** It needs earlier fieldwork and a deliberate inspection, which would be a manual test.
- **Check first:** the player must be present when the press runs, and Press Golems need their own credit.

Don't extend this to other parts yet. Shafts and casings are made by hand anyway. Expert stays open, as you asked.

## 8. Restrictions checked against "what harm?"

| Restriction | Harm prevented | What the player does instead | Verdict |
|---|---|---|---|
| Sheets need one pressing | Skipping the first press forever | Builds a press | Do it |
| One `/back` per trip home | A free second home | Goes home again | Do it |
| One recovery per death | Little; it keeps the record simple | Walks | Do it |
| Fee each time you recover | None found | Gets stuck when broke | Don't |
| Travel cooldown | Commuting | Waits | Don't |
| Rising price for destinations | Private freight network | Chooses one place, uses roads | Later, with #913 |
| Shop purchase limits | None shown | Repeats crafts by hand | Don't |
| Residents paying XP per item | Would undercut mining | Sells for emeralds | Never pay XP this way |

## 9. Not tested

- No long play session, multiplayer, or second player using a shared press.
- Enjoyment. The settlement ideas are design judgment, supported by numbers.
- `/back`, destinations and projects don't exist yet, so nothing about using them is measured.
- Claiming the ballast quest reward by hand; its unlock comes from the code.
- Shop use in the other packs. I read their files; I didn't play them.
- Captain of Industry, a good comparison, because its wiki pages had moved.

## 10. Decisions for Zeke

1. **Decided:** recovery is a paid unlock at 256 XP.
2. **Decided:** Ada sells sheets only after your own or your team's press has made one.
3. **Decided:** the first settlement test is one road project.
4. **Decided:** named destinations wait for #913.
5. **Answered:** StoneBlock 4 lost Zeke to a linear story and early brushing, before he saw the shop.

## 11. Handoff for Lumina

- **Settled by Zeke:** Gather retires; breathing stays finite; return and recovery both wanted, with recovery a paid unlock at 256 XP; sheets at Ada need one pressing; home travel stays free; short aliases approved once details are final; no blanket Expert rule; no shop limits.
- **I agree with you on:** separate records, 1,024 XP for Return, no fee on recovery, retiring Familiar.
- **Recovery unlock:** Zeke chose a paid unlock, as you proposed, at 256 XP.
- **Order I'd use:** pressing rule, then Return and Recovery, then Long Breath with refunds, then Table prices, then the road project test.
- **Nothing here is approved for implementation.**

## 12. Evidence

- [Live results](../evidence/progression-935/live-followup.json), [pack counts](../evidence/progression-935/packs.json), [calculated tables](../evidence/progression-935/model.md).
- Rebuild the tables with `python3 scripts/progression_model.py`.
- Client: disposable, one player, built from `916379af`. Main has since moved, but the skill, gift and shop files used here did not change.
