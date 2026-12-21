package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Changes the distribution within a paid Mineral Discoveries roll, never the number of rolls. */
@EventBusSubscriber(modid = "coppermine")
public final class MiningFocus {
    // Same bit order as SkillTrees.activeDiscoveries and MiningSkill.specimen.
    private static final List<String> NAMES = List.of("quartz", "luminous", "lapis", "tin");
    private MiningFocus() {}

    private static int weight(int rank) {
        return rank >= 40 ? 4 : rank >= 25 ? 3 : rank >= 15 ? 2 : 1;
    }

    private static int selected(ServerPlayer player) {
        return NAMES.indexOf(SkillTrees.readAllocation(player, SkillTrees.Skill.MINING).getString("SpecimenFocus"));
    }

    static int roll(ServerPlayer player) {
        int mask = SkillTrees.activeDiscoveries(player, SkillTrees.Skill.MINING);
        if (mask == 0) return -1;
        return roll(player.getRandom(), mask, MiningSkill.rank(player), selected(player));
    }

    static int roll(RandomSource random, int mask, int rank, int selected) {
        mask &= 0b1111;
        int bonus = weight(rank) - 1;
        if (bonus == 0 || selected < 0 || selected >= NAMES.size() || (mask & (1 << selected)) == 0)
            return SkillTrees.rollDiscovery(random, mask);
        if (random.nextInt(4) != 0) return -1;
        // Give the chosen type extra tickets in the existing single draw.
        int ticket = random.nextInt(Integer.bitCount(mask) + bonus);
        if (ticket < bonus) return selected;
        ticket -= bonus;
        for (int i = 0; i < NAMES.size(); i++) if ((mask & (1 << i)) != 0 && ticket-- == 0) return i;
        return -1;
    }

    private static int focus(ServerPlayer player, String request) {
        int mask = SkillTrees.activeDiscoveries(player, SkillTrees.Skill.MINING);
        int weight = weight(MiningSkill.rank(player));
        if ("off".equals(request)) {
            SkillTrees.allocation(player, SkillTrees.Skill.MINING).remove("SpecimenFocus");
            Copperline.say(player, "Mining focus off. Known specimens have equal weight.");
            return 1;
        }
        if (weight == 1 || mask == 0) {
            Copperline.say(player, "Focus requires Mining 15 and a known specimen from Mineral Discoveries.");
            return 0;
        }
        int choice = request == null ? selected(player) : NAMES.indexOf(request);
        boolean active = choice >= 0 && (mask & (1 << choice)) != 0;
        if (request != null && active)
            SkillTrees.allocation(player, SkillTrees.Skill.MINING).putString("SpecimenFocus", request);
        var options = new java.util.StringJoiner(", ");
        for (int i = 0; i < NAMES.size(); i++) if ((mask & (1 << i)) != 0) options.add(NAMES.get(i));
        String status = active ? NAMES.get(choice) + " (" + weight + " of " + (Integer.bitCount(mask) + weight - 1)
            + " shares)" : request == null ? "off" : request + " is locked. Focus unchanged";
        Copperline.say(player, "Mining focus · " + status + ". Choose " + options + " or off. Still 1 in 4 pockets.");
        return request == null || active ? 1 : 0;
    }

    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        var command = Commands.literal("focus").executes(ctx -> focus(ctx.getSource().getPlayerOrException(), null));
        for (var name : NAMES) command.then(Commands.literal(name).executes(ctx -> focus(ctx.getSource().getPlayerOrException(), name)));
        command.then(Commands.literal("off").executes(ctx -> focus(ctx.getSource().getPlayerOrException(), "off")));
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("mining").then(command)));
    }
}
