package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class MealFreightGameTest {
    @GameTest(template="test_room", timeoutTicks=160)
    public static void aPinnedKitchenSuppliesTheMineAndGetsItsTinsBack(GameTestHelper h) {
        var l=h.getLevel();
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"ShiftCook"));
        var home=h.absolutePos(new BlockPos(2,3,2)); var mine=home.west(192); var bench=home.south(2);
        l.getChunkAt(mine);
        var oldBase=l.getBlockState(mine); var oldTop=l.getBlockState(mine.above());
        CopperlineGameTests.station(l,home); CopperlineGameTests.station(l,mine);
        try {
            CopperlineGameTests.use(p,home,Items.COPPER_INGOT,1);
            CopperlineGameTests.use(p,mine,Items.COPPER_INGOT,1);
            // Separate progression tests earn these stamps. This kitchen starts with a commissioned route.
            Copperline.record(p,Copperline.AGE); Copperline.record(p,Copperline.TUNED); Copperline.data(p).putBoolean("attuned",true);
            l.setBlockAndUpdate(bench,ProjectTableContent.BLOCK.get().defaultBlockState());
            var table=(ProjectTableEntity)l.getBlockEntity(bench);
            var tin=FieldKitContent.MESS_TIN.get(); var cake=FieldKitContent.TOASTED_SEEDCAKE.get();
            var meal=FieldKitContent.PORTERS_SUPPER.get();
            for (int base:new int[]{0,9}) {
                table.setItem(base,new ItemStack(tin)); table.setItem(base+1,new ItemStack(cake)); table.setItem(base+2,new ItemStack(Items.BAKED_POTATO));
            }
            p.setPos(bench.getX()+.5,bench.getY(),bench.getZ()+1.25);
            var menu=new ProjectTableMenu(8,p.getInventory(),table);p.containerMenu=menu;
            h.assertTrue(menu.clickMenuButton(p,0),"Could not pin the kitchen recipe.");
            menu.clicked(0,0,ClickType.PICKUP,p); menu.clicked(0,0,ClickType.PICKUP,p);
            h.assertTrue(menu.getCarried().is(meal)&&menu.getCarried().getCount()==2&&table.isEmpty()&&table.isPinned(),"The two lunches must consume two real tins and both fillings.");
            var departure=(BarrelBlockEntity)l.getBlockEntity(home); var arrival=(BarrelBlockEntity)l.getBlockEntity(mine);
            departure.setItem(0,menu.getCarried()); menu.setCarried(ItemStack.EMPTY);
            h.assertTrue(CopperlineGameTests.use(p,home,Items.REDSTONE,1)==0&&arrival.countItem(meal)==2&&departure.isEmpty(),"The mine did not receive lunch.");
            h.assertTrue("provisions".equals(Copperline.data(p).getString("firstCargoKind")),"Lunch should be recorded as provisions.");
            p.setPos(mine.getX()+.5,mine.getY(),mine.getZ()+1.25); p.setNoGravity(true); p.setShiftKeyDown(false);
            p.getFoodData().setFoodLevel(2); p.getFoodData().setSaturation(0);
            var hand=InteractionHand.MAIN_HAND; p.setItemInHand(hand,arrival.removeItem(0,2));
            for(int n=0;n<2;n++){
                p.gameMode.useItem(p,l,p.getItemInHand(hand),hand);
                h.assertTrue(p.isUsingItem(),"The player did not start eating the shipped supper.");
                for(int tick=0;tick<45&&p.isUsingItem();tick++)p.doTick();
            }
            h.assertTrue(p.getFoodData().getFoodLevel()==20&&p.getInventory().countItem(tin)==2&&Copperline.has(p,"field/first_supper"),"Supper should feed the shift and leave exactly two empty tins.");
            for(int i=0;i<p.getInventory().getContainerSize();i++) if(p.getInventory().getItem(i).is(tin)){
                var empty=p.getInventory().removeItem(i,2);
                if(arrival.getItem(0).isEmpty()) arrival.setItem(0,empty);
                else arrival.getItem(0).grow(empty.getCount());
            }
            p.setShiftKeyDown(true);
            h.assertTrue(CopperlineGameTests.use(p,mine,Items.REDSTONE,1)==0&&arrival.isEmpty()&&departure.countItem(tin)==2&&Copperline.has(p,Copperline.RETURN_FREIGHT),"Returning the two empties must pay for freight and earn the real return stamp.");
            departure.clearContent();
        } finally {
            l.setBlockAndUpdate(mine.above(),oldTop); l.setBlockAndUpdate(mine,oldBase);
        }
        h.succeed();
    }
}
