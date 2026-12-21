# Combat tactics and practice

Each choice costs 64 points after 128 lifetime points in its own tree. Buying the two
prerequisite ranks costs 24 + 48, so a fresh character needs **136 points** per path.

| Choice | Prerequisite | How to use it | One way to earn 136 |
| --- | --- | --- | --- |
| Watch Your Flanks | Battle Guard II | When a monster hurts you, look for a warning if three or more visible hostile mobs within eight blocks are targeting you. It repeats at most once every five seconds. | Nine two-hit kills at 4 + 4 + 8 Combat each earn 144. |
| Riposte | Sword Guard II | Fully block a hostile melee attack, then land a sword strike at 90% charge or higher on that same monster within 1.5 seconds. The first such strike adds 0.8 knockback before resistance. | 34 qualifying sword hits earn 4 Swordsmanship each. |
| Deflection | Bracing II | Raise your shield just before a monster hits. A successful block during the first half second of active blocking saves shield wear. | Lose 68 HP across eligible encounters, earning 2 Defense per HP. |

At 20 ticks per second a shield takes five ticks to raise. Face the attacker and block on
ticks 5–14 to use Deflection. On tick 15 a successful melee block can still open a
30-tick Riposte window. A hit from behind cannot. Riposte affects only the primary
target and adds no damage or extra practice.

## Repeated injuries

Hostile attacks retain the usual 16-point limit per hit, once per tick. Other sources
share one saved allowance per player, including falls, fire, self damage, player attacks
and allied attacks. By default Normal, Expert and Extreme allow 24 points up front
(enough for one root purchase), then restore one point every 100 server ticks. A full
refill takes two minutes. Zero ticks disables this additional limit, as on Easy.
Changing hazards or equipment and reloading the save preserve the allowance. Each
usable Clockwork armor piece earns the same whole points as the wearer.

For a sustained one HP of environmental health loss each second with sufficient healing,
20 TPS and a full allowance at tick zero, the first hour covers 3,600 hits through tick 71,980.

| Profile | First hour of Defense | Sustained points per minute |
| --- | --- | --- |
| Easy | 3,600 × 2 = 7,200 | 120 |
| Normal, Expert, Extreme | 24 + floor(71,980 / 100) = 743 | 12 |

## Guard and health review

The existing shared 50% ceiling includes Battle Guard (15%), Sword Guard with a sword
in hand (15%), Steady Guard (10%) and Battle Endurance (10% × rank / (rank + 20)).
A 10 HP hostile hit before armor becomes 6 HP with all three guards, or 5.5 HP with
20 Battle Endurance ranks. The new techniques leave that calculation alone.

[Extra Hearts](../coppermine/src/main/java/dev/zythis/coppermine/SkillTrees.java) costs
64 × rank. All 20 purchases cost 13,440 Combat and raise base health from 20 to 60 HP.
The last purchase buys 2 HP for 1,280. The first [Heart Strength](../coppermine/src/main/java/dev/zythis/coppermine/HeartProgress.java)
purchase buys **30 HP for 128** because it upgrades all 30 hearts at once. That is 150
times the HP per point of the preceding purchase. At full health with 40% guard and
no other mitigation, this changes the incoming hostile damage needed to defeat a
player from 100 to 150 HP. Neither purchase heals the player.

Existing ranks and prices are preserved. For a future tuning trial, compare survival
at 60, 70, 80 and 90 HP against the same group of monsters. This would show whether
upgrading one row at a time would smooth the jump while retaining the full tier benefit.
