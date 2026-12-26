package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The inventory key opens a worn Work Belt, preferring its fitted Project Table. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BeltInventoryKeyGameTests {
    /** A detached player cannot open a real screen, so it records what it was asked to open. */
    static ServerPlayer recorder(GameTestHelper h, List<MenuProvider> opened) {
        var l = h.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "BeltKeyTester");
        var p = new ServerPlayer(l.getServer(), l, profile, ClientInformation.createDefault()) {
            @Override public OptionalInt openMenu(MenuProvider menu) { opened.add(menu); return OptionalInt.empty(); }
            @Override public OptionalInt openMenu(MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra) { opened.add(menu); return OptionalInt.empty(); }
        };
        p.connection = new ServerGamePacketListenerImpl(l.getServer(), new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        p.getAbilities().instabuild = false;
        var at = h.absolutePos(new BlockPos(3, 1, 3));
        p.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        return p;
    }

    private static ItemStack belt() {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        return belt;
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void theInventoryKeyOpensOnlyAWornBelt(GameTestHelper h) {
        var opened = new ArrayList<MenuProvider>();
        var p = recorder(h, opened);
        h.assertTrue(!BeltContent.openFromInventoryKey(p) && opened.isEmpty(), "no belt, yet something opened");
        p.setItemInHand(InteractionHand.OFF_HAND, belt());
        h.assertTrue(!BeltContent.openFromInventoryKey(p) && opened.isEmpty(), "a belt held offhand for fitting took over the inventory key");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        p.setItemSlot(EquipmentSlot.CHEST, belt());
        h.assertTrue(BeltContent.openFromInventoryKey(p) && opened.size() == 1
                && opened.get(0).createMenu(1, p.getInventory(), p) instanceof BeltMenu, "a worn belt did not open its supplies");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aBeltWithAProjectTableOpensItsWorkbench(GameTestHelper h) {
        var opened = new ArrayList<MenuProvider>();
        var p = recorder(h, opened);
        var belt = belt();
        p.setItemSlot(EquipmentSlot.CHEST, belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), p) == 1, "the Project Table did not fit");
        h.assertTrue(BeltContent.openFromInventoryKey(p) && opened.size() == 1, "the inventory key opened nothing");
        var table = BeltWorkshop.live(p, belt).table();
        h.assertTrue(opened.get(0) == table && table.stillValid(p), "the inventory key did not open the belt's own workbench");
        BeltWorkshop.live(p, belt).openControls(p);
        h.assertTrue(opened.size() == 2 && opened.get(1).createMenu(2, p.getInventory(), p) instanceof BeltMenu,
                "the workbench's Work Belt button did not return to the belt");
        h.succeed();
    }

    /** #490: the Hub's exhibit guard keeps a visitor's own belt and its workbench open, and still closes containers. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void theHubGuardKeepsOnlyTheBeltAndItsWorkbenchOpen(GameTestHelper h) {
        var opened = new ArrayList<MenuProvider>();
        var p = recorder(h, opened);
        var belt = belt();
        p.setItemSlot(EquipmentSlot.CHEST, belt);
        h.assertTrue(BeltContent.openFromInventoryKey(p) && opened.size() == 1, "the worn belt did not open");
        h.assertTrue(HubContent.personal(opened.get(0).createMenu(1, p.getInventory(), p)), "the Hub would close a visitor's own belt");
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), p) == 1, "the Project Table did not fit");
        h.assertTrue(BeltContent.openFromInventoryKey(p) && opened.size() == 2, "the belt's workbench did not open");
        var workbench = opened.get(1).createMenu(2, p.getInventory(), p);
        h.assertTrue(workbench instanceof ProjectTableMenu table && table.beltWorkshop() && HubContent.personal(workbench),
                "the Hub would close the belt's own workbench");

        var chest = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(chest, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
        var chestMenu = ((MenuProvider) h.getLevel().getBlockEntity(chest)).createMenu(3, p.getInventory(), p);
        h.assertTrue(chestMenu != null && !HubContent.personal(chestMenu), "the Hub would keep a placed chest open");
        var placed = h.absolutePos(new BlockPos(1, 1, 3));
        h.getLevel().setBlockAndUpdate(placed, ProjectTableContent.BLOCK.get().defaultBlockState());
        var tableMenu = ((MenuProvider) h.getLevel().getBlockEntity(placed)).createMenu(4, p.getInventory(), p);
        h.assertTrue(tableMenu instanceof ProjectTableMenu table && !table.beltWorkshop() && !HubContent.personal(tableMenu),
                "the Hub would keep a placed Project Table open");
        h.succeed();
    }

    /** #492: crouch-using a placed table to fit a part names the part, even though survival uses it up first. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void fittingAPartNamesItAfterSurvivalUsesItUp(GameTestHelper h) {
        var said = new ArrayList<String>();
        var l = h.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "BeltFitter");
        var p = new ServerPlayer(l.getServer(), l, profile, ClientInformation.createDefault()) {
            @Override public void sendSystemMessage(Component message) { said.add(message.getString()); }
        };
        p.connection = new ServerGamePacketListenerImpl(l.getServer(), new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        p.getAbilities().instabuild = false;
        var stand = h.absolutePos(new BlockPos(3, 1, 3));
        p.setPos(stand.getX() + .5, stand.getY(), stand.getZ() + .5);
        var at = h.absolutePos(new BlockPos(2, 1, 2));
        l.setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
        var part = new ItemStack(ProjectTableContent.ITEM.get());
        String name = part.getHoverName().getString();
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltWorkshopGameTests.socket(belt);
        p.setItemInHand(InteractionHand.OFF_HAND, belt);
        p.setItemInHand(InteractionHand.MAIN_HAND, part);
        p.setShiftKeyDown(true);
        var event = new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, at,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        NeoForge.EVENT_BUS.post(event);
        p.setShiftKeyDown(false);
        h.assertTrue(event.isCanceled() && p.getMainHandItem().isEmpty(), "the Project Table was not fitted and used up: " + said);
        h.assertTrue(said.stream().anyMatch(s -> s.endsWith("Fitted " + name + " to your Work Belt.")),
                "fitting did not name the part: " + said);
        h.succeed();
    }
}
