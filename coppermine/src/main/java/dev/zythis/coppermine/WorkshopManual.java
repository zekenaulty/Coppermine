package dev.zythis.coppermine;

import java.util.ArrayList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;

/** Small, permanent field reference; quests remain the authority for earned drawings. */
public final class WorkshopManual {
    private WorkshopManual(){}
    /**
     * The personal copy players carry. Vanilla's {@code ServerPlayer.openItemGui} only tells the client to open
     * {@code minecraft:written_book}, so this item asks for the book screen itself. The client opens any held item
     * that carries written-book pages, and this one carries them as a default component (#386).
     */
    public static final class Book extends WrittenBookItem {
        public Book(Item.Properties properties){super(properties);}
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
            var stack=player.getItemInHand(hand);
            if(player instanceof ServerPlayer sp)sp.connection.send(new ClientboundOpenBookPacket(hand));
            player.awardStat(Stats.ITEM_USED.get(this));
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
        }
    }
    public static WrittenBookContent content(){
        var pages=new ArrayList<Filterable<Component>>();
        String[][] entries={
            {"THE MILLWRIGHT", "Ada Pike's field manual. Follow the copper paths. Named golems mark your place. The quest book gives goals and rewards; JEI gives recipes."},
            {"YOUR FOUR HOMES", "Empty-hand a floor gate to found or visit your team's base. Find the Wilds gate by the oak for normal terrain with hostile mobs. Its homestead has the same starter stations."},
            {"KEEP THE ADDRESS", "Use /coppermine home sky, stone, ocean or wilds to revisit a founded base. In that world, /coppermine home set moves your team's arrival to safe ground."},
            {"PACK A GATE", "Outside the hub, crouch-use any gate with an Omni-Tool. Every mode works. A moved Wild Gate detaches its old partner and links anew next trip."},
            {"THE FIRST STONES", "At home, mine the Cobbleforge north of the path. A pick gives cobble, a Stone Hammer gives gravel. The face stays solid. Crouch-use an Omni-Tool to move it."},
            {"HAND ASSAY", "Hold a mesh in your main hand and four matching cobble, sand or gravel offhand or in an equipped Work Belt. Use it on running water. JEI's Hand Sifting pages show each weave and feed. Nine matching fines pack into a pile."},
            {"FOUR STONE", "Stack a furnace over an empty downward hopper and a single empty chest. Load four cobble. Crouch-inspect with copper. After “Batch witnessed”, add fuel and watch four stone reach the chest."},
            {"CHALK ON THE RIM", "The north-west gallery shows four real waterwheels. Crouch-use copper on a hub for a reading. Exhibits sign nothing: turn a wheel of your own for the first-turn gauges."},
            {"FOLLOW THE COGS", "Large cog to small cog doubles RPM. Five steps take 8 to 256 RPM. Inspect the high-end gauge to file the four-wheel drawing. Gearing keeps the SU budget."},
            {"SPEED IS A BUDGET", "One millstone spends 1,024 SU at 256 RPM. Use 128 RPM for two mills or a press. A stalled shaft needs more wheel capacity or a slower machine branch."},
            {"A MILL FOR THE ROAD", "The north-east gallery runs a compact mill, gearbox and millstone over flowing water. Copy it at home; your own millstone's first batch signs the fieldwork lesson."},
            {"YOUR FIRST METALS", "Mill cobble to sand, then sand to gravel. Mill or crush gravel for fines. Wash suitable fines and piles before firing to double their metal yield."},
            {"POTS AND LOAM", "Compost greens for bone meal. Two sand, two gravel and one bone meal make four dirt. Mill dirt for clay, then fire terracotta for Crop and Tree Pots."},
            {"THE CREW'S PLACE", "Hub golems demonstrate the trades. Your worker's Stock page opens Power and routes. Fit a Spring Cell, then use Omni-Tool Link to register a supply port."},
            {"A COMPANION ON THE ROAD", "Deploy a Companion Golem. Use an empty hand to choose Assist, Defend, Explore or Follow. Crouch-use an empty hand to pack it. A paired Golem Radio sends key sights and named compass waypoints to a Workshop Survey Receiver."},
            {"KEEP THE BOND", "A fitted rotor catches a fall. Pick up a fallen companion's packed body. If the body is lost, The Homestead opens a reclaim quest. Use /coppermine companion to see lost bonds."},
            {"SKYFIRE", "The south-east mirrors feed a heat conduit, store and receiver. Nine base panels reach Kindled in clear noon sun. A thermal cell covers shade and night."},
            {"SHARED PORTS", "Use an Omni Tool to open conduit ports. Turn on From block at the source and To block at the destination. Match their channels."},
            {"ITEM ORDERS", "Set samples, counts and Complete Order at a precision inlet. Station side modes still apply. Shift-use the hub with a wrench for clear casing."},
            {"HEAT AT THE STATION", "The kiln needs heat below or a fitted Solar Hearth. Rock sources and washing still need water, lava and rotation. Basin alloying needs Kindled heat."},
            {"THE INTERNAL HEARTH", "Use a Solar Hearth on the refinery to install it. It takes priority for kiln and golems, frees the bottom connection, and can join side heat conduits."},
            {"KEEP YOUR HEAT", "The Hearth button in Refine returns it with heat and cap intact. Packing keeps it too. Redstone pauses delivery and holds its reserve while it charges."},
            {"THE ROAD TO THE END", "Craft a Wild Gate: four obsidian, four gold and a compass. Its return pair links your home to ordinary terrain. Eyes locate genuine strongholds in the Wilds."},
            {"THE EYE SUPPLY", "Hunt Endermen in the Wilds, or barter gold with Nether Piglins. Mix two Cinder Flour, a Luminous Grit or Glowstone Dust, and Coal Dust over Kindled heat for Blaze Powder."},
            {"WRITE HOME FIRST", "A valid bed or respawn anchor wins. Gates preserve that choice. Without one, your own recorded home is the fallback. Set a safe arrival before following Eyes; carry at least twelve and spares."},
            {"THE LAST ADDRESS", "Fill every inward-facing frame in the stronghold. The normal End, dragon and outer islands await. The first exit keeps the credits; later exits use the same bed and home return rules."},
            {"AT THE ASSAY LINE", "Watch a Cobble Crucible feed a two-pass Milling Column. Gravel falls to Create crushing wheels. A chute and belt carry the fines to the Project Table."},
            {"FAN-HEATED KILN", "The kiln uses a water-driven Thermal Exchanger with a lava reservoir. Its fan smelts cobble into stone without burning fuel."},
            {"DUNGEON HOLD", "Use the purple Dungeon Gate to claim a hold. Explore linked rooms and vaults above and below. Use a Hearthstone to return to your team's claim."},
            {"NAMED STOPS", "Open your signed line with a copper sheet. After return freight, crouch-use a Hearthstone on either signed stop. Carry one paper for the ride."},
            {"FIND THE NEXT PAGE", "Use /coppermine guide for a replacement, or craft a book with copper. The quest book tracks progress. Hover gates for controls; JEI shows their recipes."}
        };
        for(var e:entries)Journal.page(pages,e[0],e[1]);
        return new WrittenBookContent(Filterable.passThrough("Millwright's Field Manual"),"Ada Pike",0,pages,true);
    }
    public static void give(ServerPlayer player){
        var inv=player.getInventory();for(int i=0;i<inv.getContainerSize();i++)if(inv.getItem(i).is(HubContent.MANUAL.get()))return;
        if(inv.add(new ItemStack(HubContent.MANUAL.get())))player.inventoryMenu.broadcastChanges();
        else player.displayClientMessage(Component.literal("Make one inventory slot available for the field manual."),false);
    }
    static ItemStack book(){var s=new ItemStack(net.minecraft.world.item.Items.WRITTEN_BOOK);s.set(DataComponents.WRITTEN_BOOK_CONTENT,content());return s;}
}
