# A village near the first arrival

[Issue #24](https://github.com/zekenaulty/Coppermine/issues/24) makes the village
commission system accessible from Coppermine's starting worlds. On a team's
first supported arrival, the server checks for a living nearby village. Sky,
Ocean and Stone reuse a suitable survey settlement or place one native survey
village in unchanged, unclaimed terrain. New Wilds homes are instead selected
beside a living vanilla village. If a suitable site cannot be established, the
request reports the reason while existing terrain and home addresses remain in
place.

The recorded village address must be within **192 horizontal blocks**, equivalent to
twelve chunks, of the recorded entry anchor. The check is the Euclidean circle
`dx² + dz² <= 192²`; elevation does not add to that distance. This measures the
survey village's center or the Wilds village's actual meeting bell, rather than
its outermost building or the length of a walking route. Travel uses the world's
normal movement and building mechanics.

## Supported worlds and anchors

| World | First anchor |
| --- | --- |
| Standalone Sky Island | The placed Overworld spawn |
| Standalone Ocean World | The placed Overworld spawn |
| Standalone Stone Block | The placed Overworld spawn |
| Hub Sky home, `coppermine:home_sky` | The team's registered Sky homestead |
| Hub Ocean home, `coppermine:home_ocean` | The team's registered Ocean homestead |
| Hub Stone home, `coppermine:home_stone` | The team's registered Stone homestead |
| Hub Wilds home, `coppermine:wilds` | The team's registered Wilds homestead |

The protected Hub plaza, ordinary terrain Overworlds, Nether, End and Underworks
are outside this feature's coverage. An ordinary Wild Gate crossing without a
registered Wilds homestead does not create a team-home guarantee. Structure
generation must be enabled. Custom dimensions and unrelated flat presets do
not acquire villages through this system.

Sky villages use the existing supported island terrain and foundations. Ocean
villages use the existing island terrain at its normal ocean elevation. Stone
villages use the existing cavern terrain near the entry's floor level, with the
native underground farm lighting. The village contains native homes, roads,
residents, meeting and work sites, and the existing small-village industrial
extension. [Village Works](village-works.md) and
[The Village on the Clock](village-industry.md) continue to handle its commissions.

### Selecting a new Wilds home

The first request for a Wilds home prepares its location asynchronously. An
accepted request does not mean the home already exists or the player has
travelled. Stay near the place where you requested it while the search runs;
moving more than 32 blocks away or changing dimension cancels pending travel.
Existing Wilds homes keep their addresses and use ordinary immediate home
travel.

A new team's gate checks any prepared clearing first. If none is available or
the clearing fails validation, the search can prepare up to four village
candidates at once. Wilds home previews and moves use the same search with
their own footprint and distance checks. The first site to pass every check
wins. Only the server thread approves the site and writes blocks. When a
request finishes or is cancelled, it gives up all its chunk tickets.

The action bar shows rejections. A progress message reports elapsed time,
the current phase, ready chunks and the latest rejection every 200 ticks
or ten seconds, whichever comes first on a running server. Each phase can
wait 1,200 ticks and the entire search can take 6,000 ticks. These deadlines
use game time, so low tick rates can extend the real wait.

Servers default to six simultaneous team searches and two reserve clearings
(`wilds.maxConcurrentSearches` and `wilds.reserveSize`). Teams share six new
ticket holds per tick and up to 64 outstanding chunk loads. Overlapping
searches share the same native ticket. The background search prepares one
candidate at a time and yields to players.

The search uses normal vanilla village candidates near the team's reserved plot
area. It confirms a loaded native village, living adult residents, actual beds
and a surviving bell before selecting a home within 192 horizontal blocks of
that bell. The starter stays outside the village's bounding box and its
12-block margin. The search uses the same [village gap](exploration-sites.md#village-spacing) as
terrain generation. It looks farther for candidates as the gap grows and still
checks at most 25 candidates per plot. The game never pastes a village into noise terrain.

Only newly generated terrain is eligible for the new starter. Its complete
25 by 18 by 25 possible-write envelope must still match the captured terrain,
with claims, structures, entities and block entities checked before founding.
The bounded search can fail without moving an existing home or replacing a
developed area. An older Wilds home without a suitable village nearby remains
in place and receives a blocked nearby-village result; retry can inspect the
same area again.

## One result for each team and dimension

The first anchor and result are saved for the FTB team in that dimension. If FTB
Teams is absent, the player UUID is used. When the team service is still
initializing, the request waits for its identity to become available.

Additional teammates, repeat visits, deaths, and server restarts reuse that
record. Moving a bed or changing the home return point later does not move the
recorded village anchor. Each home dimension has an independent record. A
player who changes teams uses the new team's record for its registered home.
If the team has no home there and travel uses your personal home, the nearby
village and retry command follow your personal record. Visiting it leaves the
team free to found its own home later. Existing records keep their original
anchors. Nearby teams can reuse the same living settlement.

Existing saves receive their first record from the existing shared spawn or
registered home when a player next enters the supported world. The check does
not use a player's incidental login position. Legacy player-owned homesteads
are resolved through the existing home registry.

A successful record remains successful after players alter the village. This
feature establishes the initial settlement; protecting residents and developing
the buildings remain part of play. Repeated entry does not rebuild the village
or replenish its inhabitants.

## Find the village and recover a blocked request

The arrival message reports the request's state. Use:

```text
/coppermine village nearby
```

The command shows the saved village coordinates and distance when ready, or the
current pending/blocked reason. The existing Survey Compass includes completed
village bearings in **Villages** mode. Normal survey discovery still requires
actually reaching the placed settlement; a pending request is not a discovery.

After resolving an obstruction or a temporary loading problem, use:

```text
/coppermine village nearby retry
```

Retry checks the original entry area. A successful record is unchanged. For an
added Sky, Ocean or Stone survey village, an
interrupted placement is inspected at its saved address. Before the first block
write, the server records the checked placement intent through NeoForge's IO
queue and waits for its durable write to be acknowledged. On restart, it can
adopt the completed living village. If no native start exists and the complete
recorded footprint still passes the exact pristine-terrain, claim and occupancy
checks, it can finish that recorded placement at the same address. Partial
terrain changes or an incomplete native village remain blocked for inspection;
they are not cleared or rebuilt. A ready record never rebuilds its village. A
retry requested while another placement job is active leaves the existing
status in place.

## Existing settlements, claims and builds

An existing Coppermine survey village or Wilds vanilla village qualifies when it has a real native
structure start, its complete envelope is loaded, and living adult residents,
meeting-bell and home POIs are present. The POIs must still match their actual
blocks. A predicted structure coordinate alone does not satisfy the request.

New survey-village placement checks its complete possible write envelope before changing any
blocks. Every included chunk must be unclaimed, including claims held by the
requesting team. The envelope must match the world's original flat layers and
contain no existing structure metadata, block entities or entities. Build
height, world border and the starting homestead's reserved space are checked as
well. Changed terrain, containers and claimed areas cause that candidate to be
skipped. Exhausting the bounded candidates produces a blocked result.

The server processes one placement job at a time and uses temporary, bounded
chunk tickets while checking and placing it. Those tickets are released when
the job finishes, blocks, fails or the server stops. The feature does not keep a
village permanently loaded.

## How starter villages relate to ordinary generation

Sky, Ocean and Stone can receive a bounded addition around the entry anchor;
the Wilds instead selects an existing native village and a nearby home site. The normal
survey configuration keeps spacing **23 chunks**, separation **13 chunks**, and
salt **32041417**. Its village percentage remains **43**, dungeon percentage
**26**, and large-site percentage **13**. These are the initial rolls. The village gap
then filters ordinary village candidates while preserving other types of sites.

## Verification

The final source is the `4993c759e71679842e2ead07daf8b9fd91fd8f26` main base plus
the eleven feature files pinned in
[tested-sources.sha256](evidence/nearby-villages/tested-sources.sha256).
[The validation receipts](evidence/nearby-villages/README.md) separate the earlier
client build, native lifecycle observations and final automated run.

- **Automated suite:** all 532 required GameTests passed. The framework reran
  the existing three-worker station-order test before the final passing result.
  Focused tests cover immutable entry records, independent owner/dimension
  ledgers, retries, save/load and saved placement intent, invalid addresses,
  horizontal distance and unchanged ordinary survey settings.
- **Native placement fixture:** an actual village in pristine air checks
  obstruction/container preservation, residents and native POIs, saved starts
  and references, real Survey Compass use, existing-village reuse and refusal
  to replay over changed blocks. Its residents and materials are supplied by
  the fixture, and synthetic owner IDs exercise ledger semantics.
- **Native client:** real Hub Sky, Ocean and Stone homes received villages
  160.000, 159.806 and 160.000 horizontal blocks away. Their original addresses,
  adult identities, fixed block samples and explicit marker contents survived a
  full client-process restart. A new Wilds home was selected 128 blocks from a
  living vanilla village; return travel and an integrated-server save/reload
  preserved its original residents and markers. A separate fresh standalone
  Sky save automatically reached readiness before its inspection teleport.
- **Ordinary jar:** the build passed with all six nearby-village production
  classes present; the testmod's 147 source-class families and their inner
  classes, plus the test-room fixture, were absent.

Native inspection used explicit helper travel/teleports and supplied gold-block
and quartz-barrel markers. The first three baselines track original adults only;
the Wilds baseline tracks all original residents. The standalone smoke had no
marker or reload check. These results do not claim a complete earned Survival
journey, a multi-client team transition or a hard-crash recovery test.

The implementation is split across `NearbyVillages` (arrival state and bounded
jobs), `NearbyVillageLookup` (living survey settlement reuse),
`NearbyVanillaVillages` (loaded vanilla village validation),
`NearbyWildsHomes` (asynchronous Wilds home selection),
`NearbyVillagePlacement` (whole-envelope safety and native placement), and the
existing `ExplorationSites`/`SurveyCompass` lookup and discovery paths.
