# Clockwork armor and Work Belt — validation receipt

## Source and integration

The native visual review used published source
[`17dda05d`](https://github.com/zekenaulty/Coppermine/commit/17dda05d0c2ee68908668047dd04862dbba89dda),
whose tree is identical to the tested local source `d352ed7165b3fbafd2b25ab97ae9f8977868f596`.
[source-pin.json](source-pin.json) records the exact commits, trees and subsequent integration.

While the armor review was finishing, the village job houses merged to main in
[`a99b0306`](https://github.com/zekenaulty/Coppermine/commit/a99b0306314e4624e2ce34d1ef415b8a53e97cd2).
They were integrated without conflict. The only shared language-file edit retained both sets of keys.
The combined source is
[`bc7c4b6e`](https://github.com/zekenaulty/Coppermine/commit/bc7c4b6e6032154276e2b513a6326ce5585cc5a8).
Its only changes after the integrated test source are one English JEI explanation and the matching
guide sentence: worn armor loses armor/toughness/fitting bonuses, while retained enchantments still
follow vanilla rules. No gameplay or rendering code changed after that test source.

Later evidence changes do not alter production behavior. The player-facing explanation, stage
thresholds, fitting limits and repair instructions are in [clockwork-equipment.md](../../clockwork-equipment.md).
Defense talent values and prices are in [skill-trees.md](../../skill-trees.md).

## Automated gameplay and authoring

[validation.txt](validation.txt) preserves the actual run summaries and hashes of the full local logs.
The feature adds 22 GameTests: eight armor-progression cases, four Defense-passive cases, seven Work
Belt consolidation cases and three appearance cases. The original feature suite passed all 753 tests.
The integrated run passed **all 758 required tests**, including the five newly merged village-job tests.

Coverage includes actual hostile damage and absorption, separate player/item XP, the last usable
armor hit, repair after rank growth, saved fractional wear/XP, compatible paid fitting installation,
Defense purchasing/refunds, conditional armor bonuses, unchanged appearance identity, complete
legacy contents, oversized/unsupported payload refusal, reserved metadata isolation and native
merchant payment/state preservation.

Commands used with Java 21 and the locally cached Gradle distribution:

```sh
gradle --offline --no-daemon --console=plain --max-workers=2 \
  --project-cache-dir .gradle/copper-tests -Pdemo -PcopperTests runGameTestServer
python3 scripts/art/clockwork_armor.py --check
python3 scripts/quests.py check
gradle --offline --no-daemon --console=plain --max-workers=2 \
  --project-cache-dir .gradle/copper-release -Pdemo -PcopperRelease jar
git diff --check
```

The armor authoring check matched all 149 deterministic resources. Quest checking reported 14 chapters,
94 native journal entries and 115 generated files. GameTests and the native client ran sequentially,
using isolated test/release project caches; neither uses a player's existing game instance.

### Findings corrected during review

- The first native run exposed JEI's rejection of an empty ingredient-removal list. The retired bag was
  already absent from discovery; the final plugin checks that the list is nonempty before removal.
- Idle armor initially made the legs read as a single solid shape. Recessed inner plates now expose a
  narrow articulation groove, verified on armor stands and the actual player from front and back.
- Migration review found that unrelated custom metadata could contain belt-owned keys. All original
  data is archived, while live belt identity, contents, upgrades and workshop fields start clean.
  Oversized item payloads are rejected before constructing destination storage.
- Two new merchant fixtures were corrected to use the live native offer list; native
  `AbstractVillager.overrideOffers` does not install that fixture's offers. The final test pays for a
  converted offer and verifies its result and preserved merchant state.
- The absorption fixture initially set hearts without increasing the native maximum absorption
  attribute. It now establishes and consumes real absorption before asserting unchanged XP.
- An existing campfire test waited twenty extra ticks before searching for its cooked drop. The saved
  failure world still contained the expected healthy output outside that small search area. The test
  now observes and collects it as cooking completes, then independently checks appliance outputs.
  Production cooking behavior was not changed.
- Review narrowed the worn-armor JEI and guide wording so it does not imply that preserved native
  Protection enchantments are disabled.

## Native client review

The review used Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Curios 9.6.1 and JEI 19.76.1.484
with software OpenGL. Screenshots are unedited captures of Minecraft's own render target.

The opt-in helpers are restricted to the exact disposable integrated world **Clockwork Armor Review**
and its owner. They seed explicit equipment samples, position the review stands/player, resize the
window, open the Defense menu, save the world and record state. Native keyboard/mouse input controls
camera mode, crouching, inventory navigation, JEI search and client exit. These are QA loadouts,
not survival-earned progression or a measurement of acquisition rates.

[native-review.json](native/native-review.json) contains the source-pinned state and input receipts.
The native player used the **SLIM** model. The screenshots also cover ordinary armor stands; no claim
is made that every third-party player model or pose was exercised.

| Observed view | Result and capture |
| --- | --- |
| Mark I–V lineup | Distinct palettes and progressively added geometry; [five stages](native/stages.png) |
| Fitted player, front | Faceplate, chest cog, knee/boot separation, buckle and hanging magnet; [front](native/player-front.png) |
| Fitted player, rear | Back mechanisms and separate linen pouches; [rear](native/player-back.png) |
| Native crouch held | Body, armor and belt follow the crouching pose; [crouching](native/crouch-back.png) |
| Work Belt inventory | Linen icon, three U-shaped magnets, fittings and five helmet-stage icons; [inventory](native/belt-icons.png) |
| Defense at 1280×800, GUI 640×400 | All eight tabs and five talents fit; [wide tree](native/defense-wide.png) |
| Defense at 960×720, GUI 320×240 | All tabs/actions remain accessible; narrow labels use intentional ellipses; [compact tree](native/defense-compact.png) |
| JEI search for `linen field bag` | No retired-bag result; [search](native/jei-retired-bag.png) |
| Worn-out fitted armor | Darkened faceplate/lamps and damaged appearance retain the same item; [worn suit](native/worn-front.png) |

The final run completed JEI initialization without the earlier plugin exception and showed no armor,
belt model or missing-texture error. The log still contains the offline Mojang key-service failure and
the software renderer's unsupported GLSL 4.60 capability probe; neither prevented the reviewed client
from rendering or saving. The world was saved, returned to the title screen and the client quit normally.

Independent mechanics, migration/rendering and visual reviews found no remaining material blocker.

## Production artifact

[release.json](release.json) records the production-only 0.39.0 jar, its exact size and SHA-256, the
source tree, and byte comparisons for the 33 reviewed production classes. No GameTest or native-review
helper classes are packaged. The final artifact includes the merged village job houses.

This evidence supports local compilation, automated native gameplay tests and the specific client
views above. It does not claim installation into the user's instance, an uploaded binary release,
long-term Survival balance or an extended multiplayer soak test.
