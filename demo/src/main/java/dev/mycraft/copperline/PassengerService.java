package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseTorchBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Point-to-point travel over a player's own attuned line. No ticket, container or entity is created. */
final class PassengerService {
    static final String PASSAGE = "resonance/passage";
    private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);
    private PassengerService() {}

    static int waypoints(ServerPlayer player) {
        var data = Copperline.data(player);
        String home = data.contains(Copperline.HOME) ? Copperline.label(data,Copperline.HOME) : "unsigned";
        String field = data.contains(Copperline.FIELD) ? Copperline.label(data,Copperline.FIELD) : "unsigned";
        Copperline.say(player, "Line waypoints: "+home+" / "+field+". Crouch-use a Hearthstone on a signed station and carry one paper for the ride. Use the Hearthstone itself to return to Dungeon Hold.");
        return 1;
    }

    static int waypoint(ServerPlayer player, String destination) {
        if (!DungeonContent.isHearthstone(player.getMainHandItem()) && !DungeonContent.isHearthstone(player.getOffhandItem())) {
            Copperline.say(player,"Hold a Hearthstone to select a waypoint.");
            return 0;
        }
        // Dungeon Hold is a separate base-return waypoint. A full label on the current line takes precedence.
        var data = Copperline.data(player);
        for (String departure : List.of(Copperline.HOME,Copperline.FIELD)) {
            String arrival = departure.equals(Copperline.HOME) ? Copperline.FIELD : Copperline.HOME;
            if (!data.contains(departure) || !data.contains(arrival)
                || !Copperline.inSiteWorld(player,data,departure)
                || !player.canInteractWithBlock(Copperline.site(data,departure),0)
                || !(destination.equalsIgnoreCase(Copperline.label(data,arrival)) || destination.equalsIgnoreCase(arrival)
                    || arrival.equals(Copperline.FIELD)&&destination.equalsIgnoreCase("node"))) continue;
            return boardWithInventoryFare(player,Copperline.site(data,departure));
        }
        if (destination.equalsIgnoreCase("Dungeon Hold")) {
            var item = DungeonContent.HEARTHSTONE.get();
            if (player.getCooldowns().isOnCooldown(item) || !DungeonContent.returnHome(player)) return 0;
            player.getCooldowns().addCooldown(item,100);
            return 1;
        }
        Copperline.say(player,"Stand beside one signed station and use the other station's waypoint name.");
        return 0;
    }

    static void board(ServerPlayer p, BlockPos origin, ItemStack paper) {
        if (paper != p.getMainHandItem() || !paper.is(Items.PAPER) || paper.isEmpty() || !p.isShiftKeyDown()) return;
        boardPaid(p,origin,paper);
    }

    static int boardWithInventoryFare(ServerPlayer player, BlockPos origin) {
        var inventory = player.getInventory();
        ItemStack fare = ItemStack.EMPTY;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(Items.PAPER)) { fare = stack; break; }
        }
        if (fare.isEmpty() && player.getAbilities().instabuild) fare = new ItemStack(Items.PAPER);
        if (fare.isEmpty()) {
            Copperline.say(player, "Carry one sheet of paper for the ride.");
            return 0;
        }
        var data = Copperline.data(player);
        int rides = data.getInt("rides");
        boardPaid(player, origin, fare);
        return data.getInt("rides") > rides ? 1 : 0;
    }

    private static void boardPaid(ServerPlayer p, BlockPos origin, ItemStack paper) {
        ServerLevel level = p.serverLevel();
        if (!p.isAlive() || p.isSpectator() || p.isChangingDimension()
                || !p.canInteractWithBlock(origin, 0)) {
            Copperline.say(p, "To board, stand beside your own signed station.");
            return;
        }
        if (p.isSleeping() || p.isPassenger() || p.isVehicle() || !p.getShoulderEntityLeft().isEmpty()
                || !p.getShoulderEntityRight().isEmpty()) {
            Copperline.say(p, "One passenger per ticket. Wake up, dismount and let any shoulder passengers down.");
            return;
        }
        var data = Copperline.data(p);
        if (!Copperline.has(p, Copperline.RETURN_FREIGHT)) {
            Copperline.say(p, "Passenger service opens when your first return freight reaches its station.");
            return;
        }
        if (!data.getBoolean("attuned") || !data.contains(Copperline.HOME, 4) || !data.contains(Copperline.FIELD, 4)) {
            Copperline.say(p, "Your passenger stamp is good. Sign and tune both stations on the current line first.");
            return;
        }
        BlockPos home = Copperline.site(data, Copperline.HOME), field = Copperline.site(data, Copperline.FIELD);
        String arrival;
        BlockPos target;
        if (!Copperline.inSiteWorld(p, data, Copperline.HOME) || !Copperline.inSiteWorld(p, data, Copperline.FIELD)) {
            Copperline.say(p, "Passenger service uses a pair of stops in the same world."); return;
        }
        if (origin.equals(home) && !field.equals(home)) { arrival = Copperline.FIELD; target = field; }
        else if (origin.equals(field) && !field.equals(home)) { arrival = Copperline.HOME; target = home; }
        else { Copperline.say(p, "This barrel is outside your signed passenger route."); return; }
        if (!Postmark.loaded(level, origin) || !Postmark.loaded(level, target)) {
            Copperline.say(p, "No answer from the other station. Keep both ends loaded. Your paper stayed here.");
            return;
        }
        if (!canBoardAt(p, origin) || !canBoardAt(p, target)) {
            Copperline.say(p, "Both ends need your signed stations and permission to use them. A barrel also needs its upright rod. No fare was taken.");
            return;
        }
        for (Direction side : SIDES) {
            BlockPos landing = target.relative(side);
            if (!safeLanding(p, landing)) continue;

            // This same-world connection teleport synchronizes the player without a POST_TELEPORT chunk ticket.
            Vec3 feet = Vec3.atBottomCenterOf(landing);
            p.connection.teleport(feet.x, feet.y, feet.z, p.getYRot(), p.getXRot());
            if (!p.blockPosition().equals(landing)) {
                Copperline.say(p, "The passage did not reach its platform. No fare was taken.");
                return;
            }
            if (p.isFallFlying()) p.stopFallFlying();
            p.setDeltaMovement(Vec3.ZERO);
            p.setKnownMovement(Vec3.ZERO);
            p.resetFallDistance();
            p.setOnGround(true);
            p.connection.send(new ClientboundSetEntityMotionPacket(p));
            if (!p.getAbilities().instabuild) paper.shrink(1);
            String label = Copperline.label(data, arrival);
            data.putInt("rides", data.getInt("rides") + 1);
            data.putString("lastPassengerArrival", label);
            data.putLong("lastPassengerSite", target.asLong());
            Copperline.record(p, PASSAGE);
            Journal.refresh(p);
            Copperline.ring(level, target, 1.5f);
            Copperline.say(p, "Arrived at " + label + ". Your passenger ticket is stamped.");
            return;
        }
        Copperline.say(p, "No safe platform at the far station. Let the area finish loading and leave a clear, unoccupied space beside the barrel at its level, with solid footing. Your paper stayed here.");
    }

    private static boolean canBoardAt(ServerPlayer p, BlockPos at) {
        ServerLevel level = p.serverLevel();
        if (!StationEndpoint.usableFootprint(p, at, InteractionHand.MAIN_HAND)) return false;
        var storage=StationEndpoint.storage(level,at);var station=level.getBlockEntity(at);
        return storage!=null&&station!=null&&Copperline.owns(station,p)&&StationEndpoint.canOperate(p,storage);
    }

    private static boolean safeLanding(ServerPlayer p, BlockPos landing) {
        ServerLevel level = p.serverLevel();
        AABB body = p.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(landing));
        var border = level.getWorldBorder();
        if (body.minX < border.getMinX() || body.maxX > border.getMaxX() || body.minZ < border.getMinZ()
                || body.maxZ > border.getMaxZ() || body.minY - 1 < level.getMinBuildHeight()
                || body.maxY > level.getMaxBuildHeight()) return false;
        int minX = Mth.floor(body.minX), maxX = Mth.floor(Math.nextDown(body.maxX));
        int minZ = Mth.floor(body.minZ), maxZ = Mth.floor(Math.nextDown(body.maxZ));
        int floorY = landing.getY() - 1, headY = Mth.floor(Math.nextDown(body.maxY));
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            // A readable LevelChunk can precede its saved entities' arrival in the entity index.
            // During promotion or unload, an empty collision query cannot prove that a platform is empty.
            if (chunk == null || !level.areEntitiesLoaded(chunk.getPos().toLong())
                    || !Visibility.fromFullChunkStatus(chunk.getFullStatus()).isAccessible()) return false;
            BlockPos floor = new BlockPos(x, floorY, z);
            var ground = chunk.getBlockState(floor);
            if (!Copperline.canUse(p, floor, InteractionHand.MAIN_HAND) || !ground.getFluidState().isEmpty()
                    || !ground.isFaceSturdy(chunk, floor, Direction.UP) || p.getType().isBlockDangerous(ground)
                    || ground.is(Blocks.MAGMA_BLOCK) || ground.is(Blocks.POINTED_DRIPSTONE)
                    || ground.is(Blocks.LAVA_CAULDRON) || ground.is(Blocks.MOVING_PISTON)
                    || ground.is(Blocks.CAMPFIRE) || ground.is(Blocks.SOUL_CAMPFIRE) || ground.is(Blocks.BIG_DRIPLEAF)
                    || ground.getBlock() instanceof TrapDoorBlock || (ground.getBlock() instanceof FallingBlock
                        && FallingBlock.isFree(chunk.getBlockState(floor.below())))) return false;
            for (int y = floorY + 1; y <= headY; y++) {
                BlockPos space = new BlockPos(x, y, z);
                var state = chunk.getBlockState(space);
                // Air and ordinary torch blocks keep the waiting area usable without standing in a portal,
                // powder snow, fire, a mod's contact-effect block, or even a non-colliding liquid.
                if ((!state.isAir() && !(state.getBlock() instanceof BaseTorchBlock))
                        || !state.getFluidState().isEmpty() || !Copperline.canUse(p, space, InteractionHand.MAIN_HAND)) return false;
            }
        }
        return level.noCollision(p, body)
                && level.getEntities(p, body, e -> e.isAlive() && !e.isSpectator()).isEmpty();
    }
}
