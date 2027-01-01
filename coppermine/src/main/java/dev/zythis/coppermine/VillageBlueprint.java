package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import java.util.List;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Small authored plans that can be rotated and built in the local material palette. */
enum VillageBlueprint {
    WALK("Footpath lanterns", "Mining", 384, 256, 100, 40,
        () -> new ItemStack(FieldKitContent.SURVEY_CORD.get()), List.of(
            List.of("FFFFF", "FFFFF", "FFFFF"),
            List.of("PAAAP", ".AAA.", "PAAAP"),
            List.of("LA.AL", ".AAA.", "LAAAL"))),
    MILL_HOUSE("Milling house", "Mining", 448, 320, 75, 30,
        () -> new ItemStack(Items.WHEAT, 4), workshop("FFFF", "AKAA", "AMAA", "AAAA")),
    PRESS_HOUSE("Pressing house", "Building", 512, 384, 75, 30,
        () -> new ItemStack(Items.COPPER_INGOT, 2), workshop("FZFF", "AQAA", "AAAA", "AHXA")),
    MIX_HOUSE("Mixing house", "Building", 640, 448, 75, 30,
        () -> new ItemStack(Items.CLAY_BALL, 4), workshop("FZFF", "AVAA", "AAKA", "AIGA")),
    SAWMILL("Sawmill", "Building", 512, 384, 75, 30,
        () -> new ItemStack(Items.OAK_LOG, 2), List.of(
            List.of("FFFF", "FFFF", "FFFF", "FFFF"),
            List.of("PAAP", "AAAA", "ASXA", "PDAP"),
            List.of("PAAP", "AAAA", "AAAA", "PAAP"),
            List.of("P..P", "....", "....", "P..P"),
            List.of("RRRR", "RRRR", "RRRR", "RRRR"))),
    WASH_HOUSE("Wash house", "Mining", 576, 384, 75, 30,
        () -> new ItemStack(Items.GRAVEL, 4), fanHouse(false)),
    BLAST_HOUSE("Blast house", "Building", 640, 448, 75, 30,
        () -> new ItemStack(Items.SAND, 4), fanHouse(true)),
    CANOPY("Meeting canopy", "Building", 768, 768, 180, 75,
        () -> new ItemStack(ProjectTableContent.BARREL_DRAWER.get()), List.of(
            List.of("FFFFF", "FFFFF", "FFFFF", "FFFFF", "FFFFF"),
            List.of("PAAAP", "AAAAA", "AAAAA", "AAAAA", "PAAAP"),
            List.of("PAAAP", "AAAAA", "AAAAA", "AAAAA", "PAAAP"),
            List.of("RRRRR", "R...R", "R...R", "R...R", "RRRRR"))),
    GARDEN("Village growing beds", "Harvest", 1024, 1024, 200, 80,
        () -> new ItemStack(GardenContent.CROP_POT.get()), List.of(
            List.of("FOOOF", "FOWOF", "FOOOF"),
            List.of("ACCCA", "ACACA", "ACCCA"),
            List.of("AAAAA", "AAAAA", "AAAAA"))),
    DEPOT("Public receiving depot", "Building", 2048, 2048, 300, 120,
        () -> new ItemStack(PrecisionContent.FUNNEL.get(), 2), List.of(
            List.of("FFFFF", "FFFFF", "FFFFF", "FFFFF", "FFFFF"),
            List.of("PAAAP", "AAAAA", "ABDBA", "AAAAA", "PAAAP"),
            List.of("PAAAP", "AAAAA", "AAAAA", "AAAAA", "PAAAP"),
            List.of("RRRRR", "RRRRR", "RRRRR", "RRRRR", "RRRRR"))),
    WHEEL_HOUSE("Crushing House", "Mining", 576, 384, 75, 30,
        () -> new ItemStack(Items.COBBLESTONE, 4), CrushingHouse.DRAWING);

