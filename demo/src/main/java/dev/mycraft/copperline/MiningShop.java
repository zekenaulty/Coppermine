package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid="mycraft")
public final class MiningShop {
    private MiningShop() {}

    enum Shelf {
        SUPPLIES("Supplies & Parts"),
        TOOLS("Wheels & Tools"),
        MACHINES("Machines");
        final String label;
        Shelf(String label){this.label=label;}
        String commandName(){return name().toLowerCase(Locale.ROOT);}
    }

    record Offer(Shelf shelf, String id, Supplier<Item> stock, int count, int cost, Predicate<ServerPlayer> gate, String requirement) {
        Offer(Shelf shelf, String id, Item item, int count, int cost){this(shelf,id,()->item,count,cost,null,null);}
        Item item(){return stock.get();}
        boolean unlocked(ServerPlayer p){return gate==null || gate.test(p);}
    }

    // Anchored to 1 Cobblestone = 1.5 XP (~1:1 replacement in early mining; ~1.5x bonus rock on a full 1-hour mining session).
    static final List<Offer> STOCK=List.of(
        // Shelf 1: Supplies, bulk rock sinks & basic kinetic parts
        new Offer(Shelf.SUPPLIES,"supper",Items.BREAD,2,4),
        new Offer(Shelf.SUPPLIES,"torches",Items.TORCH,8,6),
        new Offer(Shelf.SUPPLIES,"andesite",Items.ANDESITE,4,12),
        new Offer(Shelf.SUPPLIES,"cobble",Items.COBBLESTONE,16,24),
        new Offer(Shelf.SUPPLIES,"deepslate",()->Items.COBBLED_DEEPSLATE,8,24,p->MiningSkill.rank(p)>=3,"Reach Mining 3 · Quarry Hand"),
        new Offer(Shelf.SUPPLIES,"netherrack",()->Items.NETHERRACK,8,24,p->MiningSkill.rank(p)>=4||Copperline.has(p,FirstLavaContent.FITTED_CRUCIBLE_CORE),"Reach Mining 4 · Assayer or fit a Crucible Core"),
        new Offer(Shelf.SUPPLIES,"obsidian",()->Items.OBSIDIAN,4,48,p->MiningSkill.rank(p)>=6||Copperline.has(p,FirstLavaContent.FITTED_CRUCIBLE_CORE),"Reach Mining 6 · Seam Cutter or fit a Crucible Core"),
        new Offer(Shelf.SUPPLIES,"shaft",()->AllBlocks.SHAFT.asItem(),8,12,p->BuilderSkill.rank(p)>=2,"Reach Building 2 · Joiner"),
        new Offer(Shelf.SUPPLIES,"cogwheel",()->AllBlocks.COGWHEEL.asItem(),4,12,p->BuilderSkill.rank(p)>=2,"Reach Building 2 · Joiner"),
        new Offer(Shelf.SUPPLIES,"large_cogwheel",()->AllBlocks.LARGE_COGWHEEL.asItem(),4,16,p->BuilderSkill.rank(p)>=2,"Reach Building 2 · Joiner"),
        new Offer(Shelf.SUPPLIES,"casing",()->AllBlocks.ANDESITE_CASING.asItem(),2,18,p->BuilderSkill.rank(p)>=3,"Reach Building 3 · Mason"),
        new Offer(Shelf.SUPPLIES,"alloy",()->AllItems.ANDESITE_ALLOY.get(),4,20,p->BuilderSkill.rank(p)>=3,"Reach Building 3 · Mason"),
        new Offer(Shelf.SUPPLIES,"conduit",()->SolarThermalContent.CONDUIT_ITEM.get(),8,28,p->Copperline.has(p,SolarThermalContent.SOLAR_KINDLED),"Focus a Kindled Solar Heat Receiver"),

        // Shelf 2: Wheels, workshop fittings & powered tools
        new Offer(Shelf.TOOLS,"water_wheel",()->AllBlocks.WATER_WHEEL.asItem(),1,20,p->Copperline.has(p,"hydraulics/first_turn"),"Inspect a turning Water Wheel (Chalk on the rim)"),
        new Offer(Shelf.TOOLS,"large_water_wheel",()->AllBlocks.LARGE_WATER_WHEEL.asItem(),1,32,p->Copperline.has(p,"hydraulics/first_turn"),"Inspect a turning Water Wheel (Chalk on the rim)"),
        new Offer(Shelf.TOOLS,"drawer",()->ProjectTableContent.BARREL_DRAWER.get(),1,24,p->BuilderSkill.rank(p)>=4,"Reach Building 4 · Tinker"),
        new Offer(Shelf.TOOLS,"crucible",()->FirstLavaContent.CRUCIBLE_ITEM.get(),1,28,p->Copperline.has(p,"field/first_lava"),"Draw lava from a Stone Crucible"),
        new Offer(Shelf.TOOLS,"drill",()->AllBlocks.MECHANICAL_DRILL.asItem(),1,48,p->Copperline.has(p,RefinerCommission.MILL),"File the open Millstone trial"),
        new Offer(Shelf.TOOLS,"saw",()->AllBlocks.MECHANICAL_SAW.asItem(),1,48,p->HarvestSkill.rank(p)>=3||BuilderSkill.rank(p)>=4,"Reach Harvest 3 · Crofter or Building 4 · Tinker"),
        new Offer(Shelf.TOOLS,"deepslate_core",()->FirstLavaContent.DEEPSLATE_CORE.get(),1,72,p->Copperline.has(p,FirstLavaContent.FITTED_CRUCIBLE_CORE),"Craft or fit a Crucible Core"),
        new Offer(Shelf.TOOLS,"nether_core",()->FirstLavaContent.NETHER_CORE.get(),1,88,p->Copperline.has(p,FirstLavaContent.FITTED_CRUCIBLE_CORE),"Craft or fit a Crucible Core"),
        new Offer(Shelf.TOOLS,"obsidian_core",()->FirstLavaContent.OBSIDIAN_CORE.get(),1,144,p->Copperline.has(p,FirstLavaContent.FITTED_CRUCIBLE_CORE)&&Copperline.has(p,"assay/first_fired_carbon"),"Fit a Crucible Core and fire a Carbon Pellet"),
        new Offer(Shelf.TOOLS,"crushing_wheels",()->AllBlocks.CRUSHING_WHEEL.asItem(),2,160,p->Copperline.has(p,RefinerCommission.ROLLS),"File the open Crushing Wheel trial"),

        // Shelf 3: Mastered compact Copperline machines (unlocked only after personally fabricating the first unit)
        new Offer(Shelf.MACHINES,"freight_station",()->IntegrationContent.STATION_ITEM.get(),1,64,p->Copperline.has(p,"integration/made_station"),"Fabricate a Freight Station at your Project Table"),
        new Offer(Shelf.MACHINES,"solar_panel",()->SolarThermalContent.SOLAR_PANEL_ITEM.get(),3,64,p->Copperline.has(p,SolarThermalContent.SOLAR_KINDLED),"Focus a Kindled Solar Heat Receiver"),
        new Offer(Shelf.MACHINES,"cobble_crucible",()->FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get(),1,96,p->Copperline.has(p,FirstLavaContent.MADE_COBBLE_CRUCIBLE),"Craft a Cobble Crucible"),
        new Offer(Shelf.MACHINES,"solar_receiver",()->SolarThermalContent.SOLAR_RECEIVER_ITEM.get(),1,96,p->Copperline.has(p,SolarThermalContent.SOLAR_KINDLED),"Focus a Kindled Solar Heat Receiver"),
        new Offer(Shelf.MACHINES,"thermal_cell",()->SolarThermalContent.THERMAL_CELL_ITEM.get(),1,112,p->Copperline.has(p,SolarThermalContent.MADE_THERMAL_CELL),"Craft an Insulated Thermal Cell"),
        new Offer(Shelf.MACHINES,"thermal_exchanger",()->FanModuleContent.THERMAL_EXCHANGER.get().asItem(),1,120,p->Copperline.has(p,"fanworks/made_exchanger"),"Fabricate a Thermal Exchanger at your Project Table"),
        new Offer(Shelf.MACHINES,"kiln",()->IntegrationContent.KILN_ITEM.get(),1,128,p->Copperline.has(p,"integration/made_kiln"),"Fabricate an Integrated Kiln at your Project Table"),
        new Offer(Shelf.MACHINES,"milling_column",()->RefinerContent.MILLING_COLUMN.get().asItem(),1,136,p->Copperline.has(p,"quarry/made_column"),"Fabricate a Milling Column at your Project Table"),
        new Offer(Shelf.MACHINES,"compact_mill",()->WaterMillContent.STANDARD.get().asItem(),1,144,p->Copperline.has(p,"hydraulics/compact_mill"),"Fabricate a Compact Water Mill at your Project Table"),
        new Offer(Shelf.MACHINES,"washing_chamber",()->FanModuleContent.WASHING_CHAMBER.get().asItem(),1,160,p->Copperline.has(p,"fanworks/made_chamber"),"Fabricate a Hydraulic Washing Chamber at your Project Table"),
        new Offer(Shelf.MACHINES,"roll_crusher",()->RefinerContent.ROLL_CRUSHER.get().asItem(),1,192,p->Copperline.has(p,"quarry/made_crusher"),"Fabricate a Paired Roll Crusher at your Project Table"),
        new Offer(Shelf.MACHINES,"heavy_mill",()->WaterMillContent.HEAVY.get().asItem(),1,200,p->Copperline.has(p,"hydraulics/heavy_mill"),"Fabricate a Heavy Water Mill at your Project Table"),
        new Offer(Shelf.MACHINES,"assembly_golem",()->GolemContent.ASSEMBLY_GOLEM_ITEM.get(),1,240,p->Copperline.has(p,GolemContent.MADE_ASSEMBLY_GOLEM),"Craft a Mechanical Assembly Golem"),
        new Offer(Shelf.MACHINES,"quarry_refinery",()->RefinerContent.QUARRY_REFINERY.get().asItem(),1,256,p->Copperline.has(p,"quarry/made_refinery"),"Fabricate a Quarry Refinery at your Project Table")
    );

    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        var shop=Commands.literal("shop").executes(c->show(c.getSource(),Shelf.SUPPLIES));
        for(var shelf:Shelf.values()){
            shop.then(Commands.literal(shelf.commandName()).executes(c->show(c.getSource(),shelf)));
        }
        shop.then(Commands.literal("all").executes(c->show(c.getSource(),null)));
        var buy=Commands.literal("buy");
        for(var offer:STOCK)buy.then(Commands.literal(offer.id()).executes(c->buy(c.getSource().getPlayerOrException(),offer)));
        e.getDispatcher().register(Commands.literal("copperline").then(shop.then(buy)));
    }

    private static MutableComponent tab(String text,String command,boolean active){
        var pill=Component.literal("["+text+"]");
        return pill.withStyle(s->s.withColor(active?ChatFormatting.GOLD:ChatFormatting.YELLOW)
            .withBold(active).withUnderlined(!active)
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,command)));
    }

    private static int show(CommandSourceStack source,Shelf filter) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var p=source.getPlayerOrException();
        p.sendSystemMessage(Component.literal("Ada’s supply shelf · "+points(p)+" XP available").withStyle(ChatFormatting.GOLD));
        var nav=Component.literal("Shelves: ").withStyle(ChatFormatting.GRAY)
            .append(tab(Shelf.SUPPLIES.label,"/copperline shop supplies",filter==Shelf.SUPPLIES)).append("  ")
            .append(tab(Shelf.TOOLS.label,"/copperline shop tools",filter==Shelf.TOOLS)).append("  ")
            .append(tab(Shelf.MACHINES.label,"/copperline shop machines",filter==Shelf.MACHINES)).append("  ")
            .append(tab("All","/copperline shop all",filter==null));
        p.sendSystemMessage(nav);
        for(var o:STOCK){
            if(filter!=null&&o.shelf()!=filter)continue;
            var row=Component.literal((o.unlocked(p)?"  [Buy] ":"  [Locked] ")+o.count()+" × ")
                    .append(o.item().getDescription()).append("  ·  "+o.cost()+" XP");
            if(o.unlocked(p))row.withStyle(s->s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/copperline shop buy "+o.id())));
            else row.append("  ·  "+o.requirement()).withStyle(ChatFormatting.GRAY);
            p.sendSystemMessage(row);
        }
        return 1;
    }

    // Vanilla's totalExperience can exceed the spendable bar after an enchantment.
    private static long base(int level){
        double n=level;
        return (long)(level<=16?n*(n+6):level<=31?(5*n*n-81*n+720)/2:(9*n*n-325*n+4440)/2);
    }
    private static double inBar(ServerPlayer p) {
        // Float storage can put a whole point just under its integer boundary.
        double value=(double)p.experienceProgress*p.getXpNeededForNextLevel();
        double integer=Math.rint(value);
        return Math.abs(value-integer)<0.0001?integer:value;
    }
    static long points(ServerPlayer p){return base(p.experienceLevel)+(long)inBar(p);}

    static int buy(ServerPlayer p,Offer offer){
        var packageStack=new ItemStack(offer.item(),offer.count());
        if(!offer.unlocked(p)){
            p.sendSystemMessage(Component.literal(offer.requirement()+" to unlock this parcel."));
            return 0;
        }
        if(p.isSpectator()||points(p)<offer.cost()){
            p.sendSystemMessage(Component.literal("This parcel costs "+offer.cost()+" XP. Your balance is "+points(p)+" XP."));
            return 0;
        }
        int room=0;
        for(var slot:p.getInventory().items){
            if(slot.isEmpty())room+=packageStack.getMaxStackSize();
            else if(ItemStack.isSameItemSameComponents(slot,packageStack))room+=slot.getMaxStackSize()-slot.getCount();
            if(room>=offer.count())break;
        }
        if(room<offer.count()){
            p.sendSystemMessage(Component.literal("Make room for the whole parcel. Your XP is untouched."));
            return 0;
        }
        int level=p.experienceLevel;
        double remaining=inBar(p)-offer.cost();
        while(remaining<0 && level>0){level--;remaining+=base(level+1)-base(level);}
        // Use the same server setters as /experience to force the HUD to synchronize.
        // Preserve fractional progress left by enchanting when changing level width.
        p.setExperienceLevels(level);
        p.experienceProgress=(float)(remaining/p.getXpNeededForNextLevel());
        p.totalExperience=Math.max(0,p.totalExperience-offer.cost());
        p.getInventory().add(packageStack);
        p.sendSystemMessage(Component.literal("Received "+offer.count()+" × ").append(offer.item().getDescription())
                .append(" for "+offer.cost()+" XP. You have "+points(p)+" XP left."));
        return 1;
    }
}
