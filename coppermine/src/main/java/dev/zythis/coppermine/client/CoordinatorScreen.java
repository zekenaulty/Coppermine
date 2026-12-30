package dev.zythis.coppermine.client;

import dev.zythis.coppermine.CoordinatorContent;
import dev.zythis.coppermine.CoordinatorMenu;
import dev.zythis.coppermine.CoordinatorMenu.Action;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid="coppermine", value=Dist.CLIENT, bus=EventBusSubscriber.Bus.MOD)
public final class CoordinatorScreen extends StationInventoryScreen<CoordinatorMenu> {
    private static final int VISIBLE = 3;
    private final Button[] rows = new Button[VISIBLE];
    private final List<Button> editButtons = new ArrayList<>();
    private StationNavigation rail;
    @Override protected StationNavigation navigation() { return rail; }
    private Button ordersTab, crewTab, up, down, pause, remove, save, policy, previousRecipe, nextRecipe;
    private EditBox amount, search;
    private Button tripTab, pave, send, onceButton;
    private final Button[] horizons = new Button[3];
    private boolean trip, paving = true;
    private int minutes = 60;
    private CompoundTag indexed;
    private final List<String> names=new ArrayList<>();
    private final List<Integer> matches=new ArrayList<>();
    private String filtered;
    private boolean crew, saving, keep, once;
    private int receipt;
    private int offset;
    private long selected;
    private ItemStack draft = ItemStack.EMPTY;
    private String recipe = "";