    // Same occupied cells as the raised drawing. Only new mill sheets request this variant.
    private static final List<List<String>> FLOOR_MILL = List.of(
        List.of("FFFF", "FFFF", "FFFF", "FFFF"),
        List.of("PAAP", "AAAA", "AMAA", "PGAP"),
        List.of("PAAP", "AAAA", "AAAA", "PYAP"),
        List.of("P..P", "....", "AAAA", "P..P"),
        List.of("RRRR", "RRRR", "RRRR", "RRRR"));

    final String title, skill;
    final int xp, marks, reputation, trust;
    final Supplier<ItemStack> reward;
    final List<List<String>> layers;

    VillageBlueprint(String title, String skill, int xp, int marks, int reputation, int trust,
                     Supplier<ItemStack> reward, List<List<String>> layers) {
        this.title = title;
        this.skill = skill;
        this.xp = xp;
        this.marks = marks;
        this.reputation = reputation;
        this.trust = trust;
        this.reward = reward;
        this.layers = layers;
    }

    // The drive sits in the third row. Both front bays and the top of the mill must stay accessible.
    private static List<List<String>> workshop(String floor, String bottom, String middle, String top) {
        return List.of(List.of("FFFF", "FFFF", floor, "FFFF"),
            List.of("PAAP", "AAAA", bottom, "PAAP"),
            List.of("PAAP", "AAAA", middle, "PAAP"),
            List.of("P..P", "....", top, "P..P"),
            List.of("RRRR", "RRRR", "RRRR", "RRRR"));
    }

    // The fan blows left, ending at a full stone stop. The hood leaves only a loading slot
    // above the depot. Water needs front and rear dams. The sealed grate has no fluid.
    private static List<List<String>> fanHouse(boolean blast) {
        return List.of(List.of("FFFFF", "FFFFF", "FFFFF", "FFFFF"),
            List.of("PAAAP", blast ? "AAAAA" : "AATAA", blast ? "TDENX" : "TDUNX", blast ? "PAAAP" : "PATAP"),
            List.of("PAAAP", "AAAAA", blast ? "AJAAA" : "AAAAA", "PAAAP"),
            List.of("P...P", ".....", ".....", "P...P"),
            List.of("RRRRR", "RRRRR", "RRRRR", "RRRRR"));
    }

    boolean reservesLot() { return workshop() || this == WHEEL_HOUSE; }

    // Only the six families with a MillUpgrade path.
    boolean workshop() {
        return switch (this) {
            case MILL_HOUSE, PRESS_HOUSE, MIX_HOUSE, SAWMILL, WASH_HOUSE, BLAST_HOUSE -> true;
            default -> false;
        };
    }

    boolean needsCoolerWorld(Level level) {
        return (this == WASH_HOUSE || this == WHEEL_HOUSE) && level.dimensionType().ultraWarm();
    }

    static final String WATER_WARNING = "Build where water can stay in the trough.";

    record Cell(BlockPos pos, char symbol, Rotation rotation, boolean architectural) {
        BlockState sample(boolean hot) { return VillageBlueprint.sample(symbol, hot).rotate(rotation); }
    }

    List<Cell> cells(BlockPos anchor, Direction forward) {
        return cells(anchor, forward, false);
    }

    boolean secondLayout() { return this == MILL_HOUSE || this == CANOPY; }

    private List<List<String>> drawing(boolean layout2) {
        if (layout2 && this == MILL_HOUSE) return FLOOR_MILL;
        if (layout2 && this == CANOPY) return VillagePavilion.LAYERS;
        return layers;
    }

