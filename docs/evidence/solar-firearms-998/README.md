# Firearms, dragon parts and solar fire · #998

Client runs of [firearm_bosses.py](../../../tools/mcbotty/scenarios/firearm_bosses.py) on Linux with software rendering, 1280×720 at GUI 2, in one disposable single-player world (superflat, seed 998). Guns, parts and ranks were **supplied by command**. Every number below is in [reports.json](reports.json) with the revision it came from. Headless numbers are in the GameTests and are not repeated as client results.

| Phases | Revision |
| --- | --- |
| `ground`, `pillar`, `perched`, `flying`, `flight` | `d1f262c7` |
| `flight` with crouch on another key | `9068f2eb` |
| `guidance`, `solar`, `charging`, `flight --solar` | `cc6bed80` |
| `fitting`, `belts` | `68b2e01d` |
| `strafing` | `841743ca` |

Between `cc6bed80` and `68b2e01d` the only game change is that a Coupler needs its belt to be worn.

## Fitting and guidance

The Solar Focus and the Double Barrel went on the shotgun through Equipment. The Coupler was refused on a belt without a refinery, then fitted once it had one.

![The Solar Focus quoted for a shotgun](focus-on-the-bench.webp)
![The shotgun's tooltip: six rays, 7.5 damage each, 20 kJ a barrel](shotgun-tooltip.webp)
![JEI's recipe for the Solar Coupler](coupler-recipe.webp)

## Rays

The first build drew rays with the pistol's large dust, which merged into a cloud over the target. Each barrel also turned its ring at random, so two rings could overlap. Both are fixed here. The frames are crops, shot in slow motion with the interface hidden and Particles set to All.

| One barrel, six rays | Both barrels, twelve rays |
| --- | --- |
| ![Six separate rays](one-barrel.webp) | ![Two rings between each other](both-barrels.webp) |

Loading one barrel took the store from 20 to 4 kJ and both from 40 to 9 kJ. The gun's own core added the 4 and 9 kJ during the several seconds of loading and reading. Four cartridges in the bag stayed untouched.

## Time from empty

Rates measured in the End, where there is no daylight. Times are worked out from the rate.

| Source | Rate | Pistol shot or one barrel | Both barrels |
| --- | --- | --- | --- |
| Glowstone core alone | 1 kW | 20 s | 40 s |
| Belt with a Master Solar Hearth and Coupler | 21 kW | 1 s | 2 s |

## Two belts

One belt worn and a second held offhand, both with a refinery, Master Solar Hearth and Coupler.

| Case | Pistol and shotgun | Hearths |
| --- | --- | --- |
| Second belt held too | 21 kW, as with one | Worn one works. Held one stays at 0 J |
| Belts swapped in Worn gear | 21 kW | New worn one works. The one taken off stays at 31,090,600 J |
| None worn, one held | 1 kW, the core alone | Held one keeps its heat |
| Coupler fitted through Equipment's **Off hand** | Held belt gained it, one of two Couplers used | Worn belt kept its own Coupler and heat |

The client run swapped belts between shots. A swap with a part-charged Focus, a nearly full Focus and the joule-by-joule balance are covered headless, in `onlyTheWornBeltFeedsAGunWhenASecondIsHeld`.

![Off hand selected on the bench with a belt worn](coupler-off-hand.webp)

## Walking while loading

Sideways speed over 20 ticks with a fresh gun in hand, in blocks a second. The Marksmanship rank was written into the closed world's save. Pistol and shotgun agree within the timing error of a read, about a tick.

| Marksmanship | Strafing | Loading | Share |
| --- | --- | --- | --- |
| Rank 0, as before this change | 4.3 | 0.86 | 20% |
| Rank 5 | 4.3 | 1.73 | 40% |
| Rank 10 | 4.3 | 2.59 | 60% |

Full speed came back after releasing Use, swapping to another item and dropping the gun, at all three ranks.

## In flight

Two barrels loaded, then crouch held and Use clicked. Cartridges and rays behaved alike, and so did a second crouch key.

| | Crouch | Barrels fired |
| --- | --- | --- |
| On foot | Works | Both |
| Chopper | **Dismounts the player** | Both, while falling |
| Rotor Harness | **Never registers** | One |

The two flight faults belong to #997 and are not changed here.

| Chopper | Rotor Harness |
| --- | --- |
| ![Both barrels fired after dismounting](chopper.webp) | ![One barrel left loaded](harness.webp) |

## Crystals and the dragon

Both guns broke a crystal on the ground and one on a pillar. A dragon set to 30 health died in flight to gunfire and was credited once. A perched dragon aimed at its visible eyes took neck damage, because Minecraft's head box sits below the head it draws.

![An empty crystal stand after one shotgun shell](pillar-crystal.webp)
![The dragon's death](dragon-dead.webp)

## Not covered

A full fight against a full-health dragon, multiplayer, other GUI scales, and solar rays fired at a dragon in a client. The last is covered headless.
