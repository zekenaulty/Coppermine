package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Owner-directed work and nearby tasks. Assigned pots share the same single-action transaction as Garden. */
final class CompanionFieldwork {
    private static final int SHOT_HEAT = 200, MINE_HEAT = 100;
    // The first 63 cells are the Manhattan radius-three neighbourhood.
    private static final int NEAR = 63, SCAN_BUDGET = 48;
    private static final double POT_REACH = 2.6;
    private final CompanionGolem golem;
    private final CompanionWorkshop kit;
    private int nextStrike, scanCursor;
    private boolean mining, blocked;
    private BlockPos miningTarget;
    private BlockState minedState;
    private float miningWork;
    private BlockPos heldPot;
    private HarvestSkill.GolemFind heldFind;
    private BlockState heldPlant;

    CompanionFieldwork(CompanionGolem golem) {
        this.golem = golem;
        kit = golem.workshop();
    }

    boolean mining() { return mining; }
    void toggleMining() { setMining(!mining); }
    void setMining(boolean enabled) {
        mining = enabled;
        miningTarget = null;
        miningWork = 0;
    }

    private boolean active(ServerLevel level, ServerPlayer owner) {
        return owner != null && owner.getUUID().equals(golem.operator()) && owner.level() == level
                && golem.level() == level && owner.isAlive() && !owner.isSpectator() && !HubContent.isHub(level);
    }