    List<Cell> cells(BlockPos anchor, Direction forward, boolean layout2) {
        var layers = drawing(layout2);
        var cells = new java.util.ArrayList<Cell>();
        for (int y = 0; y < layers.size(); y++) {
            var layer = layers.get(y);
            for (int z = 0; z < layer.size(); z++) {
                var row = layer.get(z);
                for (int x = 0; x < row.length(); x++) {
                    char symbol = row.charAt(x);
                    // The shared P legend still belongs to public works and unconverted layouts.
                    if ((this == PRESS_HOUSE || this == MIX_HOUSE || this == SAWMILL || this == WASH_HOUSE) && symbol == 'P') symbol = '|';
                    if (symbol != '.') cells.add(new Cell(anchor.relative(forward, z)
                        .relative(forward.getClockWise(), x).above(y - 1), symbol, VillageSchematics.rotation(forward),
                        reservesLot() && "FZRT".indexOf(symbol) >= 0));
                }
            }
        }
        return cells;
    }

    static String material(char symbol, boolean hot) {
        return switch (symbol) {
            case 'A' -> "clear two-way passage";
            case '*' -> "hanging lantern under a gable";
            case '#' -> "timber beam or bracket (planks)";
            case '=' -> "lower wooden roof slab";
            case '1' -> "clear or rear board, plank stand or Bell";
            case '2' -> "clear or Noticeboard above stand or Bell";
            case '3' -> "clear or Schematic Table";
            case '4' -> "clear or hanging Bell";
            case '5' -> "clear or standing Bell";
            case 'F' -> "floor, e.g. planks, cobblestone or stone bricks";
            case 'P' -> "fence or wall post";
            case '|' -> "full support post, e.g. cobblestone or planks";
            case 'L' -> "lantern or soul lantern";
            case 'R' -> "roof plank, slab, or stair";
            case 'O' -> hot ? "soul sand bed" : "farmland · till dirt with a hoe";
            case 'W' -> hot ? "soul sand in the centre" : "water source in the centre";
            case 'C' -> hot ? "mature Nether wart above soul sand" : "ripe crop above farmland";
            case 'B' -> "barrel (ordinary or upgraded)";
            case 'D' -> "Create Depot";
            case 'Q' -> "Depot for sheets or Basin for compacting";
            case 'Z' -> "Floor or, under a Basin, Solar Heat Receiver, Solar Hearth or captured Blaze Burner";
            case 'K' -> "hand crank under the shaft";
            case 'Y' -> "hand crank on top of the rear cog";
            case 'M' -> "millstone";
            case 'H' -> "mechanical press, shaft toward crank";
            case 'X' -> "hand crank on the right end of the shaft";
            case 'S' -> "mechanical saw, blade up, shaft toward crank";
            case 'T' -> "solid stone bricks";
            case 'E' -> "Sealed Blast Grate";
            case 'U' -> "water source between the dams";
            case 'N' -> "encased fan facing the depot";
            case 'J' -> "lower stone brick slab above the depot";
            case 'V' -> "basin";
            case 'I' -> "mechanical mixer";
            case 'G' -> "small cogwheel, vertical axle";
            default -> CrushingHouse.material(symbol);
        };
    }

