package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

/** Real equipped addresses, native menu gestures and paid host-session replacement. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class EquippedToolmakingGameTests {
    private static final class Viewer extends ServerPlayer {
        private int nextMenu=20;
        final List<ClientboundContainerSetSlotPacket> directInventoryUpdates=new ArrayList<>();
        Viewer(GameTestHelper h){
            super(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"EquippedBenchQA"),ClientInformation.createDefault());
            var wire=new Connection(PacketFlow.SERVERBOUND);new io.netty.channel.embedded.EmbeddedChannel(wire);
            connection=new ServerGamePacketListenerImpl(server,wire,this,CommonListenerCookie.createInitial(getGameProfile(),false)){
                @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) {
                    if(outbound instanceof ClientboundContainerSetSlotPacket update
                            &&update.getContainerId()==ClientboundContainerSetSlotPacket.PLAYER_INVENTORY)directInventoryUpdates.add(update);
                }
            };
            setGameMode(GameType.SURVIVAL);setShiftKeyDown(false);setNoGravity(true);
        }
        // Keep native removed() and open/close events; detached test players have no remote client.
        @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> extra){
            if(containerMenu!=inventoryMenu){
                if(provider.shouldTriggerClientSideContainerClosingOnOpen())closeContainer();else doCloseContainer();
            }
            var menu=provider.createMenu(++nextMenu,getInventory(),this);
            if(menu==null)return OptionalInt.empty();
            containerMenu=menu;NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(this,menu));
            return OptionalInt.of(menu.containerId);
        }
        @Override public OptionalInt openMenu(MenuProvider provider){return openMenu(provider,buffer->{});}
    }
    private record Fixture(Viewer player,ProjectTableEntity table,ToolmakingMenu menu) { }
    private static Fixture physical(GameTestHelper h){
        var at=h.absolutePos(new BlockPos(3,3,3));
        h.getLevel().setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(at,ProjectTableContent.BLOCK.get().defaultBlockState());
        var table=(ProjectTableEntity)h.getLevel().getBlockEntity(at);var player=new Viewer(h);
        player.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);
        return fixture(player,table);
    }
    private static Fixture fixture(Viewer player,ProjectTableEntity table){
        var menu=new ToolmakingMenu(9,player.getInventory(),table);player.containerMenu=menu;menu.broadcastChanges();
        return new Fixture(player,table,menu);
    }
    private static void accessory(ServerPlayer player,String slot,ItemStack stack){
        CuriosApi.getCuriosInventory(player).orElseThrow().getStacksHandler(slot).orElseThrow().getStacks().setStackInSlot(0,stack);
    }
    private static ItemStack wornBelt(Viewer player){
        var belt=wearPlainBelt(player);
        BeltWorkshopGameTests.socket(belt);
        return belt;
    }
    private static ItemStack wearPlainBelt(Viewer player){
        var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);
        if(ModList.get().isLoaded("curios"))accessory(player,"belt",belt);else player.setItemSlot(EquipmentSlot.CHEST,belt);
        return belt;
    }
    private static Fixture portable(GameTestHelper h,boolean advanced,boolean refinery){
        var player=new Viewer(h);var belt=wornBelt(player);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ProjectTableContent.ITEM.get()),player)==1,"fixture table fitting failed");
        if(advanced)h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(ToolmakingContent.MODULE.get()),player)==1,"fixture Toolmaking fitting failed");
        if(refinery)h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player)==1,"fixture refinery fitting failed");
        var work=BeltWorkshop.live(player,belt);work.bind(()->BeltContent.worn(player)==belt,BeltContent::openBelt);
        return fixture(player,work.table());
    }
    private static boolean select(Fixture f,EquippedWorkpiece.Source source){
        return f.menu().clickMenuButton(f.player(),ToolmakingMenu.SELECT_TARGET_BASE+source.ordinal());
    }
    private static boolean apply(Fixture f){return f.menu().clickMenuButton(f.player(),f.menu().applyAction());}
    private static void packetAction(GameTestHelper h,Fixture f,int action){
        var bytes=new FriendlyByteBuf(Unpooled.buffer());
        try{
            ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(bytes,new ServerboundContainerButtonClickPacket(f.menu().containerId,action));
            var decoded=ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(bytes);
            h.assertTrue(decoded.containerId()==f.menu().containerId&&decoded.buttonId()==action,"native Apply packet truncated its menu or quote address");
            f.player().connection.handleContainerButtonClick(decoded);
        }finally{bytes.release();}
    }
    private static void material(Fixture f,ItemStack stack){f.menu().getSlot(ToolmakingMenu.MATERIAL).set(stack);}
    private static int remaining(Fixture f){return f.menu().getSlot(ToolmakingMenu.MATERIAL).getItem().getCount();}

    @GameTest(template="test_room",timeoutTicks=40)
    public static void wornSocketPaymentIsBoundToOneBeltAndOneApply(GameTestHelper h){
        var f=physical(h);var player=f.player();var first=wearPlainBelt(player);
        var source=ModList.get().isLoaded("curios")?EquippedWorkpiece.Source.BELT:EquippedWorkpiece.Source.CHEST;
        h.assertTrue(select(f,source),"plain belt not selectable");
        material(f,new ItemStack(FoldstoneContent.FITTING.get(),2));
        int stale=f.menu().applyAction();
        var second=wearPlainBelt(player);
        h.assertTrue(!f.menu().clickMenuButton(player,stale)&&remaining(f)==2
                &&!BeltWorkshop.hasSocket(BeltContent.read(first))&&!BeltWorkshop.hasSocket(BeltContent.read(second)),
                "a stale fitting quote paid for a swapped belt");
        h.assertTrue(select(f,source),"replacement belt not selectable");
        int quoted=f.menu().applyAction();
        h.assertTrue(apply(f)&&remaining(f)==1&&BeltContent.worn(player)==second
                &&BeltWorkshop.hasSocket(BeltContent.read(second))&&Copperline.has(player,"toolmaking/belt_socket")
                &&!Copperline.has(player,FoldstoneContent.DISCOVERY),"gifted socket was not paid on the selected belt");
        h.assertTrue(!f.menu().clickMenuButton(player,quoted)&&!apply(f)&&remaining(f)==1,
                "replayed or duplicate Apply spent a second fitting");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equippedBeltInstallsItsOwnModuleAndKeepsTheBenchOpen(GameTestHelper h){
        var f=portable(h,false,false);var player=f.player();var belt=BeltContent.worn(player);var originalWork=BeltWorkshop.live(player,belt);
        belt.set(DataComponents.CUSTOM_NAME,Component.literal("The workshop I wear"));
        CustomData.update(DataComponents.CUSTOM_DATA,belt,tag->tag.putString("ForeignRecord","keep me"));
        var id=BeltContent.identify(belt);var table=originalWork.table();
        table.setItem(0,new ItemStack(Items.OAK_LOG));table.setPinned(true);
        h.assertTrue(table.depositDrawer(-1,new ItemStack(Items.COPPER_INGOT,37),false).isEmpty(),"fixture stock did not fit");
        h.assertTrue(f.menu().clickMenuButton(player,ToolmakingMenu.SELECT_EQUIPPED),"worn host was not selectable");
        var source=f.menu().selectedTarget();var before=belt.copy();
        // Modules do not stack. Keep the second physical donor in a real hotbar slot.
        player.getInventory().setItem(8,new ItemStack(ToolmakingContent.MODULE.get()));
        material(f,new ItemStack(ToolmakingContent.MODULE.get()));
        h.assertTrue(remaining(f)==1,"the first legal Toolmaking donor was not in Material");
        h.assertTrue(f.menu().canApply()&&f.menu().materialCost()==1&&ItemStack.matches(before,belt)
                &&f.menu().getSlot(ToolmakingMenu.TOOL).getItem().isEmpty(),"preview moved or modified its unpaid worn target");
        h.assertTrue(apply(f),"basic belt table could not fit its own Toolmaking Module");
        var work=BeltWorkshop.live(player,belt);
        h.assertTrue(BeltContent.worn(player)==belt,"self fitting replaced the actual equipped ItemStack");
        h.assertTrue(player.containerMenu==f.menu(),"self fitting replaced or closed the open Equipment menu");
        h.assertTrue(f.menu().stillValid(player),"self fitting left the Equipment menu bound to an inaccessible workshop");
        h.assertTrue(f.menu().selectedTarget()==source,"self fitting changed the selected equipment address");
        h.assertTrue(work.table().hasModule(StationModule.TOOLMAKING),"self fitting did not publish Toolmaking in the live replacement table");
        h.assertTrue(remaining(f)==0,"self fitting did not consume exactly one legal Toolmaking donor; remaining="+remaining(f));
        h.assertTrue(!originalWork.accessible(player),"self fitting left the old workshop session accessible");
        h.assertTrue(player.getInventory().countItem(ToolmakingContent.MODULE.get())==1,"self fitting consumed the separate spare module");
        f.menu().clicked(ToolmakingMenu.PLAYER_END-1,0,ClickType.PICKUP,player);
        f.menu().clicked(ToolmakingMenu.MATERIAL,0,ClickType.PICKUP,player);
        h.assertTrue(f.menu().getCarried().isEmpty()&&remaining(f)==1,"native clicks did not move the separate donor into Material");
        h.assertTrue(!apply(f)&&remaining(f)==1,"repeated Apply paid for a duplicate module");
        f.menu().clicked(ToolmakingMenu.MATERIAL,0,ClickType.PICKUP,player);
        f.menu().clicked(ToolmakingMenu.PLAYER_END-1,0,ClickType.PICKUP,player);
        h.assertTrue(f.menu().getCarried().isEmpty()&&remaining(f)==0
                &&player.getInventory().countItem(ToolmakingContent.MODULE.get())==1,"returning the unused duplicate module lost an item");
        int slots=work.table().drawerSlots();material(f,new ItemStack(ProjectTableContent.BARREL_DRAWER.get(),2));
        h.assertTrue(apply(f)&&remaining(f)==1&&BeltWorkshop.live(player,belt).table().drawerSlots()==slots+27,"self drawer fitting did not consume one drawer");
        material(f,new ItemStack(ProjectTableContent.STORAGE_MATRIX.get(),5));
        h.assertTrue(apply(f)&&remaining(f)==1&&BeltWorkshop.live(player,belt).table().matrixStacks()==16,"self matrix fitting lost its four-piece cost or depth");
        h.assertTrue(!apply(f)&&remaining(f)==1,"filled matrix grade accepted another payment");
        material(f,new ItemStack(BeltContent.MAGNET.get(),2));
        h.assertTrue(apply(f)&&remaining(f)==1&&BeltContent.fittedMagnetTier(belt)==1,"self magnet fitting failed");
        h.assertTrue(!apply(f)&&remaining(f)==1,"duplicate magnet was consumed");
        material(f,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get(),2));
        h.assertTrue(apply(f)&&remaining(f)==1,"newly installed Toolmaking did not unlock self refinery fitting");
        work=BeltWorkshop.live(player,belt);
        h.assertTrue(work.refinery()!=null&&work.table().hasModule(StationModule.TOOLMAKING)&&work.table().matrixStacks()==16
                &&work.table().drawerSlots()==slots+27&&work.table().isPinned()&&work.table().getItem(0).is(Items.OAK_LOG)
                &&work.table().countItem(Items.COPPER_INGOT)==37&&BeltContent.identify(belt).equals(id)
                &&belt.getHoverName().getString().equals("The workshop I wear")
                &&belt.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getString("ForeignRecord").equals("keep me"),
                "self refinery conversion lost existing grid, stock, fittings, identity or foreign components");
        h.assertTrue(f.menu().clickMenuButton(player,ToolmakingMenu.BACK_TO_WORKBENCH)
                &&player.containerMenu instanceof ProjectTableMenu returned&&returned.inventoryReturnTarget()==work.table()
                &&player.getInventory().countItem(AdvancedWorksContent.REFINERY_ITEM.get())==1
                &&player.getInventory().items.stream().noneMatch(s->s.is(BeltContent.BELT.get())),
                "Back did not use the refreshed table or returned a preview as a real belt");
        var saved=ItemStack.parse(player.registryAccess(),belt.save(player.registryAccess())).orElseThrow();
        if(source==EquippedWorkpiece.Source.BELT)accessory(player,"belt",saved);else player.setItemSlot(EquipmentSlot.CHEST,saved);
        var restored=BeltWorkshop.live(player,saved);
        h.assertTrue(restored.refinery()!=null&&restored.table().countItem(Items.COPPER_INGOT)==37&&restored.table().isPinned()
                &&restored.table().matrixStacks()==16,"paid self upgrades did not survive item serialization");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equippedBeltApplyKeepsChangesMadeAfterItsPreview(GameTestHelper h){
        var f=portable(h,true,true);var player=f.player();var belt=BeltContent.worn(player);
        var old=BeltWorkshop.live(player,belt);var plant=old.refinery();
        plant.water.fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);
        plant.lava.fill(new FluidStack(Fluids.LAVA,1000),FluidAction.EXECUTE);
        plant.cobbleEnabled=false;plant.deepslateEnabled=false;plant.refiningEnabled=false;
        plant.trayIn.setStackInSlot(0,new ItemStack(Items.KELP,3));
        plant.installEngine(new ItemStack(WaterMillContent.INDUSTRIAL_HEAVY.get()));old.toggleRunning();plant.setChanged();
        h.assertTrue(f.menu().clickMenuButton(player,ToolmakingMenu.SELECT_EQUIPPED),"refinery host not selectable");
        material(f,new ItemStack(ProjectTableContent.BARREL_DRAWER.get(),2));
        int quotedAction=f.menu().applyAction();
        // Production and external collection advance after the displayed result was calculated.
        old.table().depositDrawer(-1,new ItemStack(Items.DIAMOND,7),false);
        for(int tick=0;tick<8;tick++)BeltWorkshop.tick(player);
        var live=new CompoundTag();plant.writeModule(live,player.registryAccess());live.remove("SharedTable");
        h.assertTrue(live.contains("KilnBay",10)&&live.getFloat("HeatWork")>0,"fixture did not start native kiln work");
        f.menu().broadcastChanges();
        h.assertTrue(f.menu().applyAction()==quotedAction,"harmless stock or refinery progress changed the fitting quote's identity");
        h.assertTrue(f.menu().clickMenuButton(player,quotedAction)&&remaining(f)==1,"live refinery changes invalidated a still-equivalent fitting operation");
        var replacement=BeltWorkshop.live(player,belt);var after=new CompoundTag();replacement.refinery().writeModule(after,player.registryAccess());after.remove("SharedTable");
        h.assertTrue(live.equals(after)&&replacement.running()&&replacement.table().countItem(Items.DIAMOND)==7,
                "equipped Apply restored old fluid, engine, processing, output or stock state from its preview");
        var paid=belt.copy();old.table().setItem(1,new ItemStack(Items.DIRT));
        plant.water.drain(100,FluidAction.EXECUTE);plant.setChanged();
        h.assertTrue(ItemStack.matches(paid,belt)&&!old.accessible(player)&&f.menu().stillValid(player),
                "a retired host session overwrote the paid replacement or closed the refreshed bench");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void reclamationFitsARunningFullHostWithoutToolmaking(GameTestHelper h){
        var f=portable(h,false,true);var player=f.player();var belt=BeltContent.worn(player);
        var old=BeltWorkshop.live(player,belt);var plant=old.refinery();var id=BeltContent.identify(belt);
        plant.water.fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);
        plant.lava.fill(new FluidStack(Fluids.LAVA,1000),FluidAction.EXECUTE);
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        plant.trayIn.setStackInSlot(0,new ItemStack(Items.KELP,3));
        plant.installEngine(new ItemStack(WaterMillContent.INDUSTRIAL_HEAVY.get()));
        plant.setOverflow(RefineryOverflow.Mode.STOP);
        for(int i=0;i<RefineryMesh.SLOTS;i++)plant.meshes.setStackInSlot(i,RefineryMesh.forSlot(i).sample());
        old.toggleRunning();
        old.table().depositDrawer(-1,new ItemStack(Items.DIAMOND,1),false);
        RefineryOverflowGameTests.fillGroups(old.table(),1);
        h.assertTrue(f.menu().clickMenuButton(player,ToolmakingMenu.SELECT_EQUIPPED),"host not selectable");
        material(f,new ItemStack(BeltContent.RECLAMATION.get(),2));
        int quoted=f.menu().applyAction();
        h.assertTrue(f.menu().canApply()&&f.menu().materialCost()==1&&!plant.overflowView().getBoolean("Installed"),"preview charged or needed Toolmaking");
        old.table().depositDrawer(-1,new ItemStack(Items.DIAMOND,7),false);
        for(int i=0;i<8;i++)BeltWorkshop.tick(player);
        var live=BeltContent.read(belt);
        h.assertTrue(live.getCompound("BeltRefinery").getFloat("HeatWork")>0,"kiln did not advance");
        live.getCompound("BeltRefinery").putBoolean("Reclamation",true);
        h.assertTrue(f.menu().clickMenuButton(player,quoted)&&remaining(f)==1,"failed single payment on the full host");
        var next=BeltWorkshop.live(player,belt);
        h.assertTrue(next!=old&&next.running()&&BeltContent.worn(player)==belt&&BeltContent.identify(belt).equals(id)
                &&live.equals(BeltContent.read(belt))&&next.table().countItem(Items.DIAMOND)==8,"Apply replaced live production, identity, mode or fittings");
        h.assertTrue(!apply(f)&&!f.menu().clickMenuButton(player,quoted)&&remaining(f)==1
                &&f.menu().status()==ToolmakingMenu.RECLAMATION_INSTALLED&&f.menu().materialCost()==0,"duplicate or stale charge");
        old.table().setItem(1,new ItemStack(Items.DIRT));plant.water.drain(100,FluidAction.EXECUTE);plant.setChanged();
        h.assertTrue(!old.accessible(player)&&live.equals(BeltContent.read(belt))&&f.menu().stillValid(player),"retired write or bench closed");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void reclamationOnAPlainBenchRequiresOnlyARefinery(GameTestHelper h){
        var f=physical(h);var belt=wornBelt(f.player());
        h.assertTrue(f.menu().clickMenuButton(f.player(),ToolmakingMenu.SELECT_EQUIPPED),"belt not selectable");
        material(f,new ItemStack(BeltContent.RECLAMATION.get()));
        h.assertTrue(!apply(f)&&remaining(f)==1&&f.menu().materialCost()==0
                &&f.menu().status()==ToolmakingMenu.RECLAMATION_NEEDS_REFINERY,"missing refinery charged or gave no reason");
        BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),f.player());f.menu().broadcastChanges();
        h.assertTrue(apply(f)&&remaining(f)==0&&BeltContent.read(belt).getCompound("BeltRefinery").getBoolean("Reclamation"),"plain bench rejected module");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=140)
    public static void reclamationThresholdBurstsAndPlayerSaveSurviveSwaps(GameTestHelper h){
        for(int n:new int[]{63,64,65}){
            var player=new Viewer(h);var ledger=new RefineryOverflow();
            ledger.reclaim(player,n);
            h.assertTrue(player.totalExperience==n/64&&ledger.credited==n/64&&Copperline.data(player).getCompound("Reclamation").getInt("Progress")==n%64,"wrong XP at "+n);
        }
        var player=new Viewer(h);var first=new RefineryOverflow();first.reclaim(player,64*20+63);
        var second=new RefineryOverflow();second.reclaim(player,64*5);
        h.assertTrue(player.totalExperience==1&&second.credited==0,"changed belt bypassed cooldown");
        var saved=player.saveWithoutId(new CompoundTag());BeltWorkshop.forget(player);
        var restored=new Viewer(h);restored.load(saved);
        second.reclaim(restored,64);
        h.assertTrue(restored.totalExperience==1&&second.credited==0,"player reload bypassed cooldown");
        h.runAfterDelay(99,()->{
            second.reclaim(restored,64);
            h.assertTrue(restored.totalExperience==1,"early burst payment");
        });
        h.runAfterDelay(100,()->{
            second.reclaim(restored,0);
            h.assertTrue(restored.totalExperience==1,"idle backlog paid");
            second.reclaim(restored,1);
            h.assertTrue(restored.totalExperience==2&&second.credited==1,"fraction or exact cooldown boundary lost");
            h.succeed();
        });
    }

    @GameTest(template="test_room",timeoutTicks=80)
    public static void onlyNewPoweredBeltRollsRecoverLosses(GameTestHelper h){
        var f=portable(h,false,true);var player=f.player();var belt=BeltContent.worn(player);
        var work=BeltWorkshop.live(player,belt);var plant=work.refinery();
        plant.water.fill(new FluidStack(Fluids.WATER,1000),FluidAction.EXECUTE);
        plant.lava.fill(new FluidStack(Fluids.LAVA,1000),FluidAction.EXECUTE);
        plant.installEngine(new ItemStack(WaterMillContent.INDUSTRIAL_HEAVY.get()));
        plant.cobbleEnabled=plant.refiningEnabled=false;
        plant.setOverflow(RefineryOverflow.Mode.ALL);
        RefineryOverflowGameTests.fillGroups(work.table(),0);
        var state=new CompoundTag();plant.writeModule(state,player.registryAccess());
        var held=new net.minecraft.nbt.ListTag();held.add(new ItemStack(Items.GRAVEL,64).save(player.registryAccess()));
        state.put("DeepProducts",held);state.put("HeatProducts",held.copy());state.put("WashProducts",held.copy());
        plant.readModule(state,player.registryAccess());
        plant.installReclamation();plant.setChanged();
        BeltWorkshop.tick(player);
        h.assertTrue(plant.overflow.totals.isEmpty()&&player.totalExperience==0,"stopped belt ran");
        work.toggleRunning();BeltWorkshop.tick(player);
        var deposit=new ItemStack(Items.GRAVEL,64);
        h.assertTrue(work.table().depositDrawer(-1,deposit,true).getCount()==64&&work.table().depositDrawer(-1,deposit,false).getCount()==64,"external deposit got voided");
        var checked=new CompoundTag();plant.writeModule(checked,player.registryAccess());
        h.assertTrue(plant.overflow.totals.getOrDefault(Items.GRAVEL,0L)==64&&player.totalExperience==0
                &&checked.contains("WashProducts")&&checked.contains("HeatProducts")&&!checked.contains("DeepProducts"),"protected stock paid or paid job discarded");
        for(int i=0;i<2000&&player.totalExperience==0;i++)BeltWorkshop.tick(player);
        h.assertTrue(player.totalExperience==1&&plant.overflow.credited==1&&plant.sourceCharges()>0
                &&plant.overflow.totals.values().stream().mapToLong(Long::longValue).sum()>=128,"fresh powered losses did not pay exactly once");
        var swapped=wornBelt(player);
        BeltWorkshop.fit(swapped,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player);
        BeltWorkshop.fit(swapped,new ItemStack(BeltContent.RECLAMATION.get()),player);
        var next=BeltWorkshop.live(player,swapped);
        var second=next.refinery();
        second.readModule(checked,player.registryAccess());
        next.toggleRunning();
        for(int i=0;i<2000&&second.overflow.totals.values().stream().mapToLong(Long::longValue).sum()<128;i++)BeltWorkshop.tick(player);
        h.assertTrue(second.overflow.totals.values().stream().mapToLong(Long::longValue).sum()>=128
                &&player.totalExperience==1&&second.overflow.credited==0,"swapping powered belts reset the cooldown");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void changingAnEquippedTargetRequiresReselection(GameTestHelper h){
        var f=physical(h);var player=f.player();var original=new ItemStack(EquipmentContent.CHEST.get());
        player.setItemSlot(EquipmentSlot.CHEST,original);material(f,new ItemStack(EquipmentContent.LINING.get(),2));
        h.assertTrue(select(f,EquippedWorkpiece.Source.CHEST),"chest target was not selectable");
        var replacement=original.copy();player.setItemSlot(EquipmentSlot.CHEST,replacement);
        h.assertTrue(!apply(f)&&remaining(f)==2&&f.menu().status()==ToolmakingMenu.TARGET_CHANGED
                &&EquipmentProgress.fitted(original,"lining")==0&&EquipmentProgress.fitted(replacement,"lining")==0,
                "a new item in the selected slot inherited the old item's pending action");
        h.assertTrue(select(f,EquippedWorkpiece.Source.CHEST)&&apply(f)&&remaining(f)==1
                &&EquipmentProgress.fitted(replacement,"lining")==1&&EquipmentProgress.fitted(original,"lining")==0,
                "explicit reselection did not apply exactly once to the replacement");
        var tool=OmniToolGameTests.fresh();player.getInventory().selected=0;player.getInventory().setItem(0,tool);
        material(f,new ItemStack(Items.COPPER_INGOT,2));
        h.assertTrue(select(f,EquippedWorkpiece.Source.MAIN_HAND),"main hand was not selectable");
        player.getInventory().setItem(0,ItemStack.EMPTY);player.getInventory().setItem(1,tool);player.getInventory().selected=1;
        h.assertTrue(!apply(f)&&remaining(f)==2&&OmniTool.upgrades(tool).units(Items.COPPER_INGOT)==0,
                "moving the same item to a different selected hotbar address kept stale authority");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equippedPreviewsCannotBeTakenAndClosingReturnsOnlyMaterials(GameTestHelper h){
        var f=physical(h);var player=f.player();
        player.setItemSlot(EquipmentSlot.MAINHAND,OmniToolGameTests.fresh());
        player.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(FlintlockContent.PISTOL.get()));
        player.setItemSlot(EquipmentSlot.HEAD,new ItemStack(EquipmentContent.HELMET.get()));
        var gear=new ItemStack(EquipmentContent.CHEST.get());player.setItemSlot(EquipmentSlot.CHEST,gear);
        player.setItemSlot(EquipmentSlot.LEGS,new ItemStack(EquipmentContent.LEGS.get()));
        player.setItemSlot(EquipmentSlot.FEET,new ItemStack(EquipmentContent.BOOTS.get()));
        var expected=new java.util.ArrayList<>(List.of(EquippedWorkpiece.Source.MAIN_HAND,EquippedWorkpiece.Source.OFF_HAND,
                EquippedWorkpiece.Source.HEAD,EquippedWorkpiece.Source.CHEST,EquippedWorkpiece.Source.LEGS,EquippedWorkpiece.Source.FEET));
        if(ModList.get().isLoaded("curios")){
            accessory(player,"belt",new ItemStack(BeltContent.BELT.get()));accessory(player,"back",new ItemStack(EquipmentContent.HARNESS.get()));
            accessory(player,"feet",new ItemStack(EquipmentContent.ANKLET.get()));accessory(player,"charm",new ItemStack(EquipmentContent.LENS.get()));
            expected.addAll(List.of(EquippedWorkpiece.Source.BELT,EquippedWorkpiece.Source.BACK,EquippedWorkpiece.Source.ANKLET,EquippedWorkpiece.Source.CHARM));
        }
        h.assertTrue(f.menu().availableTargets().equals(expected),"compatible occupied vanilla or functional Curios sources were missing");
        h.assertTrue(select(f,EquippedWorkpiece.Source.CHEST),"chest target was not selectable");
        material(f,new ItemStack(EquipmentContent.LINING.get(),2));
        for(int slot:List.of(ToolmakingMenu.TOOL,ToolmakingMenu.TARGET_VIEW,ToolmakingMenu.RESULT))
            for(var gesture:List.of(ClickType.PICKUP,ClickType.QUICK_MOVE,ClickType.SWAP,ClickType.THROW,ClickType.CLONE,ClickType.PICKUP_ALL))
                f.menu().clicked(slot,0,gesture,player);
        h.assertTrue(f.menu().getCarried().isEmpty()&&f.menu().quickMoveStack(player,ToolmakingMenu.TARGET_VIEW).isEmpty()
                &&f.menu().getSlot(ToolmakingMenu.TARGET_VIEW).remove(1).isEmpty()&&remaining(f)==2
                &&EquipmentProgress.fitted(gear,"lining")==0,"an equipped preview became a physical item or paid an operation");
        var cursor=new ItemStack(Items.BOOK,3);f.menu().setCarried(cursor.copy());
        h.assertTrue(!apply(f)&&!select(f,EquippedWorkpiece.Source.HEAD)
                &&!f.menu().clickMenuButton(player,ToolmakingMenu.SELECT_PLACED)&&ItemStack.matches(f.menu().getCarried(),cursor)
                &&remaining(f)==2,"a carried bench stack allowed a target or payment action");
        f.menu().setCarried(ItemStack.EMPTY);player.inventoryMenu.setCarried(cursor.copy());
        h.assertTrue(!apply(f)&&ItemStack.matches(player.inventoryMenu.getCarried(),cursor)&&remaining(f)==2,
                "the inventory cursor was ignored by equipped Apply");
        player.inventoryMenu.setCarried(ItemStack.EMPTY);player.closeContainer();
        h.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST)==gear&&player.getInventory().countItem(EquipmentContent.LINING.get())==2
                &&player.getInventory().items.stream().noneMatch(s->s.is(EquipmentContent.CHEST.get()))
                &&f.menu().getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),"closing returned an equipped preview or lost the real materials");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equippedApplyRechecksTheStationGateAndChangedCost(GameTestHelper h){
        var f=physical(h);var player=f.player();var belt=wornBelt(player);
        f.table().installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var source=ModList.get().isLoaded("curios")?EquippedWorkpiece.Source.BELT:EquippedWorkpiece.Source.CHEST;
        h.assertTrue(select(f,source),"worn belt not selectable at physical table");
        material(f,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get(),2));
        h.assertTrue(!f.menu().preview().isEmpty(),"advanced fixture did not quote refinery fitting");
        f.table().resetMachine(player);
        h.assertTrue(!apply(f)&&remaining(f)==2&&!BeltWorkshop.hasRefinery(BeltContent.read(belt))
                &&f.menu().status()==ToolmakingMenu.NEEDS_MODULE,"removed station module was not revalidated at Apply");
        f.table().installModule(new ItemStack(ToolmakingContent.MODULE.get()));f.menu().broadcastChanges();
        h.assertTrue(apply(f)&&remaining(f)==1&&BeltWorkshop.hasRefinery(BeltContent.read(belt)),"restored station gate did not allow one paid operation");
        var gear=new ItemStack(EquipmentContent.CHEST.get());gear.setDamageValue(40);player.setItemSlot(EquipmentSlot.CHEST,gear);
        material(f,new ItemStack(Items.COPPER_INGOT,4));h.assertTrue(select(f,EquippedWorkpiece.Source.CHEST),"repair target not selectable");
        h.assertTrue(f.menu().materialCost()==1,"initial repair quote should cost one ingot");
        gear.setDamageValue(200);
        h.assertTrue(!apply(f)&&remaining(f)==4&&gear.getDamageValue()==200&&f.menu().materialCost()==3,
                "a changed repair cost was charged without refreshing the quote");
        h.assertTrue(apply(f),"confirmed live repair refused the updated quote");
        h.assertTrue(remaining(f)==1,"confirmed live repair did not pay three ingots; remaining="+remaining(f));
        h.assertTrue(gear.getDamageValue()==0,"confirmed live repair did not restore the damage component to its zero default; damage="+gear.getDamageValue());
        h.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST)==gear,"confirmed live repair replaced the equipped ItemStack");
        player.containerMenu=player.inventoryMenu;
        h.assertTrue(!f.menu().clickMenuButton(player,ToolmakingMenu.SELECT_PLACED)&&remaining(f)==1,"a stale menu retained target authority");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equippedApplyRejectsStaleBroadcastQuotesAndPacketReplay(GameTestHelper h){
        var f=physical(h);var player=f.player();var gear=new ItemStack(EquipmentContent.CHEST.get());
        gear.setDamageValue(40);player.setItemSlot(EquipmentSlot.CHEST,gear);
        material(f,new ItemStack(Items.COPPER_INGOT,4));h.assertTrue(select(f,EquippedWorkpiece.Source.CHEST),"repair target not selectable");
        int earlierAction=f.menu().applyAction();
        h.assertTrue(f.menu().materialCost()==1,"initial quote did not show one ingot");
        gear.setDamageValue(200);f.menu().broadcastChanges();
        h.assertTrue(f.menu().materialCost()==3&&f.menu().applyAction()!=earlierAction,"intervening broadcast did not issue a new repair quote");
        packetAction(h,f,earlierAction); // The click was sent before that newer broadcast reached the client.
        h.assertTrue(remaining(f)==4&&gear.getDamageValue()==200,"an in-flight click paid the newer three-ingot quote");
        packetAction(h,f,ToolmakingMenu.APPLY_EQUIPPED); // Bare/unversioned Apply has no authority.
        packetAction(h,f,Integer.MAX_VALUE); // Exercise the real VarInt codec beyond the old byte/short bounds.
        h.assertTrue(remaining(f)==4&&gear.getDamageValue()==200,"an unversioned or unrelated quote authorized payment");
        int currentAction=f.menu().applyAction();packetAction(h,f,currentAction);
        h.assertTrue(remaining(f)==1&&gear.getDamageValue()==0&&player.getItemBySlot(EquipmentSlot.CHEST)==gear,
                "the current quoted packet did not perform exactly one complete in-place repair");
        material(f,new ItemStack(Items.COPPER_INGOT,3));
        h.assertTrue(f.menu().status()==ToolmakingMenu.INVEST&&f.menu().materialCost()==1,"fixture did not quote a one-ingot investment");
        int investmentAction=f.menu().applyAction();packetAction(h,f,investmentAction);
        h.assertTrue(remaining(f)==2&&EquipmentProgress.units(gear)==1&&f.menu().status()==ToolmakingMenu.INVEST
                &&f.menu().materialCost()==2&&f.menu().applyAction()!=investmentAction,"a paid investment did not consume its quote token at the next price");
        packetAction(h,f,investmentAction);
        h.assertTrue(remaining(f)==2&&EquipmentProgress.units(gear)==1,"replaying a paid quote bought a second same-price investment");
        int previousItemAction=f.menu().applyAction();var other=gear.copy();player.setItemSlot(EquipmentSlot.CHEST,other);
        h.assertTrue(select(f,EquippedWorkpiece.Source.CHEST)&&f.menu().applyAction()!=previousItemAction,
                "reselecting a different item reused an old same-price quote");
        packetAction(h,f,previousItemAction);
        h.assertTrue(remaining(f)==2&&EquipmentProgress.units(other)==1,"a quote for the previous item spent materials on its replacement");
        h.succeed();
    }

    private static void assertRepairHeld(GameTestHelper h,Fixture f,ItemStack before,String phase){
        var menu=f.menu();var player=f.player();
        h.assertTrue(menu.status()==ToolmakingMenu.CHANGE_NEEDS_ROOM&&menu.detail()==1&&!menu.canApply()
                &&menu.preview().isEmpty()&&menu.preview(true).isEmpty()&&menu.getCarried().isEmpty(),
                phase+" should block both previews and Apply, status "+menu.status());
        h.assertTrue(ItemStack.matches(player.getMainHandItem(),before)&&remaining(f)==1
                &&menu.getSlot(ToolmakingMenu.MATERIAL).getItem().is(Items.COPPER_INGOT)
                &&player.getInventory().countItem(Items.DIRT)==35*64,phase+" changed the tool, payment or full inventory");
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equippedRepairTracksRoomForNuggetsBeforeApply(GameTestHelper h){
        var f=physical(h);var p=f.player();var menu=f.menu();var inventory=p.getInventory();
        for(int i=0;i<inventory.items.size();i++)inventory.setItem(i,new ItemStack(Items.DIRT,64));
        var tool=OmniToolGameTests.fresh();tool.setDamageValue(1);var before=tool.copy();
        inventory.selected=6;p.setItemSlot(EquipmentSlot.MAINHAND,tool);
        h.assertTrue(select(f,EquippedWorkpiece.Source.MAIN_HAND),"main hand was not selectable");
        material(f,new ItemStack(Items.COPPER_INGOT));
        assertRepairHeld(h,f,before,"Initially full bag");

        // Hold the last stack across a refresh, then put it back without touching either bench input.
        menu.clicked(ToolmakingMenu.PLAYER_FIRST,0,ClickType.PICKUP,p);
        p.tickCount=10;menu.broadcastChanges();
        h.assertTrue(menu.status()==ToolmakingMenu.REPAIR&&menu.materialCost()==1&&menu.changeNuggets(false)==8
                &&!menu.preview().isEmpty()&&!menu.canApply()&&menu.getCarried().is(Items.DIRT),
                "lifting the stack should restore the quote but keep Apply disabled with a full cursor");
        p.tickCount=11;menu.clicked(ToolmakingMenu.PLAYER_FIRST,0,ClickType.PICKUP,p);
        p.tickCount=20;menu.broadcastChanges();
        assertRepairHeld(h,f,before,"Returning the stack before Apply");

        // A pickup can also fill the bag between a valid quote and its in-flight Apply packet.
        inventory.setItem(9,ItemStack.EMPTY);p.tickCount=30;menu.broadcastChanges();
        h.assertTrue(menu.canApply()&&menu.changeNuggets(false)==8,"freeing one slot did not restore Apply");
        int stale=menu.applyAction();
        p.tickCount=31;inventory.setItem(9,new ItemStack(Items.DIRT,64));
        packetAction(h,f,stale);
        assertRepairHeld(h,f,before,"Apply before the next refresh");

        var nugget=com.simibubi.create.AllItems.COPPER_NUGGET.get();
        inventory.setItem(9,new ItemStack(nugget,56));p.tickCount=40;menu.broadcastChanges();
        h.assertTrue(menu.canApply()&&menu.applyAction()!=stale&&menu.changeNuggets(false)==8,
                "room in an existing nugget stack did not restore a fresh repair quote");
        int live=menu.applyAction();
        packetAction(h,f,stale);
        h.assertTrue(menu.applyAction()==live&&ItemStack.matches(p.getMainHandItem(),before)
                &&remaining(f)==1&&inventory.countItem(nugget)==56,"an old quote paid after room returned");
        packetAction(h,f,live);packetAction(h,f,live);
        h.assertTrue(p.getMainHandItem()==tool&&OmniTool.id(before).equals(OmniTool.id(tool))&&tool.getDamageValue()==0
                &&remaining(f)==0&&inventory.countItem(nugget)==64&&inventory.countItem(Items.DIRT)==34*64,
                "retry and replay should mend the same tool once and merge exactly eight nuggets");
        h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,p.getBoundingBox().inflate(3),
                drop->drop.getItem().is(nugget)||drop.getItem().is(Items.COPPER_INGOT)).isEmpty(),"equipped repair dropped change");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void equippedRepairsSyncActualVanillaSlotsWhileTheBenchStaysOpen(GameTestHelper h){
        var f=physical(h);var player=f.player();player.getInventory().selected=6;
        var sources=List.of(EquippedWorkpiece.Source.HEAD,EquippedWorkpiece.Source.CHEST,EquippedWorkpiece.Source.LEGS,
            EquippedWorkpiece.Source.FEET,EquippedWorkpiece.Source.MAIN_HAND,EquippedWorkpiece.Source.OFF_HAND);
        var slots=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND);
        var gear=List.of(new ItemStack(EquipmentContent.HELMET.get()),new ItemStack(EquipmentContent.CHEST.get()),
            new ItemStack(EquipmentContent.LEGS.get()),new ItemStack(EquipmentContent.BOOTS.get()),OmniToolGameTests.fresh(),new ItemStack(FlintlockContent.PISTOL.get()));
        int[] inventorySlots={39,38,37,36,6,40};
        for(int i=0;i<sources.size();i++){
            var item=gear.get(i);item.setDamageValue(40);player.setItemSlot(slots.get(i),item);
            material(f,new ItemStack(Items.COPPER_INGOT,2));h.assertTrue(select(f,sources.get(i)),"repair source was not selectable: "+sources.get(i));
            player.directInventoryUpdates.clear();
            h.assertTrue(apply(f)&&item.getDamageValue()==0&&remaining(f)==1,"paid repair did not complete: "+sources.get(i));
            h.assertTrue(player.containerMenu==f.menu()&&player.getInventory().getItem(inventorySlots[i])==item,
                "repair changed the open menu or actual server equipment identity: "+sources.get(i));
            // An Omni-Tool mended by an ingot also gets its unspent nuggets back (#379): that is the only other update.
            int slot=inventorySlots[i];var nugget=Metalwork.nugget(Items.COPPER_INGOT);
            var own=player.directInventoryUpdates.stream().filter(u->u.getSlot()==slot).toList();
            h.assertTrue(own.size()==1&&player.directInventoryUpdates.stream().allMatch(u->u.getSlot()==slot||u.getItem().is(nugget)),
                "repair omitted or repeated the direct owner-inventory update: "+sources.get(i));
            var bytes=new RegistryFriendlyByteBuf(Unpooled.buffer(),player.registryAccess());
            try{
                ClientboundContainerSetSlotPacket.STREAM_CODEC.encode(bytes,own.getFirst());
                var decoded=ClientboundContainerSetSlotPacket.STREAM_CODEC.decode(bytes);
                h.assertTrue(decoded.getContainerId()==ClientboundContainerSetSlotPacket.PLAYER_INVENTORY
                        &&decoded.getSlot()==inventorySlots[i]&&ItemStack.matches(decoded.getItem(),item)&&decoded.getItem()!=item,
                    "native owner-inventory packet addressed the wrong slot or carried stale equipment: "+sources.get(i));
            }finally{bytes.release();}
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void placedEquipmentRetainsItsPhysicalPickupWorkflow(GameTestHelper h){
        var f=physical(h);var player=f.player();var held=OmniToolGameTests.fresh();player.setItemSlot(EquipmentSlot.MAINHAND,held);
        h.assertTrue(select(f,EquippedWorkpiece.Source.MAIN_HAND)&&f.menu().clickMenuButton(player,ToolmakingMenu.SELECT_PLACED),
                "source switching did not restore the physical work slot");
        var spare=OmniToolGameTests.fresh();spare.set(DataComponents.CUSTOM_NAME,Component.literal("A separate spare"));
        f.menu().getSlot(ToolmakingMenu.TOOL).set(spare);material(f,new ItemStack(Items.COPPER_INGOT,2));
        h.assertTrue(!select(f,EquippedWorkpiece.Source.MAIN_HAND)&&f.menu().getSlot(ToolmakingMenu.TOOL).getItem()==spare,
                "equipped mode hid a real placed workpiece");
        f.menu().clicked(ToolmakingMenu.RESULT,0,ClickType.PICKUP,player);var delivered=f.menu().getCarried();
        h.assertTrue(OmniTool.upgrades(delivered).units(Items.COPPER_INGOT)==1&&remaining(f)==1
                &&f.menu().getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                &&OmniTool.upgrades(held).units(Items.COPPER_INGOT)==0&&player.getMainHandItem()==held,
                "placed result pickup changed equipped gear or failed its ordinary payment");
        player.closeContainer();
        h.assertTrue(player.getInventory().countItem(ToolmakingContent.OMNI_TOOL.get())==2
                &&player.getInventory().countItem(Items.COPPER_INGOT)==1,"closing the placed workflow duplicated a preview or lost the real remainder");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void selectingEquippedGearDoesNotStartAutomaticWinding(GameTestHelper h){
        var plant=AdvancedWorksGameTests.plant(h,new BlockPos(4,3,4),128);
        plant.cobbleEnabled=plant.deepslateEnabled=plant.refiningEnabled=false;
        plant.table().installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var player=new Viewer(h);var at=plant.getBlockPos();player.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);
        var f=fixture(player,plant.table());var cell=new ItemStack(EquipmentContent.CELL.get());player.setItemSlot(EquipmentSlot.MAINHAND,cell);
        h.assertTrue(select(f,EquippedWorkpiece.Source.MAIN_HAND),"equipped winding target not selectable");
        h.startSequence().thenExecuteFor(5,f.menu()::broadcastChanges).thenExecute(()->{
            h.assertTrue(Math.abs(plant.getSpeed())>=32&&DriveBattery.charge(cell)==0&&!f.menu().canApply()
                    &&f.menu().status()==ToolmakingMenu.CHARGE,"previewing equipped gear charged it or offered an unpaid Apply");
            h.assertTrue(f.menu().clickMenuButton(player,ToolmakingMenu.SELECT_PLACED),"placed source could not be restored");
            player.setItemSlot(EquipmentSlot.MAINHAND,ItemStack.EMPTY);f.menu().getSlot(ToolmakingMenu.TOOL).set(cell);
        }).thenExecuteFor(2,f.menu()::broadcastChanges).thenExecute(()->{
            h.assertTrue(DriveBattery.charge(cell)>0,"the original physical powered bench no longer winds its real input");
        }).thenSucceed();
    }

    @GameTest(template="test_room")
    public static void shiftApplyAndPlacedResultPayTheExactBlockQuoteOnce(GameTestHelper h){
        var f=physical(h);var p=f.player();var menu=f.menu();
        var chest=new ItemStack(EquipmentContent.CHEST.get());p.setItemSlot(EquipmentSlot.CHEST,chest);
        material(f,new ItemStack(Items.COPPER_BLOCK));select(f,EquippedWorkpiece.Source.CHEST);
        int stale=menu.action(true);
        material(f,new ItemStack(Items.COPPER_BLOCK,2));packetAction(h,f,stale);
        h.assertTrue(remaining(f)==2&&EquipmentProgress.units(chest)==0,"stale bulk quote accepted");
        int live=menu.action(true);packetAction(h,f,live);packetAction(h,f,live);
        h.assertTrue(remaining(f)==0&&EquipmentProgress.units(chest)==6&&p.getItemBySlot(EquipmentSlot.CHEST)==chest
            &&p.getInventory().countItem(Items.COPPER_INGOT)==3,"bulk Apply lost change or replaced the stack");
        menu.clickMenuButton(p,ToolmakingMenu.SELECT_PLACED);
        var tool=OmniToolGameTests.fresh();menu.getSlot(0).set(tool);material(f,new ItemStack(Items.COPPER_BLOCK));
        int earlier=menu.action(false);
        tool.setDamageValue(40);packetAction(h,f,earlier);
        h.assertTrue(remaining(f)==1&&menu.getCarried().isEmpty(),"placed quote paid after a live change");
        menu.clickMenuButton(p,ToolmakingMenu.CHOOSE_INVEST);
        packetAction(h,f,menu.action(false));
        h.assertTrue(remaining(f)==0&&OmniTool.upgrades(menu.getCarried()).units(Items.COPPER_INGOT)==1
            &&p.getInventory().countItem(Items.COPPER_INGOT)==11&&menu.getCarried().getDamageValue()==40,"single pickup or change incorrect");
        h.succeed();
    }

    /** #998: with two belts carried, Off hand fits the Solar Coupler to the held one and leaves the worn one alone. */
    @GameTest(template="test_room",timeoutTicks=40,batch="solar_focus")
    public static void offHandFitsTheCouplerToTheHeldBeltOnly(GameTestHelper h){
        var f=physical(h);var player=f.player();var worn=wornBelt(player);
        h.assertTrue(f.table().installModule(new ItemStack(ToolmakingContent.MODULE.get())),"the table refused its module");
        h.assertTrue(BeltWorkshop.fit(worn,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player)==1,"worn refinery");
        var held=new ItemStack(BeltContent.BELT.get());BeltContent.identify(held);BeltWorkshopGameTests.socket(held);
        h.assertTrue(BeltWorkshop.fit(held,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player)==1,"held refinery");
        player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,held);
        var wornBefore=worn.copy();var id=BeltContent.read(held).getUUID("BeltId");
        h.assertTrue(select(f,EquippedWorkpiece.Source.OFF_HAND),"Off hand could not be selected");
        material(f,new ItemStack(BeltContent.COUPLER.get(),2));f.menu().broadcastChanges();
        h.assertTrue(apply(f)&&remaining(f)==1,"the fitting was refused or took more than one Coupler: "+remaining(f));
        var now=player.getOffhandItem();
        h.assertTrue(SolarCoupler.installed(now)&&BeltContent.read(now).getUUID("BeltId").equals(id),"the held belt did not get its Coupler");
        h.assertTrue(BeltContent.worn(player)==worn&&ItemStack.matches(wornBefore,worn)&&!SolarCoupler.installed(worn),"the worn belt changed");
        h.assertFalse(apply(f)&&remaining(f)==0,"a second Coupler was taken");
        var again=fixture(player,f.table());
        h.assertTrue(select(again,EquippedWorkpiece.Source.OFF_HAND)&&SolarCoupler.installed(player.getOffhandItem())
                &&!SolarCoupler.installed(BeltContent.worn(player))&&ItemStack.matches(wornBefore,BeltContent.worn(player)),"reopening the bench changed a belt");
        h.succeed();
    }
}
