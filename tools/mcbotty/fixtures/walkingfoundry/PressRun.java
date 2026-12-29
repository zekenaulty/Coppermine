package qa.walkingfoundry;

import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import static qa.walkingfoundry.WalkingPilot.SPAN;
import static qa.walkingfoundry.WalkingPilot.require;

/** Single workpiece. All four slots are actual vanilla frame stacks. */
record PressRun(UUID feed, UUID carrier, UUID straight, UUID bent, boolean bend, Phase phase) {
    private static final int PAD = 2, ALIGN = 12;
    enum Phase { READY, INGOT, DOWN, PRESSED, DELIVERED }

    private static List<BlockPos> route(boolean bend) {
        var inlet = new BlockPos(1, 0, 0);
        var pad = inlet.south(2);
        return bend
                ? List.of(inlet, inlet.south(), pad, pad.east(), pad.east(2), pad.east(2).south(), pad.east(2).south(2))
                : List.of(inlet, inlet.south(), pad, pad.south(), pad.south(2));
    }

    // The builder, not a command argument, chooses the exit. Reject forks and gaps.
    static boolean survey(ServerLevel level, BlockPos at) {
        boolean bend = Deck.read(level, at.offset(3, 0, 4)).is(Blocks.RED_CONCRETE);
        var path = route(bend);
        for (var pos : BlockPos.betweenClosed(at, at.offset(4, 0, 4))) {
            var state = Deck.read(level, pos);
            int index = path.indexOf(pos.subtract(at));
            if (index < 0) {
                require(!state.is(Blocks.RED_CONCRETE) && !state.is(Blocks.GREEN_CONCRETE)
                        && !state.is(Blocks.WHITE_CONCRETE) && !state.is(Blocks.WAXED_COPPER_BLOCK), "extra route tile");
            } else {
                var expected = index == 0 ? Blocks.GREEN_CONCRETE : index == PAD ? Blocks.WAXED_COPPER_BLOCK
                        : index == path.size() - 1 ? Blocks.RED_CONCRETE : Blocks.WHITE_CONCRETE;
                require(state.is(expected) && Deck.read(level, pos.above()).is(Blocks.AIR), "broken tray path");
            }
        }
        return bend;
    }

    private BlockPos anchor(BlockPos start, int pose) {
        var path = route(bend);
        return start.east(pose).offset(path.get(Math.min(pose, path.size() - 1))).above();
    }

    private static GlowItemFrame slot(ServerPlayer p, BlockPos pos, boolean shore) {
        var level = p.serverLevel();
        require(Deck.read(level, pos).is(Blocks.AIR) && PilotAccess.permits(p, pos)
                && PilotAccess.permits(p, pos.below()), "blocked or protected tray");
        if (shore) require(Deck.read(level, pos.below()).is(Blocks.STONE), "missing shore support");
        var frames = level.getEntitiesOfClass(GlowItemFrame.class, new AABB(pos));
        require(frames.size() == 1, "missing or ambiguous tray at " + pos.toShortString());
        var tray = frames.getFirst();
        require(tray.getPos().equals(pos) && tray.getDirection() == Direction.UP && !tray.isPassenger()
                && !tray.isVehicle() && tray.saveWithoutId(new CompoundTag()).getBoolean("Fixed"), "unsafe tray");
        return tray;
    }

    private record Slots(GlowItemFrame feed, GlowItemFrame carrier, GlowItemFrame straight, GlowItemFrame bent) {
        GlowItemFrame exit(boolean bend) { return bend ? bent : straight; }
    }

    private static Slots slots(ServerPlayer p, BlockPos start, BlockPos tray) {
        var slots = new Slots(slot(p, start.offset(1, 1, -1), true), slot(p, tray, false),
                slot(p, start.offset(ALIGN + 1, 1, 5), true), slot(p, start.offset(ALIGN + 3, 1, 5), true));
        var box = new AABB(start.offset(0, -1, -1)).expandTowards(SPAN + 4, 5, 6);
        require(p.serverLevel().getEntities(p, box).size() == 4, "unexpected entity on test track");
        require(p.server.getPlayerCount() == 1 && p.getInventory().isEmpty() && p.containerMenu == p.inventoryMenu
                && p.containerMenu.getCarried().isEmpty(), "one pilot with empty hands and inventory required");
        return slots;
    }

