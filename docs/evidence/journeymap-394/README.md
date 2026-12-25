# JourneyMap in Stone Block and the Wilds (#394)

Checked with JourneyMap 6.0.11 and the pack's own settings, on a disposable dedicated server (seed 299, view distance 8). The player, Bravo, wasn't an operator. The build was `dddc9702`; map settings are the same on main.

| Check | Result |
|---|---|
| One minimap | Yes, in the Hub, Stone Block and the Wilds. FTB Chunks' own stays off |
| Cave view follows elevation | Yes. Tunnels at y 64 and y 44, one above the other, each drew only on their own level ([tunnels.webp](tunnels.webp)) |
| Unlit tunnels | Drawn black, so a route shows only where there's light |
| Mobs | A cow showed. A zombie in the same tunnel didn't |
| Death | One marker, from JourneyMap. FTB's map had none ([waypoints.webp](waypoints.webp)) |
| Waypoint teleport | Not offered to Bravo in the waypoint manager |
| Hub trip | Map and waypoints kept |
| Reconnect | Waypoints kept. **Some explored cave map lost** (below) |
| Unexplored areas | **A lit sealed cave shows through rock within about two chunks** (below) |
| Keys | J, Ctrl+J, `[`, `]`, `-`, `=`, B and N, and M and Shift+M for FTB's map and claims, all did their own job ([keys.webp](keys.webp)). `[` changes the view on the surface; it made no visible change underground |
| Wilds | Surface map above ground, cave view in a natural cave at y −17 ([wilds.webp](wilds.webp)) |

The first press of J opens JourneyMap's "What's New" page instead of the map. Later presses open the map.

## The cave range

The pack limits cave mapping to two chunks around the player (`caveRenderRange` 2). I compared that with no limit (0) in Stone Block, walking the same route each time ([cave-range.webp](cave-range.webp), top row 2, bottom row 0).

| | 2 (current) | 0 (no limit) |
|---|---|---|
| Lit sealed cave 8 blocks from the tunnel | shows | shows |
| Lit sealed cave about 4 chunks away | hidden | shows |
| Reconnecting | Explored map more than two chunks away turned black, in all three tries. Half of Emberspring Hollow vanished | nothing lost |
| Going back afterwards | Standing two chunks away for 15 s didn't redraw it. Walking through it did | not needed |

So neither value both survives a reconnect and hides everything unexplored.

## Not covered

- Whether a reconnect also blacks out explored caves in the Wilds. Only one spot was mapped there.
- A real Survey Vault. The sealed caves were carved for the test.
- An operator's view, and values between 2 and the view distance.
