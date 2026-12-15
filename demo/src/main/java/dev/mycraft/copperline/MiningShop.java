package dev.mycraft.copperline;

import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid="mycraft")
public final class MiningShop {
    private MiningShop() {}

    enum Shelf {
        SUPPLIES("Essentials & Recovery"),
        GROWING("Growing & Forestry"),
        BUILDING("Building & Bulk"),
        PARTS("Parts & Kinetics"),
        TOOLS("Equipment & Storage"),
        MACHINES("Machines & Power"),
        GOLEMS("Golems & Automation"),
        MATERIALS("Metals & Gems");
        final String label;
        Shelf(String label){this.label=label;}
        String commandName(){return name().toLowerCase(Locale.ROOT);}
    }

    /**
     * One parcel on the shelf. {@code unlock} lists alternatives (any one opens the offer); each alternative is a list
     * of conditions that must all hold: {@code mining:N}, {@code harvest:N}, {@code building:N}, {@code fact:<path>}
     * or {@code obtained:<namespace:item>}. Each exact obtained item has its own permanent personal fact.
     */
    record Offer(Shelf shelf, String id, ResourceLocation itemId, String name, int count, int cost, List<List<String>> unlock, String requirement) {
        Item item(){return BuiltInRegistries.ITEM.get(itemId);}
        boolean unlocked(ServerPlayer p){return unlock.isEmpty()||unlock.stream().anyMatch(all->all.stream().allMatch(c->holds(p,c)));}
    }
    static boolean holds(ServerPlayer p,String condition){
        int colon=condition.indexOf(':');
        String kind=condition.substring(0,colon), value=condition.substring(colon+1);
        return switch(kind){
            case "mining"->MiningSkill.rank(p)>=Integer.parseInt(value);
            case "harvest"->HarvestSkill.rank(p)>=Integer.parseInt(value);
            case "building"->BuilderSkill.rank(p)>=Integer.parseInt(value);
            case "fact"->Copperline.has(p,value);
            case "obtained"->ShopDiscovery.known(p,ResourceLocation.parse(value));
            default->throw new IllegalStateException("Unknown shop condition "+condition);
        };
    }