    static PressRun bind(ServerPlayer p, BlockPos start, Deck deck) {
        boolean bend = survey(p.serverLevel(), start);
        var slots = slots(p, start, start.offset(1, 1, 0));
        var run = new PressRun(slots.feed.getUUID(), slots.carrier.getUUID(), slots.straight.getUUID(),
                slots.bent.getUUID(), bend, Phase.READY);
        run.check(slots);
        require(Deck.read(p.serverLevel(), start.offset(1, 3, 2)).is(Blocks.IRON_BLOCK)
                && Deck.read(p.serverLevel(), start.offset(1, 2, 2)).is(Blocks.AIR), "missing raised head");
        // A raised head may be the only bridge between two parts. Prove we
        // can inspect and lift the lowered assembly before admitting the ingot.
        var raised = deck.inspect(p, start, 0, 0, slots.carrier, false);
        var lowered = new HashSet<>(raised.keySet());
        lowered.remove(start.offset(1, 3, 2));
        lowered.add(start.offset(1, 2, 2));
        Deck.checkConnected(start, lowered);
        return run;
    }

    private static ItemStack sheet() {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:copper_sheet"));
        require(item != Items.AIR, "missing sheet");
        return new ItemStack(item);
    }

    private void check(Slots s) {
        require(feed.equals(s.feed.getUUID()) && carrier.equals(s.carrier.getUUID())
                && straight.equals(s.straight.getUUID()) && bent.equals(s.bent.getUUID()), "replaced tray");
        var ingot = new ItemStack(Items.COPPER_INGOT);
        require(ItemStack.matches(s.feed.getItem(), phase == Phase.READY ? ingot : ItemStack.EMPTY), "feed changed");
        var cargo = switch (phase) {
            case READY, DELIVERED -> ItemStack.EMPTY;
            case INGOT -> ingot;
            case DOWN, PRESSED -> sheet();
        };
        require(ItemStack.matches(s.carrier.getItem(), cargo), "wrong workpiece");
        require(s.exit(!bend).getItem().isEmpty(), "unused outlet changed");
        var held = s.exit(bend).getItem();
        if (phase == Phase.DELIVERED) require(ItemStack.matches(held, sheet()), "missing delivery");
        else require(held.isEmpty() || phase != Phase.READY && ItemStack.matches(held, new ItemStack(Items.EMERALD)),
                "unexpected receiver contents");
    }

    private static ItemStack press(ServerLevel level, ItemStack input) {
        var holder = level.getRecipeManager().byKey(ResourceLocation.parse("create:pressing/copper_ingot"));
        require(holder.isPresent() && holder.get().value() instanceof PressingRecipe, "missing copper recipe");
        var recipe = (PressingRecipe) holder.orElseThrow().value();
        var outputs = recipe.getRollableResults();
        require(recipe.getIngredients().size() == 1 && recipe.matches(new SingleRecipeInput(input.copy()), level)
                && recipe.getRequiredHeat() == HeatCondition.NONE && recipe.getFluidIngredients().isEmpty()
                && recipe.getFluidResults().isEmpty() && outputs.size() == 1 && outputs.getFirst().getChance() == 1f
                && ItemStack.matches(outputs.getFirst().getStack(), sheet()), "changed copper recipe");
        var result = recipe.rollResults(level.random);
        require(result.size() == 1 && ItemStack.matches(result.getFirst(), sheet()), "unexpected press output");
        return result.getFirst();
    }

    private static void handoff(GlowItemFrame from, GlowItemFrame to) {
        require(from.getPos().distManhattan(to.getPos()) == 1, "out of alignment");
        require(to.getItem().isEmpty(), "receiver full");
        var stack = from.getItem();
        from.setItem(ItemStack.EMPTY, false);
        to.setItem(stack, false);
    }

