package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.util.DimensionFilter;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.List;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.CobbleforgeEntity.Track.*;

@GameTestHolder("coppermine")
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

    /** Fix the next stroke's pocket roll as a miss, so a random pocket (#259) can't need room a test doesn't leave. */
    private static void noPocket(CompanionGolem golem) {
        var ledger = golem.workshop().skills.ledger(MiningSkill.GOLEM_POCKETS);
        golem.work().pocket = new MiningSkill.GolemPocket(ItemStack.EMPTY, new GolemSkills.Ledger(ledger.found(), ledger.dry() + 1));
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
    public static void shiftUsingTheOmniToolSelectsAndLinksWithoutDroppingWork(GameTestHelper h) {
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
        h.assertTrue(golem.work() == job && CompanionWork.selected(owner) == golem, "reselecting discarded the first link");
        shiftUse(owner, pos);
        h.assertTrue(golem.links().size() == 1 && golem.work() == job && CompanionWork.selected(owner) == null,
                "a second click duplicated or replaced a live job");
        golem.mobInteract(owner, InteractionHand.MAIN_HAND);
        golem.selectMode(CompanionGolem.Mode.DEFEND.ordinal());
        h.assertTrue(golem.work() == null && CompanionWork.selected(owner) == null && !golem.hasEffect(MobEffects.GLOWING),
                "picking a mode did not recall the companion and clear pending selection");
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

    @GameTest(template = "test_room", batch = "companion_claims")
    public static void aRemoteForgeRechecksItsOwnClaimBeforePayingAHeldStroke(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var neighbor = owner(h, pos);
        CommissionRewardGameTests.login(owner);
        CommissionRewardGameTests.login(neighbor);
        var manager = FTBChunksAPI.api().getManager();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var chunk = new ChunkDimPos(level, pos);
        var miner = companion(h, owner, pos.east(), true, false);
        var other = companion(h, owner, pos.west(), true, false);
        assign(h, miner, pos);
        assign(h, other, pos);
        h.assertTrue(manager.getChunk(chunk) == null, "forge fixture already claimed");
        try {
            h.assertTrue(manager.getOrCreateData(owner).claim(source, chunk, false).isSuccess(), "owner claim failed");
            owner.setServerLevel(level.getServer().getLevel(Level.NETHER));
            noPocket(miner);
            cut(h, miner, owner, forge, 1);
            var kit = miner.workshop();
            var tool = kit.tool().copy();
            var ledger = kit.skills.ledger(MiningSkill.GOLEM_POCKETS);
            // Use the same away actor before, during and after the change. A cached approval
            // must not survive the neighbor's claim, even if the server allows other machines.
            var away = new GolemOperator(level, owner.getUUID(), Copperline.data(owner).copy(), true);
            h.assertTrue(IntegrationContent.mayWorkAt(away, level, pos), "worksite operator lost its owner's claim");
            var job = miner.work();
            job.pocket = new MiningSkill.GolemPocket(new ItemStack(Items.FLINT, 2), new GolemSkills.Ledger(true, 0));
            job.progress = 1;
            job.recovery = 0;
            manager.getChunk(chunk).unclaim(source, true);
            h.assertTrue(manager.getOrCreateData(neighbor).claim(source, chunk, false).isSuccess(), "neighbor claim failed");
            other.tickCount = 100;
            other.workStep(level, owner);
            h.assertTrue(other.work() != null && other.work().status == CompanionWork.Status.FORBIDDEN, "remote check ignored the new owner of the forge chunk");
            miner.tickCount = 101;
            miner.workStep(level, away);
            h.assertTrue(miner.work() == job && job.status == CompanionWork.Status.FORBIDDEN && forge.xp(FORGING) == 1 && forge.xp(HONING) == 1
                    && ItemStack.matches(tool, kit.tool()) && kit.skills.experience(GolemSkills.Discipline.MINING) == 1
                    && ledger.equals(kit.skills.ledger(MiningSkill.GOLEM_POCKETS))
                    && count(miner, Items.COBBLESTONE) == 1 && count(miner, Items.FLINT) == 0,
                    "denied retry paid cargo, wear or practice, or forgot the link");
            manager.setBypassProtection(owner.getUUID(), true);
            h.assertTrue(IntegrationContent.mayWorkAt(owner, level, pos), "FTB bypass ignored");
            manager.setBypassProtection(owner.getUUID(), false);
            manager.getChunk(chunk).unclaim(source, true);
            miner.tickCount += 20;
            cut(h, miner, away, forge, 1);
            h.assertTrue(count(miner, Items.FLINT) == 2 && count(miner, Items.COBBLESTONE) == 2
                    && miner.work().pocket == null, "authorized retry lost or duplicated the held pocket");
        } finally {
            owner.setServerLevel(level);
            manager.setBypassProtection(owner.getUUID(), false);
            var claim = manager.getChunk(chunk);
            if (claim != null) claim.unclaim(source, true);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "companion_wilderness")
    public static void remoteMiningUsesTheForgesWildernessRules(GameTestHelper h) {
        var level = h.getLevel();
        var away = level.getServer().getLevel(Level.NETHER);
        var pos = forge(h);
        var owner = owner(h, pos);
        var restrictions = FTBChunksWorldConfig.NO_WILDERNESS_DIMENSIONS;
        var original = List.copyOf(restrictions.get());
        var disabled = FTBChunksWorldConfig.DISABLE_PROTECTION;
        var previous = disabled.get();
        boolean loaded = away.hasChunkAt(pos);
        // Exercise both directions in one tick. StringListValue mutates its list in place.
        try {
            owner.setServerLevel(away);
            restrictions.set(List.of(away.dimension().location().toString()));
            DimensionFilter.clearMatcherCaches();
            h.assertTrue(IntegrationContent.mayWorkAt(owner, level, pos), "owner's world blocked an open worksite");
            restrictions.set(List.of(level.dimension().location().toString()));
            DimensionFilter.clearMatcherCaches();
            h.assertFalse(IntegrationContent.mayWorkAt(owner, level, pos), "worksite required a claim");
            h.assertTrue(away.hasChunkAt(pos) == loaded, "permission check loaded the same coordinates in the owner's world");
            disabled.set(true);
            h.assertTrue(IntegrationContent.mayWorkAt(owner, level, pos), "disabled protection still refused the worksite");
            owner.setGameMode(GameType.ADVENTURE);
            h.assertFalse(IntegrationContent.mayWorkAt(owner, level, pos), "disabled protection bypassed mayBuild");
        } finally {
            disabled.set(previous);
            restrictions.set(original);
            DimensionFilter.clearMatcherCaches();
            owner.setServerLevel(level);
        }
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
        noPocket(golem);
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
        noPocket(golem);
        cut(h, golem, owner, forge, 1);
        h.succeed();
    }

    /** The companion's hammer (#288): blows only while it works, one to four a stroke, the last landing as it breaks. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aCompanionHammersInStepWithItsStrokesAndRestsWhileIdle(GameTestHelper h) {
        h.assertTrue(CompanionWork.blows(1 / 10f) == 1 && CompanionWork.blows(1 / 36f) == 3 && CompanionWork.blows(1 / 400f) == 4
                && CompanionWork.blows(2f) == 1, "blows per stroke should follow its length, one to four");
        // Over one 36-tick stroke, three blows start so that each lands at its third of the stroke.
        float rate = 1 / 36f, progress = 0;
        int struck = 0;
        var starts = new java.util.ArrayList<Integer>();
        for (int tick = 1; progress < 1; tick++) {
            progress += rate;
            if (CompanionWork.blowDue(progress, rate, struck, 3)) { struck++; starts.add(tick); }
        }
        h.assertTrue(starts.size() == 3 && java.util.stream.IntStream.range(0, 3)
                        .allMatch(i -> Math.abs(starts.get(i) - (12 * (i + 1) - CompanionGolem.IMPACT_TICKS)) <= 1),
                "blows should start one impact ahead of each beat: " + starts);

        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        assign(h, golem, pos);
        int lastSwing = -100, cuts = 0, blowsThisStroke = 0;
        for (int tick = 0; tick < 600 && cuts < 3; tick++) {
            golem.swinging = false;
            golem.tickCount++;
            long before = forge.xp(FORGING);
            golem.workStep(level, owner);
            if (golem.swinging) { lastSwing = tick; blowsThisStroke++; }
            if (forge.xp(FORGING) > before) {
                cuts++;
                h.assertTrue(blowsThisStroke >= 1 && blowsThisStroke <= CompanionWork.MAX_BLOWS,
                        "a stroke struck " + blowsThisStroke + " blows");
                int lead = tick - lastSwing;
                h.assertTrue(lead >= CompanionGolem.IMPACT_TICKS - 1 && lead <= CompanionGolem.IMPACT_TICKS + 1,
                        "the last blow should land as the stroke breaks, but started " + lead + " ticks before it");
                blowsThisStroke = 0;
            }
        }
        h.assertTrue(cuts == 3, "the companion cut " + cuts + " of 3 times");
        h.assertTrue(golem.getCurrentSwingDuration() == CompanionGolem.SWING_TICKS, "the hammer blow should last a full swing");

        // Without its tool the companion stands idle and stops hammering.
        golem.workshop().gear.setStackInSlot(CompanionWorkshop.TOOL, ItemStack.EMPTY);
        boolean swung = false;
        for (int tick = 0; tick < 60; tick++) {
            golem.swinging = false;
            golem.tickCount++;
            golem.workStep(level, owner);
            swung |= golem.swinging;
        }
        h.assertTrue(!swung && golem.work().status == CompanionWork.Status.NO_TOOL, "an idle companion kept hammering");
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
        h.assertTrue(!packed.contains("CompanionWork") && !packed.contains("WorkSites") && packed.contains("Workshop"), "a packed companion carries its job");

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

    @GameTest(template = "works_lot", timeoutTicks = 80)
    public static void roundCrossesTheFullLinkDistanceAfterAChunkWait(GameTestHelper h) {
        var level = h.getLevel();
        var near = h.absolutePos(new BlockPos(10, 2, 2));
        var far = near.south(23);
        for (int z = 1; z <= 26; z++) for (int x = 9; x <= 11; x++)
            level.setBlockAndUpdate(h.absolutePos(new BlockPos(x, 1, z)), Blocks.STONE.defaultBlockState());
        for (var pos : java.util.List.of(near, far))
            level.setBlockAndUpdate(pos, StartContent.COBBLEFORGE.get().defaultBlockState());
        var owner = owner(h, near);
        var golem = companion(h, owner, near.north(), true, false);
        golem.setOnGround(true);
        assign(h, golem, near);
        assign(h, golem, far);
        cut(h, golem, owner, (CobbleforgeEntity) level.getBlockEntity(near), 4);
        var next = golem.links().get(1);
        next.status = CompanionWork.Status.UNLOADED;
        golem.tickCount |= 1;
        golem.workStep(level, owner);
        h.assertTrue(next.status == CompanionWork.Status.TRAVELLING, "loaded destination kept its unloaded status");
        var forge = (CobbleforgeEntity) level.getBlockEntity(far);
        for (int tick = 0; tick < 800 && forge.xp(FORGING) == 0; tick++) {
            golem.tickCount++;
            golem.workStep(level, owner);
            golem.aiStep();
        }
        h.assertTrue(forge.xp(FORGING) == 1 && golem.links().size() == 2,
                "lost a valid far link, ended at " + golem.blockPosition() + " with " + golem.links().size() + " sites");
        h.succeed();
    }

    /** Every unit of {@code item} in the companion's installed supplies drawer. */
    private static long supplies(CompanionGolem golem, net.minecraft.world.item.Item item) {
        var table = golem.workshop().table();
        long total = 0;
        if (table != null) for (int slot = ProjectTableEntity.GRID; slot < table.getContainerSize(); slot++)
            if (table.drawerPreview(slot).is(item)) total += table.drawerCount(slot);
        return total;
    }

    /** Give every free drawer group one unit of some other item, so an item without a group finds no room. */
    private static void fillGroups(ProjectTableEntity table, java.util.Set<net.minecraft.world.item.Item> keepOut) {
        var others = net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                .filter(item -> item != Items.AIR && !keepOut.contains(item) && new ItemStack(item).getMaxStackSize() == 64).iterator();
        while (!table.drawerFull()) table.depositDrawer(-1, new ItemStack(others.next()), false);
    }

    /** The cut's first gravel comes with the 32nd cut. */
    private static CobbleforgeEntity nearGravel(GameTestHelper h, BlockPos pos) {
        var forge = (CobbleforgeEntity) h.getLevel().getBlockEntity(pos);
        var progress = new CompoundTag();
        progress.putLong("forging", 31);
        var saved = new CompoundTag();
        saved.put("Progress", progress);
        forge.loadWithComponents(saved, h.getLevel().registryAccess());
        return forge;
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void anInstalledTableOrRefineryTakesTheCutBeforeAFullOldCargo(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = nearGravel(h, pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        var kit = golem.workshop();
        h.assertTrue(kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false) == 1, "fixture could not install a Project Table");
        // Old cargo stays where it is, and no longer blocks work while the table has room.
        for (int slot = 0; slot < kit.cargoSlots(); slot++) kit.cargo.setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
        assign(h, golem, pos);
        cut(h, golem, owner, forge, 4);
        h.assertTrue(supplies(golem, Items.COBBLESTONE) == 4 && supplies(golem, Items.GRAVEL) == 1
                        && count(golem, Items.COBBLESTONE) == 0 && count(golem, Items.DIRT) == 64 * kit.cargoSlots(),
                "the cut missed the table: " + supplies(golem, Items.COBBLESTONE) + " cobble, " + supplies(golem, Items.GRAVEL)
                        + " gravel in supplies, " + count(golem, Items.COBBLESTONE) + " cobble in cargo");
        h.assertTrue(golem.work().status == CompanionWork.Status.WORKING && forge.xp(FORGING) == 35
                && kit.skills.experience(GolemSkills.Discipline.MINING) == 4, "routing changed the status, the forge or the practice");

        // Upgrading to a Refinery keeps the supplies, and its table keeps taking the cut.
        h.assertTrue(kit.fit(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), false) == 1
                && kit.refinery() != null && kit.table() == kit.refinery().table(), "fixture could not upgrade to a Refinery");
        h.assertTrue(supplies(golem, Items.COBBLESTONE) == 4, "the upgrade lost the table's supplies");
        cut(h, golem, owner, forge, 1);
        h.assertTrue(supplies(golem, Items.COBBLESTONE) == 5 && count(golem, Items.COBBLESTONE) == 0, "the Refinery's supplies missed the cut");

        var saved = new CompoundTag();
        golem.saveWithoutId(saved);
        var copy = CompanionContent.TYPE.get().create(level);
        copy.load(saved);
        h.assertTrue(copy.workshop().refinery() != null && supplies(copy, Items.COBBLESTONE) == 5 && supplies(copy, Items.GRAVEL) == 1
                && count(copy, Items.DIRT) == 64 * kit.cargoSlots(), "a reload changed the supplies or the cargo");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aCutWithABonusLandsWholeAcrossSuppliesAndCargoOrNotAtAll(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = nearGravel(h, pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        var kit = golem.workshop();
        h.assertTrue(kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false) == 1, "fixture could not install a Project Table");
        var table = kit.table();
        // The table has a cobblestone group with room, but no group for the bonus gravel, and the cargo is full.
        table.depositDrawer(-1, new ItemStack(Items.COBBLESTONE), false);
        fillGroups(table, java.util.Set.of(Items.GRAVEL, Items.SAND));
        for (int slot = 0; slot < kit.cargoSlots(); slot++) kit.cargo.setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
        assign(h, golem, pos);
        noPocket(golem);
        for (int tick = 0; tick < 300; tick++) { golem.tickCount++; golem.workStep(level, owner); }
        h.assertTrue(forge.xp(FORGING) == 31 && golem.work().status == CompanionWork.Status.CARGO_FULL
                        && supplies(golem, Items.COBBLESTONE) == 1 && supplies(golem, Items.GRAVEL) == 0 && count(golem, Items.GRAVEL) == 0
                        && kit.skills.experience(GolemSkills.Discipline.MINING) == 0,
                "a cut that could not land whole stored part of itself or paid: forge " + forge.xp(FORGING) + ", "
                        + supplies(golem, Items.COBBLESTONE) + " cobble in supplies");

        // One free cargo slot: the cobblestone joins its group in the table and the gravel goes to cargo, together.
        kit.cargo.setStackInSlot(4, ItemStack.EMPTY);
        cut(h, golem, owner, forge, 1);
        h.assertTrue(supplies(golem, Items.COBBLESTONE) == 2 && count(golem, Items.COBBLESTONE) == 0
                        && count(golem, Items.GRAVEL) == 1 && supplies(golem, Items.GRAVEL) == 0
                        && kit.skills.experience(GolemSkills.Discipline.MINING) == 1,
                "the split cut landed wrong: " + supplies(golem, Items.COBBLESTONE) + " cobble in supplies, "
                        + count(golem, Items.GRAVEL) + " gravel in cargo");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void pickupsAndToolRepairsUseTheInstalledSuppliesToo(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 2, 2));
        var owner = owner(h, at.south());
        var golem = companion(h, owner, at, true, false);
        var kit = golem.workshop();
        var bare = companion(h, owner, at.east(), true, false);
        var ingots = new ItemStack(Items.IRON_INGOT, 5);
        h.assertTrue(bare.workshop().stow(ingots.copy(), false).isEmpty() && count(bare, Items.IRON_INGOT) == 5,
                "a companion without a table no longer stows into its cargo");
        h.assertTrue(kit.fit(new ItemStack(ProjectTableContent.ITEM.get()), false) == 1, "fixture could not install a Project Table");
        h.assertTrue(kit.stow(ingots.copy(), true).isEmpty() && supplies(golem, Items.IRON_INGOT) == 0 && count(golem, Items.IRON_INGOT) == 0,
                "a simulated pickup stored something");
        h.assertTrue(kit.stow(ingots.copy(), false).isEmpty() && supplies(golem, Items.IRON_INGOT) == 5 && count(golem, Items.IRON_INGOT) == 0,
                "a pickup missed the installed supplies");

        var worn = kit.tool().copy();
        worn.setDamageValue(worn.getMaxDamage() - 1);
        kit.gear.setStackInSlot(CompanionWorkshop.TOOL, worn);
        var core = OmniTool.core(worn);
        kit.table().depositDrawer(-1, new ItemStack(core, 2), false);
        golem.tickCount = 20;
        kit.tick(level);
        h.assertTrue(kit.tool().getDamageValue() < worn.getDamageValue() && supplies(golem, core) == 1,
                "the companion did not mend its Omni-Tool from its supplies");
        h.succeed();
    }

    /** The rank-one supply table a fresh companion's pocket draws from, with each find's count (MiningSkill.supply). */
    private static java.util.Map<net.minecraft.world.item.Item, Integer> firstRankPockets() {
        return java.util.Map.of(Items.COAL, 3, Items.ANDESITE, 3, Items.FLINT, 3, Items.IRON_NUGGET, 4,
                com.simibubi.create.AllItems.COPPER_NUGGET.get(), 4, com.simibubi.create.AllItems.ZINC_NUGGET.get(), 4);
    }

    /** Everything in the companion's cargo that a Cobbleforge cut itself does not drop. */
    private static java.util.List<ItemStack> finds(CompanionGolem golem) {
        var out = new java.util.ArrayList<ItemStack>();
        var cargo = golem.workshop().cargo;
        for (int slot = 0; slot < cargo.getSlots(); slot++) {
            var stack = cargo.getStackInSlot(slot);
            if (!stack.isEmpty() && !stack.is(Items.COBBLESTONE) && !stack.is(Items.GRAVEL) && !stack.is(Items.SAND) && !stack.is(Items.DIRT))
                out.add(stack);
        }
        return out;
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aCompanionsFirstMineralPocketTurnsUpWithinTwelveCutsIntoItsStorage(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        var skills = golem.workshop().skills;
        assign(h, golem, pos);
        int cuts = 0;
        while (cuts < 12 && finds(golem).isEmpty()) { cut(h, golem, owner, forge, 1); cuts++; }
        var found = finds(golem);
        h.assertTrue(found.size() == 1, "no pocket within twelve cuts, as a player's first is guaranteed: " + found);
        var gift = found.getFirst();
        h.assertTrue(firstRankPockets().getOrDefault(gift.getItem(), -1) == gift.getCount(),
                "the pocket is not from the player's rank-one supply table: " + gift);
        var ledger = skills.ledger(MiningSkill.GOLEM_POCKETS);
        h.assertTrue(ledger.found() && ledger.dry() == 0 && golem.work().pocket == null, "the find was not recorded: " + ledger);
        h.assertTrue(count(golem, Items.COBBLESTONE) == cuts && skills.experience(GolemSkills.Discipline.MINING) == cuts,
                "a pocket changed the cut or the practice");
        h.assertTrue(owner.totalExperience == 0 && MiningSkill.marks(owner) == 0, "a golem pocket paid the player");

        // The ledger outlives a reload; the next guarantee is the player's longer one after a first find.
        var saved = new CompoundTag();
        golem.saveWithoutId(saved);
        var copy = CompanionContent.TYPE.get().create(level);
        copy.load(saved);
        h.assertTrue(copy.workshop().skills.ledger(MiningSkill.GOLEM_POCKETS).equals(ledger), "a reload lost the pocket ledger");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aHeldStrokeKeepsItsPocketAndStoresItWholeExactlyOnce(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        var kit = golem.workshop();
        // Eleven dry strokes: the twelfth is the guaranteed first find.
        kit.skills.record(MiningSkill.GOLEM_POCKETS, new GolemSkills.Ledger(false, 11));
        for (int slot = 0; slot < kit.cargoSlots(); slot++) kit.cargo.setStackInSlot(slot, new ItemStack(Items.DIRT, 64));
        assign(h, golem, pos);
        for (int tick = 0; tick < 300; tick++) { golem.tickCount++; golem.workStep(level, owner); }
        var held = golem.work().pocket;
        h.assertTrue(held != null && held.found() && golem.work().status == CompanionWork.Status.CARGO_FULL && forge.xp(FORGING) == 0,
                "the stroke did not hold its guaranteed pocket");
        var gift = held.gift().copy();

        // Room for the cobblestone alone: the stroke still waits, with the same roll, and the ledger is untouched.
        kit.cargo.setStackInSlot(4, ItemStack.EMPTY);
        for (int tick = 0; tick < 100; tick++) { golem.tickCount++; golem.workStep(level, owner); }
        h.assertTrue(forge.xp(FORGING) == 0 && golem.work().pocket == held && count(golem, Items.COBBLESTONE) == 0
                        && kit.skills.ledger(MiningSkill.GOLEM_POCKETS).equals(new GolemSkills.Ledger(false, 11))
                        && kit.skills.experience(GolemSkills.Discipline.MINING) == 0,
                "a stroke without room for its pocket stored part of itself, re-rolled or advanced the ledger");

        kit.cargo.setStackInSlot(5, ItemStack.EMPTY);
        cut(h, golem, owner, forge, 1);
        var found = finds(golem);
        h.assertTrue(found.size() == 1 && ItemStack.matches(found.getFirst(), gift) && count(golem, Items.COBBLESTONE) == 1,
                "the held pocket did not land with its cut: " + found + " for " + gift);
        h.assertTrue(kit.skills.ledger(MiningSkill.GOLEM_POCKETS).equals(new GolemSkills.Ledger(true, 0)) && golem.work().pocket == null
                && kit.skills.experience(GolemSkills.Discipline.MINING) == 1, "the stored pocket was not recorded once");
        h.assertTrue(owner.totalExperience == 0, "a golem pocket paid Minecraft XP");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aBlockedMineralRollSurvivesRemovingItsSiteAndPackingWithoutKeepingLinks(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        assign(h, golem, pos);
        // A two-flint find is distinctive. A fresh rank-one roll could only make three.
        var gift = new ItemStack(Items.FLINT, 2);
        golem.work().pocket = new MiningSkill.GolemPocket(gift, new GolemSkills.Ledger(true, 0));
        for (int i = 0; i < golem.workshop().cargoSlots(); i++)
            golem.workshop().cargo.setStackInSlot(i, new ItemStack(Items.STONE, 64));
        for (int tick = 0; tick < 60; tick++) { golem.tickCount++; golem.workStep(level, owner); }
        h.assertTrue(golem.work().status == CompanionWork.Status.CARGO_FULL && golem.unlink(0), "expected a blocked forge");
        var saved = new CompoundTag();
        golem.saveWithoutId(saved);
        golem.load(saved);
        assign(h, golem, pos);
        for (int tick = 0; tick < 60; tick++) { golem.tickCount++; golem.workStep(level, owner); }
        h.assertTrue(golem.work().pocket != null && ItemStack.matches(gift, golem.work().pocket.gift())
                && forge.xp(FORGING) == 0, "relink changed an unpaid roll");
        var restored = CompanionContent.TYPE.get().create(level);
        restored.moveTo(pos.east(), 0, 0);
        restored.deploy(owner, golem.packedSnapshot());
        h.assertTrue(restored.links().isEmpty(), "packing kept a world-space destination");
        restored.workshop().cargo.setStackInSlot(0, ItemStack.EMPTY);
        restored.workshop().cargo.setStackInSlot(1, ItemStack.EMPTY);
        assign(h, restored, pos);
        cut(h, restored, owner, forge, 1);
        h.assertTrue(count(restored, Items.FLINT) == 2 && count(restored, Items.COBBLESTONE) == 1
                && restored.workshop().skills.experience(GolemSkills.Discipline.MINING) == 1
                && restored.work().pocket == null, "packing discarded or duplicated the roll");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aLinkedPotThenForgeThenUnloadThenPotAgain(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, true);
        var kit = golem.workshop();
        h.assertTrue(kit.fit(new ItemStack(GardenContent.GARDENER_ITEM.get()), false) == 1, "Gardener fitting refused");
        var site = pos.east().north();
        level.setBlockAndUpdate(site, GardenContent.CROP_POT.get().defaultBlockState());
        var pot = (GardenPotEntity) level.getBlockEntity(site);
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 2, 3));
        h.assertTrue(table.feedMatrices(new ItemStack(ProjectTableContent.STORAGE_MATRIX.get(), 2)) == 2,
                "fixture could not add room for a full delivery");
        owner.setItemInHand(InteractionHand.MAIN_HAND, OmniToolGameTests.fresh());
        owner.setShiftKeyDown(true);
        for (var at : java.util.List.of(site, pos, table.getBlockPos())) {
            golem.mobInteract(owner, InteractionHand.MAIN_HAND);
            h.assertTrue(CompanionWork.selected(owner) == golem, "could not select golem for " + at);
            shiftUse(owner, at);
            h.assertTrue(golem.links().stream().anyMatch(link -> link.pos.equals(at)),
                    "could not link " + level.getBlockState(at) + " at " + at + " with " + owner.getMainHandItem()
                    + ", selection still active " + (CompanionWork.selected(owner) != null));
        }
        h.assertTrue(golem.links().size() == 3 && !kit.gardening && !golem.compressing(),
                "could not link all three sites without ambient work");
        pot.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.WHEAT, 5));
        golem.tickCount++;
        golem.workStep(level, owner);
        h.assertTrue(!pot.hasOutputs() && count(golem, Items.WHEAT) == 5, "ready pot did not take priority");
        cut(h, golem, owner, forge, 1);
        h.assertTrue(count(golem, Items.COBBLESTONE) == 1, "the golem did not mine between harvests");
        for (int i = 0; i < kit.cargoSlots(); i++)
            if (kit.cargo.getStackInSlot(i).isEmpty()) kit.cargo.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
        int dirt = count(golem, Items.DIRT);
        pot.inventory().setStackInSlot(GardenPotEntity.OUT, new ItemStack(Items.CARROT, 4));
        for (int tick = 0; tick < 1000 && pot.hasOutputs(); tick++) {
            golem.tickCount++;
            golem.workStep(level, owner);
        }
        h.assertTrue(!pot.hasOutputs() && count(golem, Items.CARROT) == 4
                && table.availableSupply(new ItemStack(Items.WHEAT)) == 5
                && table.availableSupply(new ItemStack(Items.DIRT)) == dirt
                && table.availableSupply(new ItemStack(Items.COBBLESTONE)) == forge.xp(FORGING),
                "unloading and resuming lost, duplicated or stranded supplies");
        level.setBlockAndUpdate(site, Blocks.AIR.defaultBlockState());
        cut(h, golem, owner, forge, 1);
        h.assertTrue(golem.links().size() == 2 && golem.work().site == CompanionWork.COBBLEFORGE,
                "a missing pot dropped the rest of the round");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void twoLinkedForgesTakeTurnsInFourCutBatches(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var second = pos.east(2);
        level.setBlockAndUpdate(second, StartContent.COBBLEFORGE.get().defaultBlockState());
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        assign(h, golem, pos);
        assign(h, golem, second);
        var a = (CobbleforgeEntity) level.getBlockEntity(pos);
        var b = (CobbleforgeEntity) level.getBlockEntity(second);
        cut(h, golem, owner, a, 4);
        h.assertTrue(b.xp(FORGING) == 0, "moved to the next forge before finishing a batch");
        cut(h, golem, owner, b, 4);
        h.assertTrue(a.xp(FORGING) == 4, "a busy first forge monopolized work");
        cut(h, golem, owner, a, 1);
        h.assertTrue(b.xp(FORGING) == 4, "did not cycle back to the first forge");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void fullCompanionCanCompressInPlaceAndKeepMining(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        assign(h, golem, pos);
        var kit = golem.workshop();
        for (int i = 0; i < kit.cargoSlots(); i++) kit.cargo.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
        noPocket(golem);
        golem.toggleCompression();
        cut(h, golem, owner, forge, 1);
        var packed = ResourceCompression.compress(new ItemStack(Items.DIRT));
        h.assertTrue(count(golem, packed.getItem()) == 64 && count(golem, Items.DIRT) == 0
                && count(golem, Items.COBBLESTONE) == 1, "compression failed to free room for the unpaid stroke");
        var deployed = CompanionContent.TYPE.get().create(level);
        deployed.deploy(owner, golem.packedSnapshot());
        h.assertTrue(deployed.compressing() && deployed.links().isEmpty() && count(deployed, packed.getItem()) == 64,
                "packing lost compression settings, packed cargo, or retained location bindings");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void legacyJobSurvivesMigrationAndHeldPocketSurvivesDelivery(GameTestHelper h) {
        var level = h.getLevel();
        var pos = forge(h);
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = owner(h, pos);
        var golem = companion(h, owner, pos.east(), true, false);
        var saved = new CompoundTag();
        golem.saveWithoutId(saved);
        var legacy = new CompoundTag();
        legacy.putString("Site", "cobbleforge");
        legacy.putString("Dimension", level.dimension().location().toString());
        legacy.putLong("Pos", pos.asLong());
        saved.put("CompanionWork", legacy);
        golem.load(saved);
        h.assertTrue(golem.links().size() == 1 && golem.work().pos.equals(pos), "old single-site job did not migrate");
        for (int i = 0; i < golem.workshop().cargoSlots(); i++)
            golem.workshop().cargo.setStackInSlot(i, new ItemStack(Items.STONE, 64));
        golem.work().pocket = new MiningSkill.GolemPocket(new ItemStack(Items.FLINT, 2), new GolemSkills.Ledger(true, 0));
        for (int tick = 0; tick < 200; tick++) {
            golem.tickCount++;
            golem.workStep(level, owner);
        }
        h.assertTrue(golem.work().status == CompanionWork.Status.CARGO_FULL && forge.xp(FORGING) == 0,
                "failed to hold the full cut for storage");
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(5, 2, 3));
        golem.assign(new CompanionWork(CompanionWork.TABLE, level.dimension(), table.getBlockPos()));
        var next = new CompoundTag();
        golem.saveWithoutId(next);
        var copy = CompanionContent.TYPE.get().create(level);
        copy.load(next);
        h.assertTrue(copy.links().size() == 2 && copy.work().pocket != null && copy.work().pocket.gift().getCount() == 2,
                "reload rerolled or forgot the held stroke");
        cut(h, copy, owner, forge, 1);
        // A base table accepts four stacks of stone. Keep the rest on board through the return trip.
        h.assertTrue(table.availableSupply(new ItemStack(Items.STONE)) == 256 && count(copy, Items.STONE) == 320
                && count(copy, Items.FLINT) == 2
                && count(copy, Items.COBBLESTONE) == 1 && copy.work().pocket == null, "failed to resume exactly once");
        h.succeed();
    }
}
