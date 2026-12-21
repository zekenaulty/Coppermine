# Random travel

Use `/coppermine rtp` to look for a safe landing **in your current world**. Use `/coppermine rtp cancel` to stop. You can start another search five seconds after the previous request or its completed trip. Cancelling immediately leaves the original cooldown in place.

You can travel in a normal Overworld, Sky, Ocean, Stone or Wilds. The Hub, Nether, End and other restricted dimensions are excluded. Stand up and dismount first. Travellers must be alive, able to build and outside spectator mode. No operator permission is needed. These commands do not move your home, respawn point, claims or belongings.

## How the server chooses a landing

- The search samples columns 256–2,048 blocks horizontally from your starting block. The entire landing column must fit inside the world border.
- In Sky, Ocean and Stone, the server prefers predicted landforms inside the range. In Stone it looks for an existing cavity within 24 blocks above or below your starting height. Other worlds use the surface.
- The loaded destination must have a dry, sturdy floor, two clear air blocks and permission to interact there. The server checks the terrain and protections before moving you. It never constructs a platform. A search can fail where dry land is scarce.
- The server starts at most one attempt per second across all players, with at most one background terrain request at a time. Each attempt checks up to 16 columns in that chunk. A search ends after 24 failed attempts or 60 seconds of server ticks including time in the queue. Slow ticks can increase wall-clock time.
- Disconnecting, respawning or changing worlds drops the request. A terrain request Minecraft is already processing can finish, but its result cannot move you or satisfy a later search.

## Checks on a test server

In a disposable world, try an ordinary account and record the elapsed search time and the distance to the landing. Repeat after cooldown. Start a second player's search while the first player is waiting for a distant chunk, then cancel the first. Check both positions after the chunk arrives. Repeat with a disconnect and a dimension change. Test a claimed region where the traveller has no access and confirm that arrival requires a permitted column. Check the Hub and each home preset separately.
