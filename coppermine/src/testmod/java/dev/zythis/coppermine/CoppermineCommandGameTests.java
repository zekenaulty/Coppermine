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
    private static final List<String> ROOTS = List.of("coppermine", "copperline");

    @GameTest(template = "test_room")
    public static void oldBookmarksAndNewGuideUseTheSameDispatcherAndOperatorGates(GameTestHelper h) throws Exception {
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
        var primary = dispatcher.getRoot().getChild("coppermine");
        var alias = dispatcher.getRoot().getChild("copperline");
        h.assertTrue(primary != null && alias != null && alias.getRedirect() == primary
                && alias.getCommand() == primary.getCommand(), "old books must reach the same status and descendants");
        for (String root : ROOTS) {
            h.assertTrue(dispatcher.execute(root, ordinary) == 1 && dispatcher.execute(root + " status", ordinary) == 1,
                    "missing station status under " + root);
            h.assertTrue(dispatcher.execute(root + " difficulty", console) == 1
                    && dispatcher.execute(root + " difficulty history", console) == 1, "console needs no player for " + root);
            for (String action : List.of("set expert", "cancel", "history")) {
                var input = root + " difficulty " + action;
                h.assertTrue(dispatcher.parse(input, ordinary).getReader().canRead()
                        && !dispatcher.parse(input, ordinary.withPermission(2)).getReader().canRead()
                        && !dispatcher.parse(input, console).getReader().canRead(), "wrong permission gate on " + input);
            }
        }
        reader.discard();
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void copperlineCompletesTheFullCoppermineTreeIncludingSeparatelyRegisteredBranches(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        var console = server.createCommandSourceStack().withSuppressedOutput();
        checkSuggestions(h, dispatcher, console, " ", "difficulty", "shop", "mining", "village", "qa");
        checkSuggestions(h, dispatcher, console, " diff", "difficulty");
        checkSuggestions(h, dispatcher, console, " difficulty set ex", "expert", "extreme");
        checkSuggestions(h, dispatcher, console, " shop buy andes", "andesite");
        h.succeed();
    }

    private static void checkSuggestions(GameTestHelper h, CommandDispatcher<CommandSourceStack> dispatcher,
                                         CommandSourceStack source, String suffix, String... examples) {
        List<String> first = null;
        for (String root : ROOTS) {
            String input = root + suffix;
            // Literal completions are synchronous. Never block the server thread waiting for an async provider.
            var result = dispatcher.getCompletionSuggestions(dispatcher.parse(input, source)).getNow(null);
            h.assertTrue(result != null, "missing literal suggestions for " + input);
            var names = result.getList().stream().map(Suggestion::getText).toList();
            h.assertTrue(names.containsAll(List.of(examples)) && (first == null || first.equals(names)),
                    "unexpected suggestions for " + input + " " + names);
            first = names;
        }
    }
}
