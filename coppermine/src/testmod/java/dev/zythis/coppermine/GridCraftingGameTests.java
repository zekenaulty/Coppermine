package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

/** The Mechanical Crafting Module: a refinery crafting grid sized by the crafters fed into it, for players and golems. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GridCraftingGameTests {
    private static Item item(String id){return AdvancedWorksGameTests.item(id);}
    private static AdvancedRefineryEntity refinery(GameTestHelper h,int crafters){
        var e=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),128);e.cobbleEnabled=e.deepslateEnabled=e.refiningEnabled=false;
        e.table().installModule(new ItemStack(GridCraftingContent.MODULE.get()));
        if(crafters>0)e.feedCrafters(crafters);
        return e;
    }
    private static final String[] WHEEL={" AAA ","AAPAA","APSPA","AAPAA"," AAA "};
    /** Lay Create's crushing wheel recipe into the grid, {@code n} of each item per cell. */
    private static void wheel(AdvancedRefineryEntity e,int n){
        for(int r=0;r<5;r++)for(int c=0;c<5;c++){
            var item=switch(WHEEL[r].charAt(c)){case 'A'->item("create:andesite_alloy");case 'P'->Items.OAK_PLANKS;case 'S'->Items.STONE;default->null;};
            if(item!=null)e.craftGrid.setStackInSlot(r*GridCrafting.MAX+c,new ItemStack(item,n));
        }
    }
    private static int out(AdvancedRefineryEntity e,Item item){int n=0;for(int i=0;i<AdvancedRefineryEntity.CRAFT_OUT;i++)if(e.craftOut.getStackInSlot(i).is(item))n+=e.craftOut.getStackInSlot(i).getCount();return n;}

    @GameTest(template="test_room",timeoutTicks=40)
    public static void theModuleFitsOnlyARefineryAndCraftersGrowItsGridAndItsStress(GameTestHelper h){
        var l=h.getLevel();
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(1,2,1));var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Wright"));
        p.setShiftKeyDown(true);
        p.setPos(t.getBlockPos().getX()+.5,t.getBlockPos().getY(),t.getBlockPos().getZ()+1.5);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(GridCraftingContent.MODULE.get()));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(t.getBlockPos()).add(0,.5,0),Direction.UP,t.getBlockPos(),false));
        h.assertTrue(!t.hasModule(StationModule.MECHANICAL_CRAFTING)&&p.getMainHandItem().getCount()==1,"a plain table took the crafting module");

        var e=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),64);var at=e.getBlockPos();
        p.setPos(at.getX()+.5,at.getY()+1,at.getZ()+1.5);
        var top=new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false);
        float bare=e.calculateStressApplied();
        p.setItemInHand(InteractionHand.MAIN_HAND,AllBlocks.MECHANICAL_CRAFTER.asStack(30));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,top);
        h.assertTrue(e.crafters()==0&&e.gridSize()==0,"crafters went in before the module");
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(GridCraftingContent.MODULE.get()));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,top);
        h.assertTrue(e.gridFitted()&&e.gridSize()==0,"module not fitted to the refinery");
        p.setItemInHand(InteractionHand.MAIN_HAND,AllBlocks.MECHANICAL_CRAFTER.asStack(30));
        p.gameMode.useItemOn(p,l,p.getMainHandItem(),InteractionHand.MAIN_HAND,top);
        h.assertTrue(e.crafters()==30&&e.gridSize()==5&&p.getMainHandItem().isEmpty(),"30 crafters should make a 5x5 grid: "+e.crafters()+" / "+e.gridSize());
        float each=(float)com.simibubi.create.api.stress.BlockStressValues.getImpact(AllBlocks.MECHANICAL_CRAFTER.get());
        h.assertTrue(Math.abs(e.calculateStressApplied()-bare-30*each)<1e-3,"each crafter should add its stress");
        e.craftGrid.setStackInSlot(4*GridCrafting.MAX+4,new ItemStack(Items.STONE));
        for(int i=0;i<5;i++)h.assertTrue(e.removeCrafter(),"crafter "+i+" not returned");
        h.assertTrue(e.crafters()==25&&!e.removeCrafter(),"a crafter came out from under an occupied cell");
        e.craftGrid.setStackInSlot(4*GridCrafting.MAX+4,ItemStack.EMPTY);
        e.water.setFluid(net.neoforged.neoforge.fluids.FluidStack.EMPTY);e.lava.setFluid(net.neoforged.neoforge.fluids.FluidStack.EMPTY); // reset wants drained reservoirs
        h.assertTrue(e.canResetMachine(),"refinery not ready to reset");
        p.getInventory().clearContent();e.resetMachine(p);
        h.assertTrue(p.getInventory().countItem(AllBlocks.MECHANICAL_CRAFTER.asItem())==25&&p.getInventory().countItem(GridCraftingContent.MODULE.get())==1,"reset did not return the crafters and module");
        h.assertTrue(e.crafters()==0&&!e.gridFitted(),"reset left the grid behind");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void aPlayerCraftsCrushingWheelsOnceTheGridIsFiveByFive(GameTestHelper h){
        var e=refinery(h,16);wheel(e,2);
        h.assertTrue(e.craft(true)!=null,"a 4x4 grid made a 5x5 recipe");
        e.feedCrafters(9);
        h.assertTrue(e.craft(true)==null&&e.craftRuns()==2,"craft all should start two runs");
        for(int i=0;i<GridCrafting.CELLS;i++)h.assertTrue(e.craftGrid.getStackInSlot(i).isEmpty(),"the grid should be paid when crafting starts");
        h.succeedWhen(()->{
            h.assertTrue(out(e,item("create:crushing_wheel"))==4,"waiting for four crushing wheels · "+e.craftProgress());
            h.assertTrue(e.gridCrafts()==2&&!e.crafting(),"crafts not counted");
        });
    }

    @GameTest(template="test_room",timeoutTicks=200)
    public static void theGridStillDoesOrdinaryCrafting(GameTestHelper h){
        var e=refinery(h,9);
        e.craftGrid.setStackInSlot(0,new ItemStack(Items.OAK_LOG,3));
        h.assertTrue(e.craft(false)==null&&e.craftRuns()==1&&e.craftGrid.getStackInSlot(0).getCount()==2,"a log should craft once");
        h.succeedWhen(()->h.assertTrue(out(e,Items.OAK_PLANKS)==4,"waiting for planks"));
    }

    @GameTest(template="test_room",timeoutTicks=900)
    public static void anArtisanAtTheRefineryCraftsCrushingWheelsFromTheDrawer(GameTestHelper h){
        var e=refinery(h,0);var t=e.table();
        t.depositDrawer(-1,new ItemStack(item("create:andesite_alloy"),16),false);t.depositDrawer(-1,new ItemStack(Items.OAK_PLANKS,4),false);t.depositDrawer(-1,new ItemStack(Items.STONE,1),false);
        var g=ArtisanGolemGameTests.artisan(h,t,Direction.NORTH);g.select(new ItemStack(item("create:crushing_wheel")),null);
        h.runAfterDelay(60,()->{
            h.assertTrue(g.status().contains("5×5")&&t.countItem(item("create:crushing_wheel"))==0,"without crafters the Artisan should wait for a grid: "+g.status());
            e.feedCrafters(25);
        });
        h.succeedWhen(()->{
            h.assertTrue(t.countItem(item("create:crushing_wheel"))==2,"waiting for wheels · "+g.status());
            h.assertTrue(t.countItem(item("create:andesite_alloy"))==0&&t.countItem(Items.STONE)==0,"wrong payment");
        });
    }

    @GameTest(template="test_room",timeoutTicks=900)
    public static void aMixerGolemUsesTheGridForALargeRecipe(GameTestHelper h){
        var e=refinery(h,25);var t=e.table();
        t.depositDrawer(-1,new ItemStack(item("create:andesite_alloy"),16),false);t.depositDrawer(-1,new ItemStack(Items.OAK_PLANKS,4),false);t.depositDrawer(-1,new ItemStack(Items.STONE,1),false);
        var g=AdvancedWorksGameTests.golem(h,t,true,Direction.NORTH);g.select(new ItemStack(item("create:crushing_wheel")),null);
        h.succeedWhen(()->h.assertTrue(t.countItem(item("create:crushing_wheel"))==2,"waiting for wheels · "+g.status()));
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void thePlannerOnlyOffersAGridRecipeThatFits(GameTestHelper h){
        var t=WorkshopPlanningGameTests.table(h,new BlockPos(3,2,3));
        t.depositDrawer(-1,new ItemStack(item("create:andesite_alloy"),16),false);t.depositDrawer(-1,new ItemStack(Items.OAK_PLANKS,4),false);t.depositDrawer(-1,new ItemStack(Items.STONE,1),false);
        var order=List.of(Ingredient.of(item("create:crushing_wheel")));
        h.assertTrue(WorkshopPlanner.plan(h.getLevel(),t,order,abilities(4))==null,"a 4x4 grid planned a 5x5 recipe");
        var step=WorkshopPlanner.plan(h.getLevel(),t,order,abilities(5));
        h.assertTrue(step!=null&&step.kind()==WorkshopPlanner.Kind.GRID,"a 5x5 grid should plan the crushing wheel: "+step);
        h.succeed();
    }
    private static WorkshopPlanner.Abilities abilities(int grid){
        return new WorkshopPlanner.Abilities(){
            public boolean runs(WorkshopPlanner.Producer p){return false;}
            public boolean fires(){return false;}
            public int grid(){return grid;}
        };
    }
}
