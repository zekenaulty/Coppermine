package dev.mycraft.copperline;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.core.component.DataComponents;

/**
 * Tools built from parts at a Toolmaking Module: a head (which decides the tool and most of its stats), a handle and a
 * binding. The parts are remembered on the tool, so it can be modified (swap a part) and repaired (with its head's
 * metal) at the same table. A tool's custom name, enchantments and any other data survive every change.
 *
 * <p>The tools are real vanilla pickaxes, axes and hoes underneath, so stripping, tilling, enchanting and every
 * "is this an axe" check keep working. Their stats live on the stack, set when they are made.
 */
public final class ModularTools {
    private ModularTools(){}
    /** One unit of the head's repair metal restores this fraction of the tool's durability. */
    public static final float REPAIR_PER_UNIT=.25f;

    /** The parts a tool was made from. */
    public record Parts(Item head,Item handle,Item binding){
        public static final Codec<Parts> CODEC=RecordCodecBuilder.create(i->i.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("head").forGetter(Parts::head),
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("handle").forGetter(Parts::handle),
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("binding").forGetter(Parts::binding)).apply(i,Parts::new));
        public static final StreamCodec<RegistryFriendlyByteBuf,Parts> STREAM=StreamCodec.composite(
            ByteBufCodecs.registry(Registries.ITEM),Parts::head,ByteBufCodecs.registry(Registries.ITEM),Parts::handle,
            ByteBufCodecs.registry(Registries.ITEM),Parts::binding,Parts::new);
        public ToolPart headPart(){return ToolPart.of(head);}
        public ToolPart handlePart(){return ToolPart.of(handle);}
        public ToolPart bindingPart(){return ToolPart.of(binding);}
        public Item part(ToolPart.Slot slot){return switch(slot){case HEAD->head;case HANDLE->handle;case BINDING->binding;};}
        public Parts with(ToolPart.Slot slot,Item item){
            return switch(slot){case HEAD->new Parts(item,handle,binding);case HANDLE->new Parts(head,item,binding);case BINDING->new Parts(head,handle,item);};
        }
    }

    public static Parts parts(ItemStack tool){return tool.get(ToolmakingContent.PARTS.get());}
    public static boolean isModular(ItemStack s){return s.getItem() instanceof Modular;}
    /** The item a head of this kind makes. */
    public static Item toolFor(ToolPart.Kind kind){
        return switch(kind){case PICKAXE->ToolmakingContent.PICKAXE.get();case AXE->ToolmakingContent.AXE.get();case HOE->ToolmakingContent.HOE.get();};
    }

    /** A new tool from three parts, or empty when they do not make one. */
    public static ItemStack assemble(ItemStack head,ItemStack handle,ItemStack binding){
        if(!ToolPart.is(head,ToolPart.Slot.HEAD)||!ToolPart.is(handle,ToolPart.Slot.HANDLE)||!ToolPart.is(binding,ToolPart.Slot.BINDING))return ItemStack.EMPTY;
        return build(new Parts(head.getItem(),handle.getItem(),binding.getItem()));
    }
    public static ItemStack build(Parts parts){
        var h=parts.headPart();if(h==null||h.tool().isEmpty())return ItemStack.EMPTY;
        var tool=new ItemStack(toolFor(h.tool().get()));
        tool.set(ToolmakingContent.PARTS.get(),parts);apply(tool);return tool;
    }
    /** Can {@code part} replace the matching part of {@code tool}? A head must make the same kind of tool. */
    public static boolean fits(ItemStack tool,ItemStack part){
        var parts=parts(tool);var data=ToolPart.of(part);if(parts==null||data==null)return false;
        if(parts.part(data.slot())==part.getItem())return false;
        if(data.slot()!=ToolPart.Slot.HEAD)return true;
        var current=parts.headPart();
        return data.tool().isPresent()&&current!=null&&current.tool().equals(data.tool());
    }
    /**
     * {@code tool} with {@code part} fitted in its place; everything else about the tool is kept. A new head brings
     * fresh durability (wear is in the head); a new handle or binding keeps the wear, within the new maximum.
     */
    public static ItemStack modify(ItemStack tool,ItemStack part){
        if(!fits(tool,part))return ItemStack.EMPTY;
        var data=ToolPart.of(part);var out=tool.copyWithCount(1);
        out.set(ToolmakingContent.PARTS.get(),parts(tool).with(data.slot(),part.getItem()));
        int damage=data.slot()==ToolPart.Slot.HEAD?0:tool.getDamageValue();
        apply(out);out.setDamageValue(Math.min(damage,out.getMaxDamage()-1));
        return out;
    }
    /** The repair metal for {@code tool}'s head, or null. */
    public static Item repairItem(ItemStack tool){var p=parts(tool);var h=p==null?null:p.headPart();return h==null?null:h.repair().orElse(null);}
    /** How many units of repair metal would mend {@code tool} completely. */
    public static int repairUnits(ItemStack tool){
        if(!tool.isDamaged())return 0;
        int per=Math.max(1,Math.round(tool.getMaxDamage()*REPAIR_PER_UNIT));
        return (tool.getDamageValue()+per-1)/per;
    }
    /** {@code tool} mended with up to {@code units} of repair metal. */
    public static ItemStack repair(ItemStack tool,int units){
        var out=tool.copyWithCount(1);int per=Math.max(1,Math.round(tool.getMaxDamage()*REPAIR_PER_UNIT));
        out.setDamageValue(Math.max(0,tool.getDamageValue()-per*Math.min(units,repairUnits(tool))));
        return out;
    }

    /** Write the stats the parts give: durability, mining rules and speed, attack. */
    static void apply(ItemStack tool){
        var parts=parts(tool);if(parts==null)return;
        ToolPart head=parts.headPart(),handle=parts.handlePart(),binding=parts.bindingPart();
        if(head==null||head.tool().isEmpty())return;
        var kind=head.tool().get();
        float mult=(handle==null?1:handle.durabilityMultiplier())*(binding==null?1:binding.durabilityMultiplier());
        tool.set(DataComponents.MAX_DAMAGE,Math.max(1,Math.round(head.durability()*mult)));
        var rules=new ArrayList<Tool.Rule>();
        head.incorrectFor().ifPresent(tag->rules.add(Tool.Rule.deniesDrops(tag)));
        rules.add(Tool.Rule.minesAndDrops(kind.mines,head.speed()));
        tool.set(DataComponents.TOOL,new Tool(rules,1f,1));
        tool.set(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.builder()
            .add(Attributes.ATTACK_DAMAGE,new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID,head.attack(),AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND)
            .add(Attributes.ATTACK_SPEED,new AttributeModifier(Item.BASE_ATTACK_SPEED_ID,kind.attackSpeed,AttributeModifier.Operation.ADD_VALUE),EquipmentSlotGroup.MAINHAND)
            .build());
    }
    /** Traits from every part of the tool. */
    public static List<ToolPart.Trait> traits(ItemStack tool){
        var out=new ArrayList<ToolPart.Trait>();var parts=parts(tool);if(parts==null)return out;
        for(var p:List.of(parts.headPart(),parts.handlePart(),parts.bindingPart()))
            if(p!=null)p.trait().ifPresent(t->{if(!out.contains(t))out.add(t);});
        return out;
    }
    public static boolean has(ItemStack tool,ToolPart.Trait trait){return traits(tool).contains(trait);}
    /** Mining speed of the tool's head (1 for anything that is not modular). */
    public static float speed(ItemStack tool){var p=parts(tool);var h=p==null?null:p.headPart();return h==null?1:h.speed();}
    /**
     * How much faster a golem works with this tool: a quarter per point of mining speed above stone's four, and another
     * quarter for a Keen tool. Not modular, or no tool: none.
     */
    public static float golemSpeedBonus(ItemStack tool){
        if(!isModular(tool))return 0;
        return Math.max(0,(speed(tool)-4)*.1f)+(has(tool,ToolPart.Trait.KEEN)?.25f:0);
    }
    /** Enduring parts cost nothing on an even roll. */
    static int endure(ItemStack tool,int amount,RandomSource random){
        if(!has(tool,ToolPart.Trait.ENDURING))return amount;
        int left=0;for(int i=0;i<amount;i++)if(random.nextBoolean())left++;
        return left;
    }
    /**
     * Wear for a golem's use: traits apply once, then the damage is written directly (no second pass through the item).
     * Returns the tool afterwards, empty when it broke.
     */
    public static ItemStack wear(ItemStack tool,ServerLevel level,int amount){
        if(tool.isEmpty()||!tool.isDamageableItem())return tool;
        var out=tool.copy();
        if(isModular(out))amount=endure(out,amount,level.random);
        if(amount<=0)return out;
        int damage=out.getDamageValue()+amount;
        if(damage>=out.getMaxDamage())return ItemStack.EMPTY;
        out.setDamageValue(damage);return out;
    }

    static Component name(ItemStack tool,String key){
        var p=parts(tool);var h=p==null?null:p.headPart();
        if(h==null)return Component.translatable(key);
        return Component.translatable(key+".named",Component.translatable("material.mycraft."+h.material()));
    }
    static void describe(ItemStack tool,List<Component> lines){
        var p=parts(tool);
        if(p==null){lines.add(Component.translatable("item.mycraft.modular_tool.unmade").withStyle(ChatFormatting.GRAY));return;}
        for(var slot:ToolPart.Slot.values())
            lines.add(Component.translatable("item.mycraft.modular_tool."+slot.getSerializedName(),p.part(slot).getDescription()).withStyle(ChatFormatting.GRAY));
        for(var t:traits(tool))
            lines.add(Component.translatable("trait.mycraft."+t.getSerializedName()).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.translatable("trait.mycraft."+t.getSerializedName()+".hint").withStyle(ChatFormatting.GRAY)));
    }
    static int enchantability(ItemStack tool){var p=parts(tool);var h=p==null?null:p.headPart();return h==null?0:h.enchantability();}
    static boolean repairsWith(ItemStack tool,ItemStack material){var r=repairItem(tool);return r!=null&&material.is(r);}

    /** Shared by the three tool items. */
    public interface Modular{}
    public static final class Pickaxe extends PickaxeItem implements Modular{
        public Pickaxe(){super(Tiers.IRON,new Item.Properties().attributes(PickaxeItem.createAttributes(Tiers.IRON,1,-2.8f)));}
        @Override public Component getName(ItemStack s){return name(s,getDescriptionId());}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){describe(s,lines);}
        @Override public int getEnchantmentValue(ItemStack s){return enchantability(s);}
        @Override public boolean isValidRepairItem(ItemStack s,ItemStack m){return repairsWith(s,m);}
        @Override public <T extends LivingEntity> int damageItem(ItemStack s,int amount,T entity,Consumer<Item> onBroken){return entity==null?amount:endure(s,amount,entity.getRandom());}
    }
    public static final class Axe extends AxeItem implements Modular{
        public Axe(){super(Tiers.IRON,new Item.Properties().attributes(AxeItem.createAttributes(Tiers.IRON,6,-3.1f)));}
        @Override public Component getName(ItemStack s){return name(s,getDescriptionId());}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){describe(s,lines);}
        @Override public int getEnchantmentValue(ItemStack s){return enchantability(s);}
        @Override public boolean isValidRepairItem(ItemStack s,ItemStack m){return repairsWith(s,m);}
        @Override public <T extends LivingEntity> int damageItem(ItemStack s,int amount,T entity,Consumer<Item> onBroken){return entity==null?amount:endure(s,amount,entity.getRandom());}
    }
    public static final class Hoe extends HoeItem implements Modular{
        public Hoe(){super(Tiers.IRON,new Item.Properties().attributes(HoeItem.createAttributes(Tiers.IRON,-2,-1f)));}
        @Override public Component getName(ItemStack s){return name(s,getDescriptionId());}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){describe(s,lines);}
        @Override public int getEnchantmentValue(ItemStack s){return enchantability(s);}
        @Override public boolean isValidRepairItem(ItemStack s,ItemStack m){return repairsWith(s,m);}
        @Override public <T extends LivingEntity> int damageItem(ItemStack s,int amount,T entity,Consumer<Item> onBroken){return entity==null?amount:endure(s,amount,entity.getRandom());}
    }
    /** A tool part item. Its looks and stats come from the {@code mycraft:tool_part} data map. */
    public static final class PartItem extends Item{
        public PartItem(){super(new Item.Properties());}
        @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){
            var p=ToolPart.of(s);if(p==null)return;
            lines.add(Component.translatable("item.mycraft.tool_part."+p.slot().getSerializedName()).withStyle(ChatFormatting.GRAY));
            if(p.slot()==ToolPart.Slot.HEAD)lines.add(Component.translatable("item.mycraft.tool_part.head_stats",p.durability(),String.format(java.util.Locale.ROOT,"%.1f",p.speed())).withStyle(ChatFormatting.DARK_GRAY));
            else if(p.durabilityMultiplier()!=1)lines.add(Component.translatable("item.mycraft.tool_part.multiplier",Math.round(p.durabilityMultiplier()*100-100)).withStyle(ChatFormatting.DARK_GRAY));
            p.trait().ifPresent(t->lines.add(Component.translatable("trait.mycraft."+t.getSerializedName()).withStyle(ChatFormatting.GOLD)));
        }
    }
}
