package dev.zythis.coppermine.compat;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import dev.zythis.coppermine.GardenPotBlock;
import dev.zythis.coppermine.GardenPotEntity;
import dev.zythis.coppermine.TieredStorageEntity;
import dev.zythis.coppermine.WorkshopGuidance;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.JadeIds;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade's crosshair panel for Copperline blocks. Garden pots show their plant, how fast it grows and how long it has
 * left; our machines show the same readout Create's goggles give, for a player not wearing goggles (with goggles on,
 * Create's own panel already shows it). Inventories come from Jade itself through the blocks' item handlers.
 * These read the client's copy of the block entity. A furnace's compressed fuel reserve lives only on the server, so
 * that line comes through Jade's server data.
 */
@WailaPlugin
public final class CopperlineJade implements IWailaPlugin {
    @Override public void register(IWailaCommonRegistration r){
        r.registerBlockDataProvider(FuelReserve.INSTANCE,AbstractFurnaceBlockEntity.class);
        r.registerBlockDataProvider(Workshop.INSTANCE,com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity.class);
        r.registerBlockDataProvider(Workshop.INSTANCE,com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity.class);
        r.registerBlockDataProvider(Workshop.INSTANCE,com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity.class);
        r.registerBlockDataProvider(Workshop.INSTANCE,com.simibubi.create.content.kinetics.saw.SawBlockEntity.class);
        r.registerBlockDataProvider(Workshop.INSTANCE,com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity.class);
    }
    @Override public void registerClient(IWailaClientRegistration r){
        r.registerBlockComponent(Pot.INSTANCE,GardenPotBlock.class);
        r.registerBlockComponent(Readout.INSTANCE,Block.class);
        r.registerBlockComponent(Gates.INSTANCE,Block.class);
        r.registerBlockComponent(FuelReserve.INSTANCE,AbstractFurnaceBlock.class);
        r.registerBlockComponent(MatrixHint.INSTANCE,Block.class);
        r.registerBlockComponent(Workshop.INSTANCE,Block.class);
    }

