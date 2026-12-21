package dev.zythis.coppermine;

import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PackedWorkshopGameTests {
    private static void use(ProjectTableGameTests.Bench b) {
        b.p.gameMode.useItemOn(b.p, b.h.getLevel(), b.p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(b.at), Direction.SOUTH, b.at, false));
    }

    @GameTest(template="test_room")
    public static void lockedResetRequiresKeyReachAndBuildPermission(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var name = Component.literal("North workshop");
        var label = new ItemStack(ProjectTableContent.ITEM.get());
        label.set(DataComponents.CUSTOM_NAME, name);
        label.set(DataComponents.LOCK, new LockCode("Workshop key"));
        b.table.applyComponentsFromItemStack(label);
        b.table.installDrawer(false);
        var key = new ItemStack(Items.TRIPWIRE_HOOK);
        key.set(DataComponents.CUSTOM_NAME, Component.literal("Workshop key"));
        b.p.setShiftKeyDown(true);
        b.p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        use(b);
        h.assertTrue(name.equals(b.table.getCustomName()) && b.table.barrelDrawers()==1,"locked reset without key succeeded");
        b.p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        use(b);
        h.assertTrue(b.table.barrelDrawers()==1,"ordinary off-hand use reset the table");
        b.p.setItemInHand(InteractionHand.OFF_HAND, key);
        b.p.setGameMode(GameType.ADVENTURE);
        use(b);
        h.assertTrue(b.table.barrelDrawers()==1,"adventure player could reset with key");
        b.p.setGameMode(GameType.SURVIVAL);
        var here=b.p.position();
        b.p.setPos(here.x+32,here.y,here.z);
        use(b);
        h.assertTrue(b.table.barrelDrawers()==1,"out of reach reset with key succeeded");
        b.p.setPos(here.x,here.y,here.z);
        b.table.setItem(b.table.getContainerSize()-1,new ItemStack(Items.DIAMOND));
        use(b);
        h.assertTrue(b.table.countItem(Items.DIAMOND)==1 && b.table.barrelDrawers()==1,"authorized reset destroyed deep stock");
        b.table.removeItemNoUpdate(b.table.getContainerSize()-1);
        use(b);
        h.assertTrue(b.table.getCustomName()==null && b.table.canOpen(b.p) && b.table.isFactoryDefault()
                && b.p.getInventory().countItem(ProjectTableContent.BARREL_DRAWER.get())==1,"empty keyed reset failed to clear settings or return fitting");
        b.p.setShiftKeyDown(false);
        h.assertTrue(b.p.gameMode.destroyBlock(b.at),"could not break reset table");
        var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(b.at).inflate(1.5));
        h.assertTrue(drops.size()==1 && ItemStack.matches(drops.getFirst().getItem(),new ItemStack(ProjectTableContent.ITEM.get()))
                && drops.getFirst().getItem().getMaxStackSize()==64,"reset table not identical to a newly crafted table");
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void creativeDropsOnePackedWorkshopAndNoBlank(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);var l=h.getLevel();
        b.p.setGameMode(GameType.CREATIVE);
        b.table.setItem(10,new ItemStack(Items.DIAMOND,3));
        h.assertTrue(b.p.gameMode.destroyBlock(b.at),"creative removal rejected");
        var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(b.at).inflate(1.5));
        h.assertTrue(drops.size()==1 && PackedWorkshop.isPacked(drops.getFirst().getItem()),"creative did not produce exactly one packed table");
        b.p.setGameMode(GameType.SURVIVAL);
        var restored=ProjectTableGameTests.pickUpAndPlace(h,b.p,b.at,b.at.east(2),true);
        h.assertTrue(restored.drawerCount(10)==3&&restored.getItem(10).is(Items.DIAMOND)&&restored.countItem(Items.DIAMOND)==3,"creative drop lost or duplicated its original diamonds");
        b.p.setGameMode(GameType.CREATIVE);
        l.setBlockAndUpdate(b.at, IntegrationContent.KILN.get().defaultBlockState());
        h.assertTrue(b.p.gameMode.destroyBlock(b.at) && l.getEntitiesOfClass(ItemEntity.class,new AABB(b.at).inflate(1.5)).isEmpty(),
                "creative removing a factory kiln minted a block");
        h.succeed();
    }
}
