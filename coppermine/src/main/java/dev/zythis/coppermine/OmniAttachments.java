package dev.zythis.coppermine;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Installed utility items retain their actual components; belt inventory remains on the belt. */
public final class OmniAttachments {
    private static final String DATA = "OmniAttachments";

    public enum Type {
        BELT_TERMINAL, SURVEY_CORD, SURVEY_COMPASS;
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    private OmniAttachments() {}

    public static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1")
            .playToServer(OmniActionPayload.TYPE, OmniActionPayload.CODEC, OmniActionPayload::handle)
            .playToServer(OmniModifierPayload.TYPE, OmniModifierPayload.CODEC, OmniModifierPayload::handle)
            .playToServer(WrenchPermission.Ask.TYPE, WrenchPermission.Ask.CODEC, WrenchPermission::handle)
            .playToClient(WrenchPermission.Reply.TYPE, WrenchPermission.Reply.CODEC, (reply, ctx) ->
                dev.zythis.coppermine.client.WrenchPreviewClient.receive(reply)));
    }

    public static Type byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < Type.values().length ? Type.values()[ordinal] : null;
    }

    public static Component label(Type type) {
        return Component.translatable("omni.coppermine.attachment." + type.key());
    }

    public static Type kindOf(ItemStack item) {
        if (item.is(BeltContent.TERMINAL.get())) return Type.BELT_TERMINAL;
        if (item.is(FieldKitContent.SURVEY_CORD.get())) return Type.SURVEY_CORD;
        if (item.is(ExpeditionContent.COMPASS.get())) return Type.SURVEY_COMPASS;
        return null;
    }

    private static Item item(Type type) {
        return switch (type) {
            case BELT_TERMINAL -> BeltContent.TERMINAL.get();
            case SURVEY_CORD -> FieldKitContent.SURVEY_CORD.get();
            case SURVEY_COMPASS -> ExpeditionContent.COMPASS.get();
        };
    }

    private static CompoundTag stored(ItemStack tool, Type type) {
        return tool.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
            .copyTag().getCompound(DATA).getCompound(type.key());
    }

    /** Read-only, including on a fresh creative/JEI stack. No identity is assigned here. */
    public static boolean has(ItemStack tool, Type type) {
        return type != null && OmniTool.is(tool)
            && BuiltInRegistries.ITEM.getKey(item(type)).toString().equals(stored(tool, type).getString("id"));
    }

    public static ItemStack attachment(ItemStack tool, Type type, HolderLookup.Provider lookup) {
        if (!has(tool, type)) return ItemStack.EMPTY;
        var result = ItemStack.parseOptional(lookup, stored(tool, type));
        return kindOf(result) == type ? result : ItemStack.EMPTY;
    }

    static void save(ItemStack tool, Type type, ItemStack attachment, HolderLookup.Provider lookup) {
        if (!OmniTool.is(tool) || kindOf(attachment) != type) return;
        CustomData.update(DataComponents.CUSTOM_DATA, tool,
            data -> Copperline.child(data, DATA).put(type.key(), attachment.copyWithCount(1).save(lookup)));
    }

    /** Preview only: neither input is consumed or modified. The table pays for the returned item once. */
    public static ItemStack install(ItemStack tool, ItemStack attachment, HolderLookup.Provider lookup) {
        Type type = kindOf(attachment);
        if (!OmniTool.is(tool) || type == null || has(tool, type)) return ItemStack.EMPTY;
        var result = tool.copy();
        OmniTool.identify(result);
        save(result, type, attachment, lookup);
        return result;
    }

    static InteractionResult measure(UseOnContext context) {
        var tool = context.getItemInHand();
        if (!has(tool, Type.SURVEY_CORD)) return InteractionResult.PASS;
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (!(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.FAIL;
        return measure(player, tool, context.getClickedPos(), context.getHand()) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }

    static boolean measure(ServerPlayer player, ItemStack tool, BlockPos at, InteractionHand hand) {
        var cord = attachment(tool, Type.SURVEY_CORD, player.registryAccess());
        if (cord.isEmpty() || !SurveyCordItem.survey(player, cord, at, hand)) return false;
        save(tool, Type.SURVEY_CORD, cord, player.registryAccess());
        player.getInventory().setChanged();
        return true;
    }

    static InteractionResultHolder<ItemStack> survey(Level level, Player player, ItemStack tool) {
        if (!has(tool, Type.SURVEY_COMPASS)) return InteractionResultHolder.pass(tool);
        if (!level.isClientSide) {
            var compass = attachment(tool, Type.SURVEY_COMPASS, player.registryAccess());
            if (compass.isEmpty()) return InteractionResultHolder.fail(tool);
            SurveyCompass.useSurvey(level, player, compass);
            save(tool, Type.SURVEY_COMPASS, compass, player.registryAccess());
            player.getInventory().setChanged();
            player.getCooldowns().addCooldown(tool.getItem(), 8);
        }
        return InteractionResultHolder.sidedSuccess(tool, level.isClientSide);
    }
}