    static BlockState sample(char symbol, boolean hot) {
        return switch (symbol) {
            case 'A', '1', '2', '3', '4', '5' -> Blocks.AIR.defaultBlockState();
            case '*' -> Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true);
            case '#' -> Blocks.OAK_PLANKS.defaultBlockState();
            case '=' -> Blocks.SPRUCE_SLAB.defaultBlockState();
            case 'F', 'Z' -> Blocks.STONE_BRICKS.defaultBlockState();
            case 'P' -> Blocks.OAK_FENCE.defaultBlockState();
            case '|' -> Blocks.COBBLESTONE.defaultBlockState();
            case 'L' -> Blocks.LANTERN.defaultBlockState();
            case 'R' -> Blocks.SPRUCE_SLAB.defaultBlockState();
            case 'O' -> (hot ? Blocks.SOUL_SAND : Blocks.FARMLAND).defaultBlockState();
            case 'W' -> (hot ? Blocks.SOUL_SAND : Blocks.WATER).defaultBlockState();
            case 'C' -> hot ? Blocks.NETHER_WART.defaultBlockState().setValue(net.minecraft.world.level.block.NetherWartBlock.AGE, 3)
                : Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
            case 'B' -> Blocks.BARREL.defaultBlockState();
            case 'D', 'Q' -> AllBlocks.DEPOT.getDefaultState();
            case 'Y' -> AllBlocks.HAND_CRANK.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP);
            case 'K', 'X' -> AllBlocks.HAND_CRANK.getDefaultState().setValue(BlockStateProperties.FACING,
                symbol == 'K' ? Direction.DOWN : Direction.WEST);
            case 'S' -> AllBlocks.MECHANICAL_SAW.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true);
            case 'T' -> Blocks.STONE_BRICKS.defaultBlockState();
            case 'E' -> BlastGrate.block().defaultBlockState();
            case 'U' -> Blocks.WATER.defaultBlockState();
            case 'N' -> AllBlocks.ENCASED_FAN.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST);
            case 'J' -> Blocks.STONE_BRICK_SLAB.defaultBlockState();
            case 'M' -> AllBlocks.MILLSTONE.getDefaultState();
            case 'H' -> AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
            case 'V' -> AllBlocks.BASIN.getDefaultState();
            case 'I' -> AllBlocks.MECHANICAL_MIXER.getDefaultState();
            case 'G' -> AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
            default -> CrushingHouse.sample(symbol);
        };
    }

    static boolean matches(Level level, Cell cell) {
        return matches(level, cell.pos, cell.symbol, cell.sample(level.dimensionType().ultraWarm()), cell.architectural);
    }

    // The drawing opts in by position. Check the installed support as well as the material it shows.
    static BlockState materialAt(Level level, BlockPos pos, boolean architectural) {
        var actual = level.getBlockState(pos);
        if (!architectural || !(actual.getBlock() instanceof CopperlineConduitBlock)) return actual;
        var cover = ConduitFacade.at(level, pos);
        if (cover == null || !ConduitFacade.allowed(cover, level, pos) || !actual.getFluidState().isEmpty()
            || !actual.isCollisionShapeFullBlock(level, pos)) return actual;
        for (var face : Direction.values()) if (!actual.isFaceSturdy(level, pos, face)) return actual;
        return cover;
    }

    // The fan safety check also reads the exact stone stop and dams outside a plan survey.
    static boolean matches(Level level, BlockPos pos, char symbol, BlockState expected) {
        return matches(level, pos, symbol, expected, symbol == 'T');
    }

    static boolean matches(Level level, BlockPos pos, char symbol, BlockState expected, boolean architectural) {
        var state = materialAt(level, pos, architectural);
        boolean hot = level.dimensionType().ultraWarm();
        return switch (symbol) {
            case 'A' -> passage(level, pos, state);
            case '1', '2', '3', '4', '5' -> passage(level, pos, state) || VillagePavilion.fits(symbol, state);
            case '*' -> state.is(Blocks.LANTERN) && state.getValue(BlockStateProperties.HANGING) && state.getFluidState().isEmpty();
            case '#' -> state.is(BlockTags.PLANKS) && state.isCollisionShapeFullBlock(level, pos);
            case '=' -> state.is(BlockTags.WOODEN_SLABS) && state.hasProperty(BlockStateProperties.SLAB_TYPE)
                && state.getFluidState().isEmpty()
                && state.getValue(BlockStateProperties.SLAB_TYPE) == net.minecraft.world.level.block.state.properties.SlabType.BOTTOM;
            case 'Q' -> AllBlocks.DEPOT.has(state) || AllBlocks.BASIN.has(state);
            // A builder can fit the heater before placing the Basin. A Depot needs its ordinary floor.
            case 'F', 'Z', 'O' -> (symbol == 'Z' && basinHeater(level.getBlockState(pos))
                && (level.isEmptyBlock(pos.above()) || AllBlocks.BASIN.has(level.getBlockState(pos.above()))))
                || gardenSoil(level, pos, state) || ((state.is(BlockTags.PLANKS)
                || state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.SMOOTH_STONE)
                || state.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || state.is(Blocks.END_STONE_BRICKS)
                || state.is(Blocks.CUT_SANDSTONE) || state.is(Blocks.TERRACOTTA))
                && state.isCollisionShapeFullBlock(level, pos));
            case 'P' -> state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS);
            case '|' -> WorkshopCapture.support(level, pos, state);
            case 'L' -> state.is(Blocks.LANTERN) || state.is(Blocks.SOUL_LANTERN);
            case 'R' -> state.is(BlockTags.PLANKS) || state.is(BlockTags.SLABS) || state.is(BlockTags.STAIRS);
            case 'W' -> hot ? state.is(Blocks.SOUL_SAND)
                : state.is(Blocks.WATER) && state.getFluidState().isSource();
            case 'C' -> hot ? state.is(Blocks.NETHER_WART) && state.getValue(net.minecraft.world.level.block.NetherWartBlock.AGE) == 3
                && level.getBlockState(pos.below()).is(Blocks.SOUL_SAND)
                : state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)
                && level.getBlockState(pos.below()).is(Blocks.FARMLAND);
            case 'B' -> WorkshopStorage.barrel(state);
            case 'D', 'M', 'V', 'I' -> state.is(expected.getBlock());
            case 'U' -> !hot && state.is(Blocks.WATER) && state.getFluidState().isSource();
            case 'T', 'J', 'E' -> state.equals(expected);
            case 'S' -> state.is(expected.getBlock()) && state.getValue(BlockStateProperties.FACING) == Direction.UP
                && state.getValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE)
                    == expected.getValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE);
            case 'K', 'X', 'Y', 'N' -> state.is(expected.getBlock())
                && state.getValue(BlockStateProperties.FACING) == expected.getValue(BlockStateProperties.FACING);
            case 'H' -> state.is(expected.getBlock())
                && state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis()
                    == expected.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis();
            case 'G' -> state.is(expected.getBlock()) && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y;
            default -> CrushingHouse.matches(symbol, state, expected);
        };
    }

    // Installed equipment only. Each processor checks recipe heat separately.
    static boolean basinHeater(BlockState state) {
        return state.getBlock() instanceof SolarHeatReceiverBlock || state.getBlock() instanceof SolarHearthBlock
            || AllBlocks.BLAZE_BURNER.has(state) && state.getValue(BlazeBurnerBlock.HEAT_LEVEL)
                .isAtLeast(BlazeBurnerBlock.HeatLevel.SMOULDERING);
    }

    private static boolean gardenSoil(Level level, BlockPos pos, BlockState state) {
        var plant = level.getBlockState(pos.above());
        return (state.is(Blocks.FARMLAND) && plant.getBlock() instanceof CropBlock)
            || (state.is(Blocks.SOUL_SAND) && plant.is(Blocks.NETHER_WART));
    }

    private static boolean passage(Level level, BlockPos pos, BlockState state) {
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    String plan(boolean hot, boolean layout2) {
        var layers = drawing(layout2);
        var result = new StringBuilder();
        for (int y = 0; y < layers.size(); y++)
            result.append("\n").append(y == 0 ? "Floor" : "Floor +" + y).append("   ")
                .append(String.join(" / ", layers.get(y)));
        var symbols = new java.util.TreeSet<Character>();
        for (var layer : layers) for (var row : layer) for (char c : row.toCharArray()) if (c != '.') symbols.add(c);
        if (this == CANOPY && layout2) result.append("\n").append(VillagePavilion.BILL).append(VillagePavilion.GUIDE);
        if (this == MILL_HOUSE) result.append("\nUse cobblestone for the floor. Save one fired stone for the Millstone.");
        for (char c : symbols) result.append("\n").append(c).append(" ").append(material(c, hot));
        return result.toString();
    }
}