    private static boolean loaded(ServerLevel level, BlockPos a, BlockPos b) {
        return level.hasChunksAt(new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ())),
                new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ())));
    }

    private boolean threat(ServerPlayer owner, LivingEntity target) {
        return target instanceof Enemy && target.isAlive() && target.level() == owner.level()
                && target.distanceToSqr(owner) < 64 && !owner.isAlliedTo(target)
                && loaded(owner.serverLevel(), golem.blockPosition(), target.blockPosition());
    }

    boolean defend(ServerPlayer owner) {
        var level = owner.serverLevel();
        if (!active(level, owner) || golem.distanceToSqr(owner) > 100) return false;
        LivingEntity enemy = owner.getLastHurtByMob();
        if (!threat(owner, enemy) || owner.tickCount - owner.getLastHurtByMobTimestamp() > 120) {
            enemy = level.getNearestEntity(level.getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(7),
                    mob -> threat(owner, mob)), TargetingConditions.forNonCombat().range(10),
                    golem, golem.getX(), golem.getY(), golem.getZ());
        }
        if (enemy == null) return false;
        golem.getLookControl().setLookAt(enemy);
        double distance = golem.distanceToSqr(enemy);
        if ((enemy instanceof AbstractSkeleton || enemy instanceof Creeper) && distance <= 144
                && golem.hasLineOfSight(enemy) && (golem.tickCount < nextStrike || kit.spendHeat(SHOT_HEAT))) {
            golem.getNavigation().stop();
            if (golem.tickCount >= nextStrike) {
                nextStrike = golem.tickCount + 20;
                beam(level, enemy.getEyePosition());
                if (enemy.hurt(golem.damageSources().mobAttack(golem), (float) (8 * golem.strike(enemy))))
                    kit.skills.award(GolemSkills.Discipline.GUARDING, 3);
            }
            return true;
        }
        if (distance >= 3.25 || !golem.hasLineOfSight(enemy)) {
            if (!golem.rotorFlying()) golem.navigate(enemy.blockPosition(), 1.23);
            return true;
        }
        golem.getNavigation().stop();
        if (golem.tickCount < nextStrike) return true;
        nextStrike = golem.tickCount + Math.max(10, Math.round(20 / (1 + kit.skills.speedBonus(GolemSkills.Discipline.GUARDING))));
        golem.swing(InteractionHand.MAIN_HAND);
        var tool = kit.tool();
        var attack = golem.getAttribute(Attributes.ATTACK_DAMAGE);
        boolean armed = OmniTool.is(tool) && !OmniTool.broken(tool) && attack != null;
        double base = attack == null ? 0 : attack.getBaseValue();
        boolean hit;
        if (attack != null) attack.setBaseValue((base + (armed ? OmniTool.attack(tool) : 0)) * golem.strike(enemy));
        try { hit = golem.doHurtTarget(enemy); }
        finally { if (attack != null) attack.setBaseValue(base); }
        if (hit) {
            kit.skills.award(GolemSkills.Discipline.GUARDING, 3);
            if (armed) kit.gear.setStackInSlot(CompanionWorkshop.TOOL, OmniTool.golemCombatWear(tool, level));
        }
        return true;
    }

    private void beam(ServerLevel level, Vec3 target) {
        var start = golem.getEyePosition();
        var delta = target.subtract(start);
        int steps = Math.clamp((int) (delta.length() * 3), 2, 32);
        for (int i = 0; i <= steps; i++) {
            var at = start.add(delta.scale((double) i / steps));
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
        level.playSound(null, golem.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.NEUTRAL, .4f, 1.8f);
    }

    /** Recheck the block after protection callbacks, which can cancel or replace it. */
    private boolean mayBreak(ServerPlayer owner, ServerLevel level, BlockPos at, BlockState state) {
        return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, at, state, owner)).isCanceled()
                && level.hasChunkAt(at) && level.getBlockState(at).equals(state);
    }

    /** Storage was checked before changing the world. Keep the drops even if a neighbour callback filled a slot. */
    private void storeDrops(List<ItemStack> drops) {
        if (!kit.deposit(drops, false)) for (var stack : drops) if (!stack.isEmpty()) golem.spawnAtLocation(stack);
    }

    /** The owner points the laser. Both the aim ray and the beam stay in loaded chunks. */
    boolean mine(ServerPlayer owner, ServerLevel level) {
        if (!mining || !active(level, owner) || !OmniTool.can(kit.tool(), OmniTool.Function.MINING)) return false;
        var end = owner.getEyePosition().add(owner.getViewVector(1).scale(8));
        if (!loaded(level, owner.blockPosition(), BlockPos.containing(end))) return false;
        var hit = owner.pick(8, 1, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return false;
        var at = block.getBlockPos();
        if (at.distToCenterSqr(golem.position()) > 64 || !loaded(level, golem.blockPosition(), at)
                || !IntegrationContent.mayModify(owner, at, InteractionHand.MAIN_HAND)) return false;
        var state = level.getBlockState(at);
        var tool = kit.tool();
        float hardness = state.getDestroySpeed(level, at);
        var function = OmniTool.functionFor(tool, state);
        if (state.isAir() || state.hasBlockEntity() || hardness < 0 || function == null
                || !state.canEntityDestroy(level, at, golem) || !tool.isCorrectToolForDrops(state)
                || !golem.sees(level, Vec3.atCenterOf(at), at) || !kit.canSpendHeat(MINE_HEAT)) return false;
        if (!at.equals(miningTarget) || state != minedState) {
            miningTarget = at.immutable();
            minedState = state;
            miningWork = 0;
        }
        miningWork += 10 * tool.getDestroySpeed(state);
        if (miningWork < Math.max(1, hardness * 30)) return true;
        var drops = Block.getDrops(state, level, at, null, golem, tool);
        if (!kit.deposit(drops, true)) return false;
        miningTarget = null;
        boolean placed = MiningSkill.isPlaced(level, at);
        if (!mayBreak(owner, level, at, state) || kit.tool() != tool || !kit.canSpendHeat(MINE_HEAT)
                || !level.destroyBlock(at, false, golem)) return false;
        MiningSkill.clearPlacedPlantOrBlock(level, at, state);
        kit.spendHeat(MINE_HEAT);
        storeDrops(drops);
        beam(level, Vec3.atCenterOf(at));
        var used = placed ? OmniTool.golemWear(tool, level, function, 1) : OmniTool.golemUse(tool, level, function, 1);
        kit.gear.setStackInSlot(CompanionWorkshop.TOOL, used);
        if (!placed) kit.skills.award(GolemSkills.Discipline.SALVAGE, 1);
        return true;
    }

    /** Check nearby cells first and a sliding slice out to six blocks. Try to reach at most one destination per decision. */
    boolean garden(ServerPlayer owner, ServerLevel level) {
        if (!kit.gardening || !kit.hasProfession(CompanionWorkshop.GARDENER) || !active(level, owner)) return false;
        var here = golem.blockPosition();
        BlockPos destination = null;
        for (int n = 0; n < NEAR + SCAN_BUDGET; n++) {
            int index = n < NEAR ? n : NEAR + scanCursor;
            if (n >= NEAR) scanCursor = (scanCursor + 1) % (CompanionGolem.SCAN.size() - NEAR);
            var at = here.offset(CompanionGolem.SCAN.get(index));
            if (at.distToCenterSqr(owner.position()) >= 64 || !level.isLoaded(at)) continue;
            var state = level.getBlockState(at);
            var pot = state.hasBlockEntity() && level.getBlockEntity(at) instanceof GardenPotEntity p ? p : null;
            boolean ripe = !state.hasBlockEntity() && state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state);
            if (!ripe && (pot == null || !potNeedsWork(pot))) continue;
            if (!IntegrationContent.mayModify(owner, at, InteractionHand.MAIN_HAND)) continue;
            if (golem.getEyePosition().distanceToSqr(Vec3.atCenterOf(at)) > POT_REACH * POT_REACH) {
                if (destination == null) destination = at;
                continue;
            }
            if (!loaded(level, here, at) || !golem.sees(level, Vec3.atCenterOf(at), at)) continue;
            if (pot != null && tendPot(level, pot)) return true;
            if (ripe && harvestCrop(owner, level, at, state, (CropBlock) state.getBlock())) return true;
        }
        if (destination != null && level.hasChunksAt(here.offset(-25, -1, -25), here.offset(25, 1, 25))) {
            for (var side : Direction.Plane.HORIZONTAL) {
                var path = golem.getNavigation().createPath(destination.relative(side), 0);
                if (path != null && path.canReach()) {
                    golem.getNavigation().moveTo(path, 1.1);
                    return true;
                }
            }
        }
        return compost();
    }

    /** An explicit link acts on this pot only, regardless of the optional Garden sweep around the owner. */
    boolean workPot(ServerPlayer owner, ServerLevel level, GardenPotEntity pot) {
        blocked = false;
        if (owner == null || !owner.getUUID().equals(golem.operator()) || golem.level() != level
                || !owner.isAlive() || owner.isSpectator() || HubContent.isHub(level)
                || !kit.hasProfession(CompanionWorkshop.GARDENER)) return false;
        var at = pot.getBlockPos();
        var center = Vec3.atCenterOf(at);
        if (golem.getEyePosition().distanceToSqr(center) > POT_REACH * POT_REACH
                || !loaded(level, golem.blockPosition(), at) || level.getBlockEntity(at) != pot
                || !IntegrationContent.mayWorkAt(owner, level, at)
                || !golem.sees(level, center, at)) return false;
        return potNeedsWork(pot) && tendPot(level, pot);
    }

    boolean blocked() { return blocked; }

    /** Cheap work hints for the route planner without cloning a whole drawer for every linked pot. */
    private boolean available(Item item) {
        var plain = new ItemStack(item);
        if (kit.table() != null && kit.table().availableSupply(plain) > 0) return true;
        for (int i = 0; i < kit.cargoSlots(); i++)
            if (ItemStack.isSameItemSameComponents(plain, kit.cargo.getStackInSlot(i))) return true;
        return false;
    }

    boolean potNeedsWork(GardenPotEntity pot) {
        if (!kit.hasProfession(CompanionWorkshop.GARDENER)) return false;
        if (pot.hasOutputs()) return true;
        if (pot.needsReplant()) return false;
        if (pot.ready()) return true;
        var plant = pot.intendedPlant();
        if (plant.isEmpty()) return false;
        if (!pot.planted() && available(plant.getItem())) return true;
        var soils = GardenPotEntity.needs(plant).soils();
        if (!soils.contains(GardenPotEntity.soilOf(pot.soil())))
            for (var soil : soils) for (var sample : Ingredient.of(soil.tag).getItems())
                if (available(sample.getItem())) return true;
        return canWater(pot) || pot.canGrow() && available(Items.BONE_MEAL);
    }

    private int spareWater() {
        return kit.refinery() == null ? 0
                : Math.max(0, kit.refinery().water.getFluidAmount() - AdvancedRefineryEntity.OPERATING);
    }

    private boolean canWater(GardenPotEntity pot) {
        return pot.usesWater() && pot.waterRoom() > 0 && (spareWater() > 0
                || kit.basin.getFluid().is(Fluids.WATER)
                || pot.waterRoom() == GardenPotEntity.WATER_CAPACITY && available(Items.WATER_BUCKET));
    }

    private boolean tendPot(ServerLevel level, GardenPotEntity pot) {
        blocked = false;
        if (pot.hasOutputs()) {
            if (!kit.deposit(pot.outputs(), false)) { blocked = true; return false; }
            pot.takeOutputs();
            kit.skills.award(GolemSkills.Discipline.GARDENING, 1);
            return true;
        }
        if (pot.needsReplant()) return false;
        if (pot.ready()) return harvestPot(level, pot);
        var plant = pot.intendedPlant();
        if (plant.isEmpty()) return false;
        var soils = GardenPotEntity.needs(plant).soils();
        if (!soils.contains(GardenPotEntity.soilOf(pot.soil()))) {
            for (var soil : soils) {
                var wanted = Ingredient.of(soil.tag);
                var paid = kit.exchangeSoil(wanted, pot.soil());
                if (!paid.isEmpty()) {
                    pot.takeSoil();
                    pot.setSoil(paid);
                    return true;
                }
                // The new soil is in stock but there was no room for the old one.
                for (var sample : wanted.getItems()) if (available(sample.getItem())) blocked = true;
            }
            if (blocked) return false;
        }
        var stock = kit.stock();
        if (!pot.planted() && pot.accepts(plant) && available(plant.getItem())
                && stock.transform(List.of(Ingredient.of(plant.getItem())), List.of(), false))
            return pot.plant(new ItemStack(plant.getItem()));
        if (canWater(pot)) {
            int spare = spareWater();
            var tank = spare > 0 ? kit.refinery().water : kit.basin;
            if (tank.getFluid().is(Fluids.WATER)) {
                int amount = pot.pour(spare > 0 ? spare : tank.getFluidAmount());
                tank.drain(amount, IFluidHandler.FluidAction.EXECUTE);
                return amount > 0;
            }
            if (stock.transform(List.of(Ingredient.of(Items.WATER_BUCKET)), List.of(), false)) {
                pot.pour(GardenPotEntity.WATER_CAPACITY);
                return true;
            }
        }
        if (pot.canGrow() && available(Items.BONE_MEAL) && stock.transform(List.of(Ingredient.of(Items.BONE_MEAL)), List.of(), false)) {
            pot.boneMeal();
            kit.skills.award(GolemSkills.Discipline.GARDENING, 1);
            return true;
        }
        return false;
    }

    private boolean harvestPot(ServerLevel level, GardenPotEntity pot) {
        var drops = new ArrayList<>(pot.rollHarvest(level));
        var function = pot.tree() ? OmniTool.Function.SHEARING : OmniTool.Function.TILLING;
        var tool = kit.tool();
        HarvestSkill.GolemFind find = null;
        if (OmniTool.can(tool, function)) {
            var sapling = GardenPotEntity.plantBlockOf(pot.plant());
            var bonus = pot.tree() && sapling != null ? new ItemStack(GardenPotEntity.leavesFor(sapling), 2)
                    : GardenerGolemEntity.mainProduce(drops, pot.plant()).copyWithCount(1);
            if (!bonus.isEmpty()) {
                drops.add(bonus);
                var state = pot.harvestState();
                if (!pot.getBlockPos().equals(heldPot) || heldPlant != state) {
                    heldPot = pot.getBlockPos();
                    heldPlant = state;
                    heldFind = HarvestSkill.golemFind(kit.skills, golem.getRandom(), tool, state);
                }
                find = heldFind;
            }
        }
        if (!kit.deposit(find == null ? drops : find.with(drops), false)) { blocked = true; return false; }
        pot.harvested();
        if (find != null) {
            find.commit(kit.skills);
            if (find.found()) Copperline.ring(level, pot.getBlockPos(), 1.25f);
            kit.gear.setStackInSlot(CompanionWorkshop.TOOL, OmniTool.golemUse(tool, level, function, 1));
        }
        heldPot = null;
        heldFind = null;
        kit.skills.award(pot.tree() ? GolemSkills.Discipline.WOODCUTTING : GolemSkills.Discipline.GARDENING, 1);
        return true;
    }

    private boolean harvestCrop(ServerPlayer owner, ServerLevel level, BlockPos at, BlockState state, CropBlock crop) {
        var seed = crop.getCloneItemStack(level, at, state);
        var drops = new ArrayList<>(Block.getDrops(state, level, at, null, golem, kit.tool()));
        for (var stack : drops) if (!stack.isEmpty() && ItemStack.isSameItem(stack, seed)) {
            stack.shrink(1);
            if (!kit.deposit(drops, true) || !mayBreak(owner, level, at, state)
                    || !level.setBlockAndUpdate(at, crop.getStateForAge(0))) return false;
            storeDrops(drops);
            kit.skills.award(GolemSkills.Discipline.GARDENING, 1);
            return true;
        }
        return false;
    }

    private boolean compost() {
        if (!available(Items.GRAVEL)) return false;
        var stock = kit.stock();
        var view = stock.view();
        if (view.countItem(Items.DIRT) >= GardenerGolemEntity.DIRT_TARGET) return false;
        var counts = new HashMap<Item, Integer>();
        var needs = new ArrayList<Ingredient>();
        for (int i = 0; i < view.drawerSlots() && needs.size() < GardenerGolemEntity.COMPOST_PER_DIRT; i++) {
            int slot = ProjectTableEntity.GRID + i;
            var sample = view.drawerPreview(slot);
            if (sample.isEmpty() || ComposterBlock.COMPOSTABLES.getFloat(sample.getItem()) <= 0
                    || !ItemStack.isSameItemSameComponents(sample, new ItemStack(sample.getItem()))) continue;
            int held = counts.getOrDefault(sample.getItem(), 0);
            int free = GardenerGolemEntity.RESERVE - held;
            int count = view.automationCount(slot);
            counts.put(sample.getItem(), held + Math.min(count, free));
            for (int n = free; n < count && needs.size() < GardenerGolemEntity.COMPOST_PER_DIRT; n++)
                needs.add(Ingredient.of(sample.getItem()));
        }
        if (needs.size() < GardenerGolemEntity.COMPOST_PER_DIRT) return false;
        needs.add(Ingredient.of(Items.GRAVEL));
        if (!stock.transform(needs, List.of(new ItemStack(Items.DIRT)), false)) return false;
        kit.skills.award(GolemSkills.Discipline.GARDENING, 1);
        return true;
    }
}
