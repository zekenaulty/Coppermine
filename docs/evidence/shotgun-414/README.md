# Clockwork Shotgun before and after fitting Double Barrel

[Watch the 30-second comparison](comparison.mp4) · [Six pulls and 18 inventory checks](receipts.csv) · [Playtest #414](https://github.com/zekenaulty/Coppermine/issues/414)

The same Rank 4 shotgun appears on both sides. The left shows it before fitting Double Barrel and the right shows it after. Each pull uses one ordinary Flintlock Cartridge. Pause near the end of each loaded pose, then watch the gun drop as it fires.

| Time | Camera | What to look for |
| --- | --- | --- |
| 0–10 s | First person | The steel barrel points toward the target. Watch the gear turn and the cock rise as the cartridge seats. |
| 10–20 s | F5 front | The player raises the gun as it loads. The body turns slightly differently in the two takes. |
| 20–30 s | Second client, spectator | The target lies to screen right. At 28 s the wooden stock appears to point toward it in both takes. The steel extends back across the player’s face. |

The side view records the **loaded pose**. The server uses the player’s pitch and yaw for the [pellet pattern](https://github.com/zekenaulty/Coppermine/blob/93dbd3df52da904ec117941215fc1353ebfea7da/coppermine/src/main/java/dev/zythis/coppermine/ClockworkShotgun.java#L84-L105) and [traces along those directions](https://github.com/zekenaulty/Coppermine/blob/93dbd3df52da904ec117941215fc1353ebfea7da/coppermine/src/main/java/dev/zythis/coppermine/FlintlockShot.java#L200-L212). Both angles were 0° on either side of each discharge, so the aim axis was +Z, toward the target. These clips establish neither a hit count nor the cause of the visual difference.

[Zeke’s approval of the look and feel](https://github.com/zekenaulty/Coppermine/issues/241#issuecomment-7993580149) stands. The [distance and Blast checks](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8092433048) are separate.

## Repeat the comparison

1. Use a disposable dedicated flat world with seed 241414, Peaceful difficulty, Normal industry and daylight held at 5500. Run two McBotty clients on loopback. Use the same [build](https://github.com/zekenaulty/Coppermine/commit/93dbd3df52da904ec117941215fc1353ebfea7da) on all three. The Coppermine jar SHA-256 was `4993122e46e77a6f6712aca9b4f22b74bbd910f2575a6b3d105452aa3c5ff341`.
2. Use 1280 × 720, GUI scale 2, FOV 70°, right hand, vanilla and mod resources with no optional resource packs or shaders. Place a target at (88, 82, 94). Stand the non-operator Survival player at (88.5, 81, 81.5), facing +Z with level aim. Hide the minimap for first person and the HUD for the two external views.
3. Stage a single shotgun with 256 practice in hotbar slot 7, Double Barrel in slot 8 and 20 Flintlock Cartridges in slot 3. For each view, start empty, load once, release, hold the loaded pose and fire once while standing. Use F5 front for the second view. For the side view, put the spectator at (86.72, 80.70, 82.87) with yaw −118° and pitch 8°. Hide the player name.
4. In the Equipment screen of a Project Table with the Toolmaking Module at (88, 81, 75), fit Double Barrel to that shotgun. Take the output and return it to slot 7. Repeat with just one cartridge loaded per pull. The receipts follow capture order. The side pair was filmed on either side of fitting.

The fitting was consumed and the item identity stayed the same. Every pull moved one loose cartridge into the paid chamber, cleared it at discharge and added one wear. The stopped save retained the empty fitted gun at six wear and 14 cartridges. A spare single prepared afterward had a different identity and appears in none of the clips.

The silent 1440 × 810 video pairs separate takes at normal speed, cropped equally within each pair and aligned to the first visible discharge. It has 720 frames at 24 fps. Software rendering can repeat frames. SHA-256 `bf806b2f87f229da32987264526f4e5ed7f94090514831c9a555ecbc4969a09d`.
