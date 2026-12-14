package dev.mycraft.copperline;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Portable maintenance of the same held tool. Material stock and spendable XP remain separate, explicitly budgeted sources. */
public final class OmniMaintenance {
    private static final String KEY="OmniMaintenance";
    public static final int MAX_XP_FLOOR=1_000_000,MAX_XP_ALLOWANCE=10_000,MAX_MATERIAL_RESERVE=4096;
    public static final int DURABILITY_PER_XP=2;
    private static final DeferredRegister<Item> ITEMS=DeferredRegister.create(Registries.ITEM,"mycraft");
    public static final Supplier<Item> FITTING=ITEMS.register("omni_maintenance_fitting",()->new Item(new Item.Properties()){
        @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,List<Component> lines,TooltipFlag flag){
            lines.add(Component.literal("Fit to an Omni-Tool at any Project Table.").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("Uses matching ingots or nuggets from its linked, equipped Work Belt.").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("XP repair needs Mending and an explicitly assigned budget.").withStyle(ChatFormatting.DARK_GRAY));
        }
    });

    public enum Mode {
        OFF("Off"),MATERIALS("Materials"),XP("XP"),MATERIALS_THEN_XP("Materials then XP");
        private final String label;
        Mode(String label){this.label=label;}
        public String label(){return label;}
        static Mode read(int id){return id>=0&&id<values().length?values()[id]:OFF;}
    }
    /** xpAllowance is the remaining explicit budget, never automatically replenished. Material reserve is in full core units. */
    public record Settings(Mode mode,int xpFloor,int xpAllowance,int materialReserve){}
    private enum MaterialResult {REPAIRED,WAITING,UNAVAILABLE}
    private OmniMaintenance(){}

    public static void register(IEventBus bus){
        ITEMS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e)->{if(e.getTabKey()==CreativeModeTabs.TOOLS_AND_UTILITIES)e.accept(FITTING.get());});
        NeoForge.EVENT_BUS.addListener(OmniMaintenance::tick);
        NeoForge.EVENT_BUS.addListener(OmniMaintenance::tooltip);
    }
    private static CompoundTag data(ItemStack tool){return tool.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(KEY);}
    private static void write(ItemStack tool,CompoundTag data){CustomData.update(DataComponents.CUSTOM_DATA,tool,tag->tag.put(KEY,data));}
    public static boolean isFitting(ItemStack stack){return stack.is(FITTING.get());}
    public static boolean installed(ItemStack tool){return OmniTool.is(tool)&&data(tool).getBoolean("Installed");}
    public static Settings settings(ItemStack tool){
        var data=data(tool);
        return new Settings(installed(tool)?Mode.read(data.getInt("Mode")):Mode.OFF,
                Math.clamp(data.getInt("XpFloor"),0,MAX_XP_FLOOR),Math.clamp(data.getInt("XpAllowance"),0,MAX_XP_ALLOWANCE),
                Math.clamp(data.getInt("MaterialReserve"),0,MAX_MATERIAL_RESERVE));
    }
    /** A fitting occupies its own functional mount; installing it twice never replaces settings or refills an XP budget. */
    public static ItemStack install(ItemStack tool){
        if(!OmniTool.is(tool)||installed(tool))return ItemStack.EMPTY;
        var result=tool.copyWithCount(1);
        var data=data(result);data.putBoolean("Installed",true);data.putInt("Format",1);data.putInt("Mode",Mode.MATERIALS.ordinal());
        data.putInt("XpFloor",100);data.putInt("XpAllowance",0);data.putInt("MaterialReserve",0);
        write(result,data);OmniTool.identify(result);return result;
    }
    /**
     * A positive explicit allowance authorizes only this player's currency. -1 preserves the live
     * remainder. Another holder changing its XP floor or spending mode revokes the old payer's consent.
     */
    public static boolean configure(ServerPlayer player,ItemStack tool,Mode mode,int xpFloor,int xpAllowance,int materialReserve){
        if(player==null||player instanceof FakePlayer||!player.isAlive()||player.isSpectator()
                ||player.getMainHandItem()!=tool||!installed(tool)||mode==null
                ||xpFloor<0||xpFloor>MAX_XP_FLOOR||xpAllowance< -1||xpAllowance>MAX_XP_ALLOWANCE
                ||materialReserve<0||materialReserve>MAX_MATERIAL_RESERVE)return false;
        var current=settings(tool);
        int allowance=xpAllowance==-1?current.xpAllowance():xpAllowance;
        var data=data(tool);
        boolean xpModeChanged=mode!=current.mode()&&(usesXp(mode)||usesXp(current.mode()));
        boolean revokePayer=xpAllowance<=0&&data.hasUUID("XpPayer")&&!xpAuthorized(tool,player.getUUID())
                &&(xpFloor!=current.xpFloor()||xpModeChanged);
        boolean samePayer=(xpAllowance==-1&&!revokePayer)||(xpAllowance==0&&!data.hasUUID("XpPayer"))
                ||(xpAllowance>0&&xpAuthorized(tool,player.getUUID()));
        var next=new Settings(mode,xpFloor,allowance,materialReserve);
        if(next.equals(current)&&samePayer)return true;
        if(xpAllowance>0)data.putUUID("XpPayer",player.getUUID());
        else if(xpAllowance==0||revokePayer)data.remove("XpPayer");
        data.putInt("Mode",mode.ordinal());data.putInt("XpFloor",xpFloor);data.putInt("XpAllowance",allowance);
        data.putInt("MaterialReserve",materialReserve);write(tool,data);return true;
    }
    private static boolean usesXp(Mode mode){return mode==Mode.XP||mode==Mode.MATERIALS_THEN_XP;}
    /** Older settings without a payer, and budgets received from another player, cannot debit this payer. */
    public static boolean xpAuthorized(ItemStack tool,java.util.UUID payer){
        var data=data(tool);
        return installed(tool)&&payer!=null&&data.hasUUID("XpPayer")&&payer.equals(data.getUUID("XpPayer"));
    }
    public static boolean hasMending(ItemStack tool,HolderLookup.Provider lookup){
        return EnchantmentHelper.getItemEnchantmentLevel(lookup.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING),tool)>0;
    }
    private static void tick(PlayerTickEvent.Post event){
        if(event.getEntity() instanceof ServerPlayer player&&player.tickCount%20==0)repairOnce(player);
    }
    /** One atomic server pulse, affecting only the held tool and its equipped, explicitly linked belt. */
    static boolean repairOnce(ServerPlayer player){
        if(player instanceof FakePlayer||player.isCreative()||player.isSpectator()||!player.isAlive())return false;
        var tool=player.getMainHandItem();
        if(!installed(tool)||!tool.isDamaged())return false;
        var settings=settings(tool);if(settings.mode()==Mode.OFF)return false;
        var belt=BeltContent.equipped(player);if(belt.isEmpty())return false;
        var beltData=BeltContent.read(belt);var id=OmniTool.id(tool);
        // Belt gathering requires a usable tool; maintenance deliberately accepts that same tool when completely worn.
        if(id==null||!beltData.hasUUID("Tool")||!id.equals(beltData.getUUID("Tool"))||BeltContent.pages(beltData)==0)return false;
        boolean repaired=false;
        if(settings.mode()==Mode.MATERIALS||settings.mode()==Mode.MATERIALS_THEN_XP){
            var result=repairMaterial(player,tool,belt,beltData,settings);
            repaired=result==MaterialResult.REPAIRED;
            // Keep saving the available material for a fully useful repair; small wear must not silently spend XP instead.
            if(result==MaterialResult.WAITING)return false;
            if(!repaired&&settings.mode()==Mode.MATERIALS_THEN_XP)repaired=repairXp(player,tool,settings);
        }else if(settings.mode()==Mode.XP)repaired=repairXp(player,tool,settings);
        if(repaired){player.getInventory().setChanged();player.containerMenu.broadcastChanges();}
        return repaired;
    }
    private static MaterialResult repairMaterial(ServerPlayer player,ItemStack tool,ItemStack belt,CompoundTag beltData,Settings settings){
        var stock=BeltContent.storage(beltData,player.registryAccess());
        long total=0;long[] available=new long[10];
        for(int i=0;i<stock.size();i++){
            int value=OmniTool.repairValue(tool,stock.preview(i));
            total+=(long)value*stock.count(i);
            if(value>0&&value<available.length)available[value]+=stock.count(i);
        }
        long free=total-9L*settings.materialReserve();
        var maintenance=data(tool);String core=BuiltInRegistries.ITEM.getKey(OmniTool.core(tool)).toString();
        int fraction=core.equals(maintenance.getString("FractionCore"))?Math.clamp(maintenance.getInt("MaterialFraction"),0,8):0;
        int chosenValue=0,chosenCount=0,healing=0,remainder=0;boolean waiting=false;
        for(int value=1;value<available.length;value++){
            // Blocks hold nine ingots and would overpay a tool. Portable maintenance never opens or consumes them.
            if(available[value]==0)continue;
            long per=(long)OmniTool.repairPer(tool)*value;
            // At low configured repair rates one nugget may buy less than one durability. Consume
            // only the smallest whole batch that immediately buys useful repair, preserving ninths.
            int count=(int)Math.max(1,(9-fraction+per-1)/per);
            if(available[value]<count||free<(long)value*count)continue;
            long points=per*count+fraction;
            int restored=(int)Math.min(Integer.MAX_VALUE,points/9);
            if(restored<=0||restored>tool.getDamageValue()){waiting=true;continue;}
            chosenValue=value;chosenCount=count;healing=restored;remainder=(int)(points%9);break;
        }
        if(chosenValue==0)return waiting?MaterialResult.WAITING:MaterialResult.UNAVAILABLE;
        // A newly worn, already-filled belt may spend its first ingot before the shop's periodic reconciliation.
        ShopDiscovery.observeBelt(player,belt);
        int remaining=chosenCount;
        for(int i=0;i<stock.size()&&remaining>0;i++){
            if(OmniTool.repairValue(tool,stock.preview(i))!=chosenValue)continue;
            int count=Math.min(remaining,stock.count(i));if(count<=0)continue;
            var withdrawn=stock.withdraw(i,count,false);
            if(withdrawn.getCount()!=count||OmniTool.repairValue(tool,withdrawn)!=chosenValue)return MaterialResult.UNAVAILABLE;
            remaining-=count;
        }
        if(remaining!=0)return MaterialResult.UNAVAILABLE;
        // All validation was against this server-thread snapshot; commit the actual item before applying its paid repair.
        BeltContent.saveStorage(belt,beltData,stock,player.registryAccess());
        tool.setDamageValue(tool.getDamageValue()-healing);
        maintenance.putString("FractionCore",core);maintenance.putInt("MaterialFraction",remainder);write(tool,maintenance);
        return MaterialResult.REPAIRED;
    }
    private static boolean repairXp(ServerPlayer player,ItemStack tool,Settings settings){
        if(settings.xpAllowance()<=0||!xpAuthorized(tool,player.getUUID())||!hasMending(tool,player.registryAccess()))return false;
        long available=Math.max(0,MiningShop.points(player)-settings.xpFloor());
        int cost=(int)Math.min(available,Math.min(settings.xpAllowance(),Math.min(CopperlineConfig.maintenanceXpPerPulse(),tool.getDamageValue()/DURABILITY_PER_XP)));
        // Wait for two points of wear instead of charging a whole XP point for one point of repair.
        if(cost<=0||!MiningShop.spendPoints(player,cost,settings.xpFloor()))return false;
        tool.setDamageValue(tool.getDamageValue()-cost*DURABILITY_PER_XP);
        var data=data(tool);data.putInt("XpAllowance",settings.xpAllowance()-cost);write(tool,data);
        return true;
    }
    private static void tooltip(ItemTooltipEvent event){
        var tool=event.getItemStack();if(!installed(tool))return;
        var settings=settings(tool);
        event.getToolTip().add(Component.literal("Maintenance: "+settings.mode().label()+" · linked Work Belt").withStyle(ChatFormatting.GRAY));
        if(settings.mode()==Mode.XP||settings.mode()==Mode.MATERIALS_THEN_XP)
            event.getToolTip().add(Component.literal("XP budget "+settings.xpAllowance()+" · protect "+settings.xpFloor()+" XP · needs Mending").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** More efficient hand servicing for the starting copper core only; field and crafting-grid repair stay unchanged. */
    public static int copperBenchRepairCount(ItemStack tool,ItemStack material){
        if(!OmniTool.is(tool)||OmniTool.core(tool)!=Items.COPPER_INGOT||!tool.isDamaged())return 0;
        int value=OmniTool.repairValue(tool,material);if(value<=0)return 0;
        long per=(long)copperBenchRepairPer(tool)*value;
        int count=(int)Math.min(material.getCount(),(9L*tool.getDamageValue()+per-1)/per);
        return per*count>=9?count:0;
    }
    public static int copperBenchRepairPer(ItemStack tool){return Math.max(1,(int)Math.ceil(tool.getMaxDamage()*CopperlineConfig.copperBenchRepairPerUnit()));}
    public static ItemStack copperBenchRepair(ItemStack tool,ItemStack material,int count){
        if(!OmniTool.is(tool)||OmniTool.core(tool)!=Items.COPPER_INGOT)return ItemStack.EMPTY;
        int actual=Math.clamp(count,0,copperBenchRepairCount(tool,material));
        long repaired=(long)copperBenchRepairPer(tool)*OmniTool.repairValue(tool,material)*actual/9;
        if(repaired<=0)return ItemStack.EMPTY;
        var result=tool.copyWithCount(1);result.setDamageValue((int)Math.max(0,tool.getDamageValue()-repaired));
        OmniTool.identify(result);OmniTool.refresh(result);return result;
    }
}
