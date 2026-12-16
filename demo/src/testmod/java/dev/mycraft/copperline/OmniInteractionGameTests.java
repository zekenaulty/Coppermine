package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class OmniInteractionGameTests {
    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = CopperlineGameTests.actor(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        var at = helper.absolutePos(new BlockPos(2, 3, 2));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        return player;
    }

    /** Keep native menu opening and closing; replace only the absent socket transport. */
    static void localConnection(ServerPlayer player) {
        var wire = player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { }
        };
    }

    @GameTest(template = "test_room")
    public static void utilityInstallPreservesBothItemsAndOriginalIdentity(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var tool = OmniToolGameTests.fresh();
        tool.setDamageValue(17);
        tool.set(DataComponents.CUSTOM_NAME, Component.literal("Persistent hammer"));
        CustomData.update(DataComponents.CUSTOM_DATA, tool, data -> data.putString("OtherOwner", "keep me"));
        var cord = new ItemStack(FieldKitContent.SURVEY_CORD.get());
        cord.set(DataComponents.CUSTOM_NAME, Component.literal("North survey cord"));
        var knot = new net.minecraft.nbt.CompoundTag();
        knot.putString("dimension", helper.getLevel().dimension().location().toString());
        knot.putLong("pos", helper.absolutePos(new BlockPos(3, 3, 3)).asLong());
        CustomData.update(DataComponents.CUSTOM_DATA, cord, data -> data.put(SurveyCordItem.MARK, knot));
        var originalTool = tool.copy();
        var originalCord = cord.copy();
        var installed = OmniAttachments.install(tool, cord, lookup);
        helper.assertTrue(!installed.isEmpty() && OmniTool.id(installed).equals(OmniTool.id(tool))
            && installed.getDamageValue() == 17 && installed.getHoverName().getString().equals("Persistent hammer")
            && installed.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString("OtherOwner").equals("keep me"),
            "installation replaced tool identity, wear, name or unrelated data");
        helper.assertTrue(ItemStack.matches(tool, originalTool) && ItemStack.matches(cord, originalCord),
            "preview installation mutated an input");
        var restored = ItemStack.parse(lookup, installed.save(lookup)).orElseThrow();
        helper.assertTrue(ItemStack.matches(OmniAttachments.attachment(restored, OmniAttachments.Type.SURVEY_CORD, lookup), originalCord),
            "attachment components or knot were lost during item serialization");
        helper.assertTrue(OmniAttachments.install(restored, cord, lookup).isEmpty()
            && OmniAttachments.install(restored, new ItemStack(Items.DIRT), lookup).isEmpty(),
            "a duplicate or unsupported attachment was accepted");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void modeIntentRequiresHeldIdentityAndInstalledFunction(GameTestHelper helper) {
        var player = player(helper, "OmniSelector");
        var tool = OmniToolGameTests.fresh();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        UUID id = OmniTool.id(tool);
        helper.assertTrue(!OmniActionPayload.select(UUID.randomUUID(), OmniTool.Mode.SMART).apply(player)
            && !OmniActionPayload.select(id, OmniTool.Mode.SURVEY_CORD).apply(player)
            && !OmniActionPayload.select(id, OmniTool.Mode.SURVEY_COMPASS).apply(player)
            && OmniTool.mode(tool) == OmniTool.Mode.SMART, "a stale identity or uninstalled survey instrument changed the mode");
        tool = OmniAttachments.install(tool, new ItemStack(FieldKitContent.SURVEY_CORD.get()), player.registryAccess());
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        helper.assertTrue(OmniActionPayload.select(id, OmniTool.Mode.SURVEY_CORD).apply(player)
            && OmniTool.mode(tool) == OmniTool.Mode.SURVEY_CORD, "an installed survey selection failed");
        helper.assertTrue(OmniActionPayload.select(id, OmniTool.Mode.SMART).apply(player)
            && OmniTool.mode(tool) == OmniTool.Mode.SMART, "returning from survey mode to SMART failed");
        player.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        helper.assertTrue(!OmniActionPayload.select(id, OmniTool.Mode.SURVEY_CORD).apply(player)
            && OmniTool.mode(player.getMainHandItem()) == OmniTool.Mode.SMART, "a delayed action affected the replacement tool");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void sneakUseInAirDoesNotCycleOrBlockTheOffhand(GameTestHelper helper) {
        var player = player(helper, "OmniOffhand");
        var tool = OmniToolGameTests.fresh();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        player.setShiftKeyDown(true);
        var result = tool.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(result.getResult() == InteractionResult.PASS && OmniTool.mode(tool) == OmniTool.Mode.SMART
            && player.getOffhandItem().is(Items.TORCH), "air sneak-use changed a mode or swallowed offhand fallback");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void ordinaryOmniOpensAndLinksTheLiveBeltWithoutATerminal(GameTestHelper helper) {
        var player = player(helper, "DefaultBeltAccess");
        localConnection(player);
        var tool = OmniToolGameTests.fresh();
        tool.setDamageValue(tool.getMaxDamage() - 1);
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var data = BeltContent.read(belt);
        var stock = BeltContent.storage(data, player.registryAccess());
        BeltContent.insert(stock, new ItemStack(Items.COPPER_INGOT, 18));
        BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setItemInHand(InteractionHand.OFF_HAND, belt);
        var id = OmniTool.id(tool);
        helper.assertTrue(!OmniAttachments.has(tool, OmniAttachments.Type.BELT_TERMINAL), "fixture unexpectedly supplied a terminal");
        helper.assertTrue(OmniActionPayload.utility(id, OmniActionPayload.LINK_BELT).apply(player)
            && BeltContent.read(belt).getUUID("Tool").equals(id), "ordinary worn Omni could not link the equipped belt");
        helper.assertTrue(OmniActionPayload.utility(id, OmniActionPayload.OPEN_BELT).apply(player)
            && player.containerMenu instanceof BeltMenu, "normal selector action still requires a terminal fitting");
        var menu = (BeltMenu)player.containerMenu;
        menu.broadcastChanges();
        menu.clicked(0, 1, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().is(Items.COPPER_INGOT) && menu.getCarried().getCount() == 1
            && BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(Items.COPPER_INGOT) == 17,
            "default belt access did not transact with the original equipped belt");
        player.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        helper.assertTrue(!menu.stillValid(player), "a replacement Omni retained the old tool's belt access");
        menu.clicked(0, 1, ClickType.PICKUP, player);
        helper.assertTrue(BeltContent.storage(BeltContent.read(belt), player.registryAccess()).typeCount(Items.COPPER_INGOT) == 17,
            "stale belt menu withdrew another item");
        player.closeContainer();
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void defaultBeltActionsRejectMissingBeltAndUnrelatedScreens(GameTestHelper helper) {
        var player = player(helper, "MissingBeltAccess");
        localConnection(player);
        var tool = OmniToolGameTests.fresh();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        var id = OmniTool.id(tool);
        helper.assertTrue(!OmniActionPayload.utility(id, OmniActionPayload.OPEN_BELT).apply(player)
            && !OmniActionPayload.utility(id, OmniActionPayload.LINK_BELT).apply(player)
            && player.containerMenu == player.inventoryMenu, "an absent belt opened a phantom menu");
        var belt = new ItemStack(BeltContent.BELT.get());
        player.setItemInHand(InteractionHand.OFF_HAND, belt);
        helper.assertTrue(OmniActionPayload.utility(id, OmniActionPayload.OPEN_BELT).apply(player), "empty equipped belt should still be inspectable");
        helper.assertTrue(!OmniActionPayload.select(id, OmniTool.Mode.SMART).apply(player)
            && !OmniActionPayload.utility(id, OmniActionPayload.LINK_BELT).apply(player),
            "a stale selector packet changed state while a container was open");
        player.closeContainer();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        helper.assertTrue(!OmniActionPayload.utility(id, OmniActionPayload.OPEN_BELT).apply(player), "non-Omni held item opened the belt");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void wornOmniTerminalUsesOriginalBeltAndRejectsStaleAccess(GameTestHelper helper) {
        var player = player(helper, "OmniTerminal");
        var tool = OmniAttachments.install(OmniToolGameTests.fresh(), new ItemStack(BeltContent.TERMINAL.get()), player.registryAccess());
        tool.setDamageValue(tool.getMaxDamage() - 1);
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltContent.install(belt, new ItemStack(BeltContent.MAGNET.get()));
        var id = BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("FilterMode", 2);
        Copperline.child(data, "Filter").putString("0", "minecraft:dirt");
        var stock = BeltContent.storage(data, player.registryAccess());
        BeltContent.insert(stock, new ItemStack(Items.COPPER_INGOT, 48));
        BeltContent.saveStorage(belt, data, stock, player.registryAccess());
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setItemInHand(InteractionHand.OFF_HAND, belt);
        helper.assertTrue(OmniActionPayload.utility(OmniTool.id(tool), OmniActionPayload.LINK_BELT).apply(player)
            && BeltContent.read(belt).getUUID("Tool").equals(OmniTool.id(tool)), "the worn tool could not pair its belt");
        var menu = new BeltMenu(96, player.getInventory(), id, null, InteractionHand.MAIN_HAND, OmniTool.id(tool));
        player.containerMenu = menu;
        menu.broadcastChanges();
        helper.assertTrue(menu.stillValid(player) && menu.count(0) == 48, "terminal did not open the original belt stock");
        menu.clicked(0, 1, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried().getCount() == 1 && BeltContent.storage(BeltContent.read(belt), player.registryAccess())
            .exactCount(new ItemStack(Items.COPPER_INGOT)) == 47 && BeltContent.read(belt).getInt("FilterMode") == 2,
            "terminal transfer changed a copy of the belt or discarded its filter");
        var replacement = OmniAttachments.install(OmniToolGameTests.fresh(), new ItemStack(BeltContent.TERMINAL.get()), player.registryAccess());
        player.setItemInHand(InteractionHand.MAIN_HAND, replacement);
        helper.assertTrue(!menu.stillValid(player), "another terminal-fitted tool kept the old menu authorized");
        menu.clicked(0, 1, ClickType.PICKUP, player);
        helper.assertTrue(BeltContent.storage(BeltContent.read(belt), player.registryAccess())
            .exactCount(new ItemStack(Items.COPPER_INGOT)) == 47, "stale menu access withdrew another item");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void installedCordRetiesItsOwnKnotBeforeUsingTheBlock(GameTestHelper helper) {
        var player = player(helper, "OmniSurveyCord");
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(pos, Blocks.LEVER.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE,
            net.minecraft.world.level.block.state.properties.AttachFace.FLOOR), 3);
        var tool = OmniAttachments.install(OmniToolGameTests.fresh(), new ItemStack(FieldKitContent.SURVEY_CORD.get()), player.registryAccess());
        tool.set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.SURVEY_CORD);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        player.gameMode.useItemOn(player, level, tool, InteractionHand.MAIN_HAND, hit);
        var cord = OmniAttachments.attachment(tool, OmniAttachments.Type.SURVEY_CORD, player.registryAccess());
        helper.assertTrue(SurveyCordItem.knot(cord) != null && SurveyCordItem.knot(cord).pos().equals(pos)
            && !level.getBlockState(pos).getValue(LeverBlock.POWERED), "measurement did not save its knot or accidentally toggled the lever");
        var denied = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player,
            InteractionHand.MAIN_HAND, pos.below(), new BlockHitResult(Vec3.atCenterOf(pos.below()), Direction.UP, pos.below(), false));
        denied.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(denied);
        cord = OmniAttachments.attachment(tool, OmniAttachments.Type.SURVEY_CORD, player.registryAccess());
        helper.assertTrue(denied.isCanceled() && denied.getCancellationResult() == InteractionResult.FAIL
            && SurveyCordItem.knot(cord).pos().equals(pos), "a prior block-use denial was bypassed by the installed cord");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void installedCompassKeepsBearingAndUsesItsOwnSurveyModes(GameTestHelper helper) {
        var player = player(helper, "OmniSurveyCompass");
        var compass = new ItemStack(ExpeditionContent.COMPASS.get());
        compass.set(DataComponents.CUSTOM_NAME, Component.literal("Old survey bearing"));
        compass.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(java.util.Optional.of(
            GlobalPos.of(player.level().dimension(), player.blockPosition())), false));
        CustomData.update(DataComponents.CUSTOM_DATA, compass, data -> data.putString("SurveyMode", "DUNGEON"));
        var tool = OmniAttachments.install(OmniToolGameTests.fresh(), compass, player.registryAccess());
        var installed = OmniAttachments.attachment(tool, OmniAttachments.Type.SURVEY_COMPASS, player.registryAccess());
        helper.assertTrue(ItemStack.matches(compass, installed), "installation discarded compass mode, target or name");
        tool.set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.SURVEY_COMPASS);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setShiftKeyDown(true);
        tool.use(player.level(), player, InteractionHand.MAIN_HAND);
        installed = OmniAttachments.attachment(tool, OmniAttachments.Type.SURVEY_COMPASS, player.registryAccess());
        helper.assertTrue(OmniTool.is(player.getMainHandItem()) && SurveyCompass.mode(installed) == SurveyCompass.Mode.POSTMARK
            && SurveyCompass.mode(compass) == SurveyCompass.Mode.DUNGEON && installed.getHoverName().equals(compass.getHoverName())
            && SurveyCompass.canReadPostmarks(tool), "attached compass action replaced the Omni or lost the donor's independent state");
        tool.remove(ToolmakingContent.OMNI_MODE.get());
        helper.assertTrue(!SurveyCompass.canReadPostmarks(tool), "inactive compass attachment stole another mode's interaction");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void settingsSavePreservesSpentBudgetUnlessExplicitlyChanged(GameTestHelper helper) {
        var player = player(helper, "OmniBudgetSettings");
        var tool = OmniMaintenance.install(OmniToolGameTests.fresh());
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        OmniMaintenance.configure(player, tool, OmniMaintenance.Mode.XP, 100, 7, 0);
        var id = OmniTool.id(tool);
        helper.assertTrue(new OmniActionPayload(id, OmniActionPayload.MAINTENANCE,
            OmniMaintenance.Mode.MATERIALS_THEN_XP.ordinal(), 120, -1, 2).apply(player)
            && OmniMaintenance.settings(tool).xpAllowance() == 7, "saving a different setting renewed the remaining XP budget");
        helper.assertTrue(new OmniActionPayload(id, OmniActionPayload.MAINTENANCE,
            OmniMaintenance.Mode.XP.ordinal(), 120, 25, 2).apply(player)
            && OmniMaintenance.settings(tool).xpAllowance() == 25, "an explicit replacement allowance was not saved");
        helper.assertTrue(!new OmniActionPayload(id, OmniActionPayload.MAINTENANCE,
            OmniMaintenance.Mode.XP.ordinal(), 120, OmniMaintenance.MAX_XP_ALLOWANCE + 1, 2).apply(player)
            && OmniMaintenance.settings(tool).xpAllowance() == 25, "an invalid settings packet bypassed the allowance limit");
        helper.succeed();
    }
}