    private Phase next(int pose) {
        return switch (phase) {
            case READY -> Phase.INGOT;
            case INGOT -> pose == PAD ? Phase.DOWN : Phase.INGOT;
            case DOWN -> Phase.PRESSED;
            case PRESSED -> pose == ALIGN ? Phase.DELIVERED : Phase.PRESSED;
            case DELIVERED -> Phase.DELIVERED;
        };
    }

    private Slots checkedSlots(ServerPlayer p, WalkingPilot.Crossing c) {
        var level = p.serverLevel();
        var at = c.start.east(c.pose);
        require(survey(level, at) == bend, "route changed");
        var s = slots(p, c.start, anchor(c.start, c.pose));
        check(s);
        require(c.pose < SPAN, "delivery complete");
        return s;
    }

    void inspect(ServerPlayer p, WalkingPilot.Crossing c) {
        var s = checkedSlots(p, c);
        c.deck.inspect(p, c.start, c.pose, c.pose, s.carrier, phase == Phase.DOWN);
        if (next(c.pose) == Phase.DELIVERED && phase != Phase.DELIVERED)
            require(s.exit(bend).getItem().isEmpty(), "receiver full");
    }

    void advance(ServerPlayer p, WalkingPilot.Crossing c) {
        var s = checkedSlots(p, c);
        var level = p.serverLevel();
        var at = c.start.east(c.pose);
        var next = next(c.pose);
        if (next == phase) {
            c.deck.translate(p, c.start, c.pose, c.pose + 1, s.carrier);
            var pos = anchor(c.start, c.pose + 1);
            s.carrier.setPos(pos.getX() + .5, pos.getY() + .03125, pos.getZ() + .5);
            c.pose++;
            c.steps++;
        } else {
            c.deck.inspect(p, c.start, c.pose, c.pose, s.carrier, phase == Phase.DOWN);
            var head = at.offset(1, 3, 2);
            switch (next) {
                case INGOT -> handoff(s.feed, s.carrier);
                case DOWN -> {
                    var output = press(level, s.carrier.getItem());
                    Deck.stroke(level, head, true);
                    s.carrier.setItem(output, false);
                }
                case PRESSED -> Deck.stroke(level, head, false);
                case DELIVERED -> handoff(s.carrier, s.exit(bend));
                default -> throw new IllegalStateException("invalid stroke");
            }
            c.press = new PressRun(feed, carrier, straight, bent, bend, next);
        }
        c.setDirty();
    }

    String report() {
        return (bend ? "bend" : "straight") + " | " + phase + " | presses "
                + (phase == Phase.READY || phase == Phase.INGOT ? 0 : 1) + " deliveries " + (phase == Phase.DELIVERED ? 1 : 0);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putUUID("Feed", feed);
        tag.putUUID("Carrier", carrier);
        tag.putUUID("Straight", straight);
        tag.putUUID("Bent", bent);
        tag.putBoolean("Bend", bend);
        tag.putString("Phase", phase.name());
        return tag;
    }

    static PressRun load(CompoundTag tag, int pose) {
        if (!tag.hasUUID("Feed") || !tag.hasUUID("Carrier") || !tag.hasUUID("Straight") || !tag.hasUUID("Bent")
                || !tag.contains("Bend", Tag.TAG_BYTE) || (tag.getByte("Bend") & ~1) != 0) return null;
        Phase phase;
        try {
            phase = Phase.valueOf(tag.getString("Phase"));
        } catch (IllegalArgumentException malformed) {
            return null;
        }
        boolean valid = switch (phase) {
            case READY -> pose == 0;
            case INGOT -> pose <= PAD;
            case DOWN -> pose == PAD;
            case PRESSED -> pose >= PAD && pose <= ALIGN;
            case DELIVERED -> pose >= ALIGN;
        };
        return valid ? new PressRun(tag.getUUID("Feed"), tag.getUUID("Carrier"), tag.getUUID("Straight"),
                tag.getUUID("Bent"), tag.getBoolean("Bend"), phase) : null;
    }
}
