# Pistol slaying mastery verification

This implements [issue #100](https://github.com/zekenaulty/Coppermine/issues/100) through
[PR #101](https://github.com/zekenaulty/Coppermine/pull/101). The
[player and integration guide](../../pistol-slaying.md) explains the progression curve,
eligibility, item ownership and concurrent ammunition boundary.

## Native behavior

**30 distinct focused GameTests passed** in a real integrated Minecraft 1.21.1 /
NeoForge 21.1.268 client, using the disposable **Flintlock Pistol Review** world.
This is a focused regression run, not a claim about the complete repository suite.

The [initial run](native-tests-initial.json) contains 29 passing cases: eleven new
mastery cases and eighteen existing pistol, equipment, Marksmanship and passive-skill
integration cases. Each receipt includes the actual `/test run` command and its native
log excerpt. The [selection](test-selection-initial.json) and
[initial source hashes](tested-sources-initial.json) identify their exact inputs.

The separately compiled [totem case](native-tests-totem.json) passed after an orderly
client restart. It consumed a real Totem of Undying, observed resurrection with no
slaying reward, then verified that a subsequent real death awards exactly one kill.
The [final source hashes](tested-sources-final.json) pin this final client. Between
the two runs, the only production changes were the tooltip ledger hint's gray color
and shorter wording; the additional test method supplies the totem scenario.

| New coverage | Observed result |
| --- | --- |
| Paid belt reload, native trigger and projectile collision | One round and one wear are charged by firing; the correct pistol receives the kill, and existing player/item practice is credited once |
| Species and progression curve | Creeper, zombie and skeleton records remain independent; triangular milestones and the 20% cap hold |
| Shot save/load, weapon growth and hand swaps | Damage retains the firing pistol's launch rank; the replacement weapon gains no equipment credit |
| Late death cancellation and retry | No reward from a canceled death; a later legitimate death still counts |
| Native resurrection | A consumed totem prevents slaying credit without exhausting a future valid kill |
| Canceled, shielded and absorbed damage | Ordinary defenses remain in charge; nonlethal hits earn no slaying kill |
| A different finishing damage source | Earlier pistol damage does not claim an environmental kill |
| Passive mobs | They develop their own species record without generating hostile-only player or general pistol practice |
| Allies, owned pets and Copperline workers | They do not develop slaying mastery |
| Creative, spectator and fake-player provenance | Ineligible shots cannot become training shots through later mode changes |
| Saved corpses and synthetic duplicate death callbacks | No duplicated or unwitnessed kill reward |
| Repair, fittings, investment, naming and item serialization | Slaying history, UUID, paid chamber, name, enchantments and foreign data remain with the same pistol |
| Fresh, legacy and malformed state | Read-only inspection remains read-only; counters/ranks remain bounded; old shots gain no retrospective snapshot |

## Actual player controls, presentation and persistence

The native client review used real loading, release and firing inputs. One supplied
QA Husk was set to one health for a bounded kill demonstration. The base pistol
earned its first Husk kill from that shot and displayed the new rank-one, +2% notice.
The observation records distinguish an earlier aim/setup miss from the successful
shot; ammunition and wear account for both.

The world was saved and the client shut down cleanly. Reopening the same disposable
save retained the base pistol's UUID, `FlintlockMastery` Husk kill, four general
pistol practice, four Marksmanship marks, remaining belt ammunition, wear and
currency. The full ledger still showed Husk rank one and one of three kills toward
rank two. This is an actual save/reopen observation, alongside the native item and
projectile serialization cases above.

A **separate supplied inspection pistol** carried rank ten, sixteen copper investments,
all three existing fittings and nine seeded species records. Its ordinary tooltip
shows the strongest three records; Shift shows six with current and next kill totals.
Both fit the tested 1280 × 800 window at GUI scale three (427 × 267 logical pixels).
The final shorter ledger hint is readable and fits one row. The full ledger displayed
eight records on page one; a real click on its navigation link opened page two and
its remaining Cow entry, with a link back to page one.

These supplied inspection histories prove rendering and navigation, not the time
needed to earn those ranks in Survival. No headshot or Enderman collision change was
part of the review.

### Captured views

![The fully fitted inspection pistol's expanded slaying tooltip](mastered-tooltip.png)

![The legitimately earned Husk rank remains visible after save and reopen](earned-ledger.png)

The [native observation receipt](native-review.json) lists the precise state readbacks,
input traces, screenshots and comparison fields. Native window captures supply visual
evidence; the existing test capture hook records GUI state before all tooltip text has
flushed, so its pre-flush screenshots are not used as the rendered-tooltip evidence.

## Release and source boundary

The ordinary `-Pdemo -PcopperRelease build --offline` build passed in 27 seconds.
The resulting JAR passes ZIP integrity checks. All **1,075 production class files**
match the final native-client compilation byte for byte, the language resource matches
source, and no testmod classes or test-only resources are packaged. Artifact identity
and checks are recorded in [release.json](release.json); the changed implementation
and test source are pinned in [source-snapshot.sha256](source-snapshot.sha256).

The work starts from main `e088023ea8e988e24f4f9936eb52366a1de93aae`. Its implementation
uses two new production classes and added language keys. Existing firearm, projectile,
material, ammunition, fitting, recipe, model and player-skill implementation files are
untouched. Unpublished metal/ammunition work is outside the tested source.

The original live player save and installed client were not used. The records establish
the source behavior, tested client presentation and release contents; they do not claim
installation or a complete long-term Survival balance run.