    /** Anchored to 1 Cobblestone = 1.5 XP. The list lives in data/mycraft/copperline/shop.json, which also builds the quest-book shelf. */
    static final List<Offer> STOCK=load();
    private static List<Offer> load(){
        try(var in=MiningShop.class.getResourceAsStream("/data/mycraft/copperline/shop.json")){
            if(in==null)throw new IllegalStateException("shop.json is missing from the mod");
            var root=com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            var shelves=root.getAsJsonArray("shelves");
            if(shelves.size()!=Shelf.values().length)throw new IllegalStateException("Shop shelf navigation is out of date");
            for(int i=0;i<shelves.size();i++){
                var declared=shelves.get(i).getAsJsonObject();var shelf=Shelf.values()[i];
                if(!shelf.commandName().equals(declared.get("id").getAsString())||!shelf.label.equals(declared.get("label").getAsString()))
                    throw new IllegalStateException("Shop shelf labels/order differ between chat, JEI and the quest book: "+shelf);
            }
            var out=new java.util.ArrayList<Offer>();var ids=new java.util.HashSet<String>();
            for(var e:root.getAsJsonArray("offers")){
                var o=e.getAsJsonObject();
                var unlock=new java.util.ArrayList<List<String>>();
                if(o.has("unlock"))for(var u:o.getAsJsonArray("unlock")){
                    var all=List.of(u.getAsString().split("\\+"));
                    for(var c:all)if(!c.matches("(mining|harvest|building):\\d+|fact:[a-z0-9_/]+|obtained:[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalStateException("Bad shop condition "+c);
                    unlock.add(all);
                }
                var offer=new Offer(Shelf.valueOf(o.get("shelf").getAsString().toUpperCase(Locale.ROOT)),o.get("id").getAsString(),
                        ResourceLocation.parse(o.get("item").getAsString()),o.get("name").getAsString(),o.get("count").getAsInt(),o.get("cost").getAsInt(),
                        List.copyOf(unlock),o.has("requirement")?o.get("requirement").getAsString():null);
                if(!ids.add(offer.id())||offer.count()<1||offer.cost()<1||unlock.isEmpty()!=(offer.requirement()==null))
                    throw new IllegalStateException("Bad shop offer "+offer.id());
                out.add(offer);
            }
            return List.copyOf(out);
        }catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
    }

    /** One offer as JEI shows it: the shelf, what it sells, its price in experience points and what unlocks it. */
    public record Listing(String shelf,ItemStack stack,int cost,String requirement){}
    public static List<Listing> listings(){
        return STOCK.stream().map(o->new Listing(o.shelf().label,new ItemStack(o.item(),o.count()),o.cost(),o.requirement())).toList();
    }

    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        var shop=Commands.literal("shop").executes(c->show(c.getSource(),Shelf.SUPPLIES));
        for(var shelf:Shelf.values()){
            shop.then(Commands.literal(shelf.commandName()).executes(c->show(c.getSource(),shelf)));
        }
        shop.then(Commands.literal("all").executes(c->show(c.getSource(),null)));
        var buy=Commands.literal("buy");
        for(var offer:STOCK)buy.then(Commands.literal(offer.id()).executes(c->buy(c.getSource().getPlayerOrException(),offer))
                .then(Commands.literal("stack").executes(c->buy(c.getSource().getPlayerOrException(),offer,parcelsPerStack(offer))))
                .then(Commands.argument("times",com.mojang.brigadier.arguments.IntegerArgumentType.integer(1,64))
                        .executes(c->buy(c.getSource().getPlayerOrException(),offer,com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c,"times")))));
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
        ShopDiscovery.reconcile(p);restock(p);
        p.sendSystemMessage(Component.literal("Ada’s supply shelf · "+points(p)+" XP available").withStyle(ChatFormatting.GOLD));
        p.sendSystemMessage(Component.literal("Shelves: ").withStyle(ChatFormatting.GRAY)
            .append(tab("All","/copperline shop all",filter==null)));
        // Two sections per line keep the full eight-section navigation readable in ordinary chat widths.
        var shelves=Shelf.values();
        for(int i=0;i<shelves.length;i+=2){
            var nav=Component.literal("  ");
            for(int j=i;j<Math.min(i+2,shelves.length);j++){
                var shelf=shelves[j];
                if(j>i)nav.append("  ");
                nav.append(tab(shelf.label,"/copperline shop "+shelf.commandName(),filter==shelf));
            }
            p.sendSystemMessage(nav);
        }
        for(var o:STOCK){
            if(filter!=null&&o.shelf()!=filter)continue;
            var row=Component.literal((o.unlocked(p)?"  [Buy] ":"  [Locked] ")+o.count()+" × ")
                    .append(o.item().getDescription()).append("  ·  "+o.cost()+" XP");
            if(o.unlocked(p)){
                row.withStyle(s->s.withColor(ChatFormatting.AQUA).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/copperline shop buy "+o.id())));
                row.append(Component.literal("  [Stack]").withStyle(s->s.withColor(ChatFormatting.DARK_AQUA)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/copperline shop buy "+o.id()+" stack"))
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                        Component.literal("Up to "+parcelsPerStack(o)*o.count()+" for "+parcelsPerStack(o)*o.cost()+" XP · buys what you can afford")))));
            }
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
        // Native XP grants convert float progress repeatedly while crossing levels:
        // giveExperiencePoints(4096) can leave 75.9998556 instead of 76 in the final bar.
        // Keep this tolerance absolute (one thousandth of a point), never level-scaled,
        // so enchanting's fractional progress is retained even at very high levels.
        double value=(double)p.experienceProgress*p.getXpNeededForNextLevel();
        double integer=Math.rint(value);
        return Math.abs(value-integer)<0.001?integer:value;
    }
    public static long points(ServerPlayer p){return base(p.experienceLevel)+(long)inBar(p);}

    /** Spend current bar points, preserving enchanting's fractional progress and an optional protected balance. */
    public static boolean spendPoints(ServerPlayer p,int cost,long reserve){
        if(cost<0||reserve<0||p.isSpectator()||points(p)-reserve<cost)return false;
        if(cost==0)return true;
        int level=p.experienceLevel;
        double remaining=inBar(p)-cost;
        while(remaining<0&&level>0){level--;remaining+=base(level+1)-base(level);}
        // The setters synchronize the HUD; totalExperience remains historical bookkeeping, never the spendable balance.
        p.setExperienceLevels(level);
        p.experienceProgress=(float)(remaining/p.getXpNeededForNextLevel());
        p.totalExperience=Math.max(0,p.totalExperience-cost);
        return true;
    }

