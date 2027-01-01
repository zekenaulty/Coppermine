package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopUpgradeAccessGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private static ServerPlayer builder(GameTestHelper h, List<String> chat) {
        var p = VillageBoardGameTests.viewer(h.getLevel(), "ShopOwner", chat::add);
        p.setGameMode(GameType.SURVIVAL);
        p.setItemInHand(HAND, new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        return p;
    }

    private static boolean click(ServerPlayer p, BlockPos at) {
        var event = new PlayerInteractEvent.RightClickBlock(p, HAND, at,
            new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
        Copperline.rightClick(event);
        return event.isCanceled();
    }

    private static boolean choose(ServerPlayer p, BlockPos at, int action) {
        var view = MillUpgrade.open(p, at);
        return view.hasUUID("Token") && MillUpgrade.choose(p, new MillUpgrade.Choice(view.getUUID("Token"), action));
    }

    @GameTest(template = "works_lot", batch = "workshop_upgrades")
    public static void omniInspectsOriginalMachinesAndLeavesLooseCreateMachinesAlone(GameTestHelper h) {
        check(h, VillageBlueprint.PRESS_HOUSE, VillageBlueprint.MIX_HOUSE, VillageBlueprint.SAWMILL);
    }

    @GameTest(template = "works_lot", batch = "workshop_upgrades")
    public static void omniDistinguishesBothFansAndStillReadsTheOldRaisedMill(GameTestHelper h) {
        check(h, VillageBlueprint.WASH_HOUSE, VillageBlueprint.BLAST_HOUSE, VillageBlueprint.MILL_HOUSE);
    }

    private static void check(GameTestHelper h, VillageBlueprint... families) {
        var level = h.getLevel();
        var chat = new ArrayList<String>();
        var p = builder(h, chat);
        var visitor = builder(h, new ArrayList<>());
        var registry = VillageCommissions.Villages.in(level);
        for (int i = 0; i < families.length; i++) {
            var family = families[i];
            var ground = h.absolutePos(new BlockPos(8 + 11 * (i % 2), 1, 2 + 12 * (i / 2)));
            var lot = WorkshopLot.of(family, ground, Direction.SOUTH);
            var at = WorkshopPlan.anchor(lot, family);
            p.setPos(Vec3.atBottomCenterOf(at.north(2)));
            visitor.setPos(p.position());
            for (var cell : family.cells(ground.above(), lot.forward()))
                level.setBlockAndUpdate(cell.pos(), cell.sample(false));
            var machine = level.getBlockEntity(at);
            boolean mill = family == VillageBlueprint.MILL_HOUSE;
            h.assertTrue(machine != null && click(p, at) == mill && MillUpgrade.open(p, at).isEmpty()
                && WorkshopGuidance.targeting(p, at).isEmpty(), "unregistered machine intercepted " + family);
            var project = new CompoundTag();
            var id = UUID.randomUUID();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
            String earned = lot.record(p, family, project, "");
            h.assertTrue(earned.contains(family.title) && earned.contains(WorkshopGuidance.machine(family))
                && earned.contains("Tier II") && earned.contains("Water power") && earned.contains("Omni-Tool"),
                "missing completion instructions " + earned);
            var saved = registry.save(new CompoundTag(), level.registryAccess()).copy();
            var old = VillageCommissions.Villages.load(saved, level.registryAccess()).workshopAt(at, family);
            h.assertTrue(old.getUUID("BuildingId").equals(id) && earned.equals(WorkshopGuidance.completion(family, old)),
                "saved workshop changed");
            if (mill) {
                old.putString("Branch", "crusher");
                old.putInt("Stage", 4);
                h.assertTrue(WorkshopGuidance.completion(family, old).contains("Tier V · Roll foundry"), "lost crusher route");
                old.putInt("Stage", 5);
                String finalTier = WorkshopGuidance.completion(family, old);
                h.assertTrue(finalTier.contains("Roll foundry · Tier V") && finalTier.contains("upkeep")
                    && !finalTier.contains("upgrades"), "advertised a sixth tier");
            }
            h.assertTrue(WorkshopGuidance.targeting(p, at).getFirst().contains(family.title)
                && WorkshopGuidance.targeting(visitor, at).getLast().contains("builder")
                && MillUpgrade.open(visitor, at).isEmpty(), "ownership hint or permission lost");
            var tool = p.getMainHandItem();
            p.setShiftKeyDown(false);
            h.assertFalse(click(p, at), "ordinary use intercepted");
            p.setShiftKeyDown(true);
            tool.set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.WRENCH);
            h.assertTrue(!click(p, at) && WorkshopGuidance.targeting(p, at).getLast().contains("Smart"), "unsafe wrench hint or interception");
            tool.set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.SMART);
            chat.clear();
            h.assertTrue(click(p, at) && level.getBlockEntity(at) == machine, "inspection dismantled machine");
            if (mill) h.assertTrue(chat.stream().anyMatch(s -> s.contains("gravel trial")), "lost Omni mill reading");
            var view = MillUpgrade.open(p, at);
            h.assertTrue(view.getInt("Stage") == 2 && view.getString("Status").contains("Water power"), "missing benefit");
            var start = new MillUpgrade.Choice(view.getUUID("Token"), -1);
            p.setItemInHand(HAND, new ItemStack(Items.WRITTEN_BOOK));
            h.assertFalse(MillUpgrade.choose(p, start), "hand change bypassed validation");
            p.setItemInHand(HAND, tool);
            h.assertTrue(!MillUpgrade.choose(p, start) && choose(p, at, -1) && choose(p, at, 1)
                && choose(p, at, 20) && !Blueprints.occupied(VillageCommissions.ledger(p)), "resume or cancel failed");
            p.setItemInHand(HAND, new ItemStack(Items.BOOK));
            h.assertTrue(choose(p, at, 0) && choose(p, at, 20), "plain book shortcut lost");
            p.setItemInHand(HAND, tool);
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_upgrades", timeoutTicks = 700)
    public static void personalPressCompletesAWaterTrialWithoutABook(GameTestHelper h) {
        var chat = new ArrayList<String>();
        var p = builder(h, chat);
        var level = h.getLevel();
        var family = VillageBlueprint.PRESS_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(12, 1, 5)), Direction.SOUTH);
        var at = WorkshopPlan.anchor(lot, family);
        p.setPos(Vec3.atBottomCenterOf(lot.local(1, 1, 0)));
        var ticket = new CompoundTag();
        ticket.putString("Design", family.name());
        level.setBlockAndUpdate(lot.ground(), net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState());
        var sheet = Blueprints.print(p, ticket, family.title, false);
        var ledger = VillageCommissions.ledger(p);
        Copperline.child(ledger, Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        h.assertTrue(Blueprints.place(p, sheet, lot.ground(), lot.forward()), "cannot place personal starter " + chat);
        for (var cell : family.cells(lot.ground().above(), lot.forward()))
            level.setBlockAndUpdate(cell.pos(), cell.sample(false));
        Blueprints.refresh(p, ledger.getCompound(Blueprints.PERSONAL));
        var machine = level.getBlockEntity(at);
        var depot = (DepotBlockEntity) level.getBlockEntity(at.below(2));
        h.assertTrue(chat.stream().anyMatch(s -> s.contains("Mechanical Press") && s.contains("Omni-Tool"))
            && click(p, at) && choose(p, at, -1), "personal completion did not lead to upgrades");
        var drive = WorkshopPlan.of(family, 2, "water");
        var cells = drive.plan().oriented(lot.forward()).stream().sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
        for (var cell : cells) {
            var pos = lot.ground().offset(cell.offset());
            if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.matches(level, pos)) continue;
            h.assertTrue(level.isEmptyBlock(pos) || pos.equals(lot.drive(family)), "unexpected rebuild " + pos);
            level.setBlockAndUpdate(pos, cell.sample());
        }
        for (var cell : cells) if (cell.symbol() == 'U') level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        h.startSequence().thenWaitUntil(() -> {
            String problem = WorkshopTrial.check(level, lot, drive, true);
            h.assertTrue(problem.isEmpty(), problem);
        }).thenExecute(() -> {
            h.assertTrue(!choose(p, at, 23) && !MillUpgrade.open(p, at).getBoolean("Ready"), "retired Test or premature Finish");
            PressingHouseGameTests.commission(h, p, ticket.getUUID("BuildingId"));
            h.assertTrue(MillUpgrade.open(p, at).getBoolean("Ready"), "missing Finish after setup");
            var active = ledger.getCompound(MillUpgrade.KEY);
            WorkshopTrial.arm(level, lot, drive, active); // Simulate an interrupted guide from an older save.
            var trial = active.getUUID(WorkshopTrial.KEY);
            ledger.put(MillUpgrade.KEY, active.copy());
            h.assertTrue(choose(p, at, 1) && ledger.getCompound(MillUpgrade.KEY).getUUID(WorkshopTrial.KEY).equals(trial),
                "layer change restarted the interrupted trial");
            ((net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(lot.local(2, 1, 2)))
                .setItem(0, new ItemStack(Items.COPPER_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(((net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(lot.local(2, 1, 2)))
            .countItem(CopperlineGameTests.sheet()) == 1 && depot.getHeldItem().isEmpty(), "waiting for fresh sheet"))
        .thenExecute(() -> {
            h.assertTrue(WorkshopTrial.remaining(level, lot, drive, ledger.getCompound(MillUpgrade.KEY)).isEmpty(),
                "interrupted press lost its delivery");
            h.assertTrue(choose(p, at, 21) && !ledger.contains(MillUpgrade.KEY) && MillUpgrade.registered(level, at).getInt("Stage") == 2
                && level.getBlockEntity(at) == machine && !p.getInventory().contains(new ItemStack(Items.BOOK))
                && chat.stream().anyMatch(s -> s.contains("Tier III") && s.contains("barrels")), "no book-free Tier II receipt");
        }).thenSucceed();
    }
}
