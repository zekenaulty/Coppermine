# Does Coppermine teach, or does it steer? Third report on #935

**Research only. Nothing in the game changed.** This follows Zeke's account of leaving StoneBlock 4 in the first hour, and his direction that villagers stay optional. Earlier reports: [first](progression-design-review-935.md), [second](progression-followup-935.md).

Labels: **[Code]** read in the source or data. **[Pack data]** counted from the files FTB publishes. **[Page]** read on the mod's own page. **[Search]** from a search summary only. **[Judgment]** my opinion. Nothing here was played for this report.

## 1. Verdict

**Mostly yes: Coppermine teaches what is possible and leaves the player free to choose how.** The quest book is open, and quests don't lock crafting. I found three places that steer too hard, and one gap in the "no villagers" promise:

1. **The kiln demonstration accepts one exact build,** and 13 plans sit behind it.
2. **Guided workshops need exact layouts.** Your own design can't yet count as a workshop.
3. **The press demonstration waits on two unrelated tasks.**
4. **Workshop designs can only be learned from a villager.** A player with no residents can build the machines, but never gets the workshop guides, upgrades or tiers. #875 is the fix, and it matters more than its place in the backlog suggests.

The largest future risk is #913, earned travel. It could take away freedom the game has today.

## 2. Three packs, three different failures

| Pack | What went wrong for Zeke | When | What it warns us about |
|---|---|---|---|
| StoneBlock 3 | Random rewards that didn't fit what he needed | Along the way | Rewards |
| Sky Adventures and Odyssey | Earning and selling became a circle with little worth buying | Middle | Economy |
| **StoneBlock 4** | **Brushing blocks one at a time, and progression on rails.** The story didn't make up for it | **First hour** | **Chores and freedom** |

Zeke never saw StoneBlock 4's economy, so nothing here should be read as his view of it.

**The pack's files match his experience [Pack data].** Quests that can be started without finishing another:

| | Quests | Open from the start | Typical step | Longest chain |
|---|---|---|---|---|
| StoneBlock 4, whole book | 942 | 284 (30%) | 4th | 100 |
| StoneBlock 4, Getting Started | 38 | **1** | | |
| StoneBlock 4, five main World Engine chapters | 154 | **0** | | |
| **Coppermine, whole book** | 185 | 58 (31%) | **2nd** | **8** |

StoneBlock 4 is about as open overall. **The rails are where every player begins:** one entry point, and the brush quest grants the first story stage. A share of open quests is not enough; the opening and the main path have to be open too. In Coppermine, 13 of 14 chapters can be started directly. Only Resonance cannot.

## 3. Coppermine's five risks

| Risk | Today | Level |
|---|---|---|
| Quest dependencies | Shallow, and quests don't lock crafting | Low |
| Commissioning tests | 60 plans need a demonstration. Most are fair; two are too strict | **Medium** |
| Prescribed construction | Workshops need a set layout | **Medium** |
| Mandatory workshop progression | Workshop tiers are optional; machines work without them | Low, but closed to players without villagers |
| Repetitive early actions | Short and can be automated; some long optional grinds | Low to medium |

### Commissioning tests

All 60 Project Table plans need the player to show something working first **[Code]**. They cover Coppermine's compact and upgraded machines, so **the ordinary Create version can always be built and used without a test.** That is the right place for a gate: you earn the small version by running the big one.

What matters is whether the test asks for a **result** or an **arrangement**.

| Demonstration | Plans | What it accepts | Verdict |
|---|---|---|---|
| Solar heat | 18 | Any solar setup that gets hot enough | Good |
| Gear train | 14 | Any drive containing a two-stage speed-up | Good. Zeke asked for this in #268 |
| **Kiln** | 10, plus 3 golems through the Gardener | Only a furnace over a downward hopper over a single chest. It must be loaded with cobblestone, empty below, and inspected **before** it runs | **Too strict** |
| Mill, crushing, washing, blasting | 8 | Any layout. The machine remembers; read it later | Good |
| Four water wheels | 7 | Any arrangement at the exact target speed, with water wheels only | Fair, since the plan packs that same set |
| **Press** | 3, plus Ada's basin and depot | Any turning press with a copper sheet, but only after the kiln **and** survey | **Wrong prerequisite** |
| Freight, survey, first Gardener | 5 | The act itself | Good |

