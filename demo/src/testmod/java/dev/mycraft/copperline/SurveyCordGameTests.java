package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class SurveyCordGameTests {
    private static final InteractionHand HAND=InteractionHand.MAIN_HAND;
    private static void use(ServerPlayer p,BlockPos pos,boolean crouch) {
        p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+1.5);p.setShiftKeyDown(crouch);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.SOUTH,pos,false);
        p.gameMode.useItemOn(p,p.serverLevel(),p.getItemInHand(HAND),HAND,hit);
    }
    @GameTest(template="test_room",timeoutTicks=150)
    public static void realKnotsArePersonalToCord(GameTestHelper h) {
        var level=h.getLevel();var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"Surveyor"));
        var center=h.absolutePos(new BlockPos(2,2,2));
        var first=new BlockPos(center.getX(),279,center.getZ());
        var shortMark=first.east(95).above(20); var threshold=first.east(96).below(3);
        var spots=List.of(first,shortMark,threshold);
        for(var at:spots) {level.getChunkAt(at);h.assertTrue(level.isEmptyBlock(at),"expected vacant survey fixture");}
        try {
            level.setBlockAndUpdate(first,Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(shortMark,Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(threshold,Blocks.STONE.defaultBlockState());
            var barrel=(BarrelBlockEntity)level.getBlockEntity(first);
            barrel.setItem(0,new ItemStack(Items.CARROT,3));
            var cord=new ItemStack(FieldKitContent.SURVEY_CORD.get()); p.setItemInHand(HAND,cord);
            CustomData.update(DataComponents.CUSTOM_DATA,cord,t->t.putString("other_component_owner","unchanged"));
            use(p,first,false);
            h.assertTrue(SurveyCordItem.knot(cord).pos().equals(first)&&p.containerMenu==p.inventoryMenu
                    &&barrel.countItem(Items.CARROT)==3,"cord use opened or edited an interactive target");
            use(p,shortMark,false);
            h.assertTrue(!Copperline.has(p,SurveyCordItem.MEASURE_ROUTE),"height or a sub-96 span counted as station distance");
            var up=SurveyCordItem.span(first,shortMark);
            h.assertTrue(up.horizontal()==95&&up.rise()==20&&!up.enough()&&SurveyCordItem.readout(up,true).contains("+20 blocks up"),"wrong short uphill readout");
            use(p,threshold,false);
            h.assertTrue(Copperline.has(p,SurveyCordItem.MEASURE_ROUTE)&&SurveyCordItem.knot(cord).pos().equals(first),
                    "96 horizontal blocks did not qualify, or measuring moved the first knot");
            var down=SurveyCordItem.span(first,threshold);
            h.assertTrue(down.horizontal()==96&&down.rise()==-3&&down.enough()&&SurveyCordItem.readout(down,true).contains("-3 blocks down"),"wrong long downhill readout");
            var diagonal=SurveyCordItem.span(first,first.offset(48,2,64));
            h.assertTrue(diagonal.horizontal()==80&&!diagonal.enough(),"used Manhattan or three-dimensional distance");
            var loaded=ItemStack.parse(level.registryAccess(),cord.save(level.registryAccess())).orElseThrow();
            h.assertTrue(SurveyCordItem.knot(loaded).equals(SurveyCordItem.knot(cord))&&loaded.getCount()==1,"knot did not survive stack serialization");
            h.assertTrue(SurveyCordItem.knot(new ItemStack(FieldKitContent.SURVEY_CORD.get()))==null,"unused cord inherited a knot");
            use(p,shortMark,true);
            h.assertTrue(SurveyCordItem.knot(cord).pos().equals(shortMark)
                    &&"unchanged".equals(cord.get(DataComponents.CUSTOM_DATA).copyTag().getString("other_component_owner")),
                    "retie failed or erased unrelated item data");
            var deny=new PlayerInteractEvent.RightClickBlock(p,HAND,first,new BlockHitResult(Vec3.atCenterOf(first),Direction.UP,first,false));
            p.setPos(first.getX()+.5, first.getY(), first.getZ()+1.5);
            deny.setUseBlock(TriState.FALSE); NeoForge.EVENT_BUS.post(deny);
            h.assertTrue(SurveyCordItem.knot(cord).pos().equals(shortMark),"protection denial retied the knot");
            h.assertTrue(!Copperline.has(p,Copperline.ORIGIN)&&!Copperline.has(p,Copperline.SURVEY)
                    &&!Copperline.has(p,Copperline.AGE)&&!Copperline.data(p).contains("home"),"surveying registered or unlocked a station");
        } finally { for(var at:spots) level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState()); }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=120)
    public static void recipeAndColdOrForeignKnot(GameTestHelper h) {
        var level=h.getLevel();var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"CordReader"));
        var recipe=Copperline.id("survey_cord");
        var input=CraftingInput.of(2,2,List.of(new ItemStack(Items.STRING),new ItemStack(Items.STICK),ItemStack.EMPTY,new ItemStack(Items.STRING)));
        var match=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
        var cord=match.value().assemble(input,level.registryAccess());
        h.assertTrue(match.id().equals(recipe)&&cord.is(FieldKitContent.SURVEY_CORD.get())&&cord.getCount()==1,"wrong pocket-crafting recipe or output");
        var string=new ItemStack(Items.STRING); p.getInventory().setItem(1,string);
        CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),string);
        h.assertTrue(p.getRecipeBook().contains(recipe),"obtaining string did not unlock the recipe");
        p.setItemInHand(HAND,cord);
        var here=h.absolutePos(new BlockPos(2,3,2));h.setBlock(new BlockPos(2,3,2),Blocks.STONE);
        var cold=here.offset(512_000,1,512_000);var chunk=new ChunkPos(cold);var source=level.getChunkSource();
        h.assertTrue(source.getChunkNow(chunk.x,chunk.z)==null && source.chunkMap.read(chunk).join().isEmpty(),"expected never-generated first knot");
        CustomData.update(DataComponents.CUSTOM_DATA,cord,root->{
            var mark=new net.minecraft.nbt.CompoundTag();
            mark.putLong("pos",cold.asLong());mark.putString("dimension",Level.NETHER.location().toString());
            root.put(SurveyCordItem.MARK,mark);
        });
        use(p,here,false);
        h.assertTrue(!Copperline.has(p,SurveyCordItem.MEASURE_ROUTE)
                        &&SurveyCordItem.knot(cord).dimension().equals(Level.NETHER.location().toString()),
                "cross-dimension read measured or changed the old knot");
        CustomData.update(DataComponents.CUSTOM_DATA,cord,root->root.getCompound(SurveyCordItem.MARK).putString("dimension",level.dimension().location().toString()));
        use(p,here,false);
        h.assertTrue(Copperline.has(p,SurveyCordItem.MEASURE_ROUTE)&&source.getChunkNow(chunk.x,chunk.z)==null
                        &&source.chunkMap.read(chunk).join().isEmpty(),"distant knot was loaded or generated to compute distance");
        h.succeed();
    }
}
