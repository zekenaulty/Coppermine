# Moving a Wilds base

Use a test save or make a backup first. The move swaps two areas. Reverting replaces **all later edits at both sites**, including inventory changes, with the last saved snapshot. Only the latest move is kept. Recovery after a process crash and links stored by other mods remain unverified.

1. As an operator with permission level 2, stand within 32 blocks of your Wilds base center. Dock or collect mobile golems. Keep players from other teams out of both areas.
2. Check the FTB map. Turn off force loading on claims in the moving area. Leave one free claim slot for every claim moving. The server secures the entire new footprint before releasing the old claims. An unclaimed column stays unclaimed. The destination must be clear even of claims your own team made.
3. Run `/coppermine rtp home move` and stay near home. If something in the base blocks the move, such as a force-loaded claim, a golem or a split link, the command says so at once. Otherwise it names the area that will move and waits. Nothing changes until you click **[Move base]** or run `/coppermine rtp home move confirm`, within a minute. It then checks again and searches for up to five minutes. The default area is 48 × 48 blocks, from 24 below the home through 24 above it. For a taller or deeper build use `/coppermine rtp home move <down> <up>` with 19–127 below and 12–128 above, within world height. Claims always cover whole columns.
4. Check the claims, home, respawn, stored items and machinery. Online teammates inside the base travel with it. Online teammates who set a respawn there keep it even while visiting another dimension. Offline teammates who stay on the same team have their respawns checked when they log in. A move followed by its undo cancels the pending change. Check the bed manually if a mod blocks the respawn update or more than 64 changes accumulate before login.
5. To undo the swap run `/coppermine rtp home revert`. It asks first too: click **[Undo move]** or run `/coppermine rtp home revert confirm`, within a minute. Keep the new site's claim pattern as it was after the move and the old site unclaimed. If the claim check fails, the snapshot remains available. Check the map and resolve the conflict before retrying.

### If the terrain check stops a move

Both sites need to support sand, gravel and other falling blocks after the swap and on return. The check includes the block just above the top and follows stacks below the floor for up to 16 blocks. A deeper stack can stop a move even if it rests on stone. Wait for active falls to finish. If the message points to a gap, check the support at the coordinates shown. For a new move, choosing a different depth or clearing can help.

A blocked undo keeps the saved move. If a column is missing material, check for blocks that fell below the floor or were mined after the move. Restore the original material in that column only if you can account for it. Get operator help if you are unsure. The check cannot tell identical replacements apart. After correcting the problem, run the undo command and confirm again. A successful undo still replaces later edits at both sites.

For a multiplayer check, compare both players' maps before and after the move and revert. Try claiming one old column before reverting. The revert should refuse, keep the moved base intact and succeed after the claim is removed. Check again after reconnecting.

## Check a home before using a gate

Run `/coppermine home check ocean` to see which home your next trip would use. Substitute `sky`, `stone` or `wilds` for another world. Checking leaves you in place and keeps your arrival and plot count unchanged. It checks the recorded address only. The landing still needs to be safe when you travel.

The current team's address takes priority. If that team has no home in the selected world, travel can use your own earlier home. If team data is unavailable, wait and check again. After leaving a party you can no longer use its address through the command. If you expected a shared base, check your membership before using a crafted gate or Hub gate. With no accessible address a gate can found a new base.

If the destination needs to load, stay within four blocks until the trip completes. Use `/coppermine home cancel` to stop waiting. Changing worlds, leaving the game or moving away cancels the trip. The game checks your team, address and landing again before moving you.

## When a Wilds move runs out of time

Stay near home until the search finishes. A timeout leaves the base in place. The message can show how many chunks were queued, waiting for terrain or waiting for entities at a deadline. Try again when the server is quieter. If clearings were occupied or changed, the search skipped those sites to protect residents and existing builds. A new search can try another plot.

Operators can find `deadlines` in the server's `Wilds search finished` line. Each entry records the search phase, whether the entire search expired, and whether villagers were still settling. The terrain and entity counts cover held chunks only. A chunk is ready when both conditions hold. For example, 108 wanted, 94 held, 76 with terrain and 30 ready means 14 queued, 18 waiting for terrain and 46 waiting for entities. These counts describe that instant. They do not measure how long each condition lasted. The occupied and changed counts track distinct locations checked for fresh clearings in this search.

## Base center and arrival

The location recorded when your team founds a base stays at its center. Running `/coppermine home set` changes where you land. It keeps the copy area in place. A preview in any home world preserves your arrival offset. A Wilds move shifts both positions together. Reverting restores the previous center and arrival, including any offset.

Start a preview or move within 32 blocks of the **base center**. If you set the arrival outside the area, move it back inside before starting. Its floor and both blocks of standing space have to fit. A permission, team or address change during a search cancels placement.

The earlier single-address format predates 0.41.0. Use the original installation for those worlds. The [current release](coppermine-migration.md) requires a fresh save.

## Checking a preview

Run `/coppermine rtp home preview` from the same starting area. An operator preview creates a real copy for testing. The original home and claims stay in place. Check the copied water wheels with Engineer’s Goggles. Their capacity and stress should be independent of the original. A later move performs a fresh search and can choose another site.

## Moving links and partial deliveries

- Include both ends of each remote conduit, remote cog or Ender Drive. A preview links its copies only to each other. A Wilds move translates each end by the same distance and leaves the original coordinates in the undo file.
- A precision funnel or chute with a partially delivered batch keeps the remaining items and its chosen recipient. Include that recipient in the area or finish or release the route before moving.
- A split or broken remote pair stops the operation before either site changes. Unlink it with the Omni Tool first. A new link across the edge of either site also prevents revert until disconnected. Retry with the same snapshot.
- Check other mods' links separately. Only these known Copperline addresses are translated.
