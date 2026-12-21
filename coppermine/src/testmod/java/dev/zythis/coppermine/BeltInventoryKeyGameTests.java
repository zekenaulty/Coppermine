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
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), p) == 1, "the Project Table did not fit");
        h.assertTrue(BeltContent.openFromInventoryKey(p) && opened.size() == 1, "the inventory key opened nothing");
        var table = BeltWorkshop.live(p, belt).table();
        h.assertTrue(opened.get(0) == table && table.stillValid(p), "the inventory key did not open the belt's own workbench");
        BeltWorkshop.live(p, belt).openControls(p);
        h.assertTrue(opened.size() == 2 && opened.get(1).createMenu(2, p.getInventory(), p) instanceof BeltMenu,
                "the workbench's Work Belt button did not return to the belt");
        h.succeed();
    }
}
