package dev.zythis.coppermine;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.server.WorldEditAccess;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.command.WorldEditTemplateCommands;
import dev.zythis.coppermine.worldedit.server.template.TemplateBlocks;
import dev.zythis.coppermine.worldedit.server.template.WorldEditTemplates;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** WorldEdit: the wand gate, block-entity-safe edits, rotation, templates and the village pool hand-off. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorldEditGameTests {
    private static final ResourceLocation HOMES = Copperline.id("expedition/v1/homes");

    private static ServerPlayer editor(GameTestHelper h, String name) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        var at = h.absolutePos(new BlockPos(4, 2, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        p.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        return p;
    }

    private static int run(ServerPlayer p, String command) throws CommandSyntaxException {
        return p.server.getCommands().getDispatcher().execute(command, p.createCommandSourceStack().withPermission(0));
    }

    private static void select(ServerPlayer p, BlockPos a, BlockPos b) {
        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        selection.clear();
        selection.getCuboid().setPos1(a);
        selection.getCuboid().setPos2(b);
    }

    private static String xyz(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private static void entrance(GameTestHelper h, BlockPos rel, String name) {
        h.setBlock(rel, Blocks.JIGSAW.defaultBlockState().setValue(JigsawBlock.ORIENTATION, FrontAndTop.NORTH_UP));
        var jigsaw = (JigsawBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(rel));
        jigsaw.setName(ResourceLocation.parse(name));
        jigsaw.setTarget(ResourceLocation.parse("minecraft:street"));
        jigsaw.setFinalState("minecraft:air");
    }

    private static String jigsawName(GameTestHelper h, BlockPos abs) {
        return h.getLevel().getBlockEntity(abs) instanceof JigsawBlockEntity jigsaw ? jigsaw.getName().toString() : "none";
    }

    @GameTest(template = "test_room")
    public static void theWandUnlocksWorldEditAndItsAbsenceHidesIt(GameTestHelper h) throws Exception {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoWand"));
        var source = p.createCommandSourceStack().withPermission(0);
        boolean refused;
        try {
            run(p, "worldedit sel clear");
            refused = false;
        } catch (CommandSyntaxException expected) {
            refused = true;
        }
        h.assertTrue(refused && !WorldEditAccess.canUse(source), "a player without a wand reached /worldedit");

        p.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        h.assertTrue(WorldEditAccess.canUse(source) && run(p, "worldedit sel clear") == 1 && run(p, "we sel clear") == 1,
                "a wand holder could not use /worldedit or /we");

        var console = h.getLevel().getServer().createCommandSourceStack();
        h.assertTrue(WorldEditAccess.canUse(console) && !WorldEditAccess.canUse(console.withPermission(0)),
                "non-player sources need operator level 2");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void threeSticksCraftTheWandWithoutAConflict(GameTestHelper h) {
        var l = h.getLevel();
        var stick = new ItemStack(Items.STICK);
        var input = CraftingInput.of(3, 3, List.of(ItemStack.EMPTY, stick, ItemStack.EMPTY,
                ItemStack.EMPTY, stick.copy(), ItemStack.EMPTY, ItemStack.EMPTY, stick.copy(), ItemStack.EMPTY));
        var matches = l.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, l);
        h.assertTrue(matches.size() == 1 && matches.get(0).id().equals(Copperline.id("worldedit_wand"))
                && WorldEditItems.isWand(matches.get(0).value().assemble(input, l.registryAccess())),
                "three sticks should craft only the WorldEdit Wand: " + matches.stream().map(r -> r.id().toString()).toList());
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void theWandSelectsCornersWithoutBreakingBlocks(GameTestHelper h) {
        var p = editor(h, "WandClicker");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        var first = h.absolutePos(new BlockPos(2, 1, 2));
        var second = h.absolutePos(new BlockPos(5, 3, 6));
        h.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
        var left = CommonHooks.onLeftClickBlock(p, first, Direction.UP, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        h.assertTrue(left.isCanceled() && first.equals(selection.getCuboid().getPos1())
                && h.getLevel().getBlockState(first).is(Blocks.STONE), "left click should set pos1 and keep the block");
        var right = CommonHooks.onRightClickBlock(p, InteractionHand.MAIN_HAND, second,
                new net.minecraft.world.phys.BlockHitResult(second.getCenter(), Direction.UP, second, false));
        h.assertTrue(right.isCanceled() && second.equals(selection.getCuboid().getPos2()), "right click should set pos2");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void setClearsContainersWithoutSpillingAndUndoRestoresThem(GameTestHelper h) throws Exception {
        var p = editor(h, "ChestKeeper");
        var chestRel = new BlockPos(3, 2, 3);
        h.setBlock(chestRel, Blocks.CHEST);
        var chest = h.absolutePos(chestRel);
        ((ChestBlockEntity) h.getLevel().getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        select(p, h.absolutePos(new BlockPos(2, 2, 2)), h.absolutePos(new BlockPos(4, 3, 4)));

        h.assertTrue(run(p, "worldedit set stone") == 1 && h.getLevel().getBlockState(chest).is(Blocks.STONE), "set failed");
        var spilled = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(chest).inflate(4));
        h.assertTrue(spilled.isEmpty(), "replacing a chest spilled " + spilled.size() + " item entities");

        h.assertTrue(run(p, "worldedit undo") == 1, "undo failed");
        h.assertTrue(h.getLevel().getBlockEntity(chest) instanceof ChestBlockEntity restored
                && restored.getItem(0).is(Items.DIAMOND) && restored.getItem(0).getCount() == 7,
                "undo should restore the chest and its seven diamonds");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aRotatedPasteTurnsStairsAndKeepsJigsawData(GameTestHelper h) throws Exception {
        var p = editor(h, "Rotator");
        entrance(h, new BlockPos(1, 2, 1), "minecraft:building_entrance");
        h.setBlock(new BlockPos(2, 2, 1), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        select(p, h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(2, 2, 1)));
        h.assertTrue(run(p, "worldedit copy") == 1 && run(p, "worldedit rotate 1") == 1, "copy or rotate failed");

        var target = h.absolutePos(new BlockPos(1, 2, 5));
        h.assertTrue(run(p, "worldedit paste --at pos " + xyz(target)) == 1, "paste failed");
        var jigsaw = h.getLevel().getBlockState(target);
        var stairs = h.getLevel().getBlockState(target.south());
        // A clockwise quarter turn: the stair east of the jigsaw ends up south of it, and north-facing states face east.
        h.assertTrue(jigsaw.is(Blocks.JIGSAW) && JigsawBlock.getFrontFacing(jigsaw) == Direction.EAST
                && jigsawName(h, target).equals("minecraft:building_entrance"),
                "jigsaw " + jigsaw + " name " + jigsawName(h, target));
        h.assertTrue(stairs.is(Blocks.OAK_STAIRS) && stairs.getValue(StairBlock.FACING) == Direction.EAST,
                "stairs should be south of the jigsaw and face east: " + stairs);
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aSavedTemplatePastesBackWithItsJigsaw(GameTestHelper h) throws Exception {
        var p = editor(h, "TemplateSaver");
        entrance(h, new BlockPos(1, 2, 1), "minecraft:building_entrance");
        h.setBlock(new BlockPos(2, 2, 1), Blocks.OAK_PLANKS);
        h.setBlock(new BlockPos(2, 3, 2), Blocks.STRUCTURE_VOID);
        select(p, h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(2, 3, 2)));
        h.assertTrue(run(p, "worldedit template save worldedit_test/roundtrip house") == 1, "template save failed");

        var id = Copperline.id("worldedit_test/roundtrip/house");
        var template = h.getLevel().getStructureManager().get(id);
        h.assertTrue(template.isPresent(), "template was not saved as " + id);
        var blocks = TemplateBlocks.read(h.getLevel(), template.get());
        var connectors = WorldEditTemplates.connectors(blocks);
        h.assertTrue(connectors.size() == 1 && connectors.get(0).name().equals("minecraft:building_entrance")
                && connectors.get(0).front() == Direction.NORTH, "connectors " + connectors);
        h.assertTrue(blocks.blocks().size() == 7, "a structure void should stay out of the template: " + blocks.blocks().size());

        var target = h.absolutePos(new BlockPos(1, 2, 5));
        h.assertTrue(run(p, "worldedit template paste " + id + " --at pos " + xyz(target)) == 1, "template paste failed");
        h.assertTrue(jigsawName(h, target).equals("minecraft:building_entrance")
                && h.getLevel().getBlockState(target.east()).is(Blocks.OAK_PLANKS), "pasted template lost its jigsaw or planks");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aVillagePoolOnlyAcceptsBuildingsWithAStreetEntrance(GameTestHelper h) throws Exception {
        var p = editor(h, "PoolKeeper");
        var source = p.createCommandSourceStack().withPermission(0);
        entrance(h, new BlockPos(1, 2, 1), "minecraft:building_entrance");
        h.setBlock(new BlockPos(2, 2, 1), Blocks.OAK_PLANKS);
        select(p, h.absolutePos(new BlockPos(1, 2, 1)), h.absolutePos(new BlockPos(2, 2, 1)));
        h.assertTrue(run(p, "worldedit template save worldedit_test/pool good") == 1, "good save failed");
        select(p, h.absolutePos(new BlockPos(2, 2, 1)), h.absolutePos(new BlockPos(2, 2, 1)));
        h.assertTrue(run(p, "worldedit template save worldedit_test/pool bad") == 1, "bad save failed");

        // A scratch resources folder: tests never write into the source checkout.
        Path root = Files.createTempDirectory("worldedit-pool");
        Path pool = root.resolve("data/coppermine/worldgen/template_pool/expedition/v1/homes.json");
        Files.createDirectories(pool.getParent());
        Files.writeString(pool, "{\"fallback\": \"minecraft:empty\", \"elements\": []}", StandardCharsets.UTF_8);
        for (String name : List.of("good", "bad")) {
            var id = Copperline.id("worldedit_test/pool/" + name);
            Path file = root.resolve("data/coppermine/structure/worldedit_test/pool/" + name + ".nbt");
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                NbtIo.writeCompressed(h.getLevel().getStructureManager().get(id).orElseThrow().save(new CompoundTag()), out);
            }
        }

        var good = Copperline.id("worldedit_test/pool/good");
        h.assertTrue(WorldEditTemplateCommands.addToPool(source, root, HOMES, Copperline.id("worldedit_test/pool/bad"), 1) == 0
                && elements(pool) == 0, "a building without a street entrance entered the pool");
        h.assertTrue(WorldEditTemplateCommands.addToPool(source, root, Copperline.id("expedition/v1/squares"), good, 1) == 0,
                "an unsupported pool was edited");
        h.assertTrue(WorldEditTemplateCommands.addToPool(source, root, HOMES, good, 3) == 1
                && WorldEditTemplateCommands.addToPool(source, root, HOMES, good, 5) == 1, "a ready building was refused");
        var json = JsonParser.parseString(Files.readString(pool)).getAsJsonObject().getAsJsonArray("elements");
        var entry = json.get(0).getAsJsonObject();
        h.assertTrue(json.size() == 1 && entry.get("weight").getAsInt() == 5
                && entry.getAsJsonObject("element").get("location").getAsString().equals(good.toString())
                && entry.getAsJsonObject("element").get("element_type").getAsString().equals("minecraft:single_pool_element"),
                "pool should hold one single element at weight 5: " + json);

        h.assertTrue(WorldEditTemplates.safePath("../evil").isEmpty() && WorldEditTemplates.safePath("village/./x").isEmpty()
                && WorldEditTemplates.safePath("village/homes/cottage").isPresent()
                && WorldEditTemplates.resourceFile(root, ResourceLocation.fromNamespaceAndPath("coppermine", "a/../../evil"),
                        "structure", ".nbt").isEmpty()
                && WorldEditTemplates.resourceFile(root, ResourceLocation.withDefaultNamespace("village/x"),
                        "structure", ".nbt").isEmpty(), "export paths must stay inside data/coppermine");
        h.succeed();
    }

    private static int elements(Path pool) throws Exception {
        return JsonParser.parseString(Files.readString(pool)).getAsJsonObject().getAsJsonArray("elements").size();
    }

    @GameTest(template = "test_room")
    public static void anOversizedSelectionIsRefusedBeforeAnyWrite(GameTestHelper h) throws Exception {
        var p = editor(h, "BigDreamer");
        var corner = h.absolutePos(new BlockPos(1, 2, 1));
        h.setBlock(new BlockPos(1, 2, 1), Blocks.OAK_PLANKS);
        select(p, corner, corner.offset(299, 20, 299));
        h.assertTrue(run(p, "worldedit set stone") == 0 && h.getLevel().getBlockState(corner).is(Blocks.OAK_PLANKS),
                "a selection above worldEdit.maxBlocks was edited");
        h.succeed();
    }
}
