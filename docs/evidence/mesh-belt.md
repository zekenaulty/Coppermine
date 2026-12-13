# Fiber Mesh supplies from the equipped Work Belt

Validated 2026-12-13 against base `8ed12d800dcd83edbe2e3ca41a09b3b9f73d8dfc`.
Minecraft 1.21.1, NeoForge 21.1.268, Java 21.

## Behavior

A Fiber Mesh held in the main hand uses offhand cobblestone first, then the
equipped Work Belt for any shortfall to four. Both sources must cover the
complete handful before either is spent. Inventory-carried belts and loose
backpack cobblestone do not supply this operation. No Omni link, magnet,
pickup setting, or gathering filter is required.

Running water, editing permission, the forty-tick cooldown, the reusable
mesh, guaranteed minerals, and Mining progression keep their existing
behavior. Other mesh tiers gain no hand-sifting operation. The existing
client/server guard against placing offhand cobblestone after missed or
cooling-down uses is unchanged.

Actual consumption happens on the server after validation. Belt withdrawals
are staged on detached counted storage, use actual withdrawn quantities
across component-distinct groups, and are saved only after the complete
shortfall is available. This also handles a cobblestone group whose maximum
stack size is one. The normal belt save path refreshes portable workshops;
inventory and open menus are synchronized after payment.

Four in-game hints and the current refinery, skyblock, and handoff guides
now describe the belt source.

## Tests and review

Four new `HandSiftingBeltGameTests` use native `gameMode.useItem` calls
against real flowing-water fixtures. They cover offhand and Curios belts,
offhand priority, split payment across named/limited-stack groups,
insufficient supply with no partial debit, carried belts/backpack feed,
cooldown boundaries, water and permission failures, other mesh tiers,
fixed mineral payouts, and Mining marks. Existing offhand-placement and
mineral-pocket tests also pass.

Command: `gradle -Pdemo -PcopperTests runGameTestServer --no-daemon --console=plain`

Final process exit: **0**.

```text
[18:17:20] [Server thread/INFO] [minecraft/GameTestServer]: ========= 618 GAME TESTS COMPLETE IN 1.263 min ======================
[18:17:20] [Server thread/INFO] [minecraft/GameTestServer]: All 618 required tests passed :)
BUILD SUCCESSFUL in 2m 24s
```

The initial run passed 614 tests. Concurrent village-palette PR #39 then
landed on main; its disjoint changes were incorporated without altering any
mesh task files. The final combined run above includes its four new tests.

Independent source review found no concrete defects in payment planning,
client prediction, server authority, or the preserved offhand guard.
Language JSON parses and `git diff --check` passes.

## Release

Command: `gradle -Pdemo -PcopperRelease jar --no-daemon --console=plain`

Process exit: **0**; `BUILD SUCCESSFUL in 21s`.

- Artifact: `build/copper-release/libs/mycraft-copperline-0.36.1.jar`
- Size: **2958807 bytes**.
- SHA-256: `619112372b622e04d356b4aba6467180c9296d1887e883181a457b86d976b03f`.
- ZIP integrity passed. All **812 production classes** match the tested
  compiled classes byte-for-byte. No GameTest, PlayReview, or ReviewCapture
  class families are packaged. The updated Fiber Mesh hint is present.

These are server tests using supplied players/materials and a local release
build. No live client playthrough or installation into the owner's running
Minecraft instance is claimed.

## Changed source snapshot

Evidence files are excluded. Hashes cover the implementation, test, hints,
and player guides used by this validation.

```text
da89c85004dcdf295b493c77cee5868017f09138bd3dc971b358cd7d5bb29c47  demo/src/main/java/dev/mycraft/copperline/HandSifting.java
09f34e9f347f16785cdec9b44b9e6451322331c9a910cf546e41b33004ca0c39  demo/src/main/resources/assets/mycraft/lang/en_us.json
96a2ae0e652c81e2b844cbc82e8c69adba1ad7d3b1109fb6fe35d6c1c4daee87  demo/src/testmod/java/dev/mycraft/copperline/HandSiftingBeltGameTests.java
5327d8a35a0f462557fbf06f89779e43cab4225588425e540f50f33023a74edb  docs/handoff/gameplay.md
5f1350876d1ed3dc94d1cc97b07cc82bc8512be001395d5343fb02420d983e89  docs/refinery-meshes.md
e490ffb5220ebce48added2fa70144cebdceb37708706863becd80a91b5cd36e  docs/skyblock-trial.md
```
