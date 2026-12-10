package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.nio.file.Files;
import java.util.UUID;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class CopperlineGameTests {
    // A regular ServerPlayer has a real PlayerAdvancements. NeoForge FakePlayer intentionally discards advancements.
    // This connection never opens a socket. The test drives the server operation, not a client click or packet.
    static ServerPlayer actor(ServerLevel l, GameProfile profile) {
        ServerPlayer p = new ServerPlayer(l.getServer(), l, profile, ClientInformation.createDefault());
        p.connection = new ServerGamePacketListenerImpl(l.getServer(), new Connection(PacketFlow.SERVERBOUND), p,
                CommonListenerCookie.createInitial(profile, false));
        p.setShiftKeyDown(true);
        p.getAbilities().instabuild = false;
        return p;
    }
    static boolean has(ServerPlayer p, String fact) { return Copperline.has(p, fact); }
    static Block createBlock(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create",name));
    }
    static Item sheet() {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("create", "copper_sheet"));
    }
    static int use(ServerPlayer p, BlockPos at, Item item, int count) {
        p.setPos(at.getX()+0.5, at.getY(), at.getZ()+1.25);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item,count));
        Copperline.inspect(p,at,InteractionHand.MAIN_HAND);
        return p.getMainHandItem().getCount();
    }
    static void station(ServerLevel l, BlockPos at) {
        l.setBlockAndUpdate(at, Blocks.BARREL.defaultBlockState());
        l.setBlockAndUpdate(at.above(),Blocks.LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING,Direction.UP));
    }
    static void notes(ServerLevel l, BlockPos at, int a,int b,int c) {
        int[] pitches={a,b,c};
        for(int i=0;i<3;i++) l.setBlockAndUpdate(at.north().offset(i-1,0,0),
                Blocks.NOTE_BLOCK.defaultBlockState().setValue(NoteBlock.NOTE,pitches[i]));
    }

    @GameTest(template="test_room",timeoutTicks=2100)
    public static void handDeliveredStoneCannotStandInForTheHopper(GameTestHelper h) {
        var l=h.getLevel();
        var p=actor(l,new GameProfile(UUID.randomUUID(),"KilnSurveyor"));
        BlockPos top=h.absolutePos(new BlockPos(3,4,3)), hop=top.below(), box=top.below(2);
        l.setBlockAndUpdate(box,Blocks.CHEST.defaultBlockState());
        l.setBlockAndUpdate(hop,Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));
        l.setBlockAndUpdate(hop.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(top,Blocks.FURNACE.defaultBlockState());
        var furnace=(FurnaceBlockEntity)l.getBlockEntity(top);
        var chest=(ChestBlockEntity)l.getBlockEntity(box);
        furnace.setItem(0,new ItemStack(Items.COBBLESTONE,4));
        use(p,top,Items.COPPER_INGOT,1);
        furnace.setItem(1,new ItemStack(Items.COAL,2));
        h.onEachTick(()->{ if(h.getTick()%20==0) Copperline.tickKiln(p); });
        h.runAtTickTime(860,()->{
            h.assertTrue(!l.getBlockState(hop).getValue(HopperBlock.ENABLED),"control hopper must remain locked");
            h.assertTrue(furnace.getItem(2).is(Items.STONE)&&furnace.getItem(2).getCount()==4&&chest.isEmpty(),
                    "negative control did not produce four held smelts");
            chest.setItem(0,furnace.removeItem(2,4));
            Copperline.tickKiln(p);
            h.assertTrue(!has(p,"field/kiln"),"four hand-delivered real smelts received hopper credit");
            chest.clearContent();
            furnace.setItem(0,new ItemStack(Items.COBBLESTONE,4));
            use(p,top,Items.COPPER_INGOT,1);
            l.setBlockAndUpdate(hop.east(),Blocks.AIR.defaultBlockState());
        });
        h.runAtTickTime(1740,()->{
            h.assertTrue(chest.countItem(Items.STONE)==4&&has(p,"field/kiln"),
                    "a fresh automated batch did not recover from a manually delivered first batch");
            h.succeed();
        });
    }

    @GameTest(template="test_room", timeoutTicks=1500)
    public static void twoAgesAndReturnFreight(GameTestHelper h) {
        var l=h.getLevel();
        var profile=new GameProfile(UUID.randomUUID(),"CopperlineTester");
        var p=actor(l,profile);
        var stranger=actor(l,new GameProfile(UUID.randomUUID(),"OtherSurveyor"));
        // The far end crosses neighboring test rooms. Their structure resets must not clear this survey.
        // The actual milestone uses horizontal distance, so preserve both boundary distances at a separate height.
        BlockPos home=h.absolutePos(new BlockPos(2,2,2)), far=home.east(96).above(80), near=home.east(95).above(80);
        BlockPos kiln=h.absolutePos(new BlockPos(4,4,4)), depot=h.absolutePos(new BlockPos(5,2,2)), press=depot.above(2);
        h.assertTrue(!has(p,"field/age_two")&&!has(p,"resonance/delivery"),"fresh player already progressed");
        station(l,home);
        station(l,near);
        station(l,far);
        use(p,home,Items.COPPER_INGOT,1);
        h.assertTrue(has(p,"field/origin"),"home registration");
        use(stranger,home,Items.COPPER_INGOT,1);
        h.assertTrue(!has(stranger,"field/origin"),"another player inherited the home address");
        use(p,near,Items.COPPER_INGOT,1);
        h.assertTrue(!has(p,"field/survey"),"station at 95 horizontal blocks accepted");
        use(p,far,Items.COPPER_INGOT,1);
        h.assertTrue(has(p,"field/survey")&&!has(p,"field/age_two"),"96-block survey should record without advancing age");
        notes(l,home,3,7,10);
        h.assertTrue(use(p,home,sheet(),2)==2 && !has(p,"resonance/tuned"),"age gate allowed tuning");
        h.assertTrue(use(p,home,Items.REDSTONE,2)==2 && !has(p,"resonance/delivery"),"early dispatch debited the player");

        l.setBlockAndUpdate(kiln.below(2),Blocks.CHEST.defaultBlockState());
        l.setBlockAndUpdate(kiln.below(),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));
        l.setBlockAndUpdate(kiln,Blocks.FURNACE.defaultBlockState());
        var f=(FurnaceBlockEntity)l.getBlockEntity(kiln);
        var chest=(ChestBlockEntity)l.getBlockEntity(kiln.below(2));
        f.setItem(0,new ItemStack(Items.COBBLESTONE,4));
        chest.setItem(0,new ItemStack(Items.STONE,4));
        use(p,kiln,Items.COPPER_INGOT,1);
        h.assertTrue(!Copperline.data(p).contains("batch"),"prestocked chest armed the witness");
        chest.clearContent();
        use(p,kiln,Items.COPPER_INGOT,1);
        h.assertTrue(Copperline.data(p).contains("batch"),"clean rig did not arm");
        chest.setItem(0,new ItemStack(Items.STONE,4));
        Copperline.tickKiln(p);
        h.assertTrue(!has(p,"field/kiln"),"stocking the chest granted a kiln milestone without smelting");
        chest.clearContent();
        // Replacing a participating block invalidates the in-progress observation.
        l.setBlockAndUpdate(kiln.below(), Blocks.AIR.defaultBlockState());
        l.setBlockAndUpdate(kiln.below(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));
        Copperline.tickKiln(p);
        h.assertTrue(!Copperline.data(p).contains("batch"),"replaced hopper preserved the original witness");
        use(p,kiln,Items.COPPER_INGOT,1);
        f.setItem(1,new ItemStack(Items.COAL));

        // A real Create press and depot process an ordinary ingot. A creative motor is only the test power source.
        l.setBlockAndUpdate(depot,createBlock("depot").defaultBlockState());
        l.setBlockAndUpdate(press,createBlock("mechanical_press").defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST));
        l.setBlockAndUpdate(press.west(),createBlock("creative_motor").defaultBlockState().setValue(BlockStateProperties.FACING,Direction.EAST));
        var d=(DepotBlockEntity)l.getBlockEntity(depot);
        d.setHeldItem(new ItemStack(Items.COPPER_INGOT));

        h.onEachTick(()->{ if(h.getTick()%20==0) Copperline.tickKiln(p); });
        h.runAtTickTime(860,()->{
            h.assertTrue(chest.countItem(Items.STONE)==4,"furnace/hopper failed to deliver four stone");
            h.assertTrue(has(p,"field/kiln")&&has(p,"field/age_two"),"real batch and survey failed to unlock Age II");
            h.assertTrue(d.getHeldItem().is(sheet()),"Create did not press the ingot into a copper sheet");
            h.assertTrue(use(p,home,sheet(),2)==2&&!has(p,"resonance/tuned"),"tuned without press registration");
            use(p,depot,Items.COPPER_INGOT,1);
            h.assertTrue(has(p,"resonance/pressed"),"powered press and sheet did not commission");
            notes(l,home,3,7,9);
            h.assertTrue(use(p,home,sheet(),2)==2&&!has(p,"resonance/tuned"),"incorrect pitches consumed a sheet or granted tuning");
            notes(l,home,3,7,10);
            h.assertTrue(use(p,home,sheet(),2)==1&&has(p,"resonance/tuned"),"incorrect price or failed valid tuning");
            h.assertTrue(use(p,home,sheet(),1)==1,"tuning twice spent a duplicate sheet");
            // Make the remote container available to this isolated test, without simulating FTB ticket behavior.
            l.getChunkAt(far);
            var a=(BarrelBlockEntity)l.getBlockEntity(home);
            var b=(BarrelBlockEntity)l.getBlockEntity(far);
            h.assertTrue(a!=null&&b!=null,"survey barrels missing from test fixture at "+home+" or "+far);
            h.assertTrue(use(p,home,Items.REDSTONE,2)==2&&!has(p,"resonance/delivery"),"empty dispatch spent dust or granted freight");
            a.setItem(2,new ItemStack(Items.TORCH,12));
            a.setItem(3,new ItemStack(Items.GLASS,2));
            for(int i=0;i<b.getContainerSize();i++) b.setItem(i,new ItemStack(Items.GLASS,64));
            b.setItem(0,new ItemStack(Items.TORCH,57));
            h.assertTrue(use(p,home,Items.REDSTONE,2)==2 && a.countItem(Items.TORCH)==12 && b.countItem(Items.TORCH)==57
                    && !has(p,"resonance/delivery"),"partial capacity lost cargo, spent dust or granted credit");
            b.clearContent();
            l.setBlockAndUpdate(far.above(),Blocks.AIR.defaultBlockState());
            h.assertTrue(use(p,home,Items.REDSTONE,2)==2 && a.countItem(Items.TORCH)==12 && b.isEmpty(),"broken endpoint failed to preserve cargo and dust");
            l.setBlockAndUpdate(far.above(),Blocks.LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING,Direction.UP));
            h.assertTrue(use(p,home,Items.REDSTONE,2)==1 && has(p,"resonance/delivery"),"valid freight price or milestone incorrect");
            h.assertTrue(!has(p,Copperline.RETURN_FREIGHT),"first shipment already stamped the return column");
            h.assertTrue(a.countItem(Items.TORCH)==4 && a.countItem(Items.GLASS)==2 && b.countItem(Items.TORCH)==8,"first occupied slot/batch was not conserved");
            b.clearContent();
            b.setItem(0,new ItemStack(Items.CARROT,3));
            h.assertTrue(use(p,far,Items.REDSTONE,1)==0 && a.countItem(Items.CARROT)==3 && b.isEmpty(),"return freight failed");
            h.assertTrue(has(p,Copperline.RETURN_FREIGHT) && !has(stranger,Copperline.RETURN_FREIGHT),
                    "a real return must stamp only the sender's journal");
            h.assertTrue(!has(stranger,"field/age_two")&&!has(stranger,"resonance/delivery"),"stranger received personal milestones");
            h.assertTrue(Copperline.data(p).getInt("trips")==2,"failed attempts or duplicate shipment changed trip count");

            // Round-trip player NBT through the game's normal serializer and deserialize it into a fresh player object.
            var serialized=p.saveWithoutId(new CompoundTag());
            var restored=actor(l,profile);
            restored.load(serialized);
            var state=Copperline.data(restored);
            h.assertTrue(state.getLong("home")==home.asLong()&&state.getLong("field")==far.asLong()
                    &&state.getBoolean("attuned")&&state.getInt("trips")==2,"station data failed player NBT round-trip");
            p.getAdvancements().save();
            var path=l.getServer().getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(profile.getId()+".json");
            try {
                h.assertTrue(Files.readString(path).contains("mycraft:resonance/delivery"),"saved advancements lack delivery");
            } catch(java.io.IOException ex) {throw new IllegalStateException("could not inspect test player's saved advancements",ex);}
            p.getAdvancements().reload(l.getServer().getAdvancements());
            h.assertTrue(has(p,"field/age_two")&&has(p,"resonance/delivery")&&has(p,Copperline.RETURN_FREIGHT),
                    "player advancements failed to reload from disk");
            for(var site:java.util.List.of(far,near)) {
                l.setBlockAndUpdate(site.above(),Blocks.AIR.defaultBlockState());
                l.setBlockAndUpdate(site,Blocks.AIR.defaultBlockState());
            }
            h.succeed();
        });
    }
}
