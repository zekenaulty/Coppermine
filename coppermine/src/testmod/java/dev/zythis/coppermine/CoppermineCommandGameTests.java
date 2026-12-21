package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.suggestion.Suggestion;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ClickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class CoppermineCommandGameTests {
    @GameTest(template = "test_room")
    public static void coppermineGuideAndConsoleRespectOperatorGates(GameTestHelper h) throws Exception {
        var server = h.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var console = server.createCommandSourceStack().withSuppressedOutput();
        var reader = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "GuideReader"));
        var ordinary = reader.createCommandSourceStack().withPermission(0).withSuppressedOutput();
        var guide = IndustrialProfile.guideLink().getStyle().getClickEvent();
        h.assertTrue(guide != null && guide.getAction() == ClickEvent.Action.RUN_COMMAND
                && guide.getValue().equals("/coppermine difficulty")
                && dispatcher.execute(guide.getValue().substring(1), ordinary) == 1,
                "the welcome link must run the new read-only guide for an ordinary player");
        h.assertTrue(dispatcher.execute("coppermine", ordinary) == 1 && dispatcher.execute("coppermine status", ordinary) == 1,
                "both the bare command and status must show station progress");
        h.assertTrue(dispatcher.execute("coppermine difficulty", console) == 1
                && dispatcher.execute("coppermine difficulty history", console) == 1, "console needs no player");
        for (String action : List.of("set expert", "cancel", "history")) {
            var input = "coppermine difficulty " + action;
            h.assertTrue(dispatcher.parse(input, ordinary).getReader().canRead()
                    && !dispatcher.parse(input, ordinary.withPermission(2)).getReader().canRead()
                    && !dispatcher.parse(input, console).getReader().canRead(), "wrong permission gate on " + input);
        }
        reader.discard();
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void coppermineCompletesItsOwnBranchesAndLeavesCopperlineFree(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var console = server.createCommandSourceStack().withSuppressedOutput();
        // The pinned test pack has no other provider for this root. A redirect would claim it on every reload.
        h.assertTrue(dispatcher.getRoot().getChild("copperline") == null, "leave /copperline free for other mods");
        checkSuggestions(h, dispatcher, console, "copper", "coppermine");
        checkSuggestions(h, dispatcher, console, "coppermine ", "difficulty", "shop", "mining", "village", "qa");
        checkSuggestions(h, dispatcher, console, "coppermine diff", "difficulty");
        checkSuggestions(h, dispatcher, console, "coppermine difficulty set ex", "expert", "extreme");
        checkSuggestions(h, dispatcher, console, "coppermine shop buy andes", "andesite");
        h.succeed();
    }

    private static void checkSuggestions(GameTestHelper h, CommandDispatcher<CommandSourceStack> dispatcher,
                                         CommandSourceStack source, String input, String... examples) {
        // Literal completions are synchronous. Never block the server thread waiting for an async provider.
        var result = dispatcher.getCompletionSuggestions(dispatcher.parse(input, source)).getNow(null);
        h.assertTrue(result != null, "missing literal suggestions for " + input);
        var names = result.getList().stream().map(Suggestion::getText).toList();
        h.assertTrue(names.containsAll(List.of(examples)), "unexpected suggestions for " + input + " " + names);
    }
}
