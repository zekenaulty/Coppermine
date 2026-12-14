# Native flintlock review

The flintlock was exercised in the real Minecraft 1.21.1 / NeoForge 21.1.268
client on base `3fa553d238f26874ff92b413e24f326d68fb594f`, with the pending
Copperline 0.37.0 feature sources. The final client exited successfully through
the ordinary Save and Quit to Title and Quit Game buttons. This review covers
the pistol's presentation, native controls, real worn-belt ammunition payment,
shared skill credit, and a loaded save/reopen boundary.

## Scene and evidence boundary

`PistolPlayReview` and `PistolReviewCapture` are test-profile helpers. They run
only with `copperline.pistolReview=true` in the exact integrated, singleplayer
`Flintlock Pistol Review` world. The fixture supplied a base pistol, a fully
developed pistol, a worn pistol, fitting items, copper, a Toolmaking Module,
139 player XP points, and 64 cartridges inside the actual Curios `belt` slot.
The offhand initially contained nothing; there were no loose inventory
cartridges. The player then operated in **Survival** against a stationary,
80-health Husk.

The developed pistol, stock, XP and target were supplied for QA. This evidence
does not establish Survival acquisition rates, material scarcity, long-term
combat balance, or earned rank-ten progression. The pistol was loaded and
fired with actual held/released mouse input. Neither helper calls its load or
fire methods. The capture helper observes rendered frames and records native
input events, item state and asynchronous server readback.

Screenshots are unedited native captures. World frames were captured after
the held item and HUD rendered; the final inventory frames were captured
after the screen rendered. The title frame used the ordinary F2 screenshot
key. [review.json](review.json) records source base, runtime, dimensions, image
hashes and full-log hashes. The viewport was 1280×800 at GUI scale three;
the smaller inventory view was 960×720 at the same scale.

## Native loading, belt payment and skills

[observations.json](observations.json) retains the paired client/server
readbacks. Repeated root model JSON is represented by its SHA-256 alongside
the actual resource-pack origin and baked transform. The original raw
receipts remain in the disposable `runs/pistol-client` directory. The
[native input acknowledgements](native-inputs.json) and
[final cycle trace](cycle02-trace.json) supplement the native input events
in those observations.

The first complete cycle started with an empty base pistol and 64 cartridges
in the equipped Curios belt. Holding Use reached the readiness state without
paying. Releasing seated one round and changed belt stock to 63. A separate
click fired, removed the chamber round, and changed wear from zero to one;
it did not consume a second cartridge. The subsequent offhand reload of the
developed pistol changed stock from 63 to 62. Inventory ammunition stayed
zero and the XP counter stayed 139.

The final-source base-pistol cycle, after the cosmetic particle correction,
started with practice four, shared Marksmanship marks four, wear one, and
62 belt cartridges. Its native hold/release changed belt stock to 61. The
shot changed wear to two. On the actual hostile hit, **both the original
pistol's practice and the player's shared Marksmanship marks changed from
four to eight**. Player rank remained zero, and the XP counter, level and
progress did not change. Husk health changed from 68.192 to 56.384003 after
native defenses; these values are observed health, not a claim that raw
pistol damage ignores armor.

The subsequently fired, already-paid offhand round used the developed
pistol. Belt stock stayed 61, its wear changed from zero to one, and shared
marks changed from eight to twelve. Its item practice changed from 1600 to
1604 while rank remained ten, matching in the settled client and server
offhand readbacks. This also exercised the final mirrored left-hand particle
origin and confirmed item practice credit for the offhand pistol.

## Gear, silhouette and controls

The chamber cog is real baked geometry. It follows the observed use and
server-synchronized shot state; it has no continuous idle rotation. In the
final cycle its sampled frame indices were zero at rest, nine at roughly
20 percent loading, 28 at 60 percent, 48 while loaded, 50 and 56 during the
shot, and zero after recovery. Its copper index mark and asymmetric dark
spokes make the rotation visible. The cock rises during loading and is
raised on the paid loaded pistol.

- [Base pistol](base.png) shows the forward barrel, copper bands and chamber
  cog at the hand.
