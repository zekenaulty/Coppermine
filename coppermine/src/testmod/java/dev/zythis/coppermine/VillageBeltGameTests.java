package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class VillageBeltGameTests {
    private static ServerPlayer player(GameTestHelper helper, String name) {
        return CopperlineGameTests.actor(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
    }

    @GameTest(template = "test_room")
    public static void magnetHonorsDistanceFiltersAndPickupOwnership(GameTestHelper helper) {
        var player = player(helper, "MagnetWorker");
        var anchor = helper.absolutePos(new BlockPos(2, 3, 2));
        player.setPos(anchor.getX() + .5, anchor.getY(), anchor.getZ() + .5);
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltContent.install(belt, new ItemStack(BeltContent.MAGNET.get()));
        var data = BeltContent.read(belt);
        data.putInt("FilterMode", 1);
        Copperline.child(data, "Filter").putString("0", "minecraft:iron_ingot");
        BeltContent.write(belt, data);
        player.setItemInHand(InteractionHand.OFF_HAND, belt);
        var nearby = drop(helper, anchor.east(2), Items.IRON_INGOT);
        var blocked = drop(helper, anchor.south(2), Items.COPPER_INGOT);
        var far = drop(helper, anchor.east(4), Items.IRON_INGOT);
        var reserved = drop(helper, anchor.west(), Items.IRON_INGOT);
        reserved.setTarget(UUID.randomUUID());
        var delayed = drop(helper, anchor.north(), Items.IRON_INGOT);
        delayed.setPickUpDelay(80);
        BeltContent.collect(new PlayerTickEvent.Post(player));
        var stock = BeltContent.storage(BeltContent.read(belt), player.registryAccess());
        helper.assertTrue(nearby.isRemoved() && stock.exactCount(new ItemStack(Items.IRON_INGOT)) == 1
            && !blocked.isRemoved() && !far.isRemoved() && !reserved.isRemoved() && !delayed.isRemoved(),
            "magnet collected across a filter, radius, pickup-delay or recipient boundary");
        for (var entity : java.util.List.of(blocked, far, reserved, delayed)) entity.discard();
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void automaticCollectionFollowsPlayerBeltAndToolChanges(GameTestHelper h) {
        var p = player(h, "BeltOwner");
        var other = player(h, "SecondOwner");
        var first = new ItemStack(BeltContent.BELT.get());
        var second = new ItemStack(BeltContent.BELT.get());
        var tool = OmniToolGameTests.fresh();
        var drops = new java.util.ArrayList<ItemEntity>();
        drops.add(new ItemEntity(h.getLevel(), 0, 0, 0, new ItemStack(Items.COAL, 4)));
        p.setItemInHand(InteractionHand.MAIN_HAND, tool);
        p.setItemInHand(InteractionHand.OFF_HAND, first);
        h.assertTrue(!BeltContent.gather(p, tool, drops)&&drops.size()==1,"empty belt swallowed drops");
        for(var belt:java.util.List.of(first, second))BeltContent.install(belt,new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltContent.install(second,new ItemStack(BeltContent.MAGNET.get()));
        h.assertTrue(BeltContent.gather(p,tool,drops)&&drops.isEmpty(),"first tool did not gather");
        p.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
        other.setItemInHand(InteractionHand.OFF_HAND,first);
        drops.add(new ItemEntity(h.getLevel(),0,0,0,new ItemStack(Items.COAL,2)));
        h.assertTrue(!BeltContent.gather(p,tool,drops)&&drops.size()==1,"stale access after unequip");
        p.setItemInHand(InteractionHand.OFF_HAND,second);
        p.setItemInHand(InteractionHand.MAIN_HAND,OmniToolGameTests.fresh());
        h.assertTrue(BeltContent.gather(p,p.getMainHandItem(),drops)&&drops.isEmpty()
                &&BeltContent.storage(BeltContent.read(first),p.registryAccess()).typeCount(Items.COAL)==4
                &&BeltContent.storage(BeltContent.read(second),p.registryAccess()).typeCount(Items.COAL)==2,
                "swapped tool or belt credited the wrong player");
        h.succeed();
    }

    private static ItemEntity drop(GameTestHelper helper, BlockPos pos, net.minecraft.world.item.Item item) {
        var entity = new ItemEntity(helper.getLevel(), pos.getX() + .5, pos.getY() + .3, pos.getZ() + .5, new ItemStack(item));
        entity.setNoPickUpDelay();
        helper.getLevel().addFreshEntity(entity);
        return entity;
    }

    @GameTest(template = "test_room")
    public static void automaticBeltKeepsMatchingMiningPocketBeforeCollectingDrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "BeltProspector");
        var pos = helper.absolutePos(new BlockPos(3, 3, 3));
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        var tool = OmniToolGameTests.fresh();
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setItemInHand(InteractionHand.OFF_HAND, belt);
        Copperline.child(Copperline.data(player), "Mining").putInt("Dry", 11);
        var drops = new java.util.ArrayList<ItemEntity>();
        drops.add(new ItemEntity(level, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Items.COAL)));
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockDropsEvent(level, pos,
            Blocks.COAL_ORE.defaultBlockState(), null, drops, player, tool));
        var stock = BeltContent.storage(BeltContent.read(belt), player.registryAccess());
        helper.assertTrue(drops.isEmpty() && stock.exactCount(new ItemStack(Items.COAL)) == 2
            && MiningSkill.marks(player) == 3 && player.getInventory().countItem(Items.COAL) == 0,
            "belt collection must preserve and deliver both the actual ore and its Mining pocket sample");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void charterRecruitsNativeLineFitterWithAnOwnedJobAndBed(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = player(helper, "VillageFounder");
        var anchor = helper.absolutePos(new BlockPos(3, 3, 3));
        player.setPos(anchor.getX() + .5, anchor.getY(), anchor.getZ() + .5);
        player.setYRot(0);
        player.getInventory().items.set(10, new ItemStack(Items.EMERALD, 8));
        var spawn = anchor.south();
        var foot = anchor.west(2);
        var head = foot.south();
        var vise = anchor.east(2);
        for (var pos : java.util.List.of(spawn, foot, head, vise, anchor.north(2)))
            level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(spawn, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(spawn.above(), Blocks.AIR.defaultBlockState(), 3);
        var bed = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH);
        level.setBlock(foot, bed, 3);
        level.setBlock(head, bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
            net.minecraft.world.level.block.state.properties.BedPart.HEAD), 3);
        level.setBlock(vise, LineFitter.VISE.get().defaultBlockState(), 3);
        level.setBlock(anchor.north(2), Blocks.BELL.defaultBlockState(), 3);
        helper.runAfterDelay(3, () -> {
            var commands = level.getServer().getCommands();
            commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village recruit");
            commands.performPrefixedCommand(player.createCommandSourceStack(), "coppermine village recruit");
            var workers = level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,
                new net.minecraft.world.phys.AABB(spawn).inflate(2), worker -> worker.getVillagerData().getProfession() == LineFitter.JOB.get());
            helper.assertTrue(workers.size() == 1 && player.getInventory().countItem(Items.EMERALD) == 4,
                "a charter should pay for exactly one recruited fitter");
            var worker = workers.getFirst();
            helper.assertTrue(worker.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE)
                .filter(location -> location.pos().equals(vise)).isPresent()
                && worker.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME)
                    .filter(location -> location.pos().equals(head)).isPresent(), "native job or bed memory was not assigned");
            worker.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void beltRetainsRepeatedStacksAndTerminalTransfers(GameTestHelper helper) {
        var p = player(helper, "BeltWorker");
        var belt = new ItemStack(BeltContent.BELT.get());
        var magnet = BeltContent.MAGNET.get().getDefaultInstance();
        helper.assertTrue(BeltContent.install(belt, magnet) == null, "magnet fitted before a drawer");
        helper.assertTrue(BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get())) != null,
            "belt would not accept the real workshop drawer");
        helper.assertTrue(BeltContent.install(belt, new ItemStack(ProjectTableContent.MATRICES.getFirst().get())) != null,
            "belt would not accept the andesite matrix");
        helper.assertTrue(BeltContent.install(belt, new ItemStack(BeltContent.RESONANT.get())) == null
            && BeltContent.install(belt, magnet) != null, "magnet tier chain was bypassed");
        var id = BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        var stock = BeltContent.storage(data, p.registryAccess());
        for (int n = 0; n < 8; n++)
            helper.assertTrue(BeltContent.insert(stock, new ItemStack(Items.COBBLESTONE, 64)).isEmpty(), "matrix depth was lost");
        helper.assertTrue(BeltContent.insert(stock, new ItemStack(Items.COBBLESTONE, 1)).getCount() == 1,
            "full count accepted a ninth stack");
        BeltContent.saveStorage(belt, data, stock, p.registryAccess());
        var restored = ItemStack.parse(p.registryAccess(), belt.save(p.registryAccess())).orElseThrow();
        p.setItemInHand(InteractionHand.OFF_HAND, restored);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BeltContent.TERMINAL.get()));
        var menu = new BeltMenu(88, p.getInventory(), id, null, InteractionHand.MAIN_HAND);
        p.containerMenu = menu;
        menu.broadcastChanges();
        helper.assertTrue(menu.stillValid(p) && menu.count(0) == 512, "terminal missed the actual belt or its stored count");
        menu.clicked(0, 0, ClickType.PICKUP, p);
        helper.assertTrue(menu.getCarried().getCount() == 64 && menu.count(0) == 448, "withdrawal did not conserve stock");
        menu.clicked(0, 0, ClickType.PICKUP, p);
        helper.assertTrue(menu.getCarried().isEmpty() && menu.count(0) == 512, "deposit lost stock");
        helper.assertTrue(menu.clickMenuButton(p, 2) && menu.clickMenuButton(p, 3), "magnet filter menu did not open");
        menu.setCarried(new ItemStack(Items.IRON_INGOT, 8));
        menu.clicked(0, 0, ClickType.PICKUP, p);
        data = BeltContent.read(restored);
        helper.assertTrue(menu.getCarried().getCount() == 8 && BeltContent.accepts(data, new ItemStack(Items.IRON_INGOT))
            && !BeltContent.accepts(data, new ItemStack(Items.COBBLESTONE)), "allow list consumed a sample or admitted a different item");
        menu.clickMenuButton(p, 3);
        data = BeltContent.read(restored);
        helper.assertTrue(!BeltContent.accepts(data, new ItemStack(Items.IRON_INGOT))
            && BeltContent.accepts(data, new ItemStack(Items.COBBLESTONE)), "block list did not reverse matching");
        var tool = new ItemStack(ToolmakingContent.OMNI_TOOL.get());
        helper.assertTrue(BeltContent.useBonus(p, tool, 3) == 0 && BeltContent.useBonus(p, tool, 1) == 1,
            "the equipped tool did not receive its bounded skill credit");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        helper.assertTrue(!menu.stillValid(p) && !menu.clickMenuButton(p, 3), "removed belt remained editable through its old menu");
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void commissionHintsUseThePaidTradeAndFinalRank(GameTestHelper helper) {
        var p = player(helper, "VillageStudent");
        for (var skill : java.util.List.of(SkillTrees.Skill.HARVEST, SkillTrees.Skill.BUILDING, SkillTrees.Skill.MINING)) {
            var hint = VillageCommissions.commissionMarks(p, skill.ledger(), 1024).orElseThrow();
            var link = hint.getSiblings().getFirst().getStyle().getClickEvent();
            helper.assertTrue(link != null && link.getAction() == ClickEvent.Action.RUN_COMMAND
                && link.getValue().equals("/coppermine skills " + skill.id())
                && hint.getString().contains(skill.title()) && hint.getString().contains("level 5/")
                && hint.getString().contains("Practice XP") && hint.getString().contains("Minecraft XP"),
                "commission must name the two balances and link the paid trade at its final rank");
            helper.assertTrue(VillageCommissions.commissionMarks(p, skill.ledger(), 1).isEmpty(),
                "same-rank payment repeated the hint");
            helper.assertTrue(VillageCommissions.commissionMarks(p, skill.ledger(), 1279)
                .orElseThrow().getString().contains("level 6/"), "later rank-up missed");
            helper.assertTrue(Copperline.data(p).getCompound(skill.ledger()).getLong("Marks") == 2304
                && p.totalExperience == 0, "guidance changed payment or minted Minecraft XP");
        }
        helper.succeed();
    }

    @GameTest(template = "test_room")
    public static void bellVillagerInspectsRotatedBlueprintAndPaysOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var chat = new java.util.ArrayList<String>();
        var p = VillageBoardGameTests.viewer(level, "VillageBuilder", chat::add);
        var anchor = helper.absolutePos(new BlockPos(6, 3, 2));
        p.setPos(anchor.getX() + .5, anchor.getY(), anchor.getZ() + .5);
        p.setYRot(90);
        var bell = anchor.offset(1, 0, -1);
        level.setBlock(bell, Blocks.BELL.defaultBlockState(), 3);
        var resident = EntityType.VILLAGER.create(level);
        helper.assertTrue(resident != null, "villager could not be created");
        resident.setNoAi(true);
        resident.setVillagerData(resident.getVillagerData().setProfession(VillagerProfession.MASON));
        resident.moveTo(anchor.getX() + 2.5, anchor.getY(), anchor.getZ() + .5, 0, 0);
        level.addFreshEntity(resident);
        helper.runAfterDelay(3, () -> {
            p.setShiftKeyDown(false);
            var before = resident.getOffers().size();
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, resident));
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, resident));
            helper.assertTrue(resident.getOffers().size() == before + 1, "old merchant stock was replaced or duplicated");
            p.setShiftKeyDown(true);
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, resident));
            var commands = level.getServer().getCommands();
            commands.performPrefixedCommand(p.createCommandSourceStack(), "coppermine village walk");
            commands.performPrefixedCommand(p.createCommandSourceStack(), "coppermine village inspect");
            helper.assertTrue(p.totalExperience == 0, "unfinished construction paid");
            var plan = VillageBlueprint.WALK;
            for (var cell : plan.cells(anchor, Direction.WEST)) {
                var block = switch (cell.symbol()) {
                    case 'F' -> Blocks.STONE_BRICKS;
                    case 'P' -> Blocks.OAK_FENCE;
                    case 'L' -> Blocks.LANTERN;
                    default -> Blocks.AIR;
                };
                level.setBlock(cell.pos(), block.defaultBlockState(), 3);
            }
            for (int i = 0; i < p.getInventory().items.size(); i++)
                p.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
            commands.performPrefixedCommand(p.createCommandSourceStack(), "coppermine village inspect");
            helper.assertTrue(p.totalExperience == 0 && MiningSkill.marks(p) == 0, "full inventory caused a partial award");
            var failed = java.util.List.copyOf(chat);
            chat.clear();
            p.getInventory().items.set(9, ItemStack.EMPTY);
            commands.performPrefixedCommand(p.createCommandSourceStack(), "coppermine village inspect");
            var paid = java.util.List.copyOf(chat);
            commands.performPrefixedCommand(p.createCommandSourceStack(), "coppermine village inspect");
            var ledger = Copperline.data(p).getCompound("VillageCommissions");
            var id = resident.getPersistentData().getString("CopperlineSettlement");
            helper.assertTrue(p.totalExperience == plan.xp && MiningSkill.marks(p) == plan.marks
                && p.getInventory().countItem(FieldKitContent.SURVEY_CORD.get()) == 1
                && ledger.getCompound("Reputation").getInt(id) == plan.reputation
                && ledger.getCompound("Trust").getInt(resident.getUUID().toString()) == plan.trust
                && Copperline.has(p, "village/walk"), "expected one complete reward and its published quest witness");
            resident.discard();
            helper.assertTrue(failed.stream().noneMatch(line -> line.contains(" accepted · "))
                && failed.getLast().contains("Make belt or backpack room"), "failed inspection showed a receipt or hid retry advice");
            var receipt = plan.title + " accepted · " + VillageCommissions.parcelLabel(plan.reward.get())
                + " (1 to backpack) · +384 XP · +256 Mining marks · +100 village rep · +40 trust.";
            helper.assertTrue(paid.stream().anyMatch(line -> line.startsWith("[" + VillageBlueprint.MILL_HOUSE.title + " · "))
                && paid.stream().anyMatch(line -> line.contains("[Open Mining"))
                && paid.getLast().endsWith(receipt), "itemized receipt must follow the refreshed job offers and skill hint");
            helper.assertTrue(chat.stream().filter(line -> line.contains(" accepted · ")).count() == 1,
                "repeated inspection printed a second receipt");
            helper.succeed();
        });
    }
}
