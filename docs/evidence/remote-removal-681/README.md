# Removing one remote leaves a remembered address

[Scope](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8147825931) · [Server observations](observations.txt) · [Probe](observer/Partner681.java)

**The Omni Tool told the player to unlink a missing partner. Following that instruction after replacing the block linked a new partner.** No power route existed between removal and deliberate input on both ends. A paired label or even a newly working connection cannot establish who owns an old payment.

## What the player can do

One local server case used existing Survival and Omni Tool methods. The probe intercepted the message sent to a server player with a mock connection. The last column counts FE a real adjacent Battery would accept from a **simulated** 200 FE offer. No FE moved. All positions stayed loaded.

| Action | A remembers B | Reciprocal pair | FE accepted in simulation |
|---|---|---|---:|
| Place A, B and a Battery east of B | No | No | 0 |
| Crouch-use A then B with the Omni Tool | Yes | Yes | 200 |
| Mine B with a diamond pick | Yes | No | 0 |
| Crouch-use A twice to inspect then clear selection. Re-place the single dropped B in the same spot | Yes | No | 0 |
| Crouch-use A then the new B | Yes | Yes | 200 |
| Crouch-use B then A | No | No | 0 |

Both after mining and after replacement, selecting A returned “Paired with … Select that end to unlink.” The next selection of the replacement returned “Linked to …”. The reverse sequence returned “Pair disconnected.” The [prompt](../../../coppermine/src/main/java/dev/zythis/coppermine/RemotePair.java#L59-L95) reads the saved target. The [route](../../../coppermine/src/main/java/dev/zythis/coppermine/RemotePair.java#L15-L29) requires a reciprocal loaded pair. The [removal hook](../../../coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitBlock.java#L302-L319) releases local extraction hardware and dirties networks, leaving the survivor's address alone. [Remote nodes cannot buy those stages](../../../coppermine/src/main/java/dev/zythis/coppermine/ConduitHardwareEdit.java#L202-L205).

A useful separate correction would distinguish a verified pair, an unloaded partner and a missing or replaced partner. A prompt to unlink should never silently mean link on the next selection. Recheck at the second click without loading chunks. No behavior was changed here.

## Which operations matter for a future paid part?

| Operation | What the current implementation permits |
|---|---|
| Mine or crouch-wrench the payer | [Survival delegates to Create](../../../coppermine/src/main/java/dev/zythis/coppermine/InsulatedThermalCellBlock.java#L76-L101). A charged cell carries [positive stored joules](../../../coppermine/src/main/java/dev/zythis/coppermine/InsulatedThermalCellEntity.java#L159-L197) via [its loot table](../../../coppermine/src/main/resources/data/coppermine/loot_table/blocks/reinforced_thermal_cell.json). A spent zero-joule cell carries no lot receipt that way. Creative crouch-wrench is separately intercepted. The [Omni Tool](../../../coppermine/src/main/java/dev/zythis/coppermine/OmniWrench.java#L219-L238) may sweep returned items into a belt. Create's `IWrenchable.onSneakWrenched` can hand over drops before destruction, so refuse before payout. |
| Reconfigure or mine a remote | Ordinary [Omni Tool crouch-use](../../../coppermine/src/main/java/dev/zythis/coppermine/OmniTool.java#L644-L656) pairs, and [Create wrench use](../../../coppermine/src/main/java/dev/zythis/coppermine/CopperlineConduitBlock.java#L379-L405) changes the face or display. Mining actually removes it. The [pair interaction check](../../../coppermine/src/main/java/dev/zythis/coppermine/Copperline.java#L211-L215) alone cannot authorize breaking both blocks. |
| Assemble a Create contraption | In this plot Create allowed movement of the remote and the reinforced cell, the two actual trial variants. It refused the ordinary conduit and base cell. Vanilla piston checks refused all four. These are movement predicates on bare blocks. We did not run a moving machine. [Keep existing unbound behavior](../../dependency-integrations.md#L42) and check the exact variant and ownership before capture. |
| Break or replace by machine | The locked Create stationary and moving drill paths use `BlockHelper.destroyBlock` without a player. A player break event alone cannot cover either. The [stationary](../../../coppermine/src/main/java/dev/zythis/coppermine/mixin/CobbleforgeDrillMixin.java) and [moving](../../../coppermine/src/main/java/dev/zythis/coppermine/mixin/CobbleforgeMovingDrillMixin.java) exceptions concern the Cobbleforge. The Deployer's punch harvest has player checks. A Schematicannon allowed to overwrite block entities can replace a target through placement. The [companion miner](../../../coppermine/src/main/java/dev/zythis/coppermine/CompanionFieldwork.java#L159-L167) already refuses block entities. |
| Move a home as an operator | [HomeLinks](../../../coppermine/src/main/java/dev/zythis/coppermine/HomeLinks.java#L22-L55) rejects a cut pair and translates complete pairs. It does not verify trial steam ownership. This is a separate administrative operation. |

The machine paths above are static checks against [Create 6.0.10](../../../coppermine/mods.lock.json#L94-L98). Relevant dependency methods are `IWrenchable.onSneakWrenched` (56–70), `BlockHelper.destroyBlock` (210–263), `BlockBreakingKineticBlockEntity` (132–141), `BlockBreakingMovementBehaviour` (221–239), `DeployerHandler.tryHarvestBlock` (382–416), `SchematicannonBlockEntity.shouldPlace` (609–623), `BlockHelper.placeSchematicBlock` (368–370) and `Contraption` (708–714, 1052–1060, 1197). The latter can capture block entity metadata and remove the entity before replacing the block. An after-removal check is too late.

## What the paid trial actually proves

[The installed pack](../../steam-audit.md#check-the-installed-pack-first) has native Create boilers. The [prepaid drive](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamTrialDrive.java#L19-L46), marker and [transient endpoint attachments](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ConduitTestEndpoint.java#L27-L65) are confined to [test builds](../../../build.gradle#L71-L75). #751’s separate measurement also requires an [explicit init script](../burner-quarry-681/measure.gradle). No player can commission or dismantle the #735 paid assembly in the shipped game. The server probe above used no trial controller, marker, receipt or synthetic remote pairing.

- [The four rows](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8139935330) distinguish cold from removed. A shallow return allowed verified use of retained endpoints. A truly unloaded cell needed a stopped controller reconstructed by the fixture. Air or a foreign payer failed. A whole-line unload lost both endpoints even with matching IDs. [Two whole-process restarts](https://github.com/zekenaulty/Coppermine/issues/681#issuecomment-8143720365) repeated that outcome with 361 mB upstream, 19 at inlet and 20 spent, all 20 captured. The paid cell had zero joules. A matching saved pair alone did not restore the handlers.
- [#735](../steam-checkpoint-681/README.md) checks exact parts and balances. [Transfer](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamQuarryTransfer.java#L124-L142) also checks live conduit and handler identity. [Explicit release](../../../coppermine/src/testmod/java/dev/zythis/coppermine/SteamCheckpoint.java#L131-L141) requires a stopped, live, empty line. It disconnects and clears markers before learning whether removal succeeded. This helper never intercepts normal mining, wrenching or machine removal. There is no evidence of a current paid-steam loss in a player world.
- **First missing refusal for any production proposal.** At that stopped 361/19/20 split, a Survival crouch-wrench on the empty reinforced payer must leave the original cell, receipt, port identities, stock, inventory, belt and ground drops unchanged. Verify before any loot is handed over. As a positive control, allow ordinary pickup of an unbound cell. Once the bound line is verified stopped at zero speed, empty and fully vented, require deliberate authorized release exactly once. Refusal of the final removal must leave the original proof intact. No automatic reconstruction or refund. This remains a future acceptance case.

## Replay the installed controls

Tested on [dc5789d9](https://github.com/zekenaulty/Coppermine/commit/dc5789d987125ecd0a69071fab18b9a3d2e27bad), identical tree `1c7666a7ab6f8fd8fbf36d006b9fe4ee4cceb069` to [#751 main](https://github.com/zekenaulty/Coppermine/commit/170667bd41499e46f641b56406e47e3e732f4664). Java 21, Minecraft 1.21.1, NeoForge 21.1.268. The ordinary [pair controls](../../../coppermine/src/testmod/java/dev/zythis/coppermine/RemotePairGameTests.java#L28-L83) unlink both ends. This extra isolated case observes the actual message, remaining peer and same-site drop replacement, outside the hosted catalog.

Use a clean disposable checkout of this evidence branch with [verification prerequisites](../../../.agents/skills/copperline-verify/SKILL.md). The portable init script selects the same observer source used in the scratch run. The observer only drives the existing server methods. It stages the initial blocks and equipment and transfers the dropped stack to hand for placement. No socket client or user world. Do not infer client rendering, claim permissions, real FE transfer or movement of an assembled machine.

```sh
bash ./gradlew --offline --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests -PgameTests=partner681 \
  -I docs/evidence/remote-removal-681/observe.gradle \
  runGameTestServer --console=plain
```

Require `partner681:0`, one required test passed and the six `PARTNER681` route rows above. Compare all four movement lines, remembered targets and messages with the observations file. Those are logged rather than fully asserted. A second launch with the portable init script reproduced all 20 lines after normalizing the coordinates. Both isolated runs logged the offline Yggdrasil public key lookup failure and completed successfully. Observer SHA-256 `733839c96cbc288b59da7f6d4d1fa466fd5488f08c11d595166afa39c4d5c5c2`.
