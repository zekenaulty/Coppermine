package dev.zythis.coppermine;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import java.util.ArrayDeque;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Operator-only observer and fixtures for a generated village in a disposable server. */
@EventBusSubscriber(modid="coppermine")
public final class SettlementLifeProbe {
    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("copper_village_life").requires(source -> source.hasPermission(4))
            .then(Commands.argument("phase", StringArgumentType.word()).executes(c -> {
                var level = c.getSource().getLevel();
                var center = BlockPos.containing(c.getSource().getPosition());
                String result = examine(level, center, StringArgumentType.getString(c, "phase"));
                c.getSource().sendSuccess(() -> Component.literal("VILLAGE_LIFE " + level.dimension().location() + " " + result), false);
                return 1;
            })));
    }

    private static String examine(ServerLevel level, BlockPos center, String phase) {
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ExplorationSites.STRUCTURE);
        var start = level.getChunkAt(center).getStartForStructure(structure);
        if (start == null || !start.isValid()) throw new IllegalArgumentException("Stand at a village's survey center");
        var bounds = start.getBoundingBox();
        var area = AABB.of(bounds);
        var residents = level.getEntitiesOfClass(Villager.class, area);
        if (residents.isEmpty()) throw new IllegalStateException("Wait for entity-ticking chunks");
        var fitter = residents.stream().filter(v -> v.getVillagerData().getProfession() == LineFitter.JOB.get()).findFirst().orElseThrow();
        var poi = level.getPoiManager();
        var vise = poi.getInRange(h -> h.is(LineFitter.SITE.getKey()), center, 64, PoiManager.Occupancy.ANY).findFirst().orElseThrow().getPos();
        var bell = poi.getInRange(h -> h.is(PoiTypes.MEETING), center, 64, PoiManager.Occupancy.ANY).findFirst().orElseThrow().getPos();
        var heads = poi.getInRange(h -> h.is(PoiTypes.HOME), center, 80, PoiManager.Occupancy.ANY).map(r -> r.getPos()).toList();
        var offers = fitter.getOffers();
        if (offers.isEmpty() || heads.size() < 2) throw new IllegalStateException("Missing beds or trades");
        var shaftOffer = offers.stream().filter(offer -> com.simibubi.create.AllBlocks.SHAFT.isIn(offer.getResult())).findFirst().orElseThrow();
        if (phase.equals("trade")) {
            var pay = shaftOffer.getCostA().copy();
            if (!shaftOffer.take(pay, ItemStack.EMPTY) || !pay.isEmpty()) throw new IllegalStateException("Unexpected shaft sale price");
            fitter.notifyTrade(shaftOffer);
            for (var v : residents) v.getInventory().addItem(new ItemStack(Items.BREAD, 12));
        } else if (phase.equals("pair")) {
            var near = BlockPos.findClosestMatch(center.above(), 16, 3, p -> walkable(level,p)
                && level.getBlockState(p.below()).is(net.minecraft.world.level.block.Blocks.DIRT_PATH)
                && walkable(level,p.east())).orElseThrow();
            var pair = residents.stream().filter(v -> !v.isBaby()).limit(2).toList();
            for (int i=0;i<pair.size();i++) {
                var v=pair.get(i);
                v.teleportTo(near.getX()+.5+i,near.getY(),near.getZ()+.5);
                v.getInventory().addItem(new ItemStack(Items.BREAD, 12));
            }
        } else if (!phase.equals("observe")) throw new IllegalArgumentException("Use observe, pair or trade");
        int jobs = 0, homes = 0, children = 0;
        for (var v : residents) {
            if (v.getBrain().getMemory(MemoryModuleType.HOME).isPresent()) homes++;
            if (v.getBrain().getMemory(MemoryModuleType.JOB_SITE).isPresent()) jobs++;
            if (v.isBaby()) children++;
        }
        var local = fitter.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(GlobalPos::pos).filter(vise::equals).isPresent();
        var node = fitter.getNavigation().createPath(bell, 1);
        long reachableBeds = heads.stream().filter(p -> {
            var path = fitter.getNavigation().createPath(p, 1);
            return path != null && path.canReach();
        }).count();
        return "walkableFrontages=" + reachFrontages(level,start,center) + " center=" + center.toShortString() + " villagers=" + residents.size() + " children=" + children
            + " homeClaims=" + homes + " jobClaims=" + jobs + " fitterClaim=" + local + " bellPath=" + (node != null && node.canReach())
            + " bedsReachable=" + reachableBeds + "/" + heads.size() + " shaftSale=" + shaftOffer.getResult().getCount()
            + " uses=" + shaftOffer.getUses() + " offers=" + offers.size();
    }
    private static boolean walkable(ServerLevel level, BlockPos feet) {
        var below=level.getBlockState(feet.below());
        var floor=below.getCollisionShape(level,feet.below());
        if (floor.isEmpty() || floor.max(Direction.Axis.Y) < .45 || floor.max(Direction.Axis.Y) > 1) return false;
        for (var p : new BlockPos[]{feet,feet.above()}) {
            var state=level.getBlockState(p);
            if (!state.getFluidState().isEmpty()) return false;
            if (!state.is(BlockTags.WOODEN_DOORS) && !state.getCollisionShape(level,p).isEmpty()) return false;
        }
        return true;
    }
    /** Native path searches have a limited follow radius. Check the continuous walkable ground between all doors. */
    private static String reachFrontages(ServerLevel level, StructureStart start, BlockPos center) {
        var first=BlockPos.findClosestMatch(center.above(),14,3,p->walkable(level,p)
            &&level.getBlockState(p.below()).is(net.minecraft.world.level.block.Blocks.DIRT_PATH)).orElseThrow();
        var reached=new HashSet<BlockPos>(); var queue=new ArrayDeque<BlockPos>();
        reached.add(first);queue.add(first);
        while (!queue.isEmpty()) {
            var p=queue.remove();
            for (var d : Direction.Plane.HORIZONTAL) for (int dy : new int[]{0,-1,1}) {
                var step=p.relative(d).offset(0,dy,0);
                if (Math.abs(step.getY()-center.getY())>5 || Math.abs(step.getX()-center.getX())>48 || Math.abs(step.getZ()-center.getZ())>48
                    || reached.contains(step) || !walkable(level,step)) continue;
                reached.add(step);queue.add(step);
            }
        }
        int total=0, open=0;
        for (var piece : start.getPieces()) {
            if (!(piece instanceof PoolElementStructurePiece p)) continue;
            for (var socket:p.getElement().getShuffledJigsawBlocks(level.getStructureManager(),p.getPosition(),p.getRotation(),level.random)) {
                if (socket.nbt()==null || !socket.nbt().getString("name").equals("minecraft:building_entrance") || socket.nbt().getString("pool").endsWith("/houses")) continue;
                total++;
                var door=socket.pos().relative(JigsawBlock.getFrontFacing(socket.state()));
                if (reached.contains(door)||reached.contains(door.above())||reached.contains(door.below())) open++;
            }
        }
        return open+"/"+total;
    }
}
