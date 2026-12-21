# Tuning the Cobbleforge

Run `/coppermine difficulty` for the world's active profile and `/coppermine mining` for your next pocket tier. Open a linked companion's controls to compare its Mining practice with yours. On Normal, Expert and Extreme the **lower Mining trade rank** determines the available supplies. A worker's speed level is a separate 0–20 scale. Letting a helper mine earns it experience and leaves your Mining and Minecraft XP unchanged.

| Bonus | Easy | Normal | Expert | Extreme |
|---|---:|---:|---:|---|
| Stone supplies, iron, copper and zinc nuggets | 1 | 1 | 1 | 1 |
| Raw iron, copper and zinc | 3 | 4 | 5 | Process |
| Redstone, lapis and quartz | 6 | 6 | 7 | Process |
| Gold | 6 | 7 | 9 with proof | Process |
| Diamond tier | 9 | 11 | 15 with proof | Process |

These are **bonus** rules. Mine real ore, wash gravel, sift with a Copper Mesh or make a diamond in a heated basin at any rank. The [refinery guide](refinery-meshes.md) explains the island route. Hand sifting earns two marks per paid rinse and cannot roll a diamond. A real harvested ore retains its matching sample. The first pocket still arrives within twelve eligible strokes.

* Easy retains the original supply pools, chances and yield bonuses. A worker can discover its own gold and diamonds.
* Normal and Expert give personal supply pockets a chance at one gold nugget or one diamond. A linked worker can instead find a gold fine after you recover gold and coal dust after you fire a carbon pellet. [Proving an operation](mining-proof.md) requires a real harvest or production run. Receiving a gift or buying from Ada gives no proof.
* Extreme relies on factories for these materials. Common nuggets still help pay for tool repairs. Helpers keep their speed and learned talents.
* A stopped worker holds a single outcome until it has enough storage. A rare bonus that no longer qualifies before payment becomes three coal. Items already collected are yours.

## Trying a variant

1. Open the world once so NeoForge writes the server configuration. Check the current profile. Save and close the world or stop its dedicated server.
2. Find `config/coppermine-server.toml` in the instance or server. For one save only, copy it to that world's `serverconfig/coppermine-server.toml` if the override does not already exist. Back up the chosen file, then edit its existing profile section. A world override takes precedence over the instance file.
3. Reopen and check the rank hints. For a clean comparison, keep the operator, worker, tool and storage identical. Changing the active mode takes a restart or reopen. See [profile commands](industrial-difficulty.md#changing-a-world).

Example of a **custom Normal** trial with gold at 8 and half as many personal diamonds as stock Normal. Change keys in place and avoid duplicate TOML tables.

```toml
[progression.normal]
oneStarterPair = true

[progression.normal.mining]
classicPockets = false
capByOperator = true
requireProof = false
rawMetalRank = 4
mineralRank = 6
goldRank = 8
diamondRank = 11
goldOneIn = 28
diamondOneIn = 256
companionDustOneIn = 15
```

Each mode has the same keys. Rank 0 disables a family. Ranks 1–40 use the full trade scale. Tiers can be independent. Set `classicPockets` to false to apply the rank and rarity settings on Easy. The operator limit applies independently. `requireProof` adds the operation check to personal rare finds. Tuned workers always need the corresponding proof. `oneStarterPair` concerns newly founded Hub homes and leaves existing barrels untouched.

## Comparing output

The three rarity settings are denominators from 2 through 1,000,000. A single draw picks at most one rare item per eligible pocket. Only the ordinary prizes benefit from yield multipliers in tuned pockets. Personal diamonds use 128 on Normal and 256 on Expert. At 30 eligible cuts per minute, Mining 11 with no extra chance or tool relief has a 1/5 base chance and a 12-cut guarantee. That gives

```
pockets per minute = 30 × 0.2 / (1 − 0.8^12) = 6.44
diamonds per hour  = 60 × 6.44 / 128 ≈ 3.02
custom trial       = 60 × 6.44 / 256 ≈ 1.51
```

As a second example, a rank 11 worker with five Prospector and eight Prospecting Mastery ranks and six strokes of tool relief finds about 38.43 pockets per 100 cuts. With operator eligibility and proof, this averages 1.37 gold fines and 2.56 coal dust. A powered Copper Mesh returns 30 and 25 respectively per 100 rolls. A rank 1 operator gets zero of either rare bonus from the same worker. These examples assume continued work, free storage and adequate repairs.

For an unmodified Easy comparison, a fresh copper Omni-Tool worker reaches gold eligibility around 34 minutes and diamonds around 166 minutes at 20 TPS. The three-hour model averages 41 diamonds. These are uninterrupted projections including tool growth, honing, auto-purchases and five recovery ticks per cut. Nine bare cargo slots, wear, walking, unloading and server lag can all reduce a real run.

## Client check

In a disposable Normal world, a [rank 9 worker with a rank 1 operator](evidence/376-progression/mining-config.png) showed rank 1 pockets. In this save only we moved raw metals from 4 to **5**. [Hover the Pockets row](evidence/376-progression/mining-config-tip.png) for the resulting next rank, work speed and talents. The server reported the same override after reopening. Screenshots show the custom threshold.

For the separate construction settings see [Building rewards](building-balance.md).
