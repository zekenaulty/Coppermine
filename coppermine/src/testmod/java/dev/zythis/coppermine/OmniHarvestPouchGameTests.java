package dev.zythis.coppermine;

import dev.ftb.mods.ftbultimine.FTBUltimine;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real right-click harvests conserve their produce and teach the player and the function being used. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class OmniHarvestPouchGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    private static ServerPlayer actor(GameTestHelper h, BlockPos at, boolean tilling) {
        var p = RollCrusherGameTests.actor(h.getLevel());
        var wire = p.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server, wire, p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) { }
        };
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        p.setPos(at.getX() + .5, at.getY() + 1.05, at.getZ() + .5);
        p.setXRot(90); p.setYRot(0);
        var tool = OmniToolGameTests.fresh();
        p.setItemInHand(MAIN, tilling ? OmniTool.add(tool, OmniTool.Function.TILLING) : tool);
        return p;
    }

    private static ItemStack wear(ServerPlayer p) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var data = BeltContent.read(belt);
        // An empty allow-list rejects magnetic pickup. Deliberate harvest collection must still work.
        data.putInt("FilterMode", 1); data.putBoolean("Pickup", false);
        BeltContent.write(belt, data);
        p.setItemSlot(EquipmentSlot.CHEST, belt);
        return belt;
    }

    private static CountedTableDrawer stock(ServerPlayer p, ItemStack belt) {
        return BeltContent.storage(BeltContent.read(belt), p.registryAccess());
    }

    private static long count(ServerPlayer p, ItemStack belt, Item item) {
        return belt.isEmpty() ? 0 : stock(p, belt).typeCount(item);
    }

    private static int fillGroup(ServerPlayer p, ItemStack belt, Item item, int spaceLeft) {
        var data = BeltContent.read(belt); var drawer = stock(p, belt);
        int capacity = drawer.capacity(new ItemStack(item)), remaining = capacity - spaceLeft;
        while (remaining > 0) {
            int amount = Math.min(item.getDefaultMaxStackSize(), remaining);
            if (!BeltContent.insert(drawer, new ItemStack(item, amount)).isEmpty())
                throw new IllegalStateException("Could not fill harvest fixture storage group");
            remaining -= amount;
        }
        BeltContent.saveStorage(belt, data, drawer, p.registryAccess());
        return capacity;
    }

    private static void quietFinds(ServerPlayer p) {
        Copperline.child(Copperline.data(p), "Harvest").putLong("LastStroke", p.server.overworld().getGameTime());
    }

    private static void forceFind(ServerPlayer p) {
        var data = Copperline.child(Copperline.data(p), "Harvest");
        data.putInt("Dry", 20); data.remove("LastStroke");
    }

    private static InteractionResult use(ServerPlayer p, BlockPos at) {
        return p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), MAIN,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static ItemStack shears(ServerPlayer p) {
        var tool = OmniTool.add(OmniToolGameTests.fresh(), OmniTool.Function.SHEARING);
        p.setItemInHand(MAIN, tool);
        return tool;
    }

    private static void noLooseDrops(GameTestHelper h, BlockPos at) {
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)).isEmpty(),
                "harvest left items on the ground despite available belt space");
    }

    @GameTest(template = "test_room")
    public static void ultimineWheatPocketsProduceSeedsAndFindWithoutCollectingOldDrops(GameTestHelper h) {
        var level = h.getLevel(); var first = h.absolutePos(new BlockPos(2, 15, 3));
        var p = actor(h, first, true); var belt = wear(p);
        for (int i = 0; i < 4; i++) {
            level.setBlockAndUpdate(first.east(i).below(), Blocks.FARMLAND.defaultBlockState());
            level.setBlockAndUpdate(first.east(i), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        }
        var oldSeeds = new ItemEntity(level, first.getX() + .5, first.getY() + .5, first.getZ() + .5,
                new ItemStack(Items.WHEAT_SEEDS, 13));
        level.addFreshEntity(oldSeeds);
        forceFind(p);
        var ultimine = FTBUltimine.getInstance();
        ultimine.setKeyPressed(p, true);
        try { use(p, first); }
        finally { ultimine.setKeyPressed(p, false); }
        for (int i = 0; i < 4; i++) h.assertTrue(level.getBlockState(first.east(i)).getValue(CropBlock.AGE) == 0,
                "Ultimine left a ripe wheat crop at index " + i);
        h.assertTrue(count(p, belt, Items.WHEAT) == 5 && count(p, belt, Items.WHEAT_SEEDS) >= 2,
                "four base wheat plus the find, or harvested seeds, missed the pouch");
        h.assertTrue(p.getInventory().countItem(Items.WHEAT) == 0 && p.getInventory().countItem(Items.WHEAT_SEEDS) == 0,
                "crop produce or seeds went to the backpack before the belt");
        h.assertTrue(HarvestSkill.marks(p) == 10 && OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.TILLING) == 8
                && p.totalExperience >= HarvestSkill.findXp(1), "expected eight tilling XP and eight harvest marks plus two belt marks");
        var loose = level.getEntitiesOfClass(ItemEntity.class, new AABB(first).expandTowards(3, 0, 0).inflate(2));
        h.assertTrue(loose.size() == 1 && loose.getFirst() == oldSeeds && oldSeeds.getItem().getCount() == 13,
                "harvest captured an old ground stack or left new crop drops behind");
        h.assertTrue(!BeltContent.read(belt).hasUUID("Tool") && BeltContent.tier(BeltContent.read(belt)) == 0,
                "harvesting unexpectedly installed or linked belt equipment");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void plainOmniCollectsNativeBerriesAndUnripeRepeatPaysNothing(GameTestHelper h) {
        var level = h.getLevel(); var at = h.absolutePos(new BlockPos(3, 15, 3));
        var p = actor(h, at, false); var belt = wear(p); quietFinds(p);
        level.setBlockAndUpdate(at.below(), Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(at, Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3));
        use(p, at);
        long berries = count(p, belt, Items.SWEET_BERRIES);
        h.assertTrue(berries >= 2 && berries <= 3 && HarvestSkill.marks(p) == 1
                && level.getBlockState(at).getValue(SweetBerryBushBlock.AGE) == 1,
                "plain Omni did not collect the native berry harvest and its one mark");
        h.assertTrue(p.getInventory().countItem(Items.SWEET_BERRIES) == 0, "berries bypassed the pouch");
        use(p, at);
        h.assertTrue(count(p, belt, Items.SWEET_BERRIES) == berries && HarvestSkill.marks(p) == 1
                && OmniTool.experience(p.getMainHandItem()).xp().isEmpty(), "unripe berries or an absent function earned credit");
        noLooseDrops(h, at); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nativeGlowBerriesReachPouchAndTeachTheInstalledHarvestFunctionOnce(GameTestHelper h) {
        var level = h.getLevel(); var at = h.absolutePos(new BlockPos(3, 15, 3));
        var p = actor(h, at, true); var belt = wear(p); quietFinds(p);
        level.setBlockAndUpdate(at.above(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(at, Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.BERRIES, true));
        use(p, at); use(p, at);
        h.assertTrue(!CaveVines.hasGlowBerries(level.getBlockState(at)) && count(p, belt, Items.GLOW_BERRIES) == 1
                && p.getInventory().countItem(Items.GLOW_BERRIES) == 0 && HarvestSkill.marks(p) == 1
                && OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.TILLING) == 1,
                "glow-berry harvest lost a drop or paid a second time on the empty vine");
        noLooseDrops(h, at); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void ripeCropPotPocketsItsHarvestAndSeedsKeepsItsPlantAndCreditsOnce(GameTestHelper h) {
        var pot = GardenGameTests.pot(h, new BlockPos(3, 15, 3), false); var at = pot.getBlockPos();
        h.assertTrue(GardenGameTests.sow(pot, new ItemStack(Items.WHEAT_SEEDS)), "could not plant the wheat pot");
        for (int i = 0; i < 4; i++) pot.boneMeal();
        var p = actor(h, at, true); var belt = wear(p); forceFind(p);
        use(p, at);
        h.assertTrue(count(p, belt, Items.WHEAT) == 2 && count(p, belt, Items.WHEAT_SEEDS) >= 2
                && p.getInventory().countItem(Items.WHEAT) == 0 && p.getInventory().countItem(Items.WHEAT_SEEDS) == 0,
                "crop pot base harvest, seeds or find did not go to the pouch");
        h.assertTrue(pot.planted() && pot.plant().is(Items.WHEAT_SEEDS) && !pot.ready() && !pot.hasOutputs()
                && pot.growth() == 0, "crop pot lost its planted seed or did not reset after harvest");
        h.assertTrue(HarvestSkill.marks(p) == 2 && OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.TILLING) == 2
                && p.totalExperience >= HarvestSkill.findXp(1), "crop-pot harvest lost or duplicated skill credit");
        var before = belt.copy(); int xp = p.totalExperience;
        use(p, at);
        h.assertTrue(ItemStack.matches(before, belt) && HarvestSkill.marks(p) == 2 && p.totalExperience == xp
                && OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.TILLING) == 2,
                "opening an empty growing pot manufactured harvest rewards");
        p.closeContainer(); noLooseDrops(h, at); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void collectedPotTrayCreditsOneHarvestAndRoutesEveryTreeByproduct(GameTestHelper h) {
        var pot = GardenGameTests.pot(h, new BlockPos(3, 15, 3), true); var at = pot.getBlockPos();
        h.assertTrue(GardenGameTests.sow(pot, new ItemStack(Items.OAK_SAPLING)), "could not plant the tree pot");
        // A known stored batch covers all leaf byproducts without depending on their random loot chances.
        pot.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.OAK_LOG, 5));
        pot.inventory().setStackInSlot(GardenPotEntity.OUT + 1, new ItemStack(Items.OAK_SAPLING, 2));
        pot.inventory().setStackInSlot(GardenPotEntity.OUT + 2, new ItemStack(Items.STICK, 3));
        pot.inventory().setStackInSlot(GardenPotEntity.OUT + 3, new ItemStack(Items.APPLE));
        var p = actor(h, at, true); var belt = wear(p); quietFinds(p);
        use(p, at);
        h.assertTrue(count(p, belt, Items.OAK_LOG) == 5 && count(p, belt, Items.OAK_SAPLING) == 2
                && count(p, belt, Items.STICK) == 3 && count(p, belt, Items.APPLE) == 1 && !pot.hasOutputs(),
                "collecting a tree-pot tray lost or misrouted its logs, saplings, sticks or apple");
        h.assertTrue(HarvestSkill.marks(p) == 2 && OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.WOODCUTTING) == 2
                && OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.TILLING) == 0,
                "one tree-pot collection credited per item or taught the wrong function");
        var before = belt.copy(); use(p, at);
        h.assertTrue(ItemStack.matches(before, belt) && HarvestSkill.marks(p) == 2
                && OmniTool.experience(p.getMainHandItem()).get(OmniTool.Function.WOODCUTTING) == 2,
                "empty tray was credited again");
        p.closeContainer(); noLooseDrops(h, at); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void partialBeltCapacityAndNoBeltPreserveEveryHarvestItem(GameTestHelper h) {
        var pot = GardenGameTests.pot(h, new BlockPos(3, 15, 3), false); var at = pot.getBlockPos();
        h.assertTrue(GardenGameTests.sow(pot, new ItemStack(Items.SUGAR_CANE)), "could not plant the cane pot");
        for (boolean equipped : new boolean[]{true, false}) {
            var p = actor(h, at, true); var belt = equipped ? wear(p) : ItemStack.EMPTY; quietFinds(p);
            int capacity = equipped ? fillGroup(p, belt, Items.SUGAR_CANE, 1) : 0;
            pot.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.SUGAR_CANE, 2));
            use(p, at);
            h.assertTrue(count(p, belt, Items.SUGAR_CANE) == capacity && p.getInventory().countItem(Items.SUGAR_CANE) == (equipped ? 1 : 2)
                    && !pot.hasOutputs() && HarvestSkill.marks(p) == 1,
                    "partial/full pouch or missing belt lost harvest overflow or altered harvest credit");
            noLooseDrops(h, at);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void fullBeltAndBackpackLeaveExactlyTheHarvestedOverflow(GameTestHelper h) {
        var level = h.getLevel(); var at = h.absolutePos(new BlockPos(3, 15, 3));
        var p = actor(h, at, true); var belt = wear(p); quietFinds(p);
        int capacity = fillGroup(p, belt, Items.GLOW_BERRIES, 0);
        for (int i = 1; i < p.getInventory().items.size(); i++)
            p.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
        level.setBlockAndUpdate(at.above(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(at, Blocks.CAVE_VINES.defaultBlockState().setValue(BlockStateProperties.BERRIES, true));
        use(p, at); use(p, at);
        var loose = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3));
        int overflow = loose.stream().filter(entity -> entity.getItem().is(Items.GLOW_BERRIES))
                .mapToInt(entity -> entity.getItem().getCount()).sum();
        h.assertTrue(count(p, belt, Items.GLOW_BERRIES) == capacity && p.getInventory().countItem(Items.GLOW_BERRIES) == 0
                && overflow == 1 && HarvestSkill.marks(p) == 1 && !CaveVines.hasGlowBerries(level.getBlockState(at)),
                "full pouch/backpack deleted, recaptured or duplicated the one harvested berry");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void finalUsableShearingStrokeStillCollectsHoneycombAndCreditsTheHarvest(GameTestHelper h) {
        var level = h.getLevel(); var at = h.absolutePos(new BlockPos(3, 15, 3));
        var p = actor(h, at, false); var belt = wear(p); var tool = shears(p); quietFinds(p);
        tool.setDamageValue(tool.getMaxDamage() - 2);
        level.setBlockAndUpdate(at, Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5));
        use(p, at);
        h.assertTrue(level.getBlockState(at).getValue(BeehiveBlock.HONEY_LEVEL) == 0 && OmniTool.broken(tool)
                && count(p, belt, Items.HONEYCOMB) == 3 && p.getInventory().countItem(Items.HONEYCOMB) == 0
                && HarvestSkill.marks(p) == 1 && OmniTool.experience(tool).get(OmniTool.Function.SHEARING) == 1,
                "last usable stroke lost its honeycomb or harvest credit when the tool became worn out");
        use(p, at);
        h.assertTrue(count(p, belt, Items.HONEYCOMB) == 3 && HarvestSkill.marks(p) == 1
                && OmniTool.experience(tool).get(OmniTool.Function.SHEARING) == 1,
                "empty hive paid for an additional shearing harvest");
        noLooseDrops(h, at); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void offhandHiveHarvestUsesOnlyTheToolInTheInteractingHand(GameTestHelper h) {
        var level = h.getLevel(); var at = h.absolutePos(new BlockPos(3, 15, 3));
        var off = InteractionHand.OFF_HAND;
        for (boolean omniInOffhand : new boolean[]{true, false}) {
            var p = actor(h, at, false); var belt = wear(p); var tool = shears(p); quietFinds(p);
            var ordinary = new ItemStack(Items.SHEARS);
            p.setItemInHand(MAIN, omniInOffhand ? new ItemStack(Items.STICK) : tool);
            p.setItemInHand(off, omniInOffhand ? tool : ordinary);
            level.setBlockAndUpdate(at, Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL, 5));
            var result = p.gameMode.useItemOn(p, level, p.getOffhandItem(), off,
                    new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
            h.assertTrue(result.consumesAction() && level.getBlockState(at).getValue(BeehiveBlock.HONEY_LEVEL) == 0,
                    "native offhand hive shearing did not execute");
            int loose = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)).stream()
                    .filter(entity -> entity.getItem().is(Items.HONEYCOMB)).mapToInt(entity -> entity.getItem().getCount()).sum();
            h.assertTrue(count(p, belt, Items.HONEYCOMB) == (omniInOffhand ? 3 : 0)
                    && loose == (omniInOffhand ? 0 : 3) && p.getInventory().countItem(Items.HONEYCOMB) == 0
                    && HarvestSkill.marks(p) == (omniInOffhand ? 1 : 0)
                    && OmniTool.experience(tool).get(OmniTool.Function.SHEARING) == (omniInOffhand ? 1 : 0)
                    && tool.getDamageValue() == (omniInOffhand ? 1 : 0)
                    && (omniInOffhand || ordinary.getDamageValue() == 1),
                    omniInOffhand ? "offhand Omni lost its harvest collection or credit"
                            : "ordinary offhand shears borrowed the held Omni's collection or skill credit");
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void topClickedPumpkinPocketsSideEjectedSeedsAndCreditsOnce(GameTestHelper h) {
        var level = h.getLevel(); var at = h.absolutePos(new BlockPos(3, 15, 3));
        var p = actor(h, at, false); var belt = wear(p); var tool = shears(p); quietFinds(p);
        tool.set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.SHEAR); // Smart leaves pumpkins whole (#400)
        level.setBlockAndUpdate(at, Blocks.PUMPKIN.defaultBlockState());
        use(p, at); use(p, at);
        h.assertTrue(level.getBlockState(at).is(Blocks.CARVED_PUMPKIN) && count(p, belt, Items.PUMPKIN_SEEDS) == 4
                && p.getInventory().countItem(Items.PUMPKIN_SEEDS) == 0 && HarvestSkill.marks(p) == 1
                && OmniTool.experience(tool).get(OmniTool.Function.SHEARING) == 1,
                "top-click carving missed its horizontally ejected seeds or duplicated shearing credit");
        noLooseDrops(h, at); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nativeSheepInteractionPocketsWoolAndKeepsTheExistingToolExperienceOnce(GameTestHelper h) {
        var level = h.getLevel(); var at = h.absolutePos(new BlockPos(3, 15, 3));
        var p = actor(h, at, false); var belt = wear(p); var tool = shears(p); quietFinds(p);
        var sheep = EntityType.SHEEP.create(level);
        h.assertTrue(sheep != null, "could not create the sheep fixture");
        sheep.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        sheep.setNoAi(true); sheep.setColor(DyeColor.WHITE); sheep.setSheared(false);
        level.addFreshEntity(sheep);
        h.assertTrue(p.interactOn(sheep, MAIN).consumesAction(), "native sheep shearing did not execute");
        long wool = count(p, belt, Items.WHITE_WOOL);
        h.assertTrue(sheep.isSheared() && wool >= 1 && wool <= 3 && p.getInventory().countItem(Items.WHITE_WOOL) == 0
                && HarvestSkill.marks(p) == 1 && OmniTool.experience(tool).get(OmniTool.Function.SHEARING) == 2,
                "sheep harvest lost wool, harvest marks or the existing two units of tool experience");
        p.interactOn(sheep, MAIN);
        h.assertTrue(count(p, belt, Items.WHITE_WOOL) == wool && HarvestSkill.marks(p) == 1
                && OmniTool.experience(tool).get(OmniTool.Function.SHEARING) == 2,
                "already-sheared sheep paid another harvest or duplicate tool experience");
        noLooseDrops(h, at); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void deniedRightClickNeitherHarvestsNorLeavesAnActiveCapture(GameTestHelper h) {
        var level = h.getLevel(); var at = h.absolutePos(new BlockPos(3, 15, 3));
        var p = actor(h, at, true); var belt = wear(p);
        level.setBlockAndUpdate(at.below(), Blocks.GRASS_BLOCK.defaultBlockState());
        var ripe = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3);
        level.setBlockAndUpdate(at, ripe);
        Consumer<PlayerInteractEvent.RightClickBlock> deny = event -> {
            if (event.getEntity() == p && event.getPos().equals(at)) {
                event.setCancellationResult(InteractionResult.FAIL); event.setCanceled(true);
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, deny);
        try { h.assertTrue(use(p, at) == InteractionResult.FAIL, "native protection did not deny the harvest"); }
        finally { NeoForge.EVENT_BUS.unregister(deny); }
        h.assertTrue(level.getBlockState(at).equals(ripe) && count(p, belt, Items.SWEET_BERRIES) == 0
                && p.getInventory().countItem(Items.SWEET_BERRIES) == 0 && HarvestSkill.marks(p) == 0
                && OmniTool.experience(p.getMainHandItem()).xp().isEmpty()
                && HarvestSkill.activeRightClickHarvester() == null, "denied action granted drops/XP or leaked its harvest context");
        noLooseDrops(h, at); h.succeed();
    }
}
