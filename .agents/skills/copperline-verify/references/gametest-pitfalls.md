# GameTest pitfalls

These came up while writing Copperline GameTests in December 2026. Each entry names the symptom you would see. Tests live in `coppermine/src/testmod/java/dev/zythis/coppermine/*GameTests.java`, under `@GameTestHolder("coppermine")`, and there is no JUnit suite. Before writing a helper, check `CopperlineGameTests` and the neighbouring tests for one that already exists.

## The test player

- **The player isn't in the world.** `CopperlineGameTests.actor(level, profile)` makes a `ServerPlayer` that isn't in the level's entity list. Explosions, area scans and `isOwnedBy(player)` never find it. To check a pet's owner, compare `getOwnerUUID()` with the player's UUID.
- **Opening a menu crashes the server.** The player has no network connection, so any block that calls `openMenu` takes down the whole test server, not just the test. Use a subclass that overrides both `openMenu` overloads, as `PowerQuestGameTests.screenless` does.
- **Driving a menu.** To drive a Project Table menu, set `player.containerMenu = menu` first. Recorded knowledge is cached for a tick, so wait one tick between `Copperline.record(...)` and crafting.
- **Packets with no channel.** A packet sent through a player with no channel can interrupt a mod's batch, and that poisons later tests in the same JVM. The FTB Ultimine fixture uses an in-memory endpoint for this; see the [engineering runbook](../../../../docs/handoff/engineering.md).
- **Login events.** A raw `PlayerLoggedInEvent` makes FTB Chunks sync every player in the level. Put such tests in their own batch.

## World and fixtures

- **Templates.** `test_room` is 8 × 7 × 8. `works_lot` is 24 × 18 × 28 of empty air and suits range and area tests. Both are in `coppermine/src/testmod/resources/data/coppermine/structure/`.
- **Facing.** A player with yaw 0 faces +Z.
- **Dropped items.** The `ItemEntity(level, x, y, z, stack)` constructor gives the item a random velocity. To check that something wasn't pushed, use the constructor that takes an explicit zero velocity.
- **Cooldowns.** An item's cooldown is still running right after you use it in a test. Tick the cooldowns, or wait, before asserting on the next action.
- **Tools that move.** A bench or station can empty the stack it was handed. Capture identity, such as an id component, before the hand-off and compare it afterwards.
- **A saved test world can hide a failure.** Local runs reuse `runs/coppermine-gametest/world`, so a test that builds far from its own room, or in another dimension, can pass on what an earlier run left there. CI always starts fresh. Delete that folder before trusting a local pass (#581).
- **Dimensions.** Datapack dimensions (arena, Proving Ground, Underworks and Wilds) load in the GameTest server through the test-only mixin in `coppermine/src/testmixin`. It also adds the three Hub home worlds (`home_sky`, `home_stone`, `home_ocean`) from `hub.json`, but the test Overworld is still flat, so `HubContent.isHubWorld` is false. Smoke-test world presets and the Hub itself on the QA server (`-Pcoppermine -PcopperTests runServer`, game directory `runs/coppermine-qa-server`) over loopback RCON: force-load chunks before `execute if block`, then send `stop`.

## Pinned expectations

Some tests deliberately pin a count, so that a change in scope gets reviewed. When your change moves one, update the number and the comment beside it in the same commit, and say so in the PR. Known pins:

- `BeltQuestDetectionGameTests` asserts the exact number of authored item tasks in the quest book, and that none of them consume items. A new item-task quest card moves it.
- Skill and progression tests compose bonuses multiplicatively. A new passive, talent or tool bonus can change an expected damage or speed figure. Recompute it from the formula. Don't copy the new observed value.

## Reading a failure

The failing line carries the lowercased method name, the test's absolute position and the assertion message. Search the test source for the message text, which is usually unique, then read the assertion's full condition before changing code. A condition such as `count==25&&noneMatch(...)` reports one message for two different causes.
