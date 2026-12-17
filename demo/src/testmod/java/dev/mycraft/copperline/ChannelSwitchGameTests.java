package dev.mycraft.copperline;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class ChannelSwitchGameTests {
    private ChannelSwitchGameTests() {}

    private static BlockState mounted(AttachFace face, Direction facing) {
        return LightingContent.SWITCH.get().defaultBlockState()
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, face)
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, facing);
    }

    private static ChannelSwitchEntity mount(GameTestHelper h, BlockPos local, AttachFace face, Direction facing) {
        h.setBlock(local, mounted(face, facing));
        return (ChannelSwitchEntity) h.getBlockEntity(local);
    }

    private static Vec3 point(ChannelSwitchEntity panel, int socket) {
        return SwitchFrame.world(panel.getBlockState(), panel.getBlockPos(),
                SwitchFrame.centerX(socket), SwitchFrame.PLATE + .3f, SwitchFrame.centerZ(socket));
    }

    private static void use(ServerPlayer p, ChannelSwitchEntity panel, int socket, ItemStack stack) {
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var out = SwitchFrame.basis(panel.getBlockState()).getColumn(1, new org.joml.Vector3f());
        var face = Direction.getNearest(out.x, out.y, out.z);
        p.gameMode.useItemOn(p, p.serverLevel(), stack, InteractionHand.MAIN_HAND,
                new BlockHitResult(point(panel, socket), face, panel.getBlockPos(), false));
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void switchesDriveTheirOwnChannelsThroughOneConduitFace(GameTestHelper h) {
        var center = new BlockPos(3, 2, 3);
        h.setBlock(center, SolarThermalContent.CONDUIT.get());
        var hub = (CopperlineConduitEntity) h.getBlockEntity(center);
        var in = hub.port(ConduitDomain.REDSTONE, Direction.WEST);
        in.extract = true;
        in.extractChannel = DyeColor.LIME.getId();
        hub.portsChanged();
        var panel = mount(h, center.west(), AttachFace.WALL, Direction.WEST);
        int orange = DyeColor.ORANGE.getId(), blue = DyeColor.BLUE.getId(), lime = DyeColor.LIME.getId();
        panel.setChannel(0, orange);
        panel.install(1, blue, false);
        panel.install(2, orange, false);
        panel.toggle(0);
        var level = h.getLevel();
        var at = hub.getBlockPos();
        h.startSequence()
                .thenIdle(3)
                .thenExecute(() -> {
                    h.assertTrue(ConduitRedstone.level(level, at, orange) == 15, "the orange switch did not reach the network");
                    h.assertTrue(ConduitRedstone.level(level, at, blue) == 0, "an off switch drove blue");
                    h.assertTrue(ConduitRedstone.level(level, at, lime) == 0, "the face's own channel read the panel");
                    panel.toggle(1);
                    panel.toggle(2);
                    panel.toggle(0);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    h.assertTrue(ConduitRedstone.level(level, at, blue) == 15, "blue did not follow its own switch");
                    h.assertTrue(ConduitRedstone.level(level, at, orange) == 15, "a duplicate orange switch did not hold the channel");
                    panel.toggle(2);
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    h.assertTrue(ConduitRedstone.level(level, at, orange) == 0 && ConduitRedstone.level(level, at, blue) == 15,
                            "channels did not switch independently");
                    h.assertTrue(h.getBlockState(center.west()).is(LightingContent.SWITCH.get()), "the panel fell off its conduit");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void coveredWireTakesOnlyItsOwnColor(GameTestHelper h) {
        var at = new BlockPos(3, 1, 3);
        var panel = mount(h, at, AttachFace.FLOOR, Direction.NORTH);
        h.setBlock(at.east(), LightingContent.WIRE.get());
        h.setBlock(at.west(), LightingContent.WIRE.get());
        var blue = (RedAlloyWireEntity) h.getBlockEntity(at.east());
        var plain = (RedAlloyWireEntity) h.getBlockEntity(at.west());
        blue.setCover(DyeColor.BLUE);
        panel.setChannel(0, DyeColor.RED.getId());
        panel.toggle(0);
        h.startSequence()
                .thenIdle(4)
                .thenExecute(() -> {
                    h.assertTrue(blue.signal == 0, "a red switch powered blue wire");
                    h.assertTrue(plain.signal == 15, "uncovered wire did not see the switch");
                    panel.install(1, DyeColor.BLUE.getId(), true);
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    h.assertTrue(blue.signal == 15, "the blue switch did not power blue wire");
                    panel.toggle(1);
                })
                .thenIdle(4)
                .thenExecute(() -> h.assertTrue(blue.signal == 0 && plain.signal == 15, "blue wire kept a released switch"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void switchesPowerNeighborsButNotTheirSupport(GameTestHelper h) {
        var wall = new BlockPos(3, 2, 3);
        h.setBlock(wall, Blocks.STONE);
        var panel = mount(h, wall.north(), AttachFace.WALL, Direction.NORTH);
        var beside = wall.north().west();
        var behind = wall.south();
        h.setBlock(beside, Blocks.REDSTONE_LAMP);
        h.setBlock(behind, Blocks.REDSTONE_LAMP);
        panel.toggle(0);
        h.startSequence()
                .thenIdle(2)
                .thenExecute(() -> {
                    h.assertTrue(h.getBlockState(beside).getValue(RedstoneLampBlock.LIT), "the switch did not light a neighbor like a lever");
                    h.assertFalse(h.getBlockState(behind).getValue(RedstoneLampBlock.LIT), "the switch powered through its support");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 10)
    public static void socketsMapToTheirOwnCellOnEveryMounting(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(1, 1, 1));
        for (var face : AttachFace.values()) for (var facing : Direction.Plane.HORIZONTAL) {
            var state = mounted(face, facing);
            var box = SwitchFrame.shape(state).bounds().move(pos);
            for (int s = 0; s < ChannelSwitchEntity.SOCKETS; s++) {
                var hit = SwitchFrame.world(state, pos, SwitchFrame.centerX(s), SwitchFrame.PLATE + .3f, SwitchFrame.centerZ(s));
                h.assertTrue(SwitchFrame.socket(SwitchFrame.local(state, pos, hit)) == s, "socket " + s + " moved on " + face + " " + facing);
                h.assertTrue(box.inflate(1e-4).contains(hit), "socket " + s + " sits outside the outline on " + face + " " + facing);
            }
        }
        // Walls read upright: the player facing a north panel looks south, so their left is east.
        var north = mounted(AttachFace.WALL, Direction.NORTH);
        Vec3 s0 = cell(north, pos, 0), s3 = cell(north, pos, 3), s12 = cell(north, pos, 12);
        h.assertTrue(s0.y > s12.y && s0.x > s3.x, "the north wall panel is not read top left first");
        h.assertTrue(s0.z > pos.getZ() + .8, "the north wall panel is not against its southern support");
        var east = mounted(AttachFace.WALL, Direction.EAST);
        h.assertTrue(cell(east, pos, 0).z > cell(east, pos, 3).z, "the east wall panel is mirrored");
        var floor = mounted(AttachFace.FLOOR, Direction.NORTH);
        h.assertTrue(cell(floor, pos, 0).z < cell(floor, pos, 12).z && cell(floor, pos, 0).x < cell(floor, pos, 3).x,
                "a floor panel does not face the player who placed it");
        h.succeed();
    }

    private static Vec3 cell(BlockState state, BlockPos pos, int socket) {
        return SwitchFrame.world(state, pos, SwitchFrame.centerX(socket), SwitchFrame.PLATE, SwitchFrame.centerZ(socket));
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void dyesAndSwitchItemsConfigureWithoutFlipping(GameTestHelper h) {
        var local = new BlockPos(3, 2, 3);
        h.setBlock(local.south(), Blocks.STONE);
        var panel = mount(h, local, AttachFace.WALL, Direction.NORTH);
        var p = IntegratedKilnGameTests.actor(h, panel.getBlockPos().north(2));
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        use(p, panel, 7, ItemStack.EMPTY);
        h.assertTrue(panel.isOn(0), "a click anywhere on a single switch did not flip it");
        var dye = new ItemStack(Items.BLUE_DYE);
        use(p, panel, 0, dye);
        h.assertTrue(panel.channel(0) == DyeColor.BLUE.getId() && panel.isOn(0) && dye.getCount() == 1,
                "dye did not set the channel cleanly");
        var spare = new ItemStack(LightingContent.SWITCH_ITEM.get(), 2);
        use(p, panel, 0, spare);
        h.assertTrue(panel.count() == 2 && spare.getCount() == 1 && panel.isOn(0) && !panel.isOn(1),
                "adding a switch flipped one or kept the item");
        h.assertTrue(panel.channel(1) == DyeColor.WHITE.getId(), "the new switch did not take a free channel");
        use(p, panel, 1, ItemStack.EMPTY);
        h.assertTrue(panel.isOn(1) && panel.isOn(0), "the panel did not flip only the clicked switch");
        use(p, panel, 2, ItemStack.EMPTY);
        h.assertTrue(panel.count() == 2 && !panel.installed(2), "an empty socket reacted");
        p.setShiftKeyDown(true);
        use(p, panel, 1, ItemStack.EMPTY);
        h.assertTrue(panel.count() == 1 && !panel.installed(1), "crouch-use did not take the switch back");
        boolean returned = false;
        for (var stack : p.getInventory().items) {
            var carried = stack.get(LightingContent.SWITCH_PANEL.get());
            returned |= stack.is(LightingContent.SWITCH_ITEM.get()) && carried != null && carried.count() == 1 && carried.on() == 1;
        }
        h.assertTrue(returned, "the removed switch did not keep its position");
        use(p, panel, 0, ItemStack.EMPTY);
        h.assertTrue(panel.count() == 1, "the last switch came out of its block");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void panelsKeepSwitchesThroughSavesAndPickup(GameTestHelper h) {
        var local = new BlockPos(2, 1, 2);
        var panel = mount(h, local, AttachFace.FLOOR, Direction.EAST);
        panel.setChannel(0, DyeColor.RED.getId());
        panel.install(5, DyeColor.LIGHT_BLUE.getId(), true);
        panel.install(15, DyeColor.RED.getId(), false);
        panel.toggle(0);
        var snapshot = panel.panel();
        var registries = h.getLevel().registryAccess();
        var copy = mount(h, local.east(2), AttachFace.FLOOR, Direction.EAST);
        copy.loadWithComponents(panel.saveWithFullMetadata(registries), registries);
        h.assertTrue(copy.panel().equals(snapshot), "saving lost switches, channels or positions");
        Codec<ChannelSwitchEntity.Panel> codec = ChannelSwitchEntity.Panel.CODEC;
        h.assertTrue(codec.parse(NbtOps.INSTANCE, codec.encodeStart(NbtOps.INSTANCE, snapshot).getOrThrow()).getOrThrow().equals(snapshot),
                "the item form did not survive its codec");

        var at = panel.getBlockPos();
        var p = IntegratedKilnGameTests.actor(h, at);
        p.setGameMode(GameType.SURVIVAL);
        h.assertTrue(p.gameMode.destroyBlock(at), "survival break failed");
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2),
                e -> e.getItem().is(LightingContent.SWITCH_ITEM.get()));
        h.assertTrue(drops.size() == 1 && snapshot.equals(drops.getFirst().getItem().get(LightingContent.SWITCH_PANEL.get())),
                "breaking did not keep the panel on its item");
        var kit = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        var dest = at.south(2);
        h.getLevel().setBlockAndUpdate(dest.below(), Blocks.STONE.defaultBlockState());
        p.setShiftKeyDown(false);
        p.setPos(dest.getX() + .5, dest.getY(), dest.getZ() + 1.5);
        p.setItemInHand(InteractionHand.MAIN_HAND, kit);
        var placedResult = p.gameMode.useItemOn(p, h.getLevel(), kit, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(dest.below()).add(0, .5, 0), Direction.UP, dest.below(), false));
        var found = h.getLevel().getBlockEntity(dest);
        h.assertTrue(found instanceof ChannelSwitchEntity placed && placed.panel().equals(snapshot),
                "placing the item did not restore the panel: " + placedResult + " " + h.getLevel().getBlockState(dest)
                        + " " + (found instanceof ChannelSwitchEntity placed ? placed.panel() + " vs " + snapshot : found));

        var plain = mount(h, local.north(), AttachFace.FLOOR, Direction.NORTH);
        h.assertTrue(plain.collectComponents().get(LightingContent.SWITCH_PANEL.get()) == null,
                "a fresh switch would not stack with crafted ones");
        h.succeed();
    }
}