Some plans need more than one demonstration, so the rows overlap.

**Suggested changes [Judgment]:**

- **Kiln:** accept any furnace, blast furnace or smoker whose output moves into storage by itself, using a hopper, chute, funnel or conduit. Any smelted item counts. Recognize it afterwards, with no inspection first.
  - **Harm prevented by keeping a test:** skipping the idea that a batch can run while you do something else.
  - **What the player does instead:** automates smelting their own way.
- **Press:** drop the kiln and survey requirement. A working press proves a working press.
- **For every future test:** ask for a result, accept any arrangement, count work already done, and never ask twice.

**We already have the precedent.** After Zeke's playtest, #887 removed the Test button from workshop upgrades and let players keep better drives. #891 let the Omni-Tool rotate machines earlier. The kiln should follow the same rule.

### Prescribed construction

- Commissioned buildings are checked block by block, and mismatches are reported by coordinate. Some materials are flexible **[Code]**.
- Players can save their own designs, but a saved design isn't recognized as a workshop **[Code]**. #873 is where that would be decided.
- **A blueprint is good teaching when it's one answer. It becomes rails when it's the only answer that counts.**
- **Suggestion:** a workshop is any marked space where the right machine is powered, reachable, and has input and output. The blueprint stays as the easy way in. That is #873 with #903, and I'd raise both above new building tiers.

### Repetitive early actions

