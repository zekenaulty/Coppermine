package dev.zythis.coppermine;

import dev.ftb.mods.ftbquests.quest.Quest;
import dev.ftb.mods.ftbquests.quest.ServerQuestFile;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Read-only supplement to FTB's team state. Never send a player's identity or accept a target team from the client. */
public interface QuestClaims {
    UUID coppermine$collector(Reward reward);

    record Request(long quest, int serial) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Copperline.id("quest_glance"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (b, v) -> b.writeLong(v.quest).writeInt(v.serial), b -> new Request(b.readLong(), b.readInt()));
        @Override public Type<Request> type() { return TYPE; }
    }

    record Detail(int serial, int knowledge, int mine, int others) implements CustomPacketPayload {
        static final Type<Detail> TYPE = new Type<>(Copperline.id("quest_detail"));
        static final StreamCodec<RegistryFriendlyByteBuf, Detail> CODEC = StreamCodec.of(
            (b, v) -> b.writeInt(v.serial).writeInt(v.knowledge).writeInt(v.mine).writeInt(v.others),
            b -> new Detail(b.readInt(), b.readInt(), b.readInt(), b.readInt()));
        @Override public Type<Detail> type() { return TYPE; }
    }

    /** Sent only to the player whose fabrication knowledge changed, even on a team-complete card. */
    record Knowledge(int mask) implements CustomPacketPayload {
        static final Type<Knowledge> TYPE = new Type<>(Copperline.id("quest_knowledge"));
        static final StreamCodec<RegistryFriendlyByteBuf, Knowledge> CODEC =
            StreamCodec.of((b, v) -> b.writeInt(v.mask), b -> new Knowledge(b.readInt()));
        @Override public Type<Knowledge> type() { return TYPE; }
    }

    static Detail detail(TeamData team, Quest quest, UUID viewer, int serial, int knowledge) {
        int mine = 0, others = 0;
        for (var reward : quest.getRewards()) {
            if (!team.isRewardClaimed(viewer, reward)) continue;
            UUID actor = reward.isTeamReward() ? ((QuestClaims) team).coppermine$collector(reward) : viewer;
            if (viewer.equals(actor)) mine++;
            else if (actor != null) others++;
        }
        return new Detail(serial, knowledge, mine, others);
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1")
            .playToServer(Request.TYPE, Request.CODEC, (request, ctx) -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                var book = ServerQuestFile.INSTANCE;
                var quest = book.getQuest(request.quest);
                if (quest == null || !QuestGlance.includes(quest)) return;
                book.getTeamData(player).ifPresent(team -> {
                    if (quest.isVisible(team)) ctx.reply(detail(team, quest, player.getUUID(), request.serial,
                        Copperline.data(player).getInt("FabricationKnowledge")));
                });
            })
            .playToClient(Knowledge.TYPE, Knowledge.CODEC, (update, ctx) ->
                dev.zythis.coppermine.client.LiveQuestCard.learn(update.mask))
            .playToClient(Detail.TYPE, Detail.CODEC, (detail, ctx) ->
                dev.zythis.coppermine.client.LiveQuestCard.receive(detail)));
    }
}
