package dev.mycraft.copperline;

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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class CompanionGameTests {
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
