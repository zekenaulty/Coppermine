package dev.mycraft.copperline;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** One editable player's entry for each end of the line, saved with that player's ledger. */
@EventBusSubscriber(modid = "mycraft")
public final class StationEntry {
    private StationEntry() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("copperline").then(Commands.literal("entry")
                .then(Commands.argument("words", StringArgumentType.greedyString()).executes(c ->
                        write(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "words"))))));
    }

    static int write(ServerPlayer p, String words) {
        if (!Copperline.has(p, Copperline.DELIVERY)) {
            Copperline.say(p, "Ada left space for the next keeper. Make the first delivery to open your page.");
            return 0;
        }
        String line = words.strip().replaceAll("[\\p{Cntrl}§]", "");
        if (line.isBlank() || line.codePointCount(0, line.length()) > 120) {
            Copperline.say(p, "Choose a line of 1 to 120 characters for this page.");
            return 0;
        }
        var d = Copperline.data(p);
        if (p.serverLevel().dimension() == Level.OVERWORLD) {
            for (String end : List.of(Copperline.HOME, Copperline.FIELD)) {
                if (!d.contains(end)) continue;
                BlockPos at = Copperline.site(d, end);
                if (!p.blockPosition().closerThan(at, 8) || Copperline.signed(p, end) == null
                        || !Copperline.canUse(p, at, InteractionHand.MAIN_HAND)) continue;
                var page = Copperline.child(Copperline.child(d, "keeperEntries"), end);
                page.putLong("where", at.asLong());
                page.putString("station", Copperline.label(d, end));
                page.putString("words", line);
                Journal.refresh(p);
                Copperline.say(p, "Your words are in the folio. Write here again to revise this station’s page.");
                return 1;
            }
        }
        Copperline.say(p, "Stand beside one of your signed stations to write its entry.");
        return 0;
    }

    static void appendPages(ServerPlayer p, List<Filterable<Component>> pages) {
        var entries = Copperline.data(p).getCompound("keeperEntries");
        for (String end : List.of(Copperline.HOME, Copperline.FIELD)) {
            if (!entries.contains(end, 10)) continue;
            var v = entries.getCompound(end);
            Journal.page(pages, "THE KEEPER’S ENTRY", v.getString("station") + " · " +
                    Copperline.coords(BlockPos.of(v.getLong("where"))) + "\n“" + v.getString("words") + "”");
        }
    }
}

