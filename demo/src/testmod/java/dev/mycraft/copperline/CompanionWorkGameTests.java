package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.mycraft.copperline.CobbleforgeEntity.Track.*;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class CompanionWorkGameTests {
    /** A stone floor under the working area and a Cobbleforge at (3,2,3). */
    private static BlockPos forge(GameTestHelper h) {
        var level = h.getLevel();
        for (int x = 0; x <= 7; x++) for (int z = 0; z <= 7; z++) {
            level.setBlockAndUpdate(h.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState());
            for (int y = 2; y <= 3; y++) level.setBlockAndUpdate(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState());
        }
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos, StartContent.COBBLEFORGE.get().defaultBlockState());
        return pos;
    }

    /** A survival player beside the forge: claims and spawn protection judge assignments as they would in play. */
    private static ServerPlayer owner(GameTestHelper h, BlockPos forge) {
        var player = IntegratedKilnGameTests.actor(h, forge.south());
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static CompanionGolem companion(GameTestHelper h, ServerPlayer owner, BlockPos at, boolean tool, boolean placed) {
        var level = h.getLevel();
        var golem = CompanionContent.TYPE.get().create(level);
        golem.moveTo(at, 0, 0);
        golem.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        if (tool) h.assertTrue(golem.workshop().fit(OmniToolGameTests.fresh(), false) == 1, "fixture could not fit the Omni-Tool");
        if (placed) {
            h.assertTrue(level.addFreshEntity(golem), "fixture could not deploy the companion");
            CompanionRecovery.deployed(level, golem);
        }
        return golem;
    }

    private static void shiftUse(ServerPlayer player, BlockPos pos) {
        player.setShiftKeyDown(true);
        player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
    }

    private static void assign(GameTestHelper h, CompanionGolem golem, BlockPos pos) {
        golem.assign(new CompanionWork(CompanionWork.COBBLEFORGE, h.getLevel().dimension(), pos));
    }

    private static int count(CompanionGolem golem, net.minecraft.world.item.Item item) {
        int total = 0;
        var cargo = golem.workshop().cargo;
        for (int slot = 0; slot < cargo.getSlots(); slot++) if (cargo.getStackInSlot(slot).is(item)) total += cargo.getStackInSlot(slot).getCount();
        return total;
    }

    /** Work ticks until the forge has counted {@code cuts} more cuts, or the budget runs out. */
    private static void cut(GameTestHelper h, CompanionGolem golem, ServerPlayer owner, CobbleforgeEntity forge, int cuts) {
        long goal = forge.xp(FORGING) + cuts;
        for (int tick = 0; tick < 200 * cuts && forge.xp(FORGING) < goal; tick++) {
            golem.tickCount++;
            golem.workStep(h.getLevel(), owner);
        }
        h.assertTrue(forge.xp(FORGING) == goal, "companion cut " + (forge.xp(FORGING) - goal + cuts) + " of " + cuts
                + " times, status " + (golem.work() == null ? "released" : golem.work().status));
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void shiftUsingTheOmniToolSelectsAssignsAndReleasesACompanion(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var stone = pos.north();
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        var owner = owner(h, pos);
        owner.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        var golem = companion(h, owner, pos.east(), true, true);

        owner.setShiftKeyDown(true);
        golem.mobInteract(owner, InteractionHand.MAIN_HAND);
        h.assertTrue(CompanionWork.selected(owner) == golem && golem.hasEffect(MobEffects.GLOWING)
                && golem.workshop().tool().getCount() == 1, "Shift-use did not select the companion");
        shiftUse(owner, stone);
        h.assertTrue(golem.work() == null && CompanionWork.selected(owner) == golem && level.getBlockState(stone).is(Blocks.STONE),
                "an unsupported block took the assignment or dropped the selection");
        // Shift-use with an Omni-Tool otherwise picks the forge up: while a companion is selected, it assigns instead.
        shiftUse(owner, pos);
        var job = golem.work();
        h.assertTrue(job != null && job.pos.equals(pos) && job.site == CompanionWork.COBBLEFORGE
                && CompanionWork.selected(owner) == null && !golem.hasEffect(MobEffects.GLOWING), "the Cobbleforge was not assigned");

        var stranger = IntegratedKilnGameTests.actor(h, pos.south());
        stranger.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        golem.mobInteract(stranger, InteractionHand.MAIN_HAND);
        h.assertTrue(CompanionWork.selected(stranger) == null && golem.work() == job, "a stranger selected or released the companion");

        golem.mobInteract(owner, InteractionHand.MAIN_HAND);
        h.assertTrue(golem.work() == null && CompanionWork.selected(owner) == golem, "Shift-use did not release and reselect");
        shiftUse(owner, pos);
        h.assertTrue(golem.work() != null, "a released companion could not be reassigned");
        golem.selectMode(CompanionGolem.Mode.DEFEND.ordinal());
        h.assertTrue(golem.work() == null, "picking a mode did not call the companion back");
        golem.mobInteract(owner, InteractionHand.MAIN_HAND);
        golem.mobInteract(owner, InteractionHand.MAIN_HAND);
        h.assertTrue(CompanionWork.selected(owner) == null && !golem.hasEffect(MobEffects.GLOWING), "a second Shift-use did not clear the selection");
        shiftUse(owner, pos);
        h.assertTrue(level.isEmptyBlock(pos) && owner.getInventory().countItem(StartContent.COBBLEFORGE_ITEM.get()) == 1
                && golem.work() == null, "without a selection, Shift-use no longer picks the forge up");

        var bare = companion(h, owner, pos.west(), false, true);
        bare.mobInteract(owner, InteractionHand.MAIN_HAND);
        h.assertTrue(CompanionWork.selected(owner) == null, "a companion without an Omni-Tool was selected");
        owner.setShiftKeyDown(false);
        bare.mobInteract(owner, InteractionHand.MAIN_HAND);
        h.assertTrue(OmniTool.is(bare.workshop().tool()), "an Omni-Tool used without Shift no longer fits the tool slot");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aCompanionMinesBesideAPlayerIntoItsCargoWithoutPlayerExperience(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        // One cut short of the first gravel and honing payouts (the 32nd cut pays both).
        var progress = new CompoundTag();
        progress.putLong("forging", 31);
        progress.putLong("honing", 31);
        var saved = new CompoundTag();
        saved.put("Progress", progress);
        forge.loadWithComponents(saved, level.registryAccess());
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        assign(h, golem, pos);

        cut(h, golem, owner, forge, 4);
        var tool = golem.workshop().tool();
        h.assertTrue(count(golem, Items.COBBLESTONE) == 4 && count(golem, Items.GRAVEL) == 1,
                "wrong cargo: " + count(golem, Items.COBBLESTONE) + " cobble, " + count(golem, Items.GRAVEL) + " gravel");
        h.assertTrue(forge.xp(FORGING) == 35 && forge.xp(HONING) == 35 && forge.xp(SCREENING) == 0, "wrong forge tracks");
        h.assertTrue(tool.getDamageValue() > 0 && tool.getDamageValue() <= 4, "wrong wear: " + tool.getDamageValue());
        // One experience per cut, as a player's tool earns here, and one more from the honing payout.
        h.assertTrue(OmniTool.experience(tool).get(OmniTool.Function.MINING) == 5,
                "wrong tool experience: " + OmniTool.experience(tool).get(OmniTool.Function.MINING));
        h.assertTrue(golem.workshop().skills.experience(GolemSkills.Discipline.MINING) == 4, "the companion's Mining practice was not credited");
        h.assertTrue(owner.totalExperience == 0 && MiningSkill.marks(owner) == 0, "companion work paid the player");

        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_PICKAXE));
        h.assertTrue(owner.gameMode.destroyBlock(pos) && owner.gameMode.destroyBlock(pos), "the player could not mine beside the companion");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5), e -> e.getItem().is(Items.COBBLESTONE));
        h.assertTrue(drops.stream().mapToInt(e -> e.getItem().getCount()).sum() == 2 && MiningSkill.marks(owner) == 2,
                "the player's own cuts were not paid normally");
        cut(h, golem, owner, forge, 1);
        h.assertTrue(level.getBlockState(pos).is(StartContent.COBBLEFORGE.get()) && forge.xp(FORGING) == 38
                && count(golem, Items.COBBLESTONE) == 5 && golem.work() != null && MiningSkill.marks(owner) == 2,
                "shared mining lost the forge, a cut or the assignment");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aFullCargoOrMissingToolPausesWithoutLosingACut(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        var kit = golem.workshop();
        for (int slot = 0; slot < kit.cargoSlots(); slot++) kit.cargo.setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
        assign(h, golem, pos);
        for (int tick = 0; tick < 300; tick++) { golem.tickCount++; golem.workStep(level, owner); }
        h.assertTrue(forge.xp(FORGING) == 0 && golem.work() != null && golem.work().status == CompanionWork.Status.CARGO_FULL
                && count(golem, Items.DIRT) == 64 * kit.cargoSlots(), "a full cargo lost, dropped or counted a cut");
        kit.cargo.setStackInSlot(4, ItemStack.EMPTY);
        cut(h, golem, owner, forge, 1);
        h.assertTrue(count(golem, Items.COBBLESTONE) == 1, "the held cut did not land once there was room");

        var tool = kit.tool().copy();
        var worn = tool.copy();
        worn.setDamageValue(worn.getMaxDamage() - 1);
        kit.gear.setStackInSlot(CompanionWorkshop.TOOL, worn);
        for (int tick = 0; tick < 200; tick++) { golem.tickCount++; golem.workStep(level, owner); }
        h.assertTrue(forge.xp(FORGING) == 1 && golem.work().status == CompanionWork.Status.WORN_TOOL, "a worn tool kept cutting");
        kit.gear.setStackInSlot(CompanionWorkshop.TOOL, ItemStack.EMPTY);
        golem.tickCount++;
        golem.workStep(level, owner);
        h.assertTrue(golem.work() != null && golem.work().status == CompanionWork.Status.NO_TOOL, "a missing tool ended or kept the work");
        kit.gear.setStackInSlot(CompanionWorkshop.TOOL, tool);
        cut(h, golem, owner, forge, 1);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theAssignmentSurvivesAReloadAndEndsWithItsForge(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        assign(h, golem, pos);
        var saved = new CompoundTag();
        golem.saveWithoutId(saved);
        var copy = CompanionContent.TYPE.get().create(level);
        copy.load(saved);
        h.assertTrue(copy.work() != null && copy.work().pos.equals(pos) && copy.work().site == CompanionWork.COBBLEFORGE
                && copy.work().dimension.equals(level.dimension()) && OmniTool.is(copy.workshop().tool()), "reload lost the assignment");
        var packed = golem.packedSnapshot().get(DataComponents.CUSTOM_DATA).copyTag();
        h.assertTrue(!packed.contains("CompanionWork") && packed.contains("Workshop"), "a packed companion carries its job");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        copy.workStep(level, owner);
        h.assertTrue(copy.work() == null, "work continued without its forge");

        // Glass on every open face: nowhere to stand within reach.
        var boxed = h.absolutePos(new BlockPos(6, 2, 6));
        level.setBlockAndUpdate(boxed, StartContent.COBBLEFORGE.get().defaultBlockState());
        for (var side : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP})
            level.setBlockAndUpdate(boxed.relative(side), Blocks.GLASS.defaultBlockState());
        var walker = companion(h, owner, h.absolutePos(new BlockPos(1, 2, 1)), true, false);
        assign(h, walker, boxed);
        for (int tick = 0; tick < 400 && walker.work() != null; tick++) { walker.tickCount++; walker.workStep(level, owner); }
        h.assertTrue(walker.work() == null, "an unreachable forge kept the companion");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void anAssignedCompanionWalksToItsForgeAndStartsCutting(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, h.absolutePos(new BlockPos(7, 2, 6)), true, false);
        golem.setOnGround(true);
        assign(h, golem, pos);
        for (int tick = 0; tick < 600 && forge.xp(FORGING) == 0; tick++) {
            golem.tickCount++;
            golem.workStep(level, owner);
            golem.aiStep();
        }
        h.assertTrue(forge.xp(FORGING) == 1 && golem.work() != null && golem.work().inReach(golem, level),
                "the companion did not walk to the forge and cut: at " + golem.blockPosition() + ", status "
                        + (golem.work() == null ? "released" : golem.work().status));
        h.succeed();
    }
}