    enum Workshop implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;
        @Override public ResourceLocation getUid() { return ResourceLocation.fromNamespaceAndPath("coppermine", "workshop"); }
        @Override public void appendServerData(CompoundTag data, BlockAccessor at) {
            if (!(at.getPlayer() instanceof ServerPlayer player) || player.level() != at.getLevel()) return;
            var lines = WorkshopGuidance.targeting(player, at.getPosition());
            if (lines.isEmpty()) return;
            data.putLong("WorkshopAnchor", at.getPosition().asLong());
            data.putString("WorkshopHint", String.join("\n", lines));
        }
        @Override public void appendTooltip(ITooltip tip, BlockAccessor at, IPluginConfig config) {
            var data = at.getServerData();
            if (!data.contains("WorkshopHint") || data.getLong("WorkshopAnchor") != at.getPosition().asLong()) return;
            var lines = data.getString("WorkshopHint").split("\n");
            for (int i = 0; i < lines.length; i++)
                tip.add(Component.literal(lines[i]).withStyle(i == 0 ? ChatFormatting.GOLD : ChatFormatting.AQUA));
        }
    }

    /** Jade sees one ordinary stack per occupied cell. Do not present that preview as a stock count. */
    enum MatrixHint implements IBlockComponentProvider {
        INSTANCE;
        @Override public ResourceLocation getUid() { return ResourceLocation.fromNamespaceAndPath("coppermine", "matrix_hint"); }
        @Override public int getDefaultPriority() { return 1001; } // After Jade's ItemStorageProvider.
        @Override public void appendTooltip(ITooltip tip, BlockAccessor at, IPluginConfig config) {
            if (at.getBlockEntity() instanceof TieredStorageEntity storage && storage.protectedStock()) {
                tip.replace(JadeIds.UNIVERSAL_ITEM_STORAGE, Component.translatable("jade.coppermine.matrix_hint"));
            }
        }
    }

    /** How much compressed fuel a furnace, smoker or blast furnace still holds, and that breaking it returns it (#379). */
    enum FuelReserve implements IBlockComponentProvider,IServerDataProvider<BlockAccessor>{
        INSTANCE;
        final ResourceLocation id=ResourceLocation.fromNamespaceAndPath("coppermine","fuel_reserve");
        @Override public ResourceLocation getUid(){return id;}
        @Override public void appendServerData(CompoundTag data,BlockAccessor at){
            if(!(at.getBlockEntity() instanceof AbstractFurnaceBlockEntity furnace))return;
            var reserve=dev.zythis.coppermine.CompressedFuel.reserve(furnace);
            if(reserve.empty())return;
            data.putString("CoppermineFuelReserveBase",BuiltInRegistries.ITEM.getKey(reserve.base()).toString());
            data.putLong("CoppermineFuelReserve",reserve.units());
        }
        @Override public void appendTooltip(ITooltip tip,BlockAccessor at,IPluginConfig config){
            var data=at.getServerData();
            var base=ResourceLocation.tryParse(data.getString("CoppermineFuelReserveBase"));
            if(base==null||!data.contains("CoppermineFuelReserve"))return;
            for(var line:dev.zythis.coppermine.CompressedFuel.reserveLines(BuiltInRegistries.ITEM.get(base),data.getLong("CoppermineFuelReserve")))
                tip.add(line);
        }
    }

    enum Gates implements IBlockComponentProvider{
        INSTANCE;
        @Override public ResourceLocation getUid(){return ResourceLocation.fromNamespaceAndPath("coppermine","gate_guide");}
        @Override public void appendTooltip(ITooltip tip,BlockAccessor at,IPluginConfig config){
            var block=at.getBlockState().getBlock();
            if(!(block instanceof dev.zythis.coppermine.HubContent.GateBlock)&&!(block instanceof dev.zythis.coppermine.WildsContent.GateBlock)&&block!=dev.zythis.coppermine.DungeonContent.GATE.get())return;
            String id=BuiltInRegistries.BLOCK.getKey(block).getPath();
            tip.add(Component.translatable("guide.coppermine.gate."+id).withStyle(ChatFormatting.AQUA));
            tip.add(Component.translatable("guide.coppermine.gate.use"));
            if(at.showDetails())tip.add(Component.translatable("guide.coppermine.gate.move").withStyle(ChatFormatting.GRAY));
        }
    }

    enum Pot implements IBlockComponentProvider{
        INSTANCE;
        final ResourceLocation id=ResourceLocation.fromNamespaceAndPath("coppermine","garden_pot");
        @Override public ResourceLocation getUid(){return id;}
        @Override public void appendTooltip(ITooltip tip,BlockAccessor at,IPluginConfig config){
            if(!(at.getBlockEntity() instanceof GardenPotEntity pot))return;
            if(pot.planted())tip.add(Component.translatable("jade.coppermine.pot.plant",pot.plant().getHoverName()));
            tip.add(Component.literal(pot.status()).withStyle(pot.ready()?ChatFormatting.GREEN:pot.canGrow()||!pot.planted()?ChatFormatting.GRAY:ChatFormatting.RED));
            if(!pot.planted()||pot.ready()||!pot.canGrow())return;
            float perSecond=Math.max(1,at.tickRate());
            int left=pot.ticksLeft();
            tip.add(Component.translatable("jade.coppermine.pot.left",duration((int)Math.ceil(left/perSecond))));
            MutableComponent rate=Component.translatable(pot.rate()>1?"jade.coppermine.pot.rate_watered":"jade.coppermine.pot.rate",
                duration((int)Math.ceil(GardenPotEntity.ripenTicks(pot.tree(),pot.rate(),false)/perSecond)));
            if(pot.fed())rate.append(Component.translatable("jade.coppermine.pot.fed"));
            tip.add(rate.withStyle(ChatFormatting.DARK_GRAY));
            if(pot.water()>0)tip.add(Component.translatable("jade.coppermine.pot.water",pot.water(),GardenPotEntity.WATER_CAPACITY).withStyle(ChatFormatting.DARK_AQUA));
        }
    }
    static String duration(int seconds){
        return seconds<60?seconds+" s":String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }

    /** Our machines' goggle readout. Lines are indented for Create's goggle icon; Jade lays its own lines out. */
    enum Readout implements IBlockComponentProvider{
        INSTANCE;
        final ResourceLocation id=ResourceLocation.fromNamespaceAndPath("coppermine","machine_readout");
        @Override public ResourceLocation getUid(){return id;}
        @Override public void appendTooltip(ITooltip tip,BlockAccessor at,IPluginConfig config){
            var be=at.getBlockEntity();
            if(!(be instanceof IHaveGoggleInformation goggles)||at.getPlayer()==null||GogglesItem.isWearingGoggles(at.getPlayer()))return;
            var type=BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
            if(type==null||!type.getNamespace().equals("coppermine"))return;
            var lines=new ArrayList<Component>();
            try{goggles.addToGoggleTooltip(lines,at.showDetails());}catch(RuntimeException e){return;} // a half-synced machine must not break the panel
            for(var line:lines)if(!line.getString().isBlank())tip.add(trimmed(line));
        }
    }
    static Component trimmed(Component line){
        if(!(line.getContents() instanceof PlainTextContents.LiteralContents text)||!text.text().startsWith(" "))return line;
        var out=Component.literal(text.text().stripLeading()).setStyle(line.getStyle());
        for(var part:line.getSiblings())out.append(part);
        return out;
    }
}
