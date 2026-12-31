package dev.zythis.coppermine.client;

import dev.ftb.mods.ftbquests.client.ClientQuestFile;
import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.zythis.coppermine.QuestClaims;
import dev.zythis.coppermine.QuestGlance;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** One visible card. Ask only when the card or its FTB state changes, never every frame. */
public final class LiveQuestCard {
    private static int sequence;
    private static long open;
    private static QuestClaims.Detail latest;
    private int serial;
    private Quest card;
    private TeamData team;
    private QuestGlance.State state;

    public static void receive(QuestClaims.Detail detail) {
        if (detail.serial() == sequence) latest = detail;
    }

    public static void learn(int knowledge) {
        // Replies and knowledge changes arrive in server order. A pending request will read the new mask.
        if (latest != null && latest.serial() == sequence)
            latest = new QuestClaims.Detail(sequence, knowledge, latest.mine(), latest.others(), latest.met());
    }

    public static void needs(long quest, int met) {
        if (quest == open && latest != null && latest.serial() == sequence)
            latest = new QuestClaims.Detail(sequence, latest.knowledge(), latest.mine(), latest.others(), met);
    }

    public Component read(Quest quest) {
        var player = Minecraft.getInstance().player;
        var book = ClientQuestFile.INSTANCE;
        if (player == null || book == null || book.selfTeamData == null || !QuestGlance.includes(quest)) return null;
        var current = QuestGlance.read(book.selfTeamData, quest, player.getUUID());
        if (quest != card || team != book.selfTeamData || !current.equals(state)) {
            team = book.selfTeamData;
            card = quest;
            state = current;
            serial = ++sequence;
            open = quest.id;
            if (state.needsDetail()) PacketDistributor.sendToServer(new QuestClaims.Request(quest.id, serial));
        }
        return state.render(latest != null && latest.serial() == serial ? latest : null);
    }
}
