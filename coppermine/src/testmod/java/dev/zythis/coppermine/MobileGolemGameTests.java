package dev.zythis.coppermine;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.*;
import java.util.List;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MobileGolemGameTests {
    private static final java.util.Set<Long> FIXTURE_TICKETS=new java.util.HashSet<>();
    @AfterBatch(batch="mobile")
    public static void releaseFixtureTickets(net.minecraft.server.level.ServerLevel level){
        for(long chunk:FIXTURE_TICKETS)level.setChunkForced(net.minecraft.world.level.ChunkPos.getX(chunk),net.minecraft.world.level.ChunkPos.getZ(chunk),false);
        FIXTURE_TICKETS.clear();
    }
    record Scene(ArtisanGolemEntity worker,ProjectTableEntity table,BarrelBlockEntity barrel,ServerPlayer owner){}
    static Scene scene(GameTestHelper h){
        return scene(h,new BlockPos(2,3,2));
    }
    static Scene scene(GameTestHelper h,BlockPos tablePos){
        var l=h.getLevel();
        for(var p:BlockPos.betweenClosed(0,2,0,8,2,8))h.setBlock(p,Blocks.STONE);
        for(var p:BlockPos.betweenClosed(0,3,0,8,6,8))h.setBlock(p,Blocks.AIR);
        var table=WorkshopPlanningGameTests.table(h,tablePos);
        var at=table.getBlockPos().south();
        l.setBlockAndUpdate(at,ArtisanGolemContent.BLOCK.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.SOUTH));
        var worker=(ArtisanGolemEntity)l.getBlockEntity(at);
        var owner=IntegratedKilnGameTests.actor(h,at);owner.setShiftKeyDown(false);worker.mobility.owner(owner);
        var barrelAt=h.absolutePos(new BlockPos(6,3,5));l.setBlockAndUpdate(barrelAt,Blocks.BARREL.defaultBlockState());
        var barrel=(BarrelBlockEntity)l.getBlockEntity(barrelAt);
        var cell=new ItemStack(EquipmentContent.CELL.get());DriveBattery.receive(cell,24000);worker.mobility.fittings.setStackInSlot(0,cell);
        h.assertTrue(worker.mobility.register(owner,barrelAt,Direction.WEST),"registered source rejected");
        // Explicit fixture preparation. Production navigation never loads or tickets these chunks.
        int cx=at.getX()>>4,cz=at.getZ()>>4;for(int x=cx-3;x<=cx+3;x++)for(int z=cz-3;z<=cz+3;z++){
            long key=net.minecraft.world.level.ChunkPos.asLong(x,z);
            if(!l.getForcedChunks().contains(key)){l.setChunkForced(x,z,true);FIXTURE_TICKETS.add(key);}
            l.getChunk(x,z);
        }
        return new Scene(worker,table,barrel,owner);
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void workerNavigatesAroundAnObstacleAndReturnsOneEscrowedLoad(GameTestHelper h){
        var s=scene(h);var g=s.worker();var id=g.workerId();s.barrel().setItem(0,new ItemStack(Items.IRON_INGOT,16));
        for(var p:BlockPos.betweenClosed(4,3,2,4,4,5))h.setBlock(p,Blocks.STONE);
        g.mobility.request(List.of(Ingredient.of(Items.IRON_INGOT)));g.mobility.configure(s.owner());
        boolean[] left={false},turned={false};
        String[] previous={""};
        h.succeedWhen(()->{
            String trace=g.mobility.phase()+" iron="+s.table().countItem(Items.IRON_INGOT)+" source="+s.barrel().getItem(0).getCount()+" cargo="+g.mobility.cargo().getCount()+" "+g.mobility.status();
            if(!trace.equals(previous[0])){previous[0]=trace;org.slf4j.LoggerFactory.getLogger(MobileGolemGameTests.class).info("MOBILE_ROUTE {}",trace);}
            if(g.mobility.away())left[0]=true;
            for(var mob:h.getLevel().getEntities(MobileGolemContent.TYPE.get(),m->m.worker().equals(id)))if(mob.getZ()>h.absolutePos(new BlockPos(0,0,6)).getZ())turned[0]=true;
            h.assertTrue(s.table().countItem(Items.IRON_INGOT)==16&&!g.mobility.away(),"waiting for native navigation and unload · "+trace);
            h.assertTrue(left[0]&&turned[0]&&s.barrel().getItem(0).isEmpty()&&g.mobility.charge()<24000&&g.workerId().equals(id),"trip skipped the obstacle, duplicated cargo or replaced the worker");
        });
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=100)
    public static void lowBatteryAndABlockedFrontPreventDeparture(GameTestHelper h){
        var s=scene(h);var g=s.worker();s.barrel().setItem(0,new ItemStack(Items.COPPER_INGOT,16));g.mobility.sample(new ItemStack(Items.COPPER_INGOT));
        DriveBattery.spend(g.mobility.fittings.getStackInSlot(0),23999);g.mobility.configure(s.owner());
        h.runAfterDelay(5,()->{
            h.assertTrue(!g.mobility.away()&&g.mobility.status().startsWith("Charging"),"admitted an unfunded return trip");
            DriveBattery.receive(g.mobility.fittings.getStackInSlot(0),24000);
            h.getLevel().setBlockAndUpdate(g.getBlockPos().south(),Blocks.STONE.defaultBlockState());
        });
        h.runAfterDelay(50,()->{
            h.assertTrue(!g.mobility.away()&&g.mobility.status().startsWith("Front exit blocked")&&s.barrel().getItem(0).getCount()==16,"blocked exit spawned a worker or spent stock");h.succeed();
        });
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=220)
    public static void aPaidCraftNeverLeavesItsDock(GameTestHelper h){
        var s=scene(h);var g=s.worker();
        RollCrusherGameTests.motor(h.getLevel(),g.getBlockPos().below(),Direction.UP,8);
        s.table().depositDrawer(-1,new ItemStack(Items.OAK_LOG),false);g.nextMode();g.select(new ItemStack(Items.OAK_PLANKS),net.minecraft.resources.ResourceLocation.withDefaultNamespace("oak_planks"));
        s.barrel().setItem(0,new ItemStack(Items.IRON_INGOT,16));g.mobility.sample(new ItemStack(Items.IRON_INGOT));
        h.startSequence().thenWaitUntil(()->h.assertTrue(g.dispatchPaid(),"wait for actual payment · "+g.status()+" · "+g.getSpeed()))
            .thenExecute(()->g.mobility.configure(s.owner())).thenIdle(50).thenExecute(()->{
                h.assertTrue(g.dispatchPaid()&&!g.mobility.away()&&s.barrel().getItem(0).getCount()==16,"mobile worker abandoned paid work");
            }).thenSucceed();
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void saveReloadKeepsTheSameWalkingTripAndCargo(GameTestHelper h){
        var s=scene(h);var g=s.worker();s.barrel().setItem(0,new ItemStack(Items.GOLD_INGOT,16));g.mobility.sample(new ItemStack(Items.GOLD_INGOT));g.mobility.configure(s.owner());
        int[] stopped = {0};
        h.startSequence().thenWaitUntil(()->h.assertTrue(g.mobility.phase()==GolemMobility.Phase.RETURNING&&!g.mobility.cargo().isEmpty(),"wait for collected cargo"))
            .thenExecute(()->{
                var id=g.workerId();var saved=g.saveCustomOnly(h.getLevel().registryAccess());g.loadCustomOnly(saved,h.getLevel().registryAccess());
                h.assertTrue(g.workerId().equals(id)&&g.mobility.cargo().getCount()==16&&g.mobility.away(),"reload lost trip or cargo");
                // Capacity is per item. Fill the returning item's own group while the worker is out.
                for (int i = 0; i < 4; i++) s.table().depositDrawer(-1, new ItemStack(Items.GOLD_INGOT, 64), false);
                h.assertTrue(s.table().depositDrawer(-1, g.mobility.cargo(), true).getCount() == 16,
                        "fixture left room for the return");
            }).thenWaitUntil(() -> h.assertTrue(g.mobility.status().startsWith("Docked · make room"),
                    "waiting for full drawer · " + g.mobility.status()))
            .thenExecute(() -> {
                stopped[0] = g.mobility.charge();
                var regs = h.getLevel().registryAccess();
                g.loadCustomOnly(g.saveCustomOnly(regs), regs);
            }).thenIdle(45).thenExecute(() -> {
                h.assertTrue(g.mobility.charge() == stopped[0] && g.mobility.cargo().getCount() == 16,
                        "blocked return kept spending spring charge or lost its cargo");
                h.assertTrue(g.mobility.report().getFirst().getString().contains("0 DU/t"),
                        "report still shows travel charges while waiting for drawer space");
                for (int i = 0; i < 4; i++)
                    h.assertTrue(s.table().tryWithdrawMatching(stack -> stack.is(Items.GOLD_INGOT), 64).getCount() == 64,
                            "could not remove staged stock");
            }).thenWaitUntil(()->h.assertTrue(s.table().countItem(Items.GOLD_INGOT)==16&&!g.mobility.away(),"loaded trip failed to redock · "+g.mobility.status()))
            .thenExecute(()->h.assertTrue(s.barrel().getItem(0).isEmpty(),"reload repeated extraction")).thenSucceed();
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void fetchTakesOnlyTheOneItemThatFitsAndDoesNotRepeatEmptyTrips(GameTestHelper h){
        var s=scene(h);var g=s.worker();
        for(int i=0;i<3;i++)s.table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,64),false);
        s.table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,63),false);
        s.barrel().setItem(0,new ItemStack(Items.IRON_INGOT,16));g.mobility.sample(new ItemStack(Items.IRON_INGOT));g.mobility.configure(s.owner());
        int[] charge={0};
        h.startSequence().thenWaitUntil(()->h.assertTrue(s.table().countItem(Items.IRON_INGOT)==256&&!g.mobility.away(),"one-item capacity fetch pending · "+g.mobility.status()))
            .thenExecute(()->charge[0]=g.mobility.charge()).thenIdle(85).thenExecute(()->{
                h.assertTrue(s.barrel().getItem(0).getCount()==15&&g.mobility.cargo().isEmpty()&&!g.mobility.away()&&g.mobility.charge()==charge[0],"partial drawer fetch lost items or repeated an empty trip");
            }).thenSucceed();
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void clearingAnOrderRecallsItsAutomaticFetchWithoutTakingSupplies(GameTestHelper h){
        var s=scene(h);var g=s.worker();s.barrel().setItem(0,new ItemStack(Items.IRON_INGOT,16));
        g.mobility.request(List.of(Ingredient.of(Items.IRON_INGOT)));g.mobility.configure(s.owner());
        int[] charge={0};
        h.startSequence().thenWaitUntil(()->{
                h.assertTrue(g.mobility.phase()==GolemMobility.Phase.OUTBOUND,"wait for automatic supply trip");
                var body = h.getLevel().getEntities(MobileGolemContent.TYPE.get(), m -> m.worker().equals(g.workerId()))
                        .stream().findFirst().orElse(null);
                h.assertTrue(body != null, "waiting for walking body");
                var path = body.getNavigation().getPath();
                h.assertTrue(path != null && !path.isDone(), "waiting for native path");
                // Stage only the next node outside the ticking area. Neither endpoint changes.
                var at = path.getNextNodePos().east(16384);
                h.assertTrue(!GolemOperator.ticking(h.getLevel(), at), "inactive step control is ticking");
                path.replaceNode(path.getNextNodeIndex(), new net.minecraft.world.level.pathfinder.Node(at.getX(), at.getY(), at.getZ()));
                charge[0] = g.mobility.charge();
            }).thenIdle(6).thenExecute(() -> {
                h.assertTrue(g.mobility.charge() == charge[0] && g.mobility.phase() == GolemMobility.Phase.OUTBOUND,
                        "inactive step kept spending spring charge or lost order · " + charge[0] + " -> " + g.mobility.charge());
                h.assertTrue(g.mobility.report().getFirst().getString().contains("0 DU/t"),
                        "spring report still charging for a paused route");
                var bodies = h.getLevel().getEntities(MobileGolemContent.TYPE.get(), m -> m.worker().equals(g.workerId()));
                h.assertTrue(bodies.size() == 1 && bodies.getFirst().onGround(),
                        "paused walker lost the ground contact needed to resume navigation");
            })
            .thenExecute(()->{g.select(ItemStack.EMPTY,null);h.assertTrue(g.mobility.phase()==GolemMobility.Phase.RETURNING,"cleared order did not recall its unpaid fetch");})
            .thenWaitUntil(()->h.assertTrue(!g.mobility.away(),"cancelled trip did not return"))
            .thenIdle(85).thenExecute(()->h.assertTrue(s.barrel().getItem(0).getCount()==16&&s.table().countItem(Items.IRON_INGOT)==0&&!g.mobility.away(),"cancelled order kept taking supplies")).thenSucceed();
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=100)
    public static void poweredRearDockWindsAndPreservesVerticalDrive(GameTestHelper h){
        var s=scene(h);var g=s.worker();var at=g.getBlockPos();
        DriveBattery.spend(g.mobility.fittings.getStackInSlot(0),24000);
        RollCrusherGameTests.motor(h.getLevel(),at.below(),Direction.UP,64);
        h.getLevel().setBlockAndUpdate(at.above(),com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS,Direction.Axis.Y));
        h.runAfterDelay(40,()->{
            h.assertTrue(g.locateCandidateWorkstationPos().equals(s.table().getBlockPos())&&g.rearWorkstation(),"rear table not resolved");
            h.assertTrue(g.mobility.charge()>0&&g.getSpeed()==64&&((com.simibubi.create.content.kinetics.base.KineticBlockEntity)h.getLevel().getBlockEntity(at.above())).getSpeed()==64,"battery winding broke through-drive");
            h.assertTrue(g.calculateStressApplied()>=4,"charger omitted stress demand");h.succeed();
        });
    }
    @GameTest(batch="mobile",template="test_room")
    public static void ordinarySavedGolemsRetainTwoEmptyFittingSlotsAndIgnoreIrrelevantPorts(GameTestHelper h){
        var s=scene(h);var g=s.worker();
        g.loadCustomOnly(new CompoundTag(),h.getLevel().registryAccess());
        h.assertTrue(g.mobility.fittings.getSlots()==2&&!g.mobility.away(),"legacy golem has no power slots");
        h.assertTrue(g.mobility.register(s.owner(),s.table().getBlockPos().below(),Direction.UP)&&!g.mobility.allowed(s.table().getBlockPos().below()),"irrelevant port should be remembered without inventing an action");h.succeed();
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void deliveryHonorsProtectedStockAndReturnsCargoFromAFullTarget(GameTestHelper h){
        var s=scene(h);var g=s.worker();s.table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,64),false);s.table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,16),false);
        s.table().setReserveStacks(new ItemStack(Items.IRON_INGOT),1);g.mobility.sample(new ItemStack(Items.IRON_INGOT));g.mobility.nextMode();g.mobility.configure(s.owner());
        h.startSequence().thenWaitUntil(()->h.assertTrue(g.mobility.away()&&!g.mobility.cargo().isEmpty(),"wait for delivery admission"))
            .thenExecute(()->{
                h.assertTrue(s.table().countItem(Items.IRON_INGOT)==64&&g.mobility.cargo().getCount()==16,"delivery spent protected stock");
                for(int i=0;i<s.barrel().getContainerSize();i++)s.barrel().setItem(i,new ItemStack(Items.STONE,64));
            }).thenWaitUntil(()->h.assertTrue(!g.mobility.away(),"full target did not return cargo · "+g.mobility.status()))
            .thenExecute(()->h.assertTrue(s.table().countItem(Items.IRON_INGOT)==80&&g.mobility.cargo().isEmpty(),"full destination lost or duplicated cargo")).thenSucceed();
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void changedPortIsRecheckedAtArrival(GameTestHelper h){
        var s=scene(h);var g=s.worker();s.barrel().setItem(0,new ItemStack(Items.DIAMOND,16));g.mobility.sample(new ItemStack(Items.DIAMOND));g.mobility.configure(s.owner());
        h.startSequence().thenWaitUntil(()->h.assertTrue(g.mobility.away(),"wait for departure"))
            .thenExecute(()->h.getLevel().setBlockAndUpdate(s.barrel().getBlockPos(),Blocks.FURNACE.defaultBlockState()))
            .thenWaitUntil(()->h.assertTrue(!g.mobility.away(),"changed port did not return"))
            .thenExecute(()->h.assertTrue(s.table().countItem(Items.DIAMOND)==0,"replaced machine became an unrestricted inventory")).thenSucceed();
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void realDockRemovalPacksBatteryToolsAndCarriedCargoOnce(GameTestHelper h){
        var s=scene(h);var g=s.worker();var id=g.workerId();g.tool.setStackInSlot(0,OmniToolGameTests.fresh());
        var toolId=OmniTool.id(g.fittedTool());s.barrel().setItem(0,new ItemStack(Items.EMERALD,16));g.mobility.sample(new ItemStack(Items.EMERALD));g.mobility.configure(s.owner());
        h.startSequence().thenWaitUntil(()->h.assertTrue(g.mobility.phase()==GolemMobility.Phase.RETURNING&&!g.mobility.cargo().isEmpty(),"wait for paid cargo"))
            .thenExecute(()->{
                var p=s.owner();p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
                h.assertTrue(p.gameMode.destroyBlock(g.getBlockPos()),"real dock break failed");
                var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(g.getBlockPos()).inflate(1),e->e.getItem().is(ArtisanGolemContent.ITEM.get()));
                h.assertTrue(drops.size()==1,"expected one packed worker");var packed=drops.getFirst().getItem().copy();drops.getFirst().discard();
                h.getLevel().setBlockAndUpdate(g.getBlockPos(),ArtisanGolemContent.BLOCK.get().defaultBlockState());var placed=(ArtisanGolemEntity)h.getLevel().getBlockEntity(g.getBlockPos());placed.applyComponentsFromItemStack(packed);
                h.assertTrue(placed.workerId().equals(id)&&placed.mobility.cargo().getCount()==16&&placed.mobility.charge()>0&&!placed.mobility.away()&&OmniTool.id(placed.fittedTool()).equals(toolId),"packing lost identity, tools, battery or escrow");
            }).thenIdle(5).thenExecute(()->h.assertTrue(h.getLevel().getEntities(MobileGolemContent.TYPE.get(),m->id.equals(m.worker())).isEmpty(),"old projection survived a revoked trip")).thenSucceed();
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void fourWorkersShareOneStationWithoutDuplicatedLoadsOrIdlePathSearch(GameTestHelper h){
        var s=scene(h);var workers=new java.util.ArrayList<ArtisanGolemEntity>();workers.add(s.worker());
        for(var face:new Direction[]{Direction.NORTH,Direction.EAST,Direction.WEST}){
            var at=s.table().getBlockPos().relative(face);h.getLevel().setBlockAndUpdate(at,ArtisanGolemContent.BLOCK.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,face));
            var g=(ArtisanGolemEntity)h.getLevel().getBlockEntity(at);var battery=new ItemStack(EquipmentContent.CELL.get());DriveBattery.receive(battery,24000);g.mobility.fittings.setStackInSlot(0,battery);
            h.assertTrue(g.mobility.register(s.owner(),s.barrel().getBlockPos(),Direction.WEST),"crew port registration");workers.add(g);
        }
        s.barrel().setItem(0,new ItemStack(Items.COPPER_INGOT,64));for(var g:workers){g.mobility.sample(new ItemStack(Items.COPPER_INGOT));g.mobility.configure(s.owner());}
        final long[] searches={0},nanos={0};
        h.succeedWhen(()->{
            for(var mob:h.getLevel().getEntities(MobileGolemContent.TYPE.get(),m->workers.stream().anyMatch(g->g.workerId().equals(m.worker())))){searches[0]=Math.max(searches[0],mob.pathAttempts());nanos[0]=Math.max(nanos[0],mob.pathNanos());}
            h.assertTrue(s.table().countItem(Items.COPPER_INGOT)==64&&workers.stream().noneMatch(g->g.mobility.away()),"crew deliveries pending");
            h.assertTrue(s.barrel().getItem(0).isEmpty()&&searches[0]<100,"crew duplicated loads or replanned every tick");
            org.slf4j.LoggerFactory.getLogger(MobileGolemGameTests.class).info("MOBILE_CREW workers=4 maxObservedSearches={} maxObservedPathMillis={}",searches[0],nanos[0]/1000000d);
        });
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void aRemoteSpringFillsTheWorkersExistingBasinAndReturns(GameTestHelper h){
        var s=scene(h);var g=s.worker();h.getLevel().setBlockAndUpdate(s.barrel().getBlockPos(),StartContent.SPRING.get().defaultBlockState());
        g.mobility.nextMode();g.mobility.nextMode();g.mobility.configure(s.owner());
        h.succeedWhen(()->h.assertTrue(g.tank.getFluidAmount()>=1000&&!g.mobility.away(),"remote fluid trip pending · "+g.mobility.status()));
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=100)
    public static void aFullBasinDoesNotSendTheWorkerOnAnEmptyFluidTrip(GameTestHelper h){
        var s=scene(h);var g=s.worker();h.getLevel().setBlockAndUpdate(s.barrel().getBlockPos(),StartContent.SPRING.get().defaultBlockState());
        g.tank.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,g.tank.getCapacity()),net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        g.mobility.nextMode();g.mobility.nextMode();g.mobility.configure(s.owner());
        h.runAfterDelay(80,()->{h.assertTrue(!g.mobility.away()&&g.mobility.charge()==24000,"full basin wasted a trip or spring charge");h.succeed();});
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=100)
    public static void protectedRemoteStockDoesNotCauseRepeatedEmptyFetches(GameTestHelper h){
        var s=scene(h);var g=s.worker();var at=s.barrel().getBlockPos();
        h.getLevel().setBlockAndUpdate(at,ProjectTableContent.BLOCK.get().defaultBlockState());var source=(ProjectTableEntity)h.getLevel().getBlockEntity(at);
        source.depositDrawer(-1,new ItemStack(Items.IRON_INGOT,16),false);source.setReserveStacks(new ItemStack(Items.IRON_INGOT),1);
        g.mobility.sample(new ItemStack(Items.IRON_INGOT));g.mobility.configure(s.owner());
        h.runAfterDelay(80,()->{h.assertTrue(!g.mobility.away()&&g.mobility.charge()==24000&&source.countItem(Items.IRON_INGOT)==16,"protected supply caused an empty trip or was taken");h.succeed();});
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=100)
    public static void chargingStatusClearsWhenTheRequestedSupplyDisappears(GameTestHelper h){
        var s=scene(h);var g=s.worker();s.barrel().setItem(0,new ItemStack(Items.IRON_INGOT,16));g.mobility.sample(new ItemStack(Items.IRON_INGOT));
        DriveBattery.spend(g.mobility.fittings.getStackInSlot(0),23999);g.mobility.configure(s.owner());
        h.runAfterDelay(5,()->{
            h.assertTrue(g.mobility.status().startsWith("Charging"),"missing initial charge status");s.barrel().clearContent();DriveBattery.receive(g.mobility.fittings.getStackInSlot(0),24000);
        });
        h.runAfterDelay(80,()->{h.assertTrue(!g.mobility.away()&&g.mobility.status().startsWith("Waiting"),"stale charging status hides missing supplies");h.succeed();});
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=100)
    public static void sealedEngineChargesWithoutAShaftAndCanBeRemovedWithItsComponents(GameTestHelper h){
        var s=scene(h);var g=s.worker();DriveBattery.spend(g.mobility.fittings.getStackInSlot(0),24000);
        var engine=new ItemStack(WaterMillContent.ADVANCED_COMPACT.get());engine.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Pip's engine"));
        g.mobility.fittings.setStackInSlot(1,engine);
        h.runAfterDelay(20,()->{
            h.assertTrue(g.getSpeed()==0&&g.mobility.charge()>0,"sealed engine failed to wind the carried spring");
            var removed=g.mobility.fittings.extractItem(1,1,false);h.assertTrue(ItemStack.matches(removed,engine),"engine removal lost components");
            int before=g.mobility.charge();
            h.runAfterDelay(10,()->{h.assertTrue(g.mobility.charge()==before,"removed engine kept generating work");h.succeed();});
        });
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=100)
    public static void aPoweredRefineryAtTheRearDrivesBothVerticalDockPorts(GameTestHelper h){
        var s=scene(h);var at=s.table().getBlockPos();
        h.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var refinery=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(at);refinery.cobbleEnabled=refinery.deepslateEnabled=refinery.refiningEnabled=false;
        RollCrusherGameTests.motor(h.getLevel(),at.west(),Direction.EAST,64);
        var g=s.worker();for(var output:List.of(g.getBlockPos().above(),g.getBlockPos().below()))h.getLevel().setBlockAndUpdate(output,com.simibubi.create.AllBlocks.SHAFT.getDefaultState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS,Direction.Axis.Y));
        h.runAfterDelay(30,()->{
            h.assertTrue(g.rearWorkstation()&&g.getSpeed()==64,"refinery rear coupling not driving the dock");
            for(var output:List.of(g.getBlockPos().above(),g.getBlockPos().below()))h.assertTrue(((com.simibubi.create.content.kinetics.base.KineticBlockEntity)h.getLevel().getBlockEntity(output)).getSpeed()==64,"vertical port lost rear drive");h.succeed();
        });
    }
    @GameTest(batch="mobile",template="test_room",timeoutTicks=700)
    public static void aMobileGardenerCollectsThePotsChosenPlantWithoutChangingIt(GameTestHelper h){
        var s=scene(h);var at=s.worker().getBlockPos();h.getLevel().setBlockAndUpdate(at,GardenContent.GARDENER.get().defaultBlockState().setValue(AbstractMechanicalGolemBlock.FACING,Direction.SOUTH));
        var g=(GardenerGolemEntity)h.getLevel().getBlockEntity(at);var cell=new ItemStack(EquipmentContent.CELL.get());DriveBattery.receive(cell,24000);g.mobility.fittings.setStackInSlot(0,cell);
        var pot=GolemReachGameTests.cropPot(h,s.barrel().getBlockPos());GardenGameTests.sow(pot,new ItemStack(Items.WHEAT_SEEDS));for(int i=0;i<4;i++)pot.boneMeal();
        h.assertTrue(g.mobility.register(s.owner(),pot.getBlockPos(),Direction.WEST),"pot registration");g.mobility.nextMode();g.mobility.nextMode();g.mobility.configure(s.owner());
        h.succeedWhen(()->{
            h.assertTrue(s.table().countItem(Items.WHEAT)>0&&!g.mobility.away(),"remote pot collection pending · "+g.mobility.status());
            h.assertTrue(pot.plant().is(Items.WHEAT_SEEDS)&&pot.assigned(),"worker changed the pot's crop");
            h.assertTrue(VillageSchematics.completed(g, "garden") >= s.table().countItem(Items.WHEAT),
                "the village recorded no retained output from the remote harvest");
        });
    }
    @GameTest(batch="mobile",template="test_room")
    public static void linkModeUsesNativeInteractionAndRespectsTheRegistrantsBuildRights(GameTestHelper h){
        var s=scene(h);var p=s.owner();var g=s.worker();var tool=OmniToolGameTests.fresh();
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,tool);
        java.util.function.BiConsumer<net.minecraft.world.phys.Vec3,Boolean> aimAndLink=(target,shift)->{
            p.setPos(target.x+.5,target.y-1.2,target.z+2.2);
            var d=target.subtract(p.getEyePosition());
            double horiz=Math.hypot(d.x,d.z);
            p.setYRot((float)(Math.toDegrees(Math.atan2(-d.x,d.z))));
            p.setXRot((float)(Math.toDegrees(-Math.atan2(d.y,horiz))));
            p.yHeadRot=p.getYRot();p.yRotO=p.getYRot();p.xRotO=p.getXRot();
            OmniActionPayload.golemLink(OmniTool.id(p.getMainHandItem()),shift).apply(p);
        };
        // Keybind links the looked-at golem dock without rotating it; Shift + keybind opens its mobility menu.
        aimAndLink.accept(net.minecraft.world.phys.Vec3.atCenterOf(g.getBlockPos()),false);
        h.assertTrue(GolemLink.hasLink(tool)&&g.facing()==Direction.SOUTH,"keybind failed to link golem dock or rotated it");
        // Looking at the registered barrel's west face toggles port registration without opening the barrel.
        var barrelWest=net.minecraft.world.phys.Vec3.atCenterOf(s.barrel().getBlockPos()).add(-.5,0,0);
        p.setPos(barrelWest.x-1.8,barrelWest.y-1.2,barrelWest.z);
        var d=barrelWest.subtract(p.getEyePosition());
        p.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        p.setXRot((float)Math.toDegrees(-Math.atan2(d.y,Math.hypot(d.x,d.z))));
        p.yHeadRot=p.getYRot();
        OmniActionPayload.golemLink(OmniTool.id(tool),false).apply(p);
        h.assertTrue(g.mobility.ports().isEmpty(),"Golem Link keybind toggle did not remove source");
        OmniActionPayload.golemLink(OmniTool.id(tool),false).apply(p);
        h.assertTrue(g.mobility.ports().size()==1&&g.facing()==Direction.SOUTH,"Golem Link keybind failed to re-register source");
        // Also verify detecting a walking MobileGolem entity directly via raycast onto a fresh Omni-Tool.
        var secondTool=OmniToolGameTests.fresh();p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,secondTool);
        var walker=MobileGolemContent.TYPE.get().create(h.getLevel());
        h.assertTrue(walker!=null,"could not spawn MobileGolem fixture");
        walker.bind(g,java.util.UUID.randomUUID());
        var walkerPos=h.absolutePos(new BlockPos(3,3,5));
        walker.setPos(walkerPos.getX()+.5,walkerPos.getY(),walkerPos.getZ()+.5);
        h.getLevel().addFreshEntity(walker);
        aimAndLink.accept(walker.getBoundingBox().getCenter(),false);
        h.assertTrue(GolemLink.hasLink(secondTool)&&GolemLink.summary(secondTool).contains(g.getBlockPos().toShortString()),
            "Golem Link keybind did not detect the walking MobileGolem entity");
        walker.discard();
        p.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        h.assertTrue(!g.mobility.register(p,s.barrel().getBlockPos(),Direction.EAST)&&g.mobility.ports().size()==1,"registration bypassed build rights");
        h.succeed();
    }
}