- [Partial reload](reload.png) shows a changed gear angle, raised cock and
  modest reload tilt.
- [Loaded pistol](loaded.png) shows the seated cog phase and separate HUD
  and vanilla action-bar lines.
- [Readiness](ready.png) shows both readiness lines during an actual held
  offhand reload, with clear vertical separation.
- [Developed pistol](fitted.png) shows the reinforced barrel, action detail,
  sight and mastery trim. These parts come from the item's stored fittings
  and rank; the base pistol keeps its wood-and-copper silhouette.
- [Third-person view](third-person.png) shows ordinary held scale and one
  raised arm, with the opposite arm relaxed. The front-on barrel is
  foreshortened; this frame is not a side-profile measurement.
- [Right-hand shot](shot.png) and [left-hand shot](offhand-shot.png) show the
  final burst at the corresponding barrel side while leaving the crosshair
  and target visible.

Holding Use, releasing to seat, and clicking again to fire worked in the
real client. The item avoids the native bow-stretch pose. The HUD sits at
GUI height minus 88, leaving space above the vanilla action-bar message.

## Inventory and loaded persistence

The worn-belt inventory key opened the actual [Work Belt](belt.png), showing
61 remaining cartridges. Its real Inventory navigation entry opened the
[ordinary player inventory](inventory.png). The pistol, three fitting icons
and worn variant remained readable in normal slots, including in the
[smaller inventory view](inventory-compact.png). The smaller frame includes
an unrelated empty JEI hover background near the screen bottom; the claim
here is limited to the pistol/fitting slot presentation.

For the save boundary, the developed pistol was left **loaded in the
offhand**. The native Save and Quit button reached the
[title screen](saved-title.png), then the client was closed, rebuilt with
the particle-only correction, restarted and the same world reopened.
`savebefore01` and `saveafter01` in the observations preserve matching:

- Pistol identity `2adbb4b8-d855-416d-8e87-6943e8c7f521` and paid loaded round.
- Rank ten, practice 1600, all three fittings, zero wear, 1196 maximum
  durability, 32-tick reload and the custom QA name.
- Exactly 62 cartridges in the real Curios belt, no loose cartridges, and
  the same 139 XP points.

No setup command was run after reopening. The loaded frame remained 48
across that save boundary. The subsequent final-source input cycles used
this preserved world.

## Corrections made during the review

The [initial orientation](before-orientation.png) pointed the barrel out of
the right edge. The authored first-person transforms were corrected to
right-hand yaw 100 degrees and left-hand yaw −100 degrees, with an inward
translation of −2 model units at the same scale. An F3+T capture still showed
the earlier orientation in that running session. After a clean client
restart, both the loaded JSON/transform readback and the native image showed
the corrected forward barrel. Final qualification uses that fresh-client
view; the observation does not assert a general resource-reload defect.

The [initial particle burst](before-particles.png) was centered very near
the camera and obscured the crosshair. Its cosmetic origin moved to eye
position plus look direction ×0.9, horizontal hand side ×0.32, and vertical
offset −0.24. The actual main/offhand and main-arm preference determine the
side. Particle counts and speeds were retained. Projectile spawn, aim,
damage, payment, wear and progression were unchanged. Both hands were
captured after a fresh compile of that final source.

## Exact reviewed bytes

[reviewed-classes.sha256](reviewed-classes.sha256) pins 53 relevant production
class files, including nested pistol models, enum parameters, gameplay,
progression, shared skill, belt controls and inventory navigation.
[reviewed-resources.sha256](reviewed-resources.sha256) pins 55 resources,
including every pistol model/texture, enum metadata, language data and
related recipes. Both manifests use paths inside the packaged jar, so the
release can compare the native-reviewed bytes directly.

[reviewed-sources.sha256](reviewed-sources.sha256) pins the corresponding
source files, art authoring code and native helpers. [initial-pin.json](initial-pin.json)
records the earlier phase before the visual corrections. Relevant compiled
classes/resources were also copied to a separate immutable review archive
before returning the build reservation; its digest is in `review.json`.
Later integration and server runs can therefore verify release parity
without depending on a mutable development output directory.
