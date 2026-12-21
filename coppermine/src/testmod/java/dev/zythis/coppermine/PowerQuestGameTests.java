package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;

/** The Power Line chapter's witnessed facts: each is earned by looking at working power, never by an idle block. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PowerQuestGameTests {
    private static ServerPlayer looker(GameTestHelper h, BlockPos local) {
        var p = IntegratedKilnGameTests.actor(h, h.absolutePos(local));
        p.setShiftKeyDown(false);
        return p;
    }

    /** A detached player has no network channel to open a screen on, so this one just notes the menu was asked for. */
    private static ServerPlayer screenless(GameTestHelper h, BlockPos local, boolean[] opened) {
        var l = h.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "DynamoTester");
        var p = new ServerPlayer(l.getServer(), l, profile, ClientInformation.createDefault()) {
            @Override public OptionalInt openMenu(MenuProvider menu) { opened[0] = true; return OptionalInt.empty(); }
            @Override public OptionalInt openMenu(MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra) { opened[0] = true; return OptionalInt.empty(); }
        };
        p.connection = new ServerGamePacketListenerImpl(l.getServer(), new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        p.getAbilities().instabuild = false;
        var at = h.absolutePos(local);
        p.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5);
        return p;
    }

    private static void use(ServerPlayer p, ItemStack held, BlockPos abs) {
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        p.gameMode.useItemOn(p, p.serverLevel(), held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(abs), Direction.SOUTH, abs, false));
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void inspectingAPoweredLightAndAChargedBatteryWitnessesThem(GameTestHelper h) {
        var lamp = new BlockPos(2, 1, 3);
        var cell = new BlockPos(4, 1, 3);
        h.setBlock(lamp, LightingContent.LAMP.get());
        h.setBlock(cell, PowerContent.BATTERIES.get(0).get());
        var p = looker(h, new BlockPos(3, 1, 3));
        use(p, ItemStack.EMPTY, h.absolutePos(lamp));
        use(p, ItemStack.EMPTY, h.absolutePos(cell));
        h.assertTrue(!Copperline.has(p, PowerQuests.FIRST_LIGHT) && !Copperline.has(p, PowerQuests.STORED_CHARGE),
                "an unpowered lamp or an empty battery was witnessed");
        h.setBlock(new BlockPos(3, 1, 3), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        var light = (ElectricLightEntity) h.getBlockEntity(lamp);
        var battery = (PowerBatteryEntity) h.getBlockEntity(cell);
        h.succeedWhen(() -> {
            h.assertTrue(light.lit() && battery.energy() > 0, "lamp lit " + light.lit() + ", battery " + battery.energy());
            use(p, ItemStack.EMPTY, h.absolutePos(lamp));
            use(p, ItemStack.EMPTY, h.absolutePos(cell));
            h.assertTrue(Copperline.has(p, PowerQuests.FIRST_LIGHT), "inspecting a lit lamp did not record first_light");
            h.assertTrue(Copperline.has(p, PowerQuests.STORED_CHARGE), "inspecting a charged battery did not record stored_charge");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void inspectingAGeneratorWitnessesOnlyAShaftItTurns(GameTestHelper h) {
        var bare = new BlockPos(5, 1, 5);
        var gen = new BlockPos(2, 2, 2);
        h.setBlock(bare, PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        h.setBlock(gen.below(), AllBlocks.SHAFT.get().defaultBlockState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Y));
        h.setBlock(gen, PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        var p = looker(h, new BlockPos(3, 1, 3));
        h.runAfterDelay(30, () -> {
            use(p, ItemStack.EMPTY, h.absolutePos(bare));
            h.assertTrue(!Copperline.has(p, PowerQuests.TURNED_SHAFT), "a generator with no shaft below was witnessed");
            use(p, ItemStack.EMPTY, h.absolutePos(gen));
            h.assertTrue(Copperline.has(p, PowerQuests.TURNED_SHAFT), "inspecting a generator turning a shaft did not record turned_shaft");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void openingARunningDynamoWitnessesIt(GameTestHelper h) {
        var at = new BlockPos(3, 1, 3);
        h.setBlock(at, WaterMillContent.DYNAMOS.get(WaterMillTier.ADVANCED_COMPACT.ordinal()).get().defaultBlockState().setValue(CompactWaterMillBlock.HORIZONTAL_AXIS, Direction.Axis.Z));
        var mill = (CompactWaterMillEntity) h.getBlockEntity(at);
        boolean[] opened = {false};
        var p = screenless(h, at, opened);
        h.succeedWhen(() -> {
            h.assertTrue(mill.lastFe() > 0, "the dynamo makes no FE yet");
            use(p, ItemStack.EMPTY, h.absolutePos(at));
            h.assertTrue(opened[0], "the dynamo's screen was not opened");
            h.assertTrue(Copperline.has(p, PowerQuests.DYNAMO_RUNNING), "opening a running dynamo did not record dynamo_running");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void fittingAGeneratorToTheRefineryWitnessesThePlant(GameTestHelper h) {
        var at = new BlockPos(3, 1, 3);
        h.getLevel().setBlockAndUpdate(h.absolutePos(at), AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant = (AdvancedRefineryEntity) h.getBlockEntity(at);
        var p = looker(h, at);
        var held = new ItemStack(PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        use(p, held, h.absolutePos(at));
        h.assertTrue(!plant.generator.empty(), "the refinery did not take the generator");
        h.assertTrue(Copperline.has(p, PowerQuests.REFINERY_PLANT), "fitting a generator did not record refinery_plant");
        h.succeed();
    }
}
