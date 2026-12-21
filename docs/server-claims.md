# Server-owned arena and hub protection

Coppermine automatically claims the public hub and each personal monster arena
using one dedicated FTB server team named **Coppermine Server**. Existing worlds may still show
**Copperline Server**. The same team UUID keeps its claims. FTB Teams owns
the team identity; FTB Chunks stores and enforces the claims. Players keep their
own teams, memberships, homes, claim allowance and force-loading allowance.
There is no player claiming step and no additional mod to install.

## Which places are claimed

The actual Coppermine Hub preset receives claims around its public Exchange at
server startup, including existing saves. The footprint follows `HubBuilder.RADIUS`
and covers 36 chunks at the current hub size. A normal Overworld or a player's
Sky, Stone, Ocean, Wilds or Underworks home is not treated as the public hub.

Each [monster arena](monster-arena.md) receives claims before its first construction
and before every later entry. Its current footprint covers 16 chunks, including
the complete hall, perimeter and roof. Existing arena geometry is not rebuilt
when adding claims. Each player's arena location stays independent even though
the same server team owns the protected land.

These are ordinary full-height chunk claims. They do not force-load chunks or
keep an unattended arena running. The team and claims persist through FTB's
normal world save/reload path. Missing arena claims are restored on the next
entry; missing hub claims are restored on the next server startup.

## Protection and public use

The dedicated team uses private block editing, block interaction, entity
interaction and nonliving-entity attack permissions. Explosion terrain damage,
mob griefing and the team's fake-player allowances are disabled. Claims are
visible on the FTB map under the server team's name and copper color.

Arena visitors can still fight hostile mobs, reload and fire the pistol, use
bows, eat, and collect drops and XP. FTB's separate item-use path remains
available when a right-click on protected masonry is refused. No player is
given a global protection bypass. The existing defeat return and live inventory,
skill and equipment progression rules continue unchanged. Creepers remain
excluded from the wave roster.

The hub keeps its existing block, item, exhibit-menu, damage, explosion and
fall-recovery guards. Narrow public actions within the hub's own server claims
remain available: travel gates, reading the manual, viewing assay information,
and inspecting the hydraulic demonstrations. These exceptions neither grant
building rights nor make gates or machines in unrelated player claims public.

## Conflicts and administration

The full footprint is checked before claiming or constructing an arena. A claim
belonging to another team is preserved. Entry explains that protection could not
be established, and the server log identifies the reason. A failed multi-chunk
claim rolls back only the claims created by that attempt, including their map
updates; previously owned chunks and loading settings remain intact.

FTB's dimension restrictions and claim-event vetoes remain authoritative. If FTB
protection is globally disabled or unavailable, the arena does not silently open
an unprotected encounter. The hub retains its existing native guards and logs
the missing FTB layer. Server-wide FTB overrides, such as an administrator's
explicit protection bypass, remain under the administrator's control.

For intentional maintenance, administrators can use FTB's normal server-team
settings and protection-bypass controls. The automatic protection routine
reasserts the dedicated team's protective settings on startup/arena entry.
Do not repurpose or delete this team while relying on its claims.

## Implementation references

- `ServerClaims` owns the marked persistent team identity, bounded footprint
  claims, preflight, rollback and policy settings.
- `ServerClaimHubAccess` supplies the limited public hub actions.
- `MonsterArena` requests protection before changing arena terrain or travelling.
- FTB's [server-team documentation](https://docs.feed-the-beast.com/mod-docs/1.21.1/mods/suite/Teams/)
  describes server ownership; its [chunk commands](https://docs.feed-the-beast.com/mod-docs/1.21.1/mods/suite/Chunks/commands/)
  describe the corresponding administrative controls.

The integration targets the pack's pinned FTB Teams 2101.1.12 and FTB Chunks
2101.1.24 versions. It uses the native property-update path so FTB permission
caches and persistent settings stay consistent.

The [native verification record](evidence/server-claims/README.md) covers the
protected public interactions, arena combat and reward handling, conflict and
rollback behavior, actual Survival inputs, shared-team save/reopen, and release
packaging.