    public CoordinatorScreen(CoordinatorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        draft=menu.initialTarget.copy();
        once=menu.onBelt;keep=!once;
        imageWidth = 212;
        imageHeight = 223;
    }
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(CoordinatorContent.MENU.get(), CoordinatorScreen::new);
        event.register(CoordinatorContent.DOCKS.get(),BeltDockScreen::new);
        event.register(CoordinatorContent.REQUEST.get(),WorkshopRequestScreen::new);
    }
    private Button button(String text, int x, int y, int w, Runnable click) {
        return addRenderableWidget(StationUi.button(Component.literal(text), b -> click.run())
            .bounds(leftPos+x, topPos+y, w, 16).build());
    }
    @Override protected void init() {
        super.init();positionStationInventory();initStationInventory();

        rail=StationNavigation.forStation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
            this::addRenderableWidget,()->menu.getCarried().isEmpty(),menu.navigation(),
            action->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action));
        String query=search==null?"":search.getValue();
        search=addRenderableWidget(new EditBox(font,leftPos+135,topPos+3,70,12,Component.literal("Find output")));
        search.setHint(Component.literal("Find output"));
        search.setValue(query);
        search.setResponder(value->{offset=0;sync();});
        ordersTab = button("Orders", 6, 17, 54, () -> tab(false, false));
        crewTab = button(menu.onBelt?"Docks":"Crew", 62, 17, 48, () -> {
            if(menu.onBelt)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);else tab(true, false);
        });
        tripTab = button("Trip", 112, 17, 58, () -> tab(false, true));
        tripTab.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Compare both jobs. Use the action below the preview to change the live choice.")));
        for (int i = 0; i < horizons.length; i++) {
            int duration = 30 * (i + 1);
            horizons[i] = button(duration + " min", 6 + 67*i, 36, 66, () -> minutes = duration);
        }
        pave = button("If I pave first", 6, 143, 99, () -> paving = true);
        send = button("If I send first", 107, 143, 99, () -> paving = false);
        onceButton = button("Send 4 once", 6, 171, 200, () -> {
            var view = menu.snapshot.getCompound("Trip");
            var action = view.getBoolean("PreferPort") ? Action.UNDO_SEND : Action.SEND_ONCE;
            PacketDistributor.sendToServer(new CoordinatorMenu.Edit(menu.containerId, action, view.getLong("Choice"),
                    ItemStack.EMPTY, null, false, 0));
        });
        up = button("‹", 172, 17, 16, () -> {offset--;sync();});
        down = button("›", 190, 17, 16, () -> {offset++;sync();});
        for (int i=0; i<VISIBLE; i++) {
            int row=i;
            rows[i]=button("", 6, 35+16*i, 200, () -> select(order(offset+row)));
        }
        editButtons.clear();
        editButtons.add(button("New", 6, 85, 52, this::fresh));
        pause=button("Pause", 60, 85, 70, () -> edit(selectedRow().getBoolean("Paused") ? Action.RESUME : Action.PAUSE));
        remove=button("Remove", 132, 85, 74, () -> { edit(Action.REMOVE); fresh(); });
        editButtons.add(pause);
        editButtons.add(remove);
        previousRecipe=button("‹", 171, 126, 16, () -> cycle(-1));
        nextRecipe=button("›", 190, 126, 16, () -> cycle(1));
        policy=button("Keep in stock", 6, 146, 96, () -> {
            // A placed station's finite request (#165) can become a standing order; only belts start new ones here.
            if(!menu.onBelt){if(once){once=false;keep=true;}else keep=!keep;return;}
            boolean wasKeep=keep;keep=once;once=!wasKeep&&!once;
        });
        editButtons.addAll(List.of(previousRecipe, nextRecipe, policy));
        String retained = amount == null ? (menu.onBelt?"1":"64") : amount.getValue();
        amount=addRenderableWidget(new EditBox(font,leftPos+141,topPos+147,64,14,Component.literal("Target units")));
        amount.setMaxLength(10);
        amount.setFilter(value -> value.chars().allMatch(c -> c>='0' && c<='9'));
        amount.setValue(retained);
        save=button("Add order", 6, 166, 86, () -> edit(Action.SAVE));
        editButtons.add(save);
        sync();
    }
    public Rect2i targetArea() { return new Rect2i(leftPos+6, topPos+105, 19,19); }
    @Override public List<Rect2i> capabilityAreas(){return rail==null?List.of():rail.areas();}
    private void tab(boolean workers, boolean preview) {
        if (trip != preview) stationButton(preview ? CoordinatorMenu.TRIP : CoordinatorMenu.LEAVE_TRIP);
        crew = workers;
        trip = preview;
        setFocused(null);
        sync();
    }
    public boolean editingOrders() { return !crew && !trip; }
    public void acceptTarget(ItemStack sample) {
        if (sample.isEmpty() || !editingOrders() || saving) return;
        draft=sample.copyWithCount(1);
        recipe="";
        edit(Action.INSPECT);
    }
    private void fresh() {
        if (saving) return;
        selected=0; draft=ItemStack.EMPTY; recipe=""; once=menu.onBelt;keep=!once;amount.setValue(once?"1":"64");
        edit(Action.INSPECT);
    }
    private void select(CompoundTag entry) {
        if (entry.isEmpty() || saving) return;
        selected=entry.getLong("Id");
        draft=item(entry,"Target"); recipe=entry.getString("Recipe");
        keep=entry.getBoolean("Keep"); once=entry.getBoolean("Once");
        amount.setValue(Integer.toString(entry.getInt("Quantity")));
        edit(Action.INSPECT);
    }
    private ItemStack item(CompoundTag tag, String key) {
        return tag.contains(key) ? ItemStack.parseOptional(minecraft.level.registryAccess(),tag.getCompound(key)) : ItemStack.EMPTY;
    }
    private ListTag orders() { return menu.snapshot.getList("Orders",Tag.TAG_COMPOUND); }
    private void filterOrders(){
        String query=search.getValue().strip().toLowerCase(java.util.Locale.ROOT);
        if(indexed!=menu.snapshot){
            indexed=menu.snapshot;
            names.clear();
            for(var entry:orders())names.add(item((CompoundTag)entry,"Target").getHoverName().getString());
            filtered=null;
        }
        if(query.equals(filtered))return;
        filtered=query;
        matches.clear();
        for(int i=0;i<names.size();i++)if(names.get(i).toLowerCase(java.util.Locale.ROOT).contains(query))matches.add(i);
    }
    private CompoundTag order(int index) {
        if(index<0||index>=matches.size())return new CompoundTag();
        return indexed.getList("Orders",Tag.TAG_COMPOUND).getCompound(matches.get(index));
    }
    private CompoundTag selectedRow() {
        for (var entry : orders()) if (((CompoundTag)entry).getLong("Id")==selected) return (CompoundTag)entry;
        return new CompoundTag();
    }
    private String selectedNotice() {
        return menu.snapshot.getLong("SavedId")==0 ? menu.snapshot.getString("Notice") : "";
    }
    private String orderTip(CompoundTag row) {
        long pending=row.getLong("Pending");
        return row.getString("Status")+"\n"+pending+" pending at this station\n"
            +"All orders for this item show the same total of paid output awaiting delivery."
            +(pending==0 ? " Workers may still be making parts." : "");
    }
    private List<String> variants() {
        if (draft.isEmpty() || !ItemStack.isSameItemSameComponents(draft,item(menu.snapshot,"Inspected"))) return List.of();
        return menu.snapshot.getList("Variants",Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
    }
    private int quantity() {
        if (!keep&&!once) return 1;
        try { return Integer.parseInt(amount.getValue()); } catch (NumberFormatException ignored) { return 0; }
    }
    private void edit(Action action) {
        if (action==Action.SAVE) {
            if (saving) return;
            saving=true;
        }
        PacketDistributor.sendToServer(new CoordinatorMenu.Edit(menu.containerId,action,selected,draft,
            recipe.isEmpty()?null:ResourceLocation.tryParse(recipe), keep, quantity(),once));
    }
    private void cycle(int delta) {
        var ids=variants();
        if (!ids.isEmpty()) recipe=ids.get(Math.floorMod(ids.indexOf(recipe)+delta,ids.size()));
    }
    private void sync() {
        rail.sync();
        int received=menu.snapshot.getInt("Receipt");
        if (received!=receipt) {
            receipt=received;
            if (saving && menu.snapshot.getLong("SavedId")>0) selected=menu.snapshot.getLong("SavedId");
            saving=false;
        }
        if(!saving&&selected!=0&&selectedRow().isEmpty())selected=0;
        tripTab.visible = menu.snapshot.getBoolean("CanPreview");
        tripTab.active = !saving && menu.getCarried().isEmpty();
        StationUi.select(tripTab, trip);
        for (int i = 0; i < horizons.length; i++) {
            horizons[i].visible = trip;
            StationUi.select(horizons[i], minutes == 30 * (i + 1));
        }
        var view = menu.snapshot.getCompound("Trip");
        send.visible = pave.visible = trip && view.contains("Pave");
        onceButton.visible = trip && view.contains("Choice");
        onceButton.active = onceButton.visible && menu.getCarried().isEmpty();
        if (onceButton.visible) {
            boolean undo = view.getBoolean("PreferPort");
            onceButton.setMessage(Component.literal(undo ? view.getBoolean("Changed") ? "Cancel one send" : "Undo send · path first"
                    : view.getLong("Free") >= 4 ? "Send 4 now · once" : "Queue 4 once · then pave"));
            onceButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(undo
                    ? "Cancel before pickup. Nothing is reserved. After pickup use Recall at the courier."
                    : "Fill this empty port to four once. Path waits for four more. If the trip fails its checks, paving continues. Deliver stays off.")));
        }
        // Mark the comparison with text. Reserve the bright selection for the live instruction.
        StationUi.select(onceButton, view.getBoolean("PreferPort"));
        search.visible=editingOrders();
        filterOrders();
        int size=matches.size();
        offset=Math.clamp(offset,0,Math.max(0,size-VISIBLE));
        StationUi.select(ordersTab,editingOrders()); StationUi.select(crewTab,crew);
        up.visible=down.visible=editingOrders();
        up.active=offset>0; down.active=offset+VISIBLE<size;
        for (int i=0;i<VISIBLE;i++) {
            var b=rows[i]; b.visible=editingOrders() && i+offset<size;
            if (!b.visible) continue;
            var row=order(offset+i);
            String count=row.getBoolean("Once")?row.getInt("Quantity")+" left":row.getBoolean("Keep") ? row.getLong("Stock")+"/"+row.getInt("Quantity") : "Continuous";
            String suffix=(row.getBoolean("Paused")?"  Ⅱ ":"  ")+count;
            String name=names.get(matches.get(offset+i));
            b.setMessage(Component.literal(font.plainSubstrByWidth(name,184-font.width(suffix))+suffix));
            StationUi.select(b,row.getLong("Id")==selected);
        }
        for (var b:editButtons) b.visible=editingOrders();
        amount.visible=editingOrders() && (keep||once);
        boolean existing=!selectedRow().isEmpty();
        pause.active=remove.active=existing && !saving;
        pause.setMessage(Component.literal(selectedRow().getBoolean("Paused")?"Resume":"Pause"));
        pause.setTooltip(!menu.onBelt && !selectedRow().getBoolean("Paused")
                ? net.minecraft.client.gui.components.Tooltip.create(Component.literal(
                "Pause this order and cancel its unpaid send. Assigned builders can still craft and pave. Paid work continues.")) : null);
        var ids=variants();
        if (!ids.isEmpty() && !ids.contains(recipe)) recipe=ids.getFirst();
        nextRecipe.active=previousRecipe.active=ids.size()>1 && !saving;
        policy.active=!saving;
        policy.setMessage(Component.literal(once?"Make once":keep?"Keep in stock":"Continuous"));
        save.active=!saving && (selected==0 ? !full() : existing) && ids.contains(recipe) && quantity()>0;
        save.setMessage(Component.literal(selected==0?"Add order":"Save changes"));
    }
    @Override protected void containerTick() { super.containerTick(); sync(); }
    /** The server's reason a new order would be refused for capacity; editing existing orders is still allowed. */
    private boolean full() { return !menu.snapshot.getString("Full").isEmpty(); }
    private String bookSummary() {
        var d=menu.snapshot;
        return "Orders "+d.getInt("Queued")+"/"+d.getInt("Capacity")+" · "+d.getInt("Running")+" running";
    }
    private String bookDetail() {
        var d=menu.snapshot;
        int queued=d.getInt("Queued"),capacity=d.getInt("Capacity");
        var text=new StringBuilder();
        text.append(queued).append(" of ").append(capacity).append(" order slots used.");
        if(queued>capacity)text.append(" Over capacity: every order keeps running, but new orders wait until the book is back under its limit.");
        if(d.getBoolean("Refinery"))text.append(" Order Ledgers fitted: ").append(d.getInt("Ledgers")).append("/3, +16 orders each.");
        else if(capacity>1)text.append(" An Advanced Refinery can fit Order Ledgers for more.");
        text.append(" ").append(d.getInt("Running")).append(" being worked now by ").append(d.getInt("Crew"))
            .append(" attached worker").append(d.getInt("Crew")==1?"":"s").append(" (up to ").append(d.getInt("MaxCrew"))
            .append("). Extra order slots never add workers: each worker carries one job at a time.");
        return text.toString();
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(search.visible&&search.isFocused()){
            if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE){setFocused(null);return true;}
            if(search.keyPressed(key,scan,mods)||search.canConsumeInput())return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (editingOrders() && targetArea().contains((int)x,(int)y) && !menu.getCarried().isEmpty()) {
            acceptTarget(menu.getCarried()); return true;
        }
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseScrolled(double mx,double my,double dx,double dy) {
        if (editingOrders() && mx>=leftPos+6 && mx<leftPos+206 && my>=topPos+35 && my<topPos+83 && dy!=0) {
            offset+=dy>0?-1:1; sync(); return true;
        }
        return super.mouseScrolled(mx,my,dx,dy);
    }
    @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my) {
        stationFrame(g, crew ? StationArt.CREW : StationArt.COORDINATOR); rail.render(g,font);
        if (editingOrders()) {
            StationUi.ghostSlot(g,leftPos+7,topPos+106);
            if (!draft.isEmpty()) g.renderItem(draft,leftPos+7,topPos+106);
        }
        for (var slot:menu.slots) StationUi.slot(g,leftPos+slot.x,topPos+slot.y);
    }
    private void line(GuiGraphics g,String text,int x,int y,int w,int color) {
        StationUi.line(g,font,Component.literal(text),x,y,w,color);
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        if (trip) {
            drawTrip(g, mx - leftPos, my - topPos);
            return;
        }
        if (crew || !menu.snapshot.contains("Capacity")) StationUi.line(g,font,title,6,5,126,StationUi.INK);
        else line(g,bookSummary(),6,5,126,menu.snapshot.getInt("Queued")>menu.snapshot.getInt("Capacity")?StationUi.ERROR:StationUi.INK);
        if (crew) {
            var workers=menu.snapshot.getList("Workers",Tag.TAG_COMPOUND);
            if (workers.isEmpty()) line(g,"No attached workers",8,43,195,StationUi.MUTED);
            for(int i=0;i<workers.size() && i<4;i++) {
                var w=workers.getCompound(i);int y=39+36*i;
                line(g,w.getString("Name")+" · "+w.getString("Role"),8,y,195,StationUi.INK);
                line(g,w.getString("Status"),8,y+11,195,StationUi.MUTED);
                String job=w.getLong("Order")>0?"Order #"+w.getLong("Order")+"   ":"";
                line(g,job+w.getString("Pos"),8,y+21,195,StationUi.MUTED);
            }
        } else {
            if (!tripTab.visible) line(g,matches.isEmpty()?"No match":(offset+1)+"–"+Math.min(offset+VISIBLE,matches.size())+"/"+matches.size(),
                114,21,54,StationUi.MUTED);
            line(g,draft.isEmpty()?"Drag an item here from JEI":draft.getHoverName().getString(),30,109,174,StationUi.INK);
            String path=recipe.contains(":")?recipe.substring(recipe.indexOf(':')+1):recipe;
            line(g,path.isEmpty()?(draft.isEmpty()?"Recipe":"No available recipe"):path,7,130,160,StationUi.MUTED);
            if (keep||once) line(g,"Units",108,150,32,StationUi.INK);
            var row=selectedRow();
            String notice=menu.snapshot.getString("Notice");
            if (!row.isEmpty()) {
                String message=selectedNotice();
                line(g,message.isEmpty()?row.getLong("Pending")+" pending":message,98,170,105,StationUi.MUTED);
                line(g,row.getString("Status"),7,187,196,StationUi.INK);
            } else if(!notice.isEmpty()){
                boolean delivered=once&&menu.snapshot.getLong("SavedId")>0&&notice.equals("Order saved");
                line(g,delivered?"Delivered to belt supplies":notice,7,187,196,StationUi.INK);
            }
            else if(selected==0&&full()) line(g,menu.snapshot.getString("Full"),7,187,196,StationUi.MUTED);
        }
    }
    @Override public void render(GuiGraphics g,int x,int y,float dt) {
        super.render(g,x,y,dt); renderTooltip(g,x,y);
        if (trip) {
            if (tripTip != null) tip(g, tripTip, x, y);
            return;
        }
        if (crew) {
            int row=Math.floorDiv(y-topPos-39,36);
            var entries=menu.snapshot.getList("Workers",Tag.TAG_COMPOUND);
            if(x>=leftPos+6 && x<leftPos+206 && row>=0 && row<entries.size())
                tip(g,entries.getCompound(row).getString("Status"),x,y);
        } else if (x>=leftPos+6 && x<leftPos+206 && y>=topPos+35 && y<topPos+83) {
            var row=order(offset+(y-topPos-35)/16);
            if(!row.isEmpty()) tip(g,orderTip(row),x,y);
        } else if (x>=leftPos+98 && x<leftPos+203 && y>=topPos+166 && y<topPos+182) {
            var row=selectedRow();
            String message=selectedNotice();
            if(!row.isEmpty()) tip(g,message.isEmpty()?orderTip(row):message,x,y);
        } else if (targetArea().contains(x,y)) tip(g,"Drag from JEI or click with a hotbar item. You keep the sample.",x,y);
        else if (x>=leftPos+6 && x<leftPos+168 && y>=topPos+126 && y<topPos+142) tip(g,recipe,x,y);
        else if (x>=leftPos+6 && x<leftPos+206 && y>=topPos+183 && y<topPos+198)
            tip(g,selectedRow().isEmpty()&&full()?menu.snapshot.getString("Full"):selectedRow().getString("Status"),x,y);
        else if (x>=leftPos+6 && x<leftPos+132 && y>=topPos+3 && y<topPos+15 && menu.snapshot.contains("Capacity")) tip(g,bookDetail(),x,y);
    }
    private String tripTip;
    private void drawTrip(GuiGraphics g, int x, int y) {
        tripTip = null;
        var d = menu.snapshot.getCompound("Trip");
        line(g, "Trip · loaded only", 7, 5, 199, StationUi.INK);
        if (d.isEmpty() || d.contains("Problem")) {
            StationUi.status(g, font, Component.literal(d.isEmpty() ? "Checking this table…" : d.getString("Problem")),
                    8, 64, 196, 4, StationUi.INK);
            return;
        }
        line(g, minutes + " min · " + (minutes * 1200) + " ticks at 20 TPS", 8, 55, 196, StationUi.MUTED);
        boolean active = d.getBoolean("Sending"), building = d.getBoolean("Paving");
        boolean once = d.getBoolean("PreferPort");
        // Only explain a live offer to its owner. A changed route must keep its warning.
        boolean waiting = once && d.contains("Choice") && !d.getBoolean("Changed");
        boolean inTransit = d.getBoolean("SingleTrip");
        boolean portRead = d.contains("AtPort") && !once && !active;
        String next = once ? d.getBoolean("Changed") ? "Trip changed · check pickup" : "Port once · path waits for 4"
                : building && active ? "Race · Deliver repeats"
                : active ? "Port first · Deliver repeats" : !building ? "No active pick"
                : d.getLong("AtPort") >= 4 ? "Port supplied · path next" : "Path first · port waits";
        String path = "Path · " + d.getString("Path");
        String port = "Port · " + (d.contains("Pave") && !active
                ? d.getLong("AtPort") + " here · Repeat off" : d.getString("Port"));
        String[] rows = {
            "Known · " + d.getString("Product") + "   " + d.getLong("OnHand") + " / " + d.getInt("Target"),
            "Protected " + d.getLong("Protected") + "    Free " + d.getLong("Free") + "    Paid " + d.getLong("Pending"),
            d.getBoolean("Paused") && building ? "Order paused · builder can pave"
                    : "Short " + d.getLong("Need") + " · " + d.getString("Reason"),
            d.contains("Path") ? path : d.getString("Status"),
            d.contains("Port") ? port : "Check Crew for worker details",
            once || d.contains("Pave") ? "Live · " + next
                    : inTransit ? "Paid counts production only"
                    : d.contains("Path") ? "Compare at four open pavers" : "One local order only"
        };
        for (int i = 0; i < rows.length; i++) {
            int at = 67 + i * 12;
            line(g, rows[i], 8, at, 196, i == 2 ? StationUi.MUTED : StationUi.INK);
            if (x < 6 || x >= 206 || y < at - 1 || y >= at + 11) continue;
            tripTip = switch (i) {
                case 0 -> rows[i] + ". On hand includes protected stock and " + d.getLong("Other")
                        + " with other components. The target counts all variants.";
                case 1 -> rows[i] + ". Reserve floor " + d.getInt("Floor")
                        + ". Free is matching stock above it. Paid counts pending production by item type. Cargo is counted separately.";
                case 2 -> d.getBoolean("Paused") && building
                        ? "Pausing cancels an unpaid send. The builder can still craft with stone and pave. Brake the builder to stop it."
                        : rows[i] + ". " + d.getString("Status") + ". Short excludes paid stock.";
                case 3 -> rows[i] + " " + d.getString("Where") + ". Stay less than 128 blocks from the plan anchor for paving. Placed blocks and inspection are separate.";
                case 4 -> inTransit ? rows[i] + ". Cargo is on the courier. Only the port can show how many are there now."
                        : rows[i] + " " + d.getString("Receiver") + ". Deliver repeats while enabled and can take up to 16.";
                default -> rows[i] + ". One batch of four plain bricks. Other workers can still take stock. Existing cargo stays with its worker.";
            };
        }
        if (d.contains("Pave")) {
            var choice = d.getCompound(paving ? "Pave" : "Send");
            line(g, "Preview · path " + choice.getLong("Path") + "    port " + choice.getLong("Port"), 8, 161, 195, StationUi.MUTED);
            String action = paving ? (d.getBoolean("Brake") ? "Deliver off · release builder brake"
                    : building ? "Leave Deliver off until paved" : "Deliver off · paper + brick offhand")
                    : building ? "Stop builder · turn Deliver on" : active ? "Keep builder off until pickup" : "Hold builder · turn Deliver on";
            if (!onceButton.visible) line(g, d.getBoolean("Paused") && building
                    ? "Brake builder to stop paving" : action, 8, 173, 195, StationUi.MUTED);
            if (x >= 6 && x < 206 && y >= 143 && y < 171)
                tripTip = onceButton.visible ? "Preview only, assuming four free bricks. Use the action below to change the live choice." : (paving ? "Switch Deliver off before pickup. Assign an idle Artisan with plain paper and a clay brick in your offhand."
                        : "Use paper on the assigned Artisan to stop it. On the courier, turn Deliver on under Order → Power and routes.")
                        + " Preview only. Wait for carried stock to settle first.";
        } else if (once) {
            line(g, "No hold · recheck at pickup", 8, 151, 195, StationUi.MUTED);
        } else if (inTransit) {
            StationUi.status(g, font, Component.literal("Stay in this dimension for delivery. Lost access can send cargo back. Repeat off · Recall at the courier."), 8, 147, 196, 4, StationUi.MUTED);
        } else {
            StationUi.status(g, font, Component.literal(d.contains("Fits")
                    ? "Make room for all four. Stop Deliver before pickup to protect the path."
                    : d.getBoolean("Paving") && d.getInt("Pavers") < 4
                    ? "Keep the path loaded and stay less than 128 blocks from the plan."
                    : portRead && d.getLong("AtPort") >= 4
                    ? "Check the path before resupplying. Short is for your Keep target. Work can resume as you return."
                    : d.contains("Path") ? "Check the path and receiver above. Hover for details."
                    : "For the comparison, keep Stone Bricks in stock and leave four pavers open."), 8, 147, 196, 3, StationUi.MUTED);
        }
        String footer = waiting ? "Pickup · stay <128 blocks from plan"
                : inTransit ? "Check the port after docking"
                : portRead ? "Port stock now · arrival time unknown"
                : "Away · unknown output, no ETA";
        line(g, footer, 8, 189, 196, StationUi.INK);
        if (x >= 6 && x < 206 && (y >= 35 && y < 65 || y >= 185 && y < 198)) {
            if (y >= 185 && waiting)
                tripTip = "Stay less than 128 blocks from the plan anchor until you see OUTBOUND with cargo 4. Paid means production. Pickup does not guarantee arrival.";
            else if (y >= 185 && (portRead || inTransit))
                tripTip = "Check the port before sending again. Work can resume as you return. Current stock cannot tell you when or why it changed.";
            else tripTip = "All three trips use this same demand. Workers need loaded chunks. Building also needs you nearby. No offline production is assumed.";
        }
    }

    private void tip(GuiGraphics g,String value,int x,int y) {
        if (!value.isEmpty()) g.renderTooltip(font,font.split(Component.literal(value),Math.min(230,width-20)),x,y);
    }
}