    static int buy(ServerPlayer p,Offer offer){return buy(p,offer,1)>0?1:0;}
    /**
     * Buy up to {@code times} parcels, one at a time, stopping at the first that cannot be paid for or stowed.
     * Returns how many were bought; one receipt covers them all.
     */
    static int buy(ServerPlayer p,Offer offer,int times){
        ShopDiscovery.reconcile(p);
        if(!offer.unlocked(p))return refuse(p,offer.requirement()+" to unlock this parcel.");
        int bought=0;String stop=null;
        while(bought<times){
            if(p.isSpectator()||points(p)<offer.cost()){stop="This parcel costs "+offer.cost()+" XP. Your balance is "+points(p)+" XP.";break;}
            var packageStack=new ItemStack(offer.item(),offer.count());
            if(!fits(p,packageStack)){stop="Make room for the whole parcel. Your XP is untouched.";break;}
            if(!spendPoints(p,offer.cost(),0)){stop="Not enough spendable XP.";break;}
            p.getInventory().add(packageStack);
            bought++;
        }
        if(bought==0)return refuse(p,stop);
        var receipt=Component.literal("Received "+(bought*offer.count())+" × ").append(offer.item().getDescription())
                .append(" for "+(bought*offer.cost())+" XP. You have "+points(p)+" XP left.");
        if(stop!=null)receipt.append(" Stopped after "+bought+": "+stop);
        // The quest book covers chat, so the receipt also goes to the action bar and the till rings.
        p.sendSystemMessage(receipt);p.displayClientMessage(receipt.copy().withStyle(ChatFormatting.GREEN),true);
        p.playNotifySound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP,net.minecraft.sounds.SoundSource.PLAYERS,.6f,.8f);
        return bought;
    }
    /** Parcels that make one full stack of the item (at least one); {@code buy ... stack} buys up to this many. */
    static int parcelsPerStack(Offer o){return Math.max(1,new ItemStack(o.item()).getMaxStackSize()/o.count());}
    private static boolean fits(ServerPlayer p,ItemStack parcel){
        int room=0;
        for(var slot:p.getInventory().items){
            if(slot.isEmpty())room+=parcel.getMaxStackSize();
            else if(ItemStack.isSameItemSameComponents(slot,parcel))room+=slot.getMaxStackSize()-slot.getCount();
            if(room>=parcel.getCount())return true;
        }
        return false;
    }

    /**
     * The quest-book shelf shows a locked parcel only once its "in stock" advancement ({@code shop/offer/<id>}) is
     * earned. Unlocks never close, so the shelf grows as the player progresses. Checked every five seconds.
     */
    static String stockFact(Offer o){return "shop/offer/"+o.id();}
    @SubscribeEvent public static void watchStock(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post e){
        if(e.getEntity() instanceof ServerPlayer p&&!(p instanceof net.neoforged.neoforge.common.util.FakePlayer)&&p.tickCount%100==20){
            ShopDiscovery.reconcile(p);restock(p);
        }
    }
    /** Earn the stock advancement of every newly unlocked parcel, and say what is new. Returns how many. */
    static int restock(ServerPlayer p){
        var fresh=new java.util.ArrayList<Component>();
        for(var o:STOCK){
            if(o.unlock().isEmpty()||!o.unlocked(p))continue;
            var a=p.server.getAdvancements().get(Copperline.id(stockFact(o)));
            if(a==null||p.getAdvancements().getOrStartProgress(a).isDone())continue;
            if(p.getAdvancements().award(a,"witnessed"))fresh.add(o.item().getDescription());
        }
        if(!fresh.isEmpty()){
            var line=Component.literal("New on Ada’s shelf: ").withStyle(ChatFormatting.GOLD);
            for(int i=0;i<fresh.size();i++){if(i>0)line.append(", ");line.append(fresh.get(i).copy().withStyle(ChatFormatting.AQUA));}
            line.append(Component.literal(" · quest book").withStyle(ChatFormatting.GRAY));
            p.sendSystemMessage(line);
        }
        return fresh.size();
    }
    private static int refuse(ServerPlayer p,String why){
        p.sendSystemMessage(Component.literal(why));
        p.displayClientMessage(Component.literal(why).withStyle(ChatFormatting.YELLOW),true);
        p.playNotifySound(net.minecraft.sounds.SoundEvents.VILLAGER_NO,net.minecraft.sounds.SoundSource.PLAYERS,.5f,1f);
        return 0;
    }
}
