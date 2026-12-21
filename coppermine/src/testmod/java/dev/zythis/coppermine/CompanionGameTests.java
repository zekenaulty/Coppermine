package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CompanionGameTests {
    @GameTest(template="test_room",timeoutTicks=30)
    public static void aLostBodyReclaimsTheSameCompanionOnce(GameTestHelper h){
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,3));
        var owner=IntegratedKilnGameTests.actor(h,at);
        var stranger=IntegratedKilnGameTests.actor(h,at);
        var golem=CompanionContent.TYPE.get().create(level);
        golem.moveTo(at,0,0);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        golem.setCustomName(net.minecraft.network.chat.Component.literal("Riveter"));
        var kit=golem.workshop();
        h.assertTrue(kit.fit(new ItemStack(ProjectTableContent.ITEM.get()),false)==1,"fixture could not fit a workshop");
        kit.table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,7),false);
        kit.cargo.setStackInSlot(0,new ItemStack(Items.BREAD,4));
        h.assertTrue(level.addFreshEntity(golem),"fixture could not deploy companion");
        CompanionRecovery.deployed(level,golem);

        owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CompanionContent.ROTOR.get()));
        golem.mobInteract(owner,InteractionHand.MAIN_HAND);
        golem.setOnGround(false);golem.setDeltaMovement(0,-.3,0);golem.fallDistance=2.5f;
        golem.catchFall(level);
        h.assertTrue(golem.rotorFlying()&&golem.isNoGravity()&&golem.fallDistance==0,"fitted rotor did not catch the fall");

        golem.setHealth(0);golem.die(level.damageSources().generic());
        var drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,golem.getBoundingBox().inflate(2),
                drop->drop.getItem().is(CompanionContent.COMPANION.get()));
        h.assertTrue(drops.size()==1,"ordinary death should drop the packed companion");
        var body=drops.getFirst();
        var data=CompanionRecovery.of(level.getServer());
        h.assertTrue(!data.hasLoss(owner),"an existing body was marked lost");
        body.setNoPickUpDelay();body.playerTouch(owner);
        var inventory=owner.getInventory();
        int slot=-1;
        for(int index=0;index<inventory.getContainerSize();index++){
            if(inventory.getItem(index).is(CompanionContent.COMPANION.get())){slot=index;break;}
        }
        h.assertTrue(slot>=0,"normal pickup did not return the companion");
        var packed=inventory.removeItem(slot,1);
        h.assertTrue(CompanionRecovery.mayDeploy(owner,packed)&&!CompanionRecovery.mayDeploy(stranger,packed),"ordinary pickup did not preserve the owner bond");
        var stale=packed.copy();
        var washed=new net.minecraft.world.entity.item.ItemEntity(level,at.getX()+.5,at.getY(),at.getZ()+.5,packed);
        h.assertTrue(level.addFreshEntity(washed),"fixture could not drop the packed body");
        washed.setPos(washed.getX(),level.getMinBuildHeight()-80,washed.getZ());
        washed.tick();
        h.assertTrue(washed.isRemoved()&&data.hasLoss(owner),"a packed body lost below the world did not open recovery");
        var saved=data.save(new net.minecraft.nbt.CompoundTag(),level.registryAccess());
        h.assertTrue(CompanionRecovery.load(saved,level.registryAccess()).hasLoss(owner),"pending recovery did not survive loading the ledger");
        int destination=inventory.getFreeSlot();
        h.assertTrue(CompanionRecovery.reclaim(stranger,"")==0&&CompanionRecovery.reclaim(owner,"")==1
                &&CompanionRecovery.reclaim(owner,"")==0,"a lost bond was reclaimable without custody or twice");
        var recovered=inventory.getItem(destination);
        h.assertTrue(CompanionRecovery.mayDeploy(owner,recovered)&&!CompanionRecovery.mayDeploy(owner,stale),"recovery left the old body deployable");
        var restored=CompanionContent.TYPE.get().create(level);
        restored.deploy(owner,recovered);
        h.assertTrue(restored.bond().equals(golem.bond())&&restored.rotorFitted()&&restored.getName().getString().equals("Riveter")
                &&restored.workshop().table().countItem(Items.IRON_INGOT)==7
                &&restored.workshop().cargo.getStackInSlot(0).getCount()==4,"snapshot lost the identity, rotor, workshop or cargo");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void refineryPickupPreservesTheBondAndFireStillOpensRecovery(GameTestHelper h){
        var level=h.getLevel();
        var refinery=MetallurgyToolingGameTests.quietPlant(h,64);
        var at=refinery.getBlockPos();
        var owner=IntegratedKilnGameTests.actor(h,at);
        var golem=CompanionContent.TYPE.get().create(level);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        var packed=CompanionRecovery.pack(level,golem);
        var drop=new ItemEntity(level,at.getX()+.5,at.getY()+1.05,at.getZ()+.5,packed);
        drop.setPickUpDelay(40);
        h.assertTrue(level.addFreshEntity(drop),"fixture could not drop a packed companion");
        var recovery=CompanionRecovery.of(level.getServer());

        h.startSequence().thenWaitUntil(()->{
            h.assertTrue(drop.isRemoved()&&refinery.caughtDrops()>=1,"the refinery has not caught the companion");
        }).thenExecute(()->{
            var stored=refinery.table().withdrawDrawer(ProjectTableEntity.GRID,1,false);
            h.assertTrue(stored.is(CompanionContent.COMPANION.get())&&CompanionRecovery.mayDeploy(owner,stored)
                    &&!recovery.hasLoss(owner),"the stored companion lost its active bond or opened a reclaim");
            var burning=new ItemEntity(level,at.getX()+.5,at.getY()+2,at.getZ()+.5,stored);
            h.assertTrue(level.addFreshEntity(burning),"fixture could not drop the companion again");
            burning.hurt(level.damageSources().inFire(),6);
            h.assertTrue(burning.isRemoved()&&recovery.hasLoss(owner),"fire did not open companion recovery");

            int slot=owner.getInventory().getFreeSlot();
            h.assertTrue(CompanionRecovery.reclaim(owner,"")==1,"could not reclaim the burned body");
            var expiring=new ItemEntity(level,at.getX()+.5,at.getY()+2,at.getZ()+.5,owner.getInventory().removeItem(slot,1));
            h.assertTrue(level.addFreshEntity(expiring),"fixture could not drop the reclaimed companion");
            expiring.lifespan=0;
            expiring.tick();
            h.assertTrue(expiring.isRemoved()&&recovery.hasLoss(owner),"expiry did not open companion recovery");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=340)
    public static void nomadWorkshopRunsAndPacksThePaidGear(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(3,2,3));
        var owner=IntegratedKilnGameTests.actor(h,pos);
        var golem=CompanionContent.TYPE.get().create(level);
        golem.moveTo(pos,0,0);
        golem.deploy(owner,new ItemStack(CompanionContent.COMPANION.get()));
        var kit=golem.workshop();
        var tool=new ItemStack(ToolmakingContent.OMNI_TOOL.get());
        tool.setDamageValue(50);
        h.assertTrue(kit.fit(tool,false)==1&&kit.mend(new ItemStack(com.simibubi.create.AllItems.COPPER_NUGGET.get())),
                "fitted Omni-Tool did not mend with its core nugget");
        h.assertTrue(kit.fit(new ItemStack(CompanionContent.CARGO_RACK.get()),false)==1&&kit.cargoSlots()==18,"cargo rack did not open its row");
        kit.cargo.setStackInSlot(10,new ItemStack(Items.BREAD,4));
        h.assertTrue(kit.fit(new ItemStack(ProjectTableContent.ITEM.get()),false)==1,"could not fit project table");
        kit.table().setItem(0,new ItemStack(Items.OAK_PLANKS));
        kit.table().setPinned(true);
        kit.table().depositDrawer(-1,new ItemStack(Items.IRON_INGOT,7),false);
        h.assertTrue(kit.fit(new ItemStack(ProjectTableContent.BARREL_DRAWER.get()),false)==1,"could not fit portable drawer upgrade");
        h.assertTrue(kit.fit(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),false)==1,"could not upgrade the mobile table");
        h.assertTrue(kit.table().drawerSlots()==54&&kit.table().getItem(0).is(Items.OAK_PLANKS)&&kit.table().isPinned(),
                "lost the grid, pin or drawer during conversion");
        var plant=kit.refinery();
        plant.water.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER,1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        plant.lava.fill(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.LAVA,1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        var cell=new ItemStack(EquipmentContent.CELL_MATRIX.get());
        DriveBattery.set(cell,DriveBattery.capacity(cell));
        h.assertTrue(kit.fit(cell,false)==1,"could not fit charged Spring Cell");
        plant.cobbleEnabled=false;
        plant.deepslateEnabled=false;
        plant.refiningEnabled=false;
        plant.trayIn.setStackInSlot(0,new ItemStack(Items.KELP));
        kit.toggleRefinery();
        // Exercise the same portable processing called by the entity while the owner is present.
        h.startSequence().thenExecuteFor(320,()->kit.tick(level)).thenExecute(()->{
            h.assertTrue(plant.trayOut.getStackInSlot(0).is(Items.DRIED_KELP),"portable refinery did not smelt kelp into its tray");
            h.assertTrue(DriveBattery.charge(kit.battery())<DriveBattery.capacity(cell),"portable production did not pay drive work");
            var saved=kit.save();
            var restored=CompanionContent.TYPE.get().create(level).workshop();
            restored.load(saved);
            h.assertTrue(restored.table().isPinned()&&restored.table().drawerSlots()==54
                    &&restored.table().countAvailableIngredient(net.minecraft.world.item.crafting.Ingredient.of(Items.IRON_INGOT))==7,
                    "portable crafting grid, drawer or stock did not survive saving");
            h.assertTrue(restored.cargoSlots()==18&&restored.cargo.getStackInSlot(10).getCount()==4
                    &&restored.tool().getDamageValue()==kit.tool().getDamageValue()&&restored.running()
                    &&restored.refinery().trayOut.getStackInSlot(0).is(Items.DRIED_KELP),"portable gear or refinery job did not survive saving");
        }).thenSucceed();
    }

    private static void use(ServerPlayer player, BlockPos pos, ItemStack item) {
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        player.gameMode.useItemOn(player, player.serverLevel(), item, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false));
    }

    @GameTest(template = "test_room")
    public static void radioUsesTheInstalledReceiverAndSurvivesAnInPlaceRefineryUpgrade(GameTestHelper h) {
        var level = h.getLevel();
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(3, 3, 3));
        var pos = table.getBlockPos();
        var operator = IntegratedKilnGameTests.actor(h, pos.south());
        operator.setShiftKeyDown(true);
        var fitting = new ItemStack(CompanionContent.RECEIVER.get());
        use(operator, pos, fitting);
        h.assertTrue(fitting.isEmpty() && table.hasModule(StationModule.SURVEY_RECEIVER), "installed receiver was not paid for");

        var radio = new ItemStack(CompanionContent.RADIO.get());
        use(operator, pos, radio);
        h.assertTrue(GolemRadio.receiver(operator, radio) == table, "native use did not pair the radio");
        var pending = new WorkshopSurvey();
        long now = WorkshopSurvey.now(level);
        var waypoint = WorkshopSurvey.landmark(level, pos.east(), WorkshopSurvey.Kind.WAYPOINT, "Copper crossing");
        var trail = WorkshopSurvey.landmark(level, pos.west(), WorkshopSurvey.Kind.TRAIL, "Trail point");
        pending.put(waypoint, WorkshopSurvey.GOLEM_LIMIT, now);
        pending.put(trail, WorkshopSurvey.GOLEM_LIMIT, now);
        var elsewhere = new BlockPos(-18_000_001, pos.getY(), 18_000_001);
        var unreachable = radio.copy();
        CustomData.update(DataComponents.CUSTOM_DATA, unreachable, tag -> tag.putLong("Pos", elsewhere.asLong()));
        h.assertTrue(!level.hasChunkAt(elsewhere) && !GolemRadio.transmit(operator, unreachable, pending)
                && !level.hasChunkAt(elsewhere) && pending.entries(now).size() == 2,
                "the radio loaded a remote chunk or removed unacknowledged readings");
        var visitor = IntegratedKilnGameTests.actor(h, pos.north());
        h.assertTrue(GolemRadio.receiver(visitor, radio) == null, "a different player used the paired radio");

        // The receiver must match the installed UUID, including when another table occupies its position.
        var receiverData = table.saveCustomOnly(level.registryAccess());
        table.survey.clear();
        h.assertTrue(!GolemRadio.transmit(operator, radio, pending) && pending.entries(now).size() == 2,
                "a different receiver accepted the pending survey");
        table.loadCustomOnly(receiverData, level.registryAccess());
        h.assertTrue(GolemRadio.transmit(operator, radio, pending) && pending.entries(now).isEmpty(), "pending readings were not acknowledged");

        use(operator, pos, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
        var refinery = ProjectTableEntity.at(level, pos);
        h.assertTrue(level.getBlockEntity(pos) instanceof AdvancedRefineryEntity && GolemRadio.receiver(operator, radio) == refinery,
                "in-place upgrade lost the receiver's identity");
        h.assertTrue(refinery.survey.entries(now).containsAll(java.util.List.of(waypoint, trail)), "refinery lost valid sightings");
        var blank = new ItemStack(Items.BOOK);
        use(operator, pos, blank);
        boolean report = operator.getInventory().items.stream().filter(item -> item.is(Items.WRITTEN_BOOK))
                .map(item -> item.get(DataComponents.WRITTEN_BOOK_CONTENT)).anyMatch(book -> book != null
                        && book.pages().stream().anyMatch(page -> page.raw().getString().contains("Copper crossing")));
        h.assertTrue(blank.isEmpty() && report, "paid report did not contain the waypoint");
        h.assertTrue(refinery.survey.entries(now).size() == 2, "printing depleted the live cache");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void revisitsRefreshOneReadingWithoutLettingAnOldRetryExtendItsLife(GameTestHelper h) {
        long seen = 100;
        long revisit = seen + 1000;
        var address = new WorkshopSurvey.Address(h.getLevel().dimension().location(), h.absolutePos(BlockPos.ZERO),
                WorkshopSurvey.Kind.BLOCK);
        var ore = net.minecraft.resources.ResourceLocation.withDefaultNamespace("copper_ore");
        var original = new WorkshopSurvey.Observation(address, ore, seen, "");
        var refreshed = new WorkshopSurvey.Observation(address, ore, revisit, "");
        var cache = new WorkshopSurvey();
        cache.put(original, WorkshopSurvey.STATION_LIMIT, seen);
        cache.put(refreshed, WorkshopSurvey.STATION_LIMIT, revisit);
        h.assertTrue(!cache.put(original, WorkshopSurvey.STATION_LIMIT, revisit), "older packet replaced a newer sighting");
        var restored = new WorkshopSurvey();
        restored.load(cache.save(), WorkshopSurvey.STATION_LIMIT);
        h.assertTrue(restored.entries(seen + WorkshopSurvey.LIFETIME).equals(java.util.List.of(refreshed)),
                "a revisit did not refresh the original address after serialization");
        h.assertTrue(restored.entries(revisit + WorkshopSurvey.LIFETIME).isEmpty(), "the refreshed reading did not expire");
        h.assertTrue(!Blocks.STONE.defaultBlockState().is(net.minecraft.tags.TagKey.create(
                net.minecraft.core.registries.Registries.BLOCK, Copperline.id("companion_survey"))), "ordinary stone counts as survey material");
        h.succeed();
    }
}
