package dev.zythis.coppermine;

import java.util.List;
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
    CANOPY("Meeting canopy", "Building", 768, 768, 180, 75,
        () -> new ItemStack(ProjectTableContent.BARREL_DRAWER.get()), List.of(
            List.of("FFFFF", "FFFFF", "FFFFF", "FFFFF", "FFFFF"),
            List.of("PAAAP", "AAAAA", "AAAAA", "AAAAA", "PAAAP"),
            List.of("PAAAP", "AAAAA", "AAAAA", "AAAAA", "PAAAP"),
            List.of("RRRRR", "R...R", "R...R", "R...R", "RRRRR"))),
    GARDEN("Village growing beds", "Harvest", 1024, 1024, 200, 80,
        () -> new ItemStack(GardenContent.CROP_POT.get()), List.of(
            List.of("FFFFF", "FFWFF", "FFFFF"),
            List.of("ACCCA", "ACACA", "ACCCA"),
            List.of("AAAAA", "AAAAA", "AAAAA"))),
    DEPOT("Public receiving depot", "Building", 2048, 2048, 300, 120,
        () -> new ItemStack(PrecisionContent.FUNNEL.get()), List.of(
            List.of("FFFFF", "FFFFF", "FFFFF", "FFFFF", "FFFFF"),
            List.of("PAAAP", "AAAAA", "ABDBA", "AAAAA", "PAAAP"),
            List.of("PAAAP", "AAAAA", "AAAAA", "AAAAA", "PAAAP"),
            List.of("RRRRR", "RRRRR", "RRRRR", "RRRRR", "RRRRR")));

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

    record Cell(BlockPos pos, char symbol) {}

    List<Cell> cells(BlockPos anchor, Direction forward) {
        var cells = new java.util.ArrayList<Cell>();
        for (int y = 0; y < layers.size(); y++) {
            var layer = layers.get(y);
            for (int z = 0; z < layer.size(); z++) {
                var row = layer.get(z);
                for (int x = 0; x < row.length(); x++) {
                    char symbol = row.charAt(x);
                    if (symbol != '.') cells.add(new Cell(anchor.relative(forward, z)
                        .relative(forward.getClockWise(), x).above(y - 1), symbol));
                }
            }
        }
        return cells;
    }

    static String material(char symbol, boolean hot) {
        return switch (symbol) {
            case 'A' -> "clear two-way passage";
            case 'F' -> "full planks or masonry";
            case 'P' -> "fence or wall post";
            case 'L' -> "lantern or soul lantern";
            case 'R' -> "roof plank, slab, or stair";
            case 'W' -> hot ? "soul sand" : "still water";
            case 'C' -> hot ? "mature Nether wart above soul sand" : "ripe crop above farmland";
            case 'B' -> "barrel";
            case 'D' -> "Create Depot";
            default -> throw new IllegalArgumentException("Unknown plan symbol " + symbol);
        };
    }

    static BlockState sample(char symbol, boolean hot) {
        return switch (symbol) {
            case 'A' -> Blocks.AIR.defaultBlockState();
            case 'F' -> Blocks.STONE_BRICKS.defaultBlockState();
            case 'P' -> Blocks.OAK_FENCE.defaultBlockState();
            case 'L' -> Blocks.LANTERN.defaultBlockState();
            case 'R' -> Blocks.SPRUCE_SLAB.defaultBlockState();
            case 'W' -> (hot ? Blocks.SOUL_SAND : Blocks.WATER).defaultBlockState();
            case 'C' -> hot ? Blocks.NETHER_WART.defaultBlockState().setValue(net.minecraft.world.level.block.NetherWartBlock.AGE, 3)
                : Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
            case 'B' -> Blocks.BARREL.defaultBlockState();
            case 'D' -> com.simibubi.create.AllBlocks.DEPOT.getDefaultState();
            default -> throw new IllegalArgumentException("Unknown plan symbol " + symbol);
        };
    }

    static boolean matches(Level level, Cell cell) {
        var state = level.getBlockState(cell.pos);
        boolean hot = level.dimensionType().ultraWarm();
        return switch (cell.symbol) {
            case 'A' -> state.getCollisionShape(level, cell.pos).isEmpty() && state.getFluidState().isEmpty();
            case 'F' -> gardenSoil(level, cell.pos, state) || ((state.is(BlockTags.PLANKS)
                || state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS) || state.is(Blocks.SMOOTH_STONE)
                || state.is(Blocks.POLISHED_BLACKSTONE_BRICKS) || state.is(Blocks.END_STONE_BRICKS)
                || state.is(Blocks.CUT_SANDSTONE) || state.is(Blocks.TERRACOTTA))
                && state.isCollisionShapeFullBlock(level, cell.pos));
            case 'P' -> state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS);
            case 'L' -> state.is(Blocks.LANTERN) || state.is(Blocks.SOUL_LANTERN);
            case 'R' -> state.is(BlockTags.PLANKS) || state.is(BlockTags.SLABS) || state.is(BlockTags.STAIRS);
            case 'W' -> hot ? state.is(Blocks.SOUL_SAND)
                : state.is(Blocks.WATER) && state.getFluidState().isSource();
            case 'C' -> hot ? state.is(Blocks.NETHER_WART) && state.getValue(net.minecraft.world.level.block.NetherWartBlock.AGE) == 3
                && level.getBlockState(cell.pos.below()).is(Blocks.SOUL_SAND)
                : state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)
                && level.getBlockState(cell.pos.below()).is(Blocks.FARMLAND);
            case 'B' -> state.is(Blocks.BARREL);
            case 'D' -> state.is(com.simibubi.create.AllBlocks.DEPOT.get());
            default -> false;
        };
    }

    private static boolean gardenSoil(Level level, BlockPos pos, BlockState state) {
        var plant = level.getBlockState(pos.above());
        return (state.is(Blocks.FARMLAND) && plant.getBlock() instanceof CropBlock)
            || (state.is(Blocks.SOUL_SAND) && plant.is(Blocks.NETHER_WART));
    }

    String plan(boolean hot) {
        var result = new StringBuilder();
        for (int y = 0; y < layers.size(); y++)
            result.append("\n").append(y == 0 ? "Floor" : "Floor +" + y).append("   ")
                .append(String.join(" / ", layers.get(y)));
        var symbols = new java.util.TreeSet<Character>();
        for (var layer : layers) for (var row : layer) for (char c : row.toCharArray()) if (c != '.') symbols.add(c);
        for (char c : symbols) result.append("\n").append(c).append(" ").append(material(c, hot));
        return result.toString();
    }
}