| Action | Cost | Way out |
|---|---|---|
| Hand sifting | 4 cobblestone every 2 seconds, with a guaranteed iron nugget and andesite. One iron ingot is 36 cobblestone and 18 seconds **[Code]** | Millstone, then powered screens |
| Mining at a Cobbleforge | About 13 minutes of holding the button to reach Mining 5 (#879) | Optional; drills make cobblestone |
| Hand cranks | Turning until each batch finishes | Water wheel |
| Expert redstone | About 900 milled deepslate; 170 to 209 minutes on one slow Millstone (#432) | More stones or a faster shaft |

- **Sifting is our closest thing to brushing.** The difference is a guaranteed result, more than one block at a time, and a quick replacement. Keep all three.
- **The Expert redstone wait is the one to watch.** It runs unattended, but a player who doesn't think to add a second Millstone just waits.
- **Rule of thumb:** no required hand action should last more than two minutes before the player can automate, skip or choose something else.

## 4. Settlements without villagers

Zeke's rule: a player can found a settlement and never have a resident.

| Needs a villager today **[Code]** | Another way? |
|---|---|
| Learning any workshop or public-works design | **None.** Designs are learned when a resident accepts the first one |
| Workshop guide, saved identity and tiers | **None,** because they start from a learned design |
| Jobs on a noticeboard | **None.** The board needs a village and a resident |
| Crop Pot, Tree Pot, flax seeds, Work Belt at Ada | Yes, all can be crafted |
| Finding flax while harvesting | None, but flax seeds are cheap to craft |
| Industry contracts | None, and that's fine. They are jobs for residents |

**Recommendation:** pull #875's first step forward. A home noticeboard offers the starter designs with no village and nobody to ask. Residents then add trades, company and extra pay. They never hold the key.

**A test for every settlement feature:** *does it work with zero residents?* If not, it needs a player or golem route, or it must clearly be a resident-only extra.

## 5. What MineColonies and the Kingdoms mods show

### MineColonies

Its loop: found a colony, build the Builder's Hut, then ask the builder for everything else and supply what they request.

| Its choice [Page] | Effect | Coppermine |
|---|---|---|
| ["Before you build any other building, you must build the Builder's Hut"](https://minecolonies.com/wiki/buildings/builder/) | One required start | You can build by hand from the first minute |
| The builder can't raise a building above their own hut's level, and does one job at a time | You wait for one worker | Several projects are already allowed at once (#902) |
| [At zero food a citizen "will stop working"](https://minecolonies.com/wiki/needs/food/) | Upkeep before progress | None, and none should be added |
| Residents become [less happy each night](https://minecolonies.com/wiki/needs/happiness/) if homeless, sick or unemployed | More to manage | None, and none should be added |
| Workers request what they need | Clear needs | Worth borrowing, as information instead of a duty |

**Zeke isn't alone.** [SlimColonies](https://www.curseforge.com/minecraft/mc-mods/slimcolonies) is a version of MineColonies that removes happiness, raids and disease. It calls itself "a streamlined MineColonies fork without the babysitting." That is the fork's own marketing, but someone cared enough to do the work.

**The speed problem could reach us by another route.** Our golems carry 16 blocks a trip and need the player nearby. If a road or large building depends on them alone, we will have rebuilt the slow builder. **The player must always be able to help, and helping must be faster than waiting.**

### Kingdoms

I found no mod called just "Kingdoms". Zeke says it's probably **Tale of Kingdoms**, and remembers it for upgrading castles.

- The original was discontinued, and its developer let others update it, according to the [FTB wiki](https://ftb.fandom.com/wiki/Tale_of_Kingdoms) **[Search]**.
- [Tale of Kingdoms 2](https://www.technicpack.net/modpack/152-tale-of-kingdoms-2.111087) is listed for Minecraft 1.5.2 **[Search]**. I found nothing saying why it stopped.
- [A revival](https://www.curseforge.com/minecraft/mc-mods/tale-of-kingdoms-a-new-conquest) says "currently we are in alpha" and supports only the first kingdom tier. Its last file is from September 2024 **[Page]**.

**What I take from it [Judgment]:** a kingdom is a very large promise. The revival has reached only its first tier, and I saw no newer file. #810 is safer when each piece is fun alone, as the road test would be, and doesn't depend on a later kingdom to make sense.

- [Players asking for its return](https://www.minecraftforum.net/forums/mapping-and-modding-java-edition/minecraft-mods/requests-ideas-for-mods/2805579-1-11-2-tale-of-kingdoms-reboot-revive-remake) remembered a castle full of people to trade with and villages to save. One said the person reviving it had quit modding **[Page, players' claims]**.
- I couldn't find how its castle upgrades worked or what they cost. Zeke's memory is the best source for that.

**Worth keeping from it [Judgment]:** seeing your own place visibly grow, one stage at a time. Our workshop tiers and the road project can give that feeling without a required castle.

[Millénaire](https://www.curseforge.com/minecraft/mc-mods/millenaire) is still updated. Its villages build themselves and the player trades with or helps them. That is a good model for optional residents: life that goes on without needing you.

## 6. The backlog, checked for freedom

| Work | State | Effect on freedom | Suggestion |
|---|---|---|---|
| #887, #891, #883, #905 | Main fixes delivered | **Better:** no Test button, earlier rotation, clearer upgrades and quest actions | Use as the standard |
| #902 | Partly delivered | **Better:** separate projects | Continue |
| **#875** first homesteader | Backlog | **Better:** play alone, invite people later | **Move up** |
| **#873, #903** own designs, redesign, relocate | Backlog | **Better:** your design can count | **Move up** |
| #912 choice of start | Deferred | **Better** | Keep |
| #869 landmarks | Ideas | **Better:** building for its own sake | Keep; don't attach bonuses |
| #871 roads | Backlog; first settlement test | Good if optional | Must work with golems and players alone |
| #870, #872, #818 hut, table, priorities | Backlog and in progress | Neutral; could become managing | Show sites with no residents. Never require a hut to build |
| #258 job board | Backlog | Neutral | Tiers may order jobs, not lock basic designs |
| #917 building skills | Backlog | **Risk:** repeating work to level a building | Small bonuses only. Never a requirement for a tier |
| **#913** earned travel | Deferred | **Highest risk:** removes freedom players have now | See below |
| #268 gear train | Lesson delivered | A gate, but any drive counts | Keep |
| #938, #939 workshop shafts | Open bugs | Exact layouts are harsher when the guide is wrong | Fix before adding layouts |
| #937 spare nugget reserve | Open PR | Neutral | None |
| #916, #920 power choice, freight | Backlog | Better if optional | None now |

**On #913:** the harm it prevents is real. Leaving at once lets a player skip building local supply. But one required machine would put the whole game on rails. **Offer several ways to earn the trip,** such as a production milestone, an exploration find or a purchase. Keep an unrestricted start as an option, and finish #911 first so a gate can't strand anyone.

## 7. Rules for new progression [Judgment]

1. **Ask for results, not arrangements.**
2. **Offer an example, and accept other answers.**
3. **Gate the convenient version, never the basic one.**
4. **Count what the player has already done.**
5. **Two ways forward at every point,** above all in the first hour.
6. **No required hand action over two minutes** without a way out.
7. **Everything works with zero residents.**
8. **Story explains. It never blocks.**
9. **Helping beats waiting.**

## 8. Smallest tests

| Question | Test | Bad sign |
|---|---|---|
| Is the opening on rails? | One hour from a new start with the quest book closed | The player is stuck, or two players do the same things in the same order |
| Is the kiln too strict? | Ask a player to automate smelting without showing the design | It works, and the game doesn't count it |
| Can you live without villagers? | Three hours, no residents | "I can't get workshops" |
| Is sifting our brushing? | Time each long hold in the first hour | More than two minutes, or a sigh |

## 9. Not tested

- The first hour wasn't played for this report. The table above is the check that matters most.
- Whether holding the button repeats sifting smoothly comes from the code, not a live run.
- MineColonies' build speed. I read its pages, not its code, and parts were cut off.
- Quest chains count direct links only, in both packs.

## 10. Zeke's decisions

1. **The kiln demonstration accepts any automated smelting.**
2. **A player's own design can count as a workshop** (#873, with #903).
3. **The home noticeboard (#875's first step) comes before the road test.**
4. "Kingdoms" is probably Tale of Kingdoms: a very old mod about upgrading castles that eventually failed, and was very good for its time.

5. **A working press counts by itself.** The kiln and survey are no longer needed first. Opening the freight line checks for them separately, so that step is unchanged.

6. **Death location, for later.** Lumina recommends saving the last death location before Recovery is bought, separately from ordinary Return. A failed recovery keeps the destination.
7. **The road, for later.** About 1,500 items stays an experimental target. Costs should come from what is physically built.

Lumina finished the design review. The first group, covering kiln, press and sheets, is implemented on this branch for review.

## 11. Handoff for Lumina

- **From Zeke:** StoneBlock 4 failed on chores and rails, not economy. Villagers, hunger and happiness are never requirements. A settlement can have no residents. Don't copy MineColonies' loop.
- **Correction:** earlier notes grouped StoneBlock 4 with reward problems. Please separate them.
- **Order:** Zeke put #875's first step before the road test. I'd fit the kiln rule first, since it's small, and #873 with #903 between them.
- **Hold:** #913 until it has several routes, and #917 until its bonuses are clearly optional.
- **Only the kiln, press and sheet group is approved for implementation.** Travel, workshop registration, the road and skill changes wait.

## 12. Evidence

[Quest and plan counts](../evidence/progression-935/freedom.json) from `python3 scripts/progression_freedom.py`, [pack counts](../evidence/progression-935/packs.json), and the issues linked by number. Code read at `4cd1b38`; `main` had not moved.
