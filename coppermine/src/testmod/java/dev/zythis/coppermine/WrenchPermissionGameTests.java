package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import dev.zythis.coppermine.WrenchPreviewState.Access;
import dev.zythis.coppermine.WrenchPreviewState.Target;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class WrenchPermissionGameTests {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final BlockPos FURNACE = new BlockPos(3, 2, 3);

    private static ServerPlayer wrencher(GameTestHelper h) {
        var player = OmniToolGameTests.smith(h);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        var tool = OmniToolGameTests.fresh();
        tool.set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.WRENCH);
        player.setItemInHand(HAND, tool);
        var pos = h.absolutePos(FURNACE);
        player.setPos(pos.getX() + .5, pos.getY() + .5 - player.getEyeHeight(), pos.getZ() - 2);
        player.setXRot(0);
        player.setYRot(0);
        player.setYHeadRot(0);
        return player;
    }

    private static Target target(ServerPlayer player, BlockPos pos, WrenchTurn.Region region) {
        return Target.capture(player, pos, WrenchTurn.Basis.of(Direction.NORTH, Direction.SOUTH), region,
            Blocks.FURNACE.defaultBlockState());
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aWrenchReplyOnlyColoursItsOriginalAimWithinItsLifetime(GameTestHelper h) {
        var player = wrencher(h);
        var pos = h.absolutePos(FURNACE);
        var aim = target(player, pos, WrenchTurn.Region.LEFT);
        var state = new WrenchPreviewState();
        var first = state.poll(aim, 0);
        h.assertTrue(state.observe(aim, 1) == Access.UNKNOWN, "an unanswered turn looked allowed");
        state.observe(target(player, pos, WrenchTurn.Region.RIGHT), 10);
        state.receive(new WrenchPermission.Reply(first.serial(), true), 12);
        h.assertTrue(state.observe(aim, 13) == Access.UNKNOWN, "returning to the original region revived a reply");
        int sent = 1;
        for (int i = 14; i < 1000; i++) {
            if (state.poll(i % 2 == 0 ? aim : null, i) != null) sent++;
        }
        h.assertTrue(sent == 4, "aim churn escaped the four queries per second limit: " + sent);
        var next = state.poll(aim, 1000);
        state.receive(new WrenchPermission.Reply(next.serial(), false), 1020);
        state.receive(new WrenchPermission.Reply(first.serial(), true), 1021);
        state.receive(new WrenchPermission.Reply(next.serial(), true), 1022);
        h.assertTrue(state.observe(aim, 1023) == Access.DENIED, "late or duplicate green replaced a refusal");

        var refresh = state.poll(aim, 1250);
        state.receive(new WrenchPermission.Reply(refresh.serial(), true), 1700);
        h.assertTrue(state.observe(aim, 1701) == Access.ALLOWED, "valid refresh was lost");
        h.assertTrue(state.observe(aim, 1900) == Access.UNKNOWN, "age was measured from receipt instead of send");
        var late = state.poll(aim, 1901);
        h.assertTrue(state.poll(aim, 2400) == null, "repeated a pending request early");
        state.receive(new WrenchPermission.Reply(late.serial(), true), 2551);
        h.assertTrue(state.observe(aim, 2552) == Access.UNKNOWN, "expired answer became green");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void changingWorldBlockToolOrModeInvalidatesTheWrenchHint(GameTestHelper h) {
        var player = wrencher(h);
        var pos = h.absolutePos(FURNACE);
        var aim = target(player, pos, WrenchTurn.Region.LEFT);
        var otherLevel = h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        var world = new Target(otherLevel, player, aim.stack(), aim.slot(), aim.tool(), aim.mode(), aim.ctrl(),
            aim.engineering(), aim.damage(), pos, aim.state(), aim.basis(), aim.region(), aim.result());
        var moved = target(player, pos.east(), aim.region());
        h.setBlock(FURNACE, Blocks.FURNACE);
        var replaced = target(player, pos, aim.region());
        player.getMainHandItem().set(ToolmakingContent.OMNI_MODE.get(), OmniTool.Mode.SMART);
        var switched = target(player, pos, aim.region());
        player.setItemInHand(HAND, player.getMainHandItem().copy());
        var swapped = target(player, pos, aim.region());
        invalidates(h, aim, world);
        invalidates(h, aim, moved);
        invalidates(h, aim, replaced);
        invalidates(h, replaced, switched);
        invalidates(h, switched, swapped);
        h.succeed();
    }

    private static void invalidates(GameTestHelper h, Target initial, Target changed) {
        var state = new WrenchPreviewState();
        var ask = state.poll(initial, 0);
        var reply = new WrenchPermission.Reply(ask.serial(), true);
        state.receive(reply, 10);
        h.assertTrue(state.observe(initial, 15) == Access.ALLOWED, "missing positive control");
        h.assertTrue(state.observe(changed, 20) == Access.UNKNOWN, "old hint survived a context change");
        var pending = state.poll(initial, 250);
        state.clear();
        state.receive(new WrenchPermission.Reply(pending.serial(), true), 260);
        h.assertTrue(state.observe(initial, 270) == Access.UNKNOWN, "logout or Use retained an in-flight hint");
    }

    @GameTest(template = "test_room", batch = "wrench_claims", timeoutTicks = 40)
    public static void wrenchChecksInteractionAndDoesNotAuthorizeTheNextClick(GameTestHelper h) {
        var owner = wrencher(h);
        var visitor = wrencher(h);
        CommissionRewardGameTests.login(owner);
        CommissionRewardGameTests.login(visitor);
        var level = h.getLevel();
        var pos = h.absolutePos(FURNACE);
        h.setBlock(FURNACE, Blocks.FURNACE);
        var state = level.getBlockState(pos);
        var manager = FTBChunksAPI.api().getManager();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var chunk = new ChunkDimPos(level, pos);
        var data = manager.getOrCreateData(owner);
        data.getTeam().setProperty(FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PRIVATE);
        data.getTeam().setProperty(FTBChunksProperties.BLOCK_EDIT_MODE, PrivacyMode.PRIVATE);
        data.getTeam().setProperty(FTBChunksProperties.BLOCK_EDIT_AND_INTERACT_MODE, PrivacyMode.PRIVATE);
        h.assertTrue(manager.getChunk(chunk) == null && data.claim(source, chunk, false).isSuccess(), "claim setup");
        try {
            var preview = new WrenchPreviewState();
            var aim = target(visitor, pos, WrenchTurn.Region.LEFT);
            var ask = preview.poll(aim, 0);
            var denied = WrenchPermission.answer(visitor, ask, 0);
            h.assertTrue(denied != null && !denied.allowed(), "a private furnace showed green to a visitor");
            preview.receive(denied, 10);
            h.assertTrue(preview.observe(aim, 20) == Access.DENIED, "the preview lost the refusal");
            h.assertTrue(WrenchPermission.answer(visitor, ask, 0) == null, "server answered twice in one tick");
            var own = WrenchPermission.answer(owner, new WrenchPreviewState().poll(target(owner, pos, aim.region()), 0), 0);
            h.assertTrue(own != null && own.allowed(), "owner was refused");

            data.getTeam().setProperty(FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PUBLIC);
            var allowed = WrenchPermission.answer(visitor, preview.poll(aim, 250), 5);
            h.assertTrue(allowed != null && allowed.allowed() && Copperline.canUse(visitor, pos, HAND)
                && !IntegrationContent.mightModify(visitor, pos, HAND), "interaction-only visitor needed edit rights");
            preview.receive(allowed, 251);
            h.assertTrue(preview.observe(aim, 252) == Access.ALLOWED, "visitor grant did not refresh");

            data.getTeam().setProperty(FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PRIVATE);
            var contents = new ItemStack(Items.PAPER, 13);
            var tool = visitor.getMainHandItem().copy();
            var furnace = (FurnaceBlockEntity) level.getBlockEntity(pos);
            furnace.setItem(0, contents.copy());
            var hit = new BlockHitResult(aim.basis().aim(pos, aim.region()), Direction.NORTH, pos, false);
            visitor.gameMode.useItemOn(visitor, level, visitor.getMainHandItem(), HAND, hit);
            h.assertTrue(level.getBlockState(pos) == state && !Copperline.canUse(visitor, pos, HAND),
                "the hint authorized Use after revocation");
            h.assertTrue(furnace == level.getBlockEntity(pos) && ItemStack.matches(contents, furnace.getItem(0))
                && ItemStack.matches(tool, visitor.getMainHandItem()), "refusal changed the furnace, stock or tool");
            data.getTeam().setProperty(FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PUBLIC);
            visitor.gameMode.useItemOn(visitor, level, visitor.getMainHandItem(), HAND, hit);
            h.assertTrue(level.getBlockState(pos) != state, "the same permitted hit did not turn the furnace");

            // An early tool gets the same claim decision on Create turns. Use still goes through the actual event.
            var box = CompoundGearboxContent.TIERS.getFirst().get();
            var from = box.defaultBlockState();
            level.setBlockAndUpdate(pos, from);
            var next = OmniWrench.nativeResult(from, level, pos, Direction.NORTH);
            var turn = Target.capture(visitor, pos, aim.basis(), null, next);
            data.getTeam().setProperty(FTBChunksProperties.BLOCK_INTERACT_MODE, PrivacyMode.PRIVATE);
            var blocked = WrenchPermission.answer(visitor, preview.poll(turn, 500), 10);
            h.assertTrue(blocked != null && !blocked.allowed(), "early gearbox preview missed private claim");
            visitor.gameMode.useItemOn(visitor, level, visitor.getMainHandItem(), HAND, hit);
            h.assertTrue(level.getBlockState(pos) == from && ItemStack.matches(tool, visitor.getMainHandItem()),
                "private claim allowed the early turn");
            var mine = Target.capture(owner, pos, aim.basis(), null, next);
            var ok = WrenchPermission.answer(owner, new WrenchPreviewState().poll(mine, 0), 10);
            owner.gameMode.useItemOn(owner, level, owner.getMainHandItem(), HAND, hit);
            h.assertTrue(ok != null && ok.allowed() && level.getBlockState(pos) == next && next != from,
                "owner preview did not match the end swap");
        } finally {
            manager.getChunk(chunk).unclaim(source, true);
        }
        h.succeed();
    }
}
