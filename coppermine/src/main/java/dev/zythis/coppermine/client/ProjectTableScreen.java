package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ProjectTableMenu;
import dev.zythis.coppermine.ProjectTableEntity.PortMode;
import dev.zythis.coppermine.IntegrationPlan;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import dev.zythis.coppermine.DrawerFindMemory;
import dev.zythis.coppermine.DrawerFindQuery;
import dev.zythis.coppermine.DrawerViewPayload;
import dev.zythis.coppermine.ProjectTableEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class ProjectTableScreen extends TransferDockScreen<ProjectTableMenu> {
    private static final String KEY = "gui.coppermine.project_table.";
    private static final int INK = StationUi.INK;
    private static final int CREAM = StationUi.PANEL_TEXT;
    private static final int GRID_START = 1; // menu slot 0 is the result
    private Button pin;
    private Button sort, prev, next;
    private boolean displayedPin;
    private Button findButton, closeFind, filterButton;
    private dev.zythis.coppermine.ItemFilters.View filters;
    private FilterOverlay filterPanel;
    private final List<Integer> shown = new ArrayList<>();
    private int hiddenByFilters;
    private Button resetSides, take, request;
    private StationNavigation capabilities;
    @Override protected StationNavigation navigation() { return capabilities; }
    private MachineItemSidePanel<PortMode> sideEditor;
    private StationNeighbourView neighbours;
    private boolean showingSides;
    private ItemStack shownBuffer=ItemStack.EMPTY;
    private EditBox findText;
    private final List<Integer> matches = new ArrayList<>();
    private boolean finding;
    private String findKey; // the table whose remembered Find this screen shows (#390)
    private int filteredPage, findTicks;
    private static int sortMode;
    private static final int PAGE=ProjectTableEntity.PAGE;
    private static final int[] SORT_ACTIONS={1,ProjectTableMenu.SORT_BY_NAME,ProjectTableMenu.SORT_BY_COUNT};
    private double wheelRest;
    private long lastWheel, lastPageRequest;
    private boolean expectingPage;
    /**
     * How long the last requested page shows before the screen follows the server again. It outlasts a slow round trip,
     * so quick turns there and back don't flicker as each is confirmed, and a turn the server refused is dropped.
     */
    private static final long PAGE_WAIT_MS = 2000;

    public ProjectTableScreen(ProjectTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = ProjectTableMenu.LAYOUT.mainWidth();
        imageHeight = 240;
    }

    private static Component label(String key, String fallback) {
        return Component.translatableWithFallback(KEY + key, fallback);
    }
    /**
     * The station's own practice, the viewer's matching skill ranks and the bonus the practice unlocks (#140). Built
     * on the container tick from synced menu values.
     */
    @Override protected StationProgress progress(){
        var lines=new ArrayList<Component>();
        for(int t=0;t<ProjectTableMenu.TRADES;t++)
            lines.add(StationProgress.text("trade_line",trade(t),menu.tradeXp(t)).withStyle(ChatFormatting.GOLD));
        lines.add(menu.diamondBonus()?StationProgress.text("diamond_on",menu.diamondPercent()).withStyle(ChatFormatting.GREEN)
                :StationProgress.text("diamond_off",ProjectTableMenu.BONUS_LEVEL,ProjectTableMenu.BONUS_MINING_XP).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(StationProgress.text("you").withStyle(ChatFormatting.YELLOW));
        for(int t=0;t<ProjectTableMenu.TRADES;t++){
            int rank=menu.tradeRank(t);
            lines.add(StationProgress.text("rank_line",trade(t),rank,ProjectTableMenu.practicePoints(rank)).withStyle(ChatFormatting.GRAY));
        }
        int bits=menu.mastery(),known=0;
        for(var m:IntegrationPlan.Mastery.values())if(m.in(bits))known++;
        lines.add(StationProgress.text("knowledge",known,IntegrationPlan.Mastery.values().length).withStyle(ChatFormatting.GRAY));
        lines.add(StationProgress.text("station_note").withStyle(ChatFormatting.DARK_GRAY));
        int level=menu.stationLevel();
        return new StationProgress(StationProgress.Kind.STATION,level,ProjectTableMenu.MAX_LEVEL,
                menu.stationXp()-(long)(level-1)*ProjectTableMenu.LEVEL_XP,ProjectTableMenu.LEVEL_XP,
                StationProgress.text("station_headline",title),lines);
    }
    private static Component trade(int t){return StationProgress.text("trade."+ProjectTableMenu.tradeKey(t));}
    /** Role colours shared by the face strips and the neighbour tiles (#159). */
    static int roleColour(PortMode mode){
        return switch(mode){case STORAGE->0xffab793d;case INPUT->0xff387459;case CRAFTED_OUTPUT->0xff426f9a;
            case DISABLED->0xff655b53;case PRODUCTS->0xff96712f;};
    }
    private static MachineItemSidePanel.Role<PortMode> role(PortMode id,String key){
        return role(id,key,roleColour(id));
    }
    private static MachineItemSidePanel.Role<PortMode> role(PortMode id,String key,int color){
        return new MachineItemSidePanel.Role<>(id,Component.translatable(KEY+"port."+key),Component.translatable(KEY+"flow."+key),
                Component.translatable(KEY+"help."+key),color);
    }

    @Override
    protected void init() {
        super.init();
        positionStationInventory();
        initTransferDock();
        capabilities=StationNavigation.forStation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
            this::addRenderableWidget,()->menu.getCarried().isEmpty(),menu.navigation(),this::sendAction);
        pin = addRenderableWidget(new TableButton(leftPos + 77, topPos + 47, 52, 19,
                Component.empty(), button -> sendAction(0)));
        sort = addRenderableWidget(new TableButton(leftPos + 150, topPos + 74, 26, 14,
                label("sort", "Sort"), button -> {
                    if(hasShiftDown())sortMode=(sortMode+1)%SORT_ACTIONS.length;
                    updateSortTooltip();sortDrawer();
                }));
        updateSortTooltip();
        prev = addRenderableWidget(new PageButton(leftPos + 51, topPos + 74, false,
                label("previous_page","Previous drawer page"), b -> requestPage(targetPage()-1)));
        next = addRenderableWidget(new PageButton(leftPos + 95, topPos + 74, true,
                label("next_page","Next drawer page"), b -> requestPage(targetPage()+1)));
        prev.setTooltip(Tooltip.create(label("previous_wheel","Previous page. You can also scroll up over the drawer.")));
        next.setTooltip(Tooltip.create(label("next_wheel","Next page. You can also scroll down over the drawer.")));
        resetSides=addRenderableWidget(new TableButton(leftPos+140,topPos+2,36,12,label("reset","Reset"),
                b->sendAction(ProjectTableMenu.RESET_SIDES)));
        resetSides.setTooltip(Tooltip.create(label("reset_tip","Restore Storage on all six faces. Contents and pattern stay in place.")));
        take=addRenderableWidget(new TableButton(leftPos+131,topPos+53,39,14,Component.empty(),b->sendAction(ProjectTableMenu.TAKE_BUFFER)));
        sideEditor=new MachineItemSidePanel<>(leftPos+7,topPos+74,this::addRenderableWidget,menu::front,menu::mode,
                (f,m)->sendAction(ProjectTableMenu.sideButton(f,m)),List.of(
                        role(PortMode.STORAGE,"storage"),role(PortMode.INPUT,"input"),
                        role(PortMode.CRAFTED_OUTPUT,"output"),role(PortMode.DISABLED,"off"),
                        role(PortMode.PRODUCTS,"products")),r->r!=PortMode.PRODUCTS||menu.supportsProducts());
        neighbours=new StationNeighbourView(leftPos+7,topPos+15,this::addRenderableWidget,menu,sideEditor,
                ProjectTableScreen::roleColour,this::sendAction);
        request=addRenderableWidget(new TableButton(leftPos+7,topPos+74,42,14,label("request","Request"),
                b->sendAction(ProjectTableMenu.OPEN_REQUEST)));
        request.setTooltip(Tooltip.create(label("request_tip",
                "Request items from this station's crew. Drag an item here from JEI to choose it.")));
        request.setTooltipDelay(java.time.Duration.ofMillis(550));
        findButton=addRenderableWidget(new TableButton(leftPos+124,topPos+74,24,14,label("find","Find"),b->openFind()));
        findButton.setTooltip(Tooltip.create(label("find_tip","Find items on every drawer page. Ctrl+F over the drawer opens Find and selects the search text. Right-click the search field to clear it. Each table keeps its search until you clear it or log out.")));
        findText=addRenderableWidget(new EditBox(font,leftPos+7,topPos+2,113,12,label("find_field","Find drawer items")));
        findText.setHint(label("find_hint","Find item…"));
        findText.setMaxLength(64);
        findText.setTooltip(Tooltip.create(label("find_help","Filter by name, item ID, @mod, #tag or %component. Try #c:ingots iron or %custom_name. Enter and Shift+Enter page through overflow. Right-click to clear.")));
        findText.setResponder(s->{if(finding)DrawerFindMemory.remember(findKey,s);updateMatches(true);});
        closeFind=addRenderableWidget(new TableButton(leftPos+164,topPos+2,13,12,Component.literal("×"),b->closeFind()));
        closeFind.setTooltip(Tooltip.create(label("find_close","Close Find and show the whole drawer. The table forgets the search.")));
        for(var w:List.of(findButton,findText,closeFind))w.setTooltipDelay(java.time.Duration.ofMillis(550));
        // Persistent display-only filters (#243): one set for a placed table's drawer, another for the belt's.
        boolean reopen=filterPanel!=null&&filterPanel.open();
        filters=InventoryFilters.view(menu.beltWorkshop()?"belt_drawer":"drawer");
        filterButton=addRenderableWidget(new FilterOverlay.Toggle(leftPos+111,topPos+74,filters,b->openFilters()));
        filterPanel=new FilterOverlay(leftPos+4,topPos+73,filters,this::drawerStock,this::addRenderableWidget,
                ()->updateMatches(true),()->hiddenByFilters,()->{menu.coverDrawer(false);updateMatches(true);});
        menu.coverDrawer(false);
        restoreFind(); // a JEI recipe view or a window resize rebuilds this screen (#390)
        if(reopen)openFilters();
        // Drag, click or wheel over this bar to change drawer pages; it follows Find's filtered pages too.
        addScrollbar(new PageScrollbar(leftPos+171,topPos+89,54,this::viewPages,this::targetPage,this::requestPage,
                ()->menu.getCarried().isEmpty(),()->!menu.showingSides()&&!filterPanel.open()));
        showingSides=!menu.showingSides();shownBuffer=ItemStack.EMPTY;syncPorts();
        syncButton();
    }

    private void findControls() {
        boolean covered=filterPanel.open();
        findButton.visible=!finding&&!menu.showingSides()&&!covered;
        findButton.active=menu.getCarried().isEmpty();
        findText.visible=closeFind.visible=finding;
        filterButton.visible=!menu.showingSides()&&!covered;
        filterButton.active=menu.getCarried().isEmpty();
    }
    private void openFilters(){
        if(menu.showingSides()||filterPanel.open())return;
        menu.coverDrawer(true);
        filterPanel.show();
        findControls();
    }
    private List<ItemStack> drawerStock(){
        var stock=new ArrayList<ItemStack>();
        for(int i=0;i<menu.drawerSlots();i++)stock.add(menu.getSlot(ProjectTableMenu.drawerMenuSlot(i)).getItem());
        return stock;
    }
    @Override public void removed(){
        menu.coverDrawer(false);
        super.removed();
    }
    private void openFind() {
        if(menu.showingSides()||!menu.getCarried().isEmpty()) return;
        finding=true;DrawerFindMemory.remember(findKey,findText.getValue());findControls();focusFind();updateMatches(true);
    }
    private void focusFind(){
        setFocused(findText);findText.setFocused(true);
        findText.moveCursorToEnd(false);findText.setHighlightPos(0);
    }
    /** The × button: the drawer shows everything again and this table forgets its search. The text stays for Find to reselect. */
    private void closeFind() {
        DrawerFindMemory.forget(findKey);hideFind();
    }
    /** Closes Find but keeps this table's search: the Item sides view covers the drawer, or there is none to show. */
    private void hideFind() {
        finding=false;updateMatches(true); // persistent filters keep their view after Find closes
        findText.setFocused(false);if(getFocused()==findText)setFocused(null);findControls();
    }
    /**
     * Shows the search this table was left with (#390), matched against what the drawer holds now. It comes back
     * unfocused, so the inventory key still closes the screen.
     */
    private void restoreFind() {
        findKey=currentFindKey();
        var query=DrawerFindMemory.recall(findKey);
        if(query.isEmpty()){hideFind();return;}
        finding=true;findText.setValue(query); // the responder keeps the same text
        findText.setFocused(false);if(getFocused()==findText)setFocused(null);
        findControls();updateMatches(true);
    }
    private String currentFindKey(){
        return minecraft==null||minecraft.level==null?null:menu.findMemoryKey(minecraft.level.dimension());
    }
    /** Logging out ends every table's remembered search (#390). */
    @net.neoforged.fml.common.EventBusSubscriber(modid="coppermine",value=net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class FindMemoryReset {
        private FindMemoryReset() {}
        @net.neoforged.bus.api.SubscribeEvent
        public static void left(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){DrawerFindMemory.forgetAll();}
    }
    public boolean isFinding(){return finding;}
    public int drawerMatchCount(){return matches.size();}
    private boolean searching(){return finding&&!findText.getValue().isBlank();}
    private boolean filtering(){return searching()||filters.active();}
    public int hiddenByFilters(){return hiddenByFilters;}
    private int viewPages(){return filtering()?Math.max(1,Math.ceilDiv(shown.size(),PAGE)):menu.pages();}
    /**
     * Find's text and the persistent filters (#243) narrow the drawer together. With only filters on, the last page
     * is topped up with empty cells so there is always somewhere to drop an item.
     */
    private void updateMatches(boolean resetPage) {
        var before=List.copyOf(shown);
        matches.clear();shown.clear();hiddenByFilters=0;
        if(filtering()){
            var matcher=searching()?new DrawerFindQuery(findText.getValue()):null;
            var stock=drawerStock();
            var view=dev.zythis.coppermine.ItemFilters.visible(stock,matcher==null?null:matcher::matches,
                    filters.rules(),InventoryFilters.classifier(),PAGE);
            matches.addAll(view.matches());hiddenByFilters=view.hidden();
            // The periodic refresh keeps every visible cell where it is while the drawer is in use (#250).
            shown.addAll(resetPage||before.isEmpty()?view.shown()
                    :dev.zythis.coppermine.ItemFilters.settle(before,view,stock,PAGE,matcher==null));
        }
        filteredPage=resetPage?0:Math.clamp(filteredPage,0,viewPages()-1);
        applyView();
    }
    private void applyView(){
        boolean filtered=filtering();
        int[] visible=filtered?shown.stream().skip((long)filteredPage*PAGE).limit(PAGE).mapToInt(Integer::intValue).toArray():new int[0];
        if(menu.setDrawerView(filtered,visible))
            PacketDistributor.sendToServer(new DrawerViewPayload(menu.containerId,filtered,visible));
    }
    private int targetPage() {
        if(filtering())return filteredPage;
        if(expectingPage&&Util.getMillis()-lastPageRequest>PAGE_WAIT_MS){expectingPage=false;menu.expectPage(-1);}
        return menu.page();
    }
    private void requestPage(int page){
        if(!menu.getCarried().isEmpty()||page<0||page>=viewPages()||page==targetPage())return;
        if(filtering()){filteredPage=page;applyView();return;}
        sendAction(ProjectTableMenu.SELECT_DRAWER_PAGE+page);
        expectingPage=true;lastPageRequest=Util.getMillis();menu.expectPage(page);
    }
    /** The workbench's request button (#165), where a JEI drag picks a target; null while requests are unavailable. */
    public net.minecraft.client.renderer.Rect2i requestArea(){
        return request!=null&&request.visible&&request.active
            ?new net.minecraft.client.renderer.Rect2i(request.getX(),request.getY(),request.getWidth(),request.getHeight()):null;
    }
    public void requestTarget(ItemStack sample){
        if(sample.isEmpty()||requestArea()==null)return;
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
            new dev.zythis.coppermine.WorkshopRequestMenu.Pick(menu.containerId,sample.copyWithCount(1),1));
    }
    /** JEI must reserve the capability rail rather than drawing bookmarks over it. */
    public List<net.minecraft.client.renderer.Rect2i> capabilityAreas(){
        return withTransferArea(capabilities==null?List.of():capabilities.areas());
    }
    @Override protected void containerTick(){
        capabilities.sync();
        super.containerTick();
        var key=currentFindKey();
        if(key!=null&&!key.equals(findKey)){findKey=key;if(!menu.showingSides())restoreFind();}
        if(filtering()&&++findTicks%5==0)updateMatches(false); // refresh moving hopper/teammate stock without stealing the current page
    }
    private boolean overDrawer(double x,double y){
        return !menu.showingSides() && !filterPanel.open() && x>=leftPos+6 && x<leftPos+170 && y>=topPos+74 && y<topPos+143;
    }
    private boolean pointerOverDrawer(){
        if(minecraft==null)return false;
        var window=minecraft.getWindow();
        return overDrawer(minecraft.mouseHandler.xpos()*width/window.getScreenWidth(),
                          minecraft.mouseHandler.ypos()*height/window.getScreenHeight());
    }
    boolean drawerWheel(double x,double y,double dx,double dy) {
        if(!overDrawer(x,y)||viewPages()<2||!menu.getCarried().isEmpty()
                ||hasShiftDown()||hasControlDown()||hasAltDown()||dy==0||Math.abs(dx)>Math.abs(dy)){
            wheelRest=0;return false;
        }
        long now=Util.getMillis();
        if(now-lastWheel>350||Math.signum(wheelRest)!=Math.signum(dy))wheelRest=0;
        lastWheel=now;
        wheelRest+=Math.clamp(dy,-1.0,1.0);
        if(Math.abs(wheelRest)>=0.9999){
            int direction=wheelRest>0?-1:1;
            wheelRest-=Math.signum(wheelRest);
            requestPage(targetPage()+direction);
        }
        quietTooltips();
        return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        return drawerWheel(x,y,dx,dy)||super.mouseScrolled(x,y,dx,dy);
    }
    boolean drawerKey(int key,int scan,int mods){
        if(menu.showingSides()) {
            if(key==GLFW.GLFW_KEY_ESCAPE){sendAction(ProjectTableMenu.BACK_TO_DRAWER);return true;}
            return false;
        }
        if(filterPanel.open()&&key==GLFW.GLFW_KEY_ESCAPE&&!(finding&&findText.isFocused())){filterPanel.close();return true;}
        if(key==GLFW.GLFW_KEY_F && (mods&(GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_SUPER))!=0
                && (mods&(GLFW.GLFW_MOD_SHIFT|GLFW.GLFW_MOD_ALT))==0
                && (finding&&findText.isFocused()||pointerOverDrawer()) && menu.getCarried().isEmpty()){
            openFind();return true;
        }
        if(!finding)return false;
        if(!findText.isFocused())return false;
        if(key==GLFW.GLFW_KEY_ESCAPE){findText.setFocused(false);setFocused(null);return true;} // the search stays (#390)
        if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER){
            if(searching()&&viewPages()>1)requestPage(Math.floorMod(filteredPage+((mods&GLFW.GLFW_MOD_SHIFT)!=0?-1:1),viewPages()));
            return true;
        }
        // EditBox consumes cursor, selection, deletion and paste keys. Printable presses get their own char event.
        return findText.keyPressed(key,scan,mods) || key>=GLFW.GLFW_KEY_SPACE&&key<=GLFW.GLFW_KEY_WORLD_2
                || key>=GLFW.GLFW_KEY_KP_0&&key<=GLFW.GLFW_KEY_KP_EQUAL;
    }
    boolean drawerChar(char ch,int mods){return finding&&findText.isFocused()&&findText.charTyped(ch,mods);}
    @Override public boolean keyPressed(int key,int scan,int mods){
        return drawerKey(key,scan,mods)||super.keyPressed(key,scan,mods);
    }
    @Override public boolean charTyped(char ch,int mods){return drawerChar(ch,mods)||super.charTyped(ch,mods);}
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button==0&&menu.showingSides()&&neighbours.click(x,y)){syncPorts();return true;}
        if(button==GLFW.GLFW_MOUSE_BUTTON_RIGHT&&finding&&findText.visible&&findText.isMouseOver(x,y)){
            findText.setValue(""); // the responder forgets the search and shows the whole drawer again
            focusFind();return true; // never reaches a slot or the carried stack
        }
        boolean top=x>=leftPos+4&&x<leftPos+171&&y>=topPos+2&&y<topPos+15;
        boolean was=finding;
        if(was&&!top&&getFocused()==findText){findText.setFocused(false);setFocused(null);}
        if(button==0&&storeClick())return true;
        boolean eaten=super.mouseClicked(x,y,button);
        // ContainerEventHandler focuses the button after its onPress callback returns.
        if(finding&&!was)focusFind();
        return eaten;
    }

    private void sendAction(int id) {
        stationButton(id);
    }

    private long storeClickAt;
    private int storeClickSlot=-1;
    private boolean swallowRelease;
    /**
     * Ctrl+Shift-click a player stack on a belt workbench to store it in supplies (#132), and Ctrl+Shift+double-click to
     * store every matching stack (#482). Ctrl is the default storage key, which players rebind in Controls (BeltStoreKey).
     * Handled here rather than through vanilla's quick move: its double-click sweep
     * matches what it saw in the slot at the second click, which the first click has usually emptied by then, and it
     * only runs with a carried stack, which the store refused. Either way the carried stack stays on the cursor.
     */
    private boolean storeClick(){
        if(!BeltStoreKey.held())return false;
        var slot=hoveredSlot;
        if(slot==null||!menu.beltPlayerSlot(slot.index))return false;
        long now=net.minecraft.Util.getMillis();
        boolean twice=storeClickSlot==slot.index&&now-storeClickAt<250L; // vanilla's double-click window
        if(!twice&&!slot.hasItem())return false;
        sendAction((twice?ProjectTableMenu.STORE_MATCHING:ProjectTableMenu.STORE_PLAYER_SLOT)+slot.index);
        storeClickAt=twice?0L:now;storeClickSlot=twice?-1:slot.index;
        swallowRelease=true;return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button){
        // The press was a store click: vanilla's release would quick-move or place the carried stack.
        if(button==0&&swallowRelease){swallowRelease=false;return true;}
        return super.mouseReleased(x,y,button);
    }

    static boolean isDrawer(Slot slot) {
        return ProjectTableMenu.isDrawerSlot(slot);
    }

    Slot drawerAt(double x, double y) {
        if(menu.showingSides())return null;
        for (int n = 0; n < menu.drawerSlots(); n++) {
            Slot s = menu.getSlot(ProjectTableMenu.drawerMenuSlot(n));
            if (s.isActive()&&isHovering(s.x, s.y, 16, 16, x, y)) return s;
        }
        return null;
    }

    /** The sort order is shared by the Project Table and the Work Belt: 0 ID, 1 name, 2 quantity. */
    static int sortMode(){return sortMode;}
    static void cycleSortMode(){sortMode=(sortMode+1)%SORT_ACTIONS.length;}
    static Component sortModeTooltip(){
        String key=switch(sortMode){case 1->"sort_name";case 2->"sort_count";default->"sort_id";};
        return Component.translatable(KEY+"sort_mode_tip",Component.translatable(KEY+key));
    }

    void sortDrawer() {
        if (!menu.showingSides()&&menu.getCarried().isEmpty()) sendAction(SORT_ACTIONS[sortMode]);
    }
    private void updateSortTooltip(){
        sort.setTooltip(Tooltip.create(sortModeTooltip()));
    }

    private void syncPorts(){
        boolean side=menu.showingSides();
        if(showingSides!=side){
            showingSides=side;
            if(side&&finding)hideFind();
            else if(!side&&!DrawerFindMemory.recall(currentFindKey()).isEmpty())restoreFind();
            if(side)filterPanel.close();
        }
        capabilities.sync();
        resetSides.visible=side;
        resetSides.active=menu.getCarried().isEmpty();
        sideEditor.sync(side,menu.getCarried().isEmpty());
        neighbours.sync(side,menu.getCarried().isEmpty());
        pin.visible=!side;
        var stock=menu.bufferedOutput();var cursor=menu.getCarried();
        take.visible=!side&&!stock.isEmpty();
        take.active=take.visible&&(cursor.isEmpty()||ItemStack.isSameItemSameComponents(cursor,stock)&&cursor.getCount()<stock.getMaxStackSize());
        if(!ItemStack.matches(shownBuffer,stock)){
            shownBuffer=stock.copy();
            take.setMessage(StationUi.text("take","Take"));
            take.setTooltip(Tooltip.create(Component.translatable(KEY+"take_tip",stock.getCount(),stock.getHoverName())));
        }
    }

    private void syncButton() {
        displayedPin = menu.isPinned();
        pin.active = displayedPin || menu.getSlot(0).hasItem();
        pin.setMessage(displayedPin ? label("unpin", "Unpin") : label("pin", "Pin grid"));
        pin.setTooltip(Tooltip.create(!pin.active ? label("pin_empty", "Lay out a complete recipe first.") : displayedPin
                ? label("unpin_tip", "Forget this pattern. Items on the table stay in place.")
                : label("pin_tip", "Remember the items in this grid as a reusable pattern.")));
    }

    @Override protected void slotClicked(Slot slot,int index,int button,net.minecraft.world.inventory.ClickType type){
        // Alt-click (#243): the clicked ingredient goes into the crafting grid; Alt+right moves one. Alt is the default (#535).
        if(slot!=null&&BeltStoreKey.gridHeld()&&menu.getCarried().isEmpty()&&menu.gridSource(index)){
            if(type==net.minecraft.world.inventory.ClickType.PICKUP&&(button==0||button==1))
                sendAction((button==1?ProjectTableMenu.TO_GRID_ONE:ProjectTableMenu.TO_GRID)+index);
            if(type==net.minecraft.world.inventory.ClickType.PICKUP||type==net.minecraft.world.inventory.ClickType.PICKUP_ALL)return;
        }
        // Ctrl+Shift-click a grid square (#243): to the other inventory than Shift would choose. It follows the storage key (#535).
        if(type==net.minecraft.world.inventory.ClickType.QUICK_MOVE&&BeltStoreKey.held()&&index>=GRID_START&&index<GRID_START+9){
            if(menu.getCarried().isEmpty())sendAction(ProjectTableMenu.GRID_TO_OTHER+index-GRID_START);
            return;
        }
        if(type==net.minecraft.world.inventory.ClickType.QUICK_MOVE && menu.beltPlayerSlot(index) && BeltStoreKey.held()){
            if(menu.getCarried().isEmpty())sendAction(ProjectTableMenu.STORE_PLAYER_SLOT+index);
            return;
        }
        super.slotClicked(slot,index,button,type);
    }
    private static Component gridHint(){
        var key=BeltStoreKey.label(BeltStoreKey.GRID);
        return BeltStoreKey.usable(BeltStoreKey.GRID)
            ?Component.translatableWithFallback(dev.zythis.coppermine.BeltStoreKeys.TO_GRID_KEY,dev.zythis.coppermine.BeltStoreKeys.TO_GRID,key,key)
            :Component.translatableWithFallback(dev.zythis.coppermine.BeltStoreKeys.GRID_UNUSABLE_KEY,dev.zythis.coppermine.BeltStoreKeys.GRID_UNUSABLE);
    }
    @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack){
        var vanilla=super.getTooltipFromContainerItem(stack);
        // Compact by default so a full grid stays readable (#242); holding Shift shows the details.
        boolean details=hasShiftDown();
        if(hoveredSlot==null)return vanilla;
        boolean belt=menu.playerInventory().showingBelt();
        if(hoveredSlot.index>=GRID_START&&hoveredSlot.index<GRID_START+9){
            var hints=new ArrayList<>(vanilla);
            if(details){
                hints.add(hint(belt?"grid_shift_belt":"grid_shift",belt?"Shift-click: onto your belt":"Shift-click: to your inventory"));
                hints.add(!BeltStoreKey.usable()?Component.translatableWithFallback(dev.zythis.coppermine.BeltStoreKeys.UNUSABLE_KEY,dev.zythis.coppermine.BeltStoreKeys.UNUSABLE)
                    :Component.translatableWithFallback(belt?dev.zythis.coppermine.BeltStoreKeys.GRID_OTHER_BELT_KEY:dev.zythis.coppermine.BeltStoreKeys.GRID_OTHER_KEY,
                        belt?dev.zythis.coppermine.BeltStoreKeys.GRID_OTHER_BELT:dev.zythis.coppermine.BeltStoreKeys.GRID_OTHER,BeltStoreKey.label()));
            }else hints.add(hint("more","Hold Shift for shortcuts").withStyle(ChatFormatting.DARK_GRAY));
            return hints;
        }
        if(!ProjectTableMenu.isDrawerSlot(hoveredSlot)){
            if(!menu.gridSource(hoveredSlot.index))return vanilla;
            var hints=new ArrayList<>(vanilla);
            if(details){
                if(menu.beltPlayerSlot(hoveredSlot.index)){
                    hints.add(hint("hotbar","Shift-click: hotbar ↔ inventory"));
                    if(BeltStoreKey.usable()){
                        var key=BeltStoreKey.label(); // the key bound in Controls (#482)
                        hints.add(Component.translatableWithFallback(dev.zythis.coppermine.BeltStoreKeys.STORE_KEY,
                            dev.zythis.coppermine.BeltStoreKeys.STORE,key));
                        hints.add(Component.translatableWithFallback(dev.zythis.coppermine.BeltStoreKeys.STORE_ALL_KEY,
                            dev.zythis.coppermine.BeltStoreKeys.STORE_ALL,key));
                    }else hints.add(Component.translatableWithFallback(dev.zythis.coppermine.BeltStoreKeys.UNUSABLE_KEY,
                        dev.zythis.coppermine.BeltStoreKeys.UNUSABLE));
                }
                hints.add(gridHint());
            }else hints.add(hint("more","Hold Shift for shortcuts").withStyle(ChatFormatting.DARK_GRAY));
            return hints;
        }
        var lines=new ArrayList<>(vanilla);
        var fmt=java.text.NumberFormat.getIntegerInstance(java.util.Locale.ROOT);
        int stored=ProjectTableMenu.storedCount(hoveredSlot),cap=menu.capacityFor(stack);
        lines.add(Component.literal(details?fmt.format(stored)+" stored · "+fmt.format(cap)+" per slot ("+fmt.format(menu.stacksPerSlot())+" stacks)"
                :fmt.format(stored)+" stored").withStyle(ChatFormatting.AQUA));
        if(stored>cap)lines.add(Component.literal("Over capacity: take items out, or feed Storage Matrices, before more fit.").withStyle(ChatFormatting.GOLD));
        if(details)lines.add(gridHint());
        return lines;
    }
    private static net.minecraft.network.chat.MutableComponent hint(String key,String fallback){
        return Component.translatableWithFallback(KEY+"hint."+key,fallback);
    }
    @Override protected void renderSlotContents(GuiGraphics g,ItemStack stack,Slot slot,String vanillaCount){
        if(!ProjectTableMenu.isDrawerSlot(slot)||stack.isEmpty()){super.renderSlotContents(g,stack,slot,vanillaCount);return;}
        int n=ProjectTableMenu.storedCount(slot);
        String text=n<100_000?Integer.toString(n):n<10_000_000?(n/1000)+"k":n<1_000_000_000?(n/1_000_000)+"M":(n/1_000_000_000)+"G";
        if(n<=99){super.renderSlotContents(g,stack,slot,n>1?text:"");return;}
        // Preserve the native durability bar, foil and cooldown. Fit every digit inside this cell.
        super.renderSlotContents(g,stack,slot,"");
        float scale=Math.min(1f,16f/font.width(text));
        var pose=g.pose();pose.pushPose();pose.translate(slot.x+16,slot.y+16,220);pose.scale(scale,scale,1);
        g.drawString(font,text,-font.width(text),-8,0xffffffff,true);pose.popPose();
    }
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        if (displayedPin != menu.isPinned() || pin.active != (menu.isPinned() || menu.getSlot(0).hasItem())) syncButton();
        syncPorts();
        boolean covered=filterPanel.open();
        sort.visible=!showingSides&&!covered;sort.active = menu.getCarried().isEmpty();
        prev.visible=next.visible=!showingSides&&!covered&&viewPages()>1;
        prev.active=sort.active && targetPage()>0;
        next.active=sort.active && targetPage()+1<viewPages();
        findControls();
        request.visible=!showingSides&&!covered&&menu.requestable();
        request.active=menu.getCarried().isEmpty();
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if(menu.showingSides()){
            var tip=neighbours.tooltip(mouseX,mouseY);
            if(tip!=null)g.renderComponentTooltip(font,tip,mouseX,mouseY);
            return;
        }

        if(!finding&&!menu.showingSides()&&isHovering(140,3,37,11,mouseX,mouseY))
            g.renderComponentTooltip(font,progressTooltip(),mouseX,mouseY);
        if(menu.missingMastery()!=0 && hoveredSlot==menu.getSlot(0)){
            var reasons=new java.util.ArrayList<Component>();
            for(var m:IntegrationPlan.Mastery.values())if(m.in(menu.missingMastery()))reasons.add(m.description());
            var transferProblem=IntegrationPlan.transferProblem(menu.missingMastery());
            if(transferProblem!=null)reasons.add(transferProblem);
            g.renderComponentTooltip(font,reasons,mouseX,mouseY);
        }
        if (!menu.isPinned() || hoveredSlot == null || hoveredSlot.hasItem() || !menu.getCarried().isEmpty()) return;
        int i = hoveredSlot.index - GRID_START;
        if (i < 0 || i >= 9) return;
        ItemStack ghost = menu.pattern(i);
        if (!ghost.isEmpty()) {
            int count = menu.matchingDrawerCount(ghost);
            g.renderComponentTooltip(font, List.of(
                    Component.translatableWithFallback(KEY + "ghost", "Pattern guide · %s", ghost.getHoverName()),
                    Component.translatableWithFallback(KEY + "drawer_count", "Matching items in drawer: %s", count)
                            .withStyle(count == 0 ? ChatFormatting.GOLD : ChatFormatting.AQUA),
                    Component.translatableWithFallback(KEY + "ghost_tip",
                            "An outline marks a remembered ingredient. The slot is empty.").withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        stationFrame(g, menu.showingSides() ? StationArt.PORTS : StationArt.TABLE);
        capabilities.render(g,font);
        renderTransferDock(g);
        StationUi.panel(g,leftPos+7,topPos+14,170,57);
        if(!menu.showingSides()){
            g.fill(leftPos+75,topPos+14,leftPos+131,topPos+71,StationUi.PAPER);
            g.fill(leftPos+134,topPos+30,leftPos+164,topPos+54,0xff927952);
            StationUi.progress(g,leftPos+80,topPos+35,39,3,1,0xff9a9b85);
            g.fill(leftPos+119,topPos+33,leftPos+122,topPos+40,0xff9a9b85);
        }
        if (!menu.showingSides()) StationUi.panel(g,leftPos+4,topPos+73,176,16);
        if (!menu.showingSides()) g.fill(leftPos+5,topPos+88,leftPos+179,topPos+145,0x90c6bea6);
        g.fill(leftPos+5,topPos+211,leftPos+179,topPos+212,0xffb5ac95);
        for (var slot : menu.slots) {
            if (!slot.isActive() || isStationInventorySlot(slot) || slot == menu.transferDock().slot()) continue;
            if (slot.x >= 0 && slot.y >= 0) StationUi.slot(g, leftPos + slot.x, topPos + slot.y);
        }
        if(!menu.showingSides())filterPanel.render(g,font);
        if(menu.showingSides()){
            sideEditor.renderStrips(g,leftPos+7,topPos+74);
            neighbours.render(g,font,mouseX,mouseY);
        }
        if(finding)g.fill(leftPos+5,topPos+2,leftPos+179,topPos+14,0xffd5c6a6);
        if (!menu.isPinned() || menu.showingSides()) return;
        for (int i = 0; i < 9; i++) {
            Slot slot = menu.getSlot(GRID_START + i);
            if (slot.hasItem()) continue;
            ItemStack guide = menu.pattern(i);
            if (guide.isEmpty()) continue;
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            g.fill(x, y, x + 16, y + 16, 0xff92aba0);
            g.renderFakeItem(guide, x, y);
            // Same depth handling as vanilla's recipe-book ghosts. The opposed corners
            // remain visible without color perception and no stack count is simulated.
            var ink = RenderType.guiGhostRecipeOverlay();
            g.fill(ink, x, y, x + 16, y + 16, 0xa18ba698);
            g.fill(ink, x, y, x + 5, y + 1, 0xff1c504a);
            g.fill(ink, x, y + 1, x + 1, y + 5, 0xff1c504a);
            g.fill(ink, x + 11, y + 15, x + 16, y + 16, 0xff1c504a);
            g.fill(ink, x + 15, y + 11, x + 16, y + 15, 0xff1c504a);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        if(!finding){
            StationUi.line(g,font,menu.showingSides()?StationUi.text("routing","Item sides"):title,8,5,menu.showingSides()?128:130,INK);
            if(!menu.showingSides())g.drawString(font,"Lv "+menu.stationLevel(),143,5,INK,false);
        }else {
            if(searching()){
                Component counter=matches.isEmpty()?label("find_none","No hits")
                        :Component.translatable(KEY+"find_hits",matches.size());
                g.drawCenteredString(font,counter,142,4,INK);
            }
        }
        if(menu.showingSides())sideEditor.renderLabels(g,font,7,74,INK);
        else if(!filterPanel.open()){
            if(!menu.requestable())g.drawString(font,StationUi.text("supplies","Supplies"),8,77,CREAM,false);
            if(viewPages()>1)StationUi.pageLabel(g,font,targetPage(),viewPages(),80,77,28,CREAM);
        }
        if(menu.showingSides())return;
        g.drawCenteredString(font, menu.missingMastery()!=0?label("locked","Locked"):label("output","Result"), 149, 19, CREAM);
        Component mode = menu.isPinned() ? label("pinned", "Pinned") : label("loose", "Loose");
        g.drawString(font, mode, 89, 18, INK, false);
        // A pinned plan has a filled diamond. A loose grid has an open diamond.
        int c = menu.isPinned() ? 0xff275c51 : 0xff775d46;
        g.fill(79, 19, 82, 20, c);
        g.fill(78, 20, 79, 23, c);
        g.fill(82, 20, 83, 23, c);
        g.fill(79, 23, 82, 24, c);
        if (menu.isPinned()) g.fill(79, 20, 82, 23, c);
    }

    private static final class PageButton extends Button {
        private final boolean right;
        PageButton(int x,int y,boolean right,Component name,OnPress press) {
            super(x,y,14,14,name,press,DEFAULT_NARRATION);
            this.right=right;
            setTooltip(Tooltip.create(name));
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partialTick){
            int x=getX(),y=getY();
            boolean focus=active&&isHoveredOrFocused();
            g.fill(x,y,x+14,y+14,focus?0xffffedbc:0xff2d4239);
            g.fill(x+1,y+1,x+13,y+13,active?0xff456b60:0xff43594e);
            g.fill(x+1,y+1,x+13,y+2,active?0xff87a38b:0xff5b7061);
            int arrow=active?0xffffedd1:0xff9ca897;
            for(int i=0;i<4;i++){
                int ax=x+(right?5+i:8-i);
                g.fill(ax,y+3+i,ax+2,y+5+i,arrow);
                g.fill(ax,y+9-i,ax+2,y+11-i,arrow);
            }
        }
    }

    private static final class TableButton extends StationUi.StationButton {
        TableButton(int x, int y, int w, int h, Component text, OnPress press) {
            super(x, y, w, h, text, press);
        }
    }
}
