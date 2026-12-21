package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Copying and pasting conduit settings with an Omni-Tool (#231). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ConduitClipboardGameTests {
    private ConduitClipboardGameTests() {}

    private static CopperlineConduitEntity conduit(GameTestHelper h, BlockPos local) {
        h.setBlock(local, SolarThermalContent.CONDUIT.get());
        return (CopperlineConduitEntity) h.getBlockEntity(local);
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aTurnedFaceKeepsItsRulesInPlace(GameTestHelper h) {
        for (var from : Direction.values()) for (var to : Direction.values()) {
            h.assertTrue(ConduitClipboard.turn(from, to, from) == to && ConduitClipboard.turn(from, to, from.getOpposite()) == to.getOpposite(),
                    "turning " + from + " onto " + to + " moved the face or its block's near side");
            var seen = java.util.EnumSet.noneOf(Direction.class);
            for (var d : Direction.values()) seen.add(ConduitClipboard.turn(from, to, d));
            h.assertTrue(seen.size() == 6, "turning " + from + " onto " + to + " is not a rotation");
        }
        h.assertTrue(ConduitClipboard.turn(Direction.NORTH, Direction.EAST, Direction.WEST) == Direction.NORTH
                && ConduitClipboard.turn(Direction.NORTH, Direction.EAST, Direction.UP) == Direction.UP, "a quarter turn went the wrong way");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aFaceClipPastesOntoAnotherFaceAndLeavesTheRestAlone(GameTestHelper h) {
        var r = h.getLevel().registryAccess();
        var a = conduit(h, new BlockPos(2, 1, 2));
        var b = conduit(h, new BlockPos(5, 1, 2));
        var port = a.port(ConduitDomain.ITEM, Direction.NORTH);
        port.insert = true;
        port.insertChannel = 1;
        port.priority = 5;
        port.speed = 3;
        port.insertFilter.items[0] = new ItemStack(Items.IRON_INGOT);
        var top = a.rule(ConduitDomain.ITEM, Direction.NORTH, Direction.UP, 2);
        top.extract = true;
        top.extractChannel = 4;
        var side = a.rule(ConduitDomain.ITEM, Direction.NORTH, Direction.WEST, 1);
        side.insert = true;
        a.port(ConduitDomain.FLUID, Direction.NORTH).extract = true;
        // The destination's other settings must survive.
        b.port(ConduitDomain.ITEM, Direction.NORTH).insert = true;
        b.port(ConduitDomain.FLUID, Direction.EAST).extract = true;
        var clip = ConduitClipboard.copy(a, ConduitClipboard.Scope.FACE_DOMAIN, Direction.NORTH, ConduitDomain.ITEM, r);
        h.assertTrue(clip.domains().equals(java.util.List.of(ConduitDomain.ITEM)) && clip.size() == 3, "the clip held " + clip.size() + " ports");

        var preview = ConduitClipboard.paste(b, clip, Direction.EAST, f -> true, r, false);
        h.assertTrue(preview.changed() == 3 && !b.port(ConduitDomain.ITEM, Direction.EAST).insert, "a preview changed the conduit or miscounted");
        var result = ConduitClipboard.paste(b, clip, Direction.EAST, f -> true, r, true);
        h.assertTrue(result.changed() == 3 && result.skippedRules() == 0, "the paste set " + result.changed() + " ports");
        var east = b.port(ConduitDomain.ITEM, Direction.EAST);
        h.assertTrue(east.insert && east.insertChannel == 1 && east.priority == 5 && east.speed == 3
                && east.insertFilter.items[0].is(Items.IRON_INGOT), "the face's settings did not arrive");
        var turnedTop = b.rule(ConduitDomain.ITEM, Direction.EAST, Direction.UP, 2);
        var turnedSide = b.rule(ConduitDomain.ITEM, Direction.EAST, Direction.NORTH, 1);
        h.assertTrue(turnedTop.extract && turnedTop.extractChannel == 4 && turnedSide.insert, "the block-face rules were not turned with the face");
        h.assertTrue(b.port(ConduitDomain.ITEM, Direction.NORTH).insert && b.port(ConduitDomain.FLUID, Direction.EAST).extract
                && !b.port(ConduitDomain.FLUID, Direction.EAST).insert, "the paste touched settings outside its scope");
        h.assertTrue(ConduitClipboard.paste(b, clip, Direction.EAST, f -> true, r, true).changed() == 0, "pasting twice changed something");

        // Without the block beside the face, rules stay as they were and the primary port still pastes.
        var c = conduit(h, new BlockPos(5, 1, 5));
        var own = c.rule(ConduitDomain.ITEM, Direction.SOUTH, Direction.UP, 3);
        own.insert = true;
        var partial = ConduitClipboard.paste(c, clip, Direction.SOUTH, f -> false, r, true);
        h.assertTrue(partial.skippedRules() == 2 && c.port(ConduitDomain.ITEM, Direction.SOUTH).insert
                && c.rule(ConduitDomain.ITEM, Direction.SOUTH, Direction.UP, 3).insert, "rules were pasted or lost without access to the block");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theOmniToolCarriesAWholeConduitBetweenConduits(GameTestHelper h) {
        var a = conduit(h, new BlockPos(2, 1, 2));
        var b = conduit(h, new BlockPos(4, 1, 2));
        h.setBlock(new BlockPos(1, 1, 2), Blocks.CHEST);
        h.setBlock(new BlockPos(3, 1, 3), Blocks.CHEST);
        var p = IntegratedKilnGameTests.actor(h, h.absolutePos(new BlockPos(3, 1, 2)));
        ConduitItemGameTests.localConnection(p);
        var tool = OmniToolGameTests.fresh();
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        a.port(ConduitDomain.ITEM, Direction.WEST).extract = true;
        a.port(ConduitDomain.REDSTONE, Direction.EAST).insert = true;
        a.port(ConduitDomain.ENERGY, Direction.UP).insert = false;
        CopperlineConduitBlock.toggleFace(h.getLevel(), a.getBlockPos(), Direction.DOWN);
        h.assertTrue(a.isSideClosed(Direction.DOWN), "the fixture face did not close");

        ConduitMenu.open(p, a, Direction.WEST);
        var menu = (ConduitMenu) p.containerMenu;
        h.assertTrue(menu.clickMenuButton(p, ConduitMenu.COPY + ConduitClipboard.Scope.CONDUIT.ordinal()), "the screen did not copy");
        var clip = ConduitClipboard.clip(tool);
        h.assertTrue(clip != null && clip.scope() == ConduitClipboard.Scope.CONDUIT && clip.domains().size() == 4,
                "the Omni-Tool did not take the whole conduit");
        var registries = h.getLevel().registryAccess();
        var saved = ItemStack.parse(registries, tool.save(registries)).orElseThrow();
        h.assertTrue(clip.equals(ConduitClipboard.clip(saved)), "the clip did not survive saving the tool");
        p.closeContainer();

        ConduitMenu.open(p, b, Direction.WEST);
        menu = (ConduitMenu) p.containerMenu;
        p.setGameMode(GameType.SPECTATOR);
        h.assertFalse(menu.clickMenuButton(p, ConduitMenu.PASTE), "a spectator pasted");
        p.setGameMode(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        h.assertFalse(menu.clickMenuButton(p, ConduitMenu.PASTE), "an Omni-Tool with nothing copied pasted");
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        h.assertFalse(menu.clickMenuButton(p, ConduitMenu.COPY), "copying worked without an Omni-Tool");
        p.setItemInHand(InteractionHand.OFF_HAND, tool);
        h.assertTrue(menu.clickMenuButton(p, ConduitMenu.PASTE), "the off-hand Omni-Tool did not paste");
        h.assertTrue(b.port(ConduitDomain.ITEM, Direction.WEST).extract && b.port(ConduitDomain.REDSTONE, Direction.EAST).insert
                && !b.port(ConduitDomain.ENERGY, Direction.UP).insert, "the whole conduit did not paste face for face");
        h.assertFalse(b.isSideClosed(Direction.DOWN), "a closed face was pasted");
        h.assertTrue(a.isSideClosed(Direction.DOWN), "the source conduit changed");
        h.assertFalse(menu.clickMenuButton(p, ConduitMenu.PASTE), "pasting a matching clip reported a change");
        p.closeContainer();
        h.succeed();
    }
}
