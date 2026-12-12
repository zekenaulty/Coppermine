package dev.mycraft.copperline.client;

import dev.mycraft.copperline.ProjectTableMenu;
import dev.mycraft.copperline.ProjectTableEntity.PortMode;
import dev.mycraft.copperline.IntegrationPlan;
import dev.mycraft.copperline.StationModule;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import dev.mycraft.copperline.DrawerFindQuery;
import net.minecraft.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class ProjectTableScreen extends AbstractContainerScreen<ProjectTableMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(
            "mycraft", "textures/gui/container/project_table.png");
    private static final String KEY = "gui.mycraft.project_table.";
    private static final int INK = 0xff34291f;
    private static final int CREAM = 0xffffedd1;
    private static final int GRID_START = 1; // menu slot 0 is the result
    private Button pin;
    private Button sort, prev, next;
    private boolean displayedPin;
    private Button findButton, priorMatch, nextMatch, closeFind;
    private Button sides, resetSides, take;
    private MachineItemSidePanel<PortMode> sideEditor;
    private boolean showingSides;
    private ItemStack shownBuffer=ItemStack.EMPTY;
    private EditBox findText;
    private final List<Integer> matches = new ArrayList<>();
    private boolean finding;
    private int selectedMatch = -1, findTicks;
    private double wheelRest;
    private long lastWheel, lastPageRequest;
    private int requestedPage = -1;

    public ProjectTableScreen(ProjectTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 240;
    }

    private TableButton plantNavigation;
    private static Component label(String key, String fallback) {
        return Component.translatableWithFallback(KEY + key, fallback);
    }
    private static MachineItemSidePanel.Role<PortMode> role(PortMode id,String key,int color){
        return new MachineItemSidePanel.Role<>(id,Component.translatable(KEY+"port."+key),Component.translatable(KEY+"flow."+key),
                Component.translatable(KEY+"help."+key),color);
    }

    @Override
    protected void init() {
        super.init();
        plantNavigation=addRenderableWidget(new TableButton(leftPos-40,topPos+4,38,16,Component.literal("Plant"),b->sendAction(8)));
        plantNavigation.visible=menu.hasPlant();
        smeltNavigation=addRenderableWidget(new TableButton(leftPos-40,topPos+22,38,16,Component.literal("Smelt"),b->sendAction(ProjectTableMenu.OPEN_SMELT)));
        toolsNavigation=addRenderableWidget(new TableButton(leftPos-40,topPos+40,38,16,Component.literal("Tools"),b->sendAction(ProjectTableMenu.OPEN_TOOLMAKING)));
        gridNavigation=addRenderableWidget(new TableButton(leftPos-40,topPos+58,38,16,Component.literal("Grid"),b->sendAction(ProjectTableMenu.OPEN_GRID)));
        navigation();
        pin = addRenderableWidget(new TableButton(leftPos + 77, topPos + 47, 52, 19,
                Component.empty(), button -> sendAction(0)));
        sort = addRenderableWidget(new TableButton(leftPos + 126, topPos + 74, 40, 14,
                label("sort", "Sort"), button -> sortDrawer()));
        sort.setTooltip(Tooltip.create(label("sort_all_tip",
                "Combine and sort stacks across all drawer pages. Items on the grid stay in place.")));
        prev = addRenderableWidget(new PageButton(leftPos + 44, topPos + 74, false,
                label("previous_page","Previous drawer page"), b -> sendAction(2)));
        next = addRenderableWidget(new PageButton(leftPos + 109, topPos + 74, true,
                label("next_page","Next drawer page"), b -> sendAction(3)));
        prev.setTooltip(Tooltip.create(label("previous_wheel","Previous page. You can also scroll up over the drawer.")));
        next.setTooltip(Tooltip.create(label("next_wheel","Next page. You can also scroll down over the drawer.")));
        sides=addRenderableWidget(new TableButton(leftPos+94,topPos+2,37,12,label("sides","Sides"),
                b->sendAction(menu.showingSides()?ProjectTableMenu.BACK_TO_DRAWER:ProjectTableMenu.SIDES)));
        resetSides=addRenderableWidget(new TableButton(leftPos+134,topPos+2,34,12,label("reset","Reset"),
                b->sendAction(ProjectTableMenu.RESET_SIDES)));
        resetSides.setTooltip(Tooltip.create(label("reset_tip","Restore Storage on all six faces. Contents and pattern stay in place.")));
        take=addRenderableWidget(new TableButton(leftPos+131,topPos+53,39,14,Component.empty(),b->sendAction(ProjectTableMenu.TAKE_BUFFER)));
        sideEditor=new MachineItemSidePanel<>(leftPos+7,topPos+74,this::addRenderableWidget,menu::front,menu::mode,
                (f,m)->sendAction(ProjectTableMenu.sideButton(f,m)),List.of(
                        role(PortMode.STORAGE,"storage",0xffab793d),role(PortMode.INPUT,"input",0xff387459),
                        role(PortMode.CRAFTED_OUTPUT,"output",0xff426f9a),role(PortMode.DISABLED,"off",0xff655b53)));
        findButton=addRenderableWidget(new TableButton(leftPos+134,topPos+2,34,12,label("find","Find"),b->openFind()));
        findButton.setTooltip(Tooltip.create(label("find_tip","Find items on every drawer page. Ctrl+F over the drawer also opens Find.")));
        findText=addRenderableWidget(new EditBox(font,leftPos+7,topPos+2,72,12,label("find_field","Find drawer items")));
        findText.setHint(label("find_hint","Find item…"));
        findText.setMaxLength(64);
        findText.setTooltip(Tooltip.create(label("find_help","Find a name, item ID, @mod or #tag. Try #c:ingots iron. Enter goes forward, Shift+Enter goes back.")));
        findText.setResponder(s->updateMatches(true));
        priorMatch=addRenderableWidget(new TableButton(leftPos+130,topPos+2,12,12,Component.literal("<"),b->stepMatch(-1)));
        nextMatch=addRenderableWidget(new TableButton(leftPos+143,topPos+2,12,12,Component.literal(">"),b->stepMatch(1)));
        closeFind=addRenderableWidget(new TableButton(leftPos+156,topPos+2,13,12,Component.literal("×"),b->closeFind()));
        priorMatch.setTooltip(Tooltip.create(label("find_previous","Previous matching slot (Shift+Enter)")));
        nextMatch.setTooltip(Tooltip.create(label("find_next","Next matching slot (Enter)")));
        closeFind.setTooltip(Tooltip.create(label("find_close","Close Find (Esc)")));
        for(var w:List.of(findButton,findText,priorMatch,nextMatch,closeFind))w.setTooltipDelay(java.time.Duration.ofMillis(550));
        closeFind();
        showingSides=!menu.showingSides();shownBuffer=ItemStack.EMPTY;syncPorts();
        syncButton();
    }

    private void findControls() {
        findButton.visible=!finding&&!menu.showingSides();
        findButton.active=menu.getCarried().isEmpty();
        findText.visible=priorMatch.visible=nextMatch.visible=closeFind.visible=finding;
        priorMatch.active=nextMatch.active=menu.getCarried().isEmpty()&&!matches.isEmpty();
    }
    private void openFind() {
        if(menu.showingSides()||!menu.getCarried().isEmpty()) return;
        finding=true;findControls();setFocused(findText);
        findText.moveCursorToEnd(false);findText.setHighlightPos(0);
    }
    private void closeFind() {
        finding=false;matches.clear();selectedMatch=-1;
        findText.setValue("");findText.setFocused(false);setFocused(null);findControls();
    }
    public boolean isFinding(){return finding;}
    public int drawerMatchCount(){return matches.size();}
    public int selectedDrawerMatch(){return selectedMatch>=0&&selectedMatch<matches.size()?matches.get(selectedMatch):-1;}
    private void updateMatches(boolean jump) {
        if(!finding)return;
        String query=findText.getValue().strip();
        int old=selectedMatch>=0&&selectedMatch<matches.size()?matches.get(selectedMatch):-1;
        matches.clear();selectedMatch=-1;
        if(query.isEmpty())return;
        var matcher=new DrawerFindQuery(query);
        for(int i=0;i<menu.drawerSlots();i++){
            ItemStack item=menu.getSlot(ProjectTableMenu.drawerMenuSlot(i)).getItem();
            if(matcher.matches(item))matches.add(i);
        }
        if(matches.isEmpty())return;
        selectedMatch=!jump&&matches.contains(old)?matches.indexOf(old):0;
        if(jump)requestPage(matches.get(selectedMatch)/27);
    }
    private void stepMatch(int direction) {
        if(matches.isEmpty() || !menu.getCarried().isEmpty())return;
        selectedMatch=Math.floorMod(selectedMatch+direction,matches.size());
        requestPage(matches.get(selectedMatch)/27);
    }
    private int targetPage() {
        if(requestedPage==menu.page()||Util.getMillis()-lastPageRequest>600)requestedPage=-1;
        return requestedPage<0?menu.page():requestedPage;
    }
    private void requestPage(int page){
        if(!menu.getCarried().isEmpty()||page<0||page>=menu.pages()||page==targetPage())return;
        requestedPage=page;lastPageRequest=Util.getMillis();
        sendAction(ProjectTableMenu.SELECT_DRAWER_PAGE+page);
    }
    private Button smeltNavigation,toolsNavigation,gridNavigation;
    /** Side tabs for what this station can do: the refinery's plant and smelting tray, and fitted modules. */
    private void navigation(){
        plantNavigation.visible=menu.hasPlant();smeltNavigation.visible=menu.hasPlant();
        toolsNavigation.visible=menu.hasModule(StationModule.TOOLMAKING);
        toolsNavigation.setY(topPos+(menu.hasPlant()?40:4));
        gridNavigation.visible=menu.hasPlant()&&menu.hasModule(StationModule.MECHANICAL_CRAFTING);
        gridNavigation.setY(topPos+(toolsNavigation.visible?58:40));
    }
    @Override protected void containerTick(){
        navigation();
        super.containerTick();
        if(finding&&++findTicks%5==0)updateMatches(false); // refresh moving hopper/teammate stock without stealing the current page
    }
    private boolean overDrawer(double x,double y){
        return !menu.showingSides() && x>=leftPos+6 && x<leftPos+170 && y>=topPos+74 && y<topPos+143;
    }
    private boolean pointerOverDrawer(){
        if(minecraft==null)return false;
        var window=minecraft.getWindow();
        return overDrawer(minecraft.mouseHandler.xpos()*width/window.getScreenWidth(),
                          minecraft.mouseHandler.ypos()*height/window.getScreenHeight());
    }
    boolean drawerWheel(double x,double y,double dx,double dy) {
        if(!overDrawer(x,y)||menu.pages()<2||!menu.getCarried().isEmpty()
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
        if(key==GLFW.GLFW_KEY_F && (mods&(GLFW.GLFW_MOD_CONTROL|GLFW.GLFW_MOD_SUPER))!=0
                && (mods&(GLFW.GLFW_MOD_SHIFT|GLFW.GLFW_MOD_ALT))==0
                && (finding&&findText.isFocused()||pointerOverDrawer()) && menu.getCarried().isEmpty()){
            openFind();return true;
        }
        if(!finding)return false;
        if(key==GLFW.GLFW_KEY_ESCAPE){closeFind();return true;}
        if(!findText.isFocused())return false;
        if(key==GLFW.GLFW_KEY_ENTER||key==GLFW.GLFW_KEY_KP_ENTER){stepMatch((mods&GLFW.GLFW_MOD_SHIFT)!=0?-1:1);return true;}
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
        boolean top=x>=leftPos+4&&x<leftPos+171&&y>=topPos+2&&y<topPos+15;
        boolean was=finding;
        if(was&&!top&&getFocused()==findText){findText.setFocused(false);setFocused(null);}
        boolean eaten=super.mouseClicked(x,y,button);
        if(finding&&button==0&&top&&(!was||priorMatch.isMouseOver(x,y)||nextMatch.isMouseOver(x,y)))setFocused(findText);
        return eaten;
    }

    private void sendAction(int id) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    static boolean isDrawer(Slot slot) {
        return ProjectTableMenu.isDrawerSlot(slot);
    }

    Slot drawerAt(double x, double y) {
        if(menu.showingSides())return null;
        for (int n = 0; n < 27; n++) {
            Slot s = menu.getSlot(ProjectTableMenu.drawerMenuSlot(menu.page()*27+n));
            if (isHovering(s.x, s.y, 16, 16, x, y)) return s;
        }
        return null;
    }

    void sortDrawer() {
        if (!menu.showingSides()&&menu.getCarried().isEmpty()) sendAction(1);
    }

    private void syncPorts(){
        boolean side=menu.showingSides();
        if(showingSides!=side){
            showingSides=side;
            if(side&&finding)closeFind();
            sides.setMessage(side?label("back","Drawer"):label("sides","Sides"));
            sides.setTooltip(Tooltip.create(side?label("back_tip","Return to the supply drawer (Esc)."):
                    label("sides_tip","Choose which faces accept supplies or release a pinned recipe’s result.")));
        }
        sides.visible=!finding;sides.active=side||menu.getCarried().isEmpty();
        resetSides.visible=side;
        sideEditor.sync(side);
        var stock=menu.bufferedOutput();var cursor=menu.getCarried();
        take.visible=!stock.isEmpty();
        take.active=take.visible&&(cursor.isEmpty()||ItemStack.isSameItemSameComponents(cursor,stock)&&cursor.getCount()<stock.getMaxStackSize());
        if(!ItemStack.matches(shownBuffer,stock)){
            shownBuffer=stock.copy();
            take.setMessage(Component.translatable(KEY+"take_count",stock.getCount()));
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

    @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack){
        var vanilla=super.getTooltipFromContainerItem(stack);
        if(hoveredSlot==null||!ProjectTableMenu.isDrawerSlot(hoveredSlot))return vanilla;
        var lines=new ArrayList<>(vanilla);
        var fmt=java.text.NumberFormat.getIntegerInstance(java.util.Locale.ROOT);
        int stored=ProjectTableMenu.storedCount(hoveredSlot),cap=menu.capacityFor(stack);
        lines.add(Component.literal(fmt.format(stored)+" stored · "+fmt.format(cap)+" per slot ("+fmt.format(menu.stacksPerSlot())+" stacks)").withStyle(ChatFormatting.AQUA));
        if(stored>cap)lines.add(Component.literal("Over capacity: take items out, or feed Storage Matrices, before more fit.").withStyle(ChatFormatting.GOLD));
        return lines;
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
        sort.visible=!showingSides;sort.active = menu.getCarried().isEmpty();
        prev.visible=next.visible=!showingSides&&menu.pages()>1;
        prev.active=sort.active && menu.page()>0;
        next.active=sort.active && menu.page()+1<menu.pages();
        findControls();
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if(finding&&!findText.getValue().isBlank()&&mouseX>=leftPos+80&&mouseX<leftPos+129&&mouseY>=topPos+2&&mouseY<topPos+14){
            int ord=selectedDrawerMatch();
            Component summary=ord<0?label("find_no_slots","No matching drawer slots.")
                    :Component.translatableWithFallback(KEY+"find_location","Match %s of %s slots, on drawer page %s.",selectedMatch+1,matches.size(),ord/27+1);
            if(ord>=0)summary=Component.literal(summary.getString()+" "+java.text.NumberFormat.getIntegerInstance(java.util.Locale.ROOT).format(menu.drawerTotal(ord))+" stored.");
            g.renderTooltip(font,summary,mouseX,mouseY);
        }
        if(menu.missingMastery()!=0 && hoveredSlot==menu.getSlot(0)){
            var reasons=new java.util.ArrayList<Component>();
            for(var m:IntegrationPlan.Mastery.values())if(m.in(menu.missingMastery()))reasons.add(m.description());
            if((menu.missingMastery()&IntegrationPlan.STORED_CONTENTS)!=0)reasons.add(Component.translatable("integration.mycraft.empty_parts"));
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
        g.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        if(menu.showingSides()){
            g.fill(leftPos+4,topPos+72,leftPos+172,topPos+146,0xff4d4136);
            g.fill(leftPos+5,topPos+73,leftPos+171,topPos+145,0xffd9c9ad);
            sideEditor.renderStrips(g,leftPos+7,topPos+74);
        }
        if(finding)g.fill(leftPos+5,topPos+2,leftPos+171,topPos+14,0xffd5c6a6);
        if (!menu.isPinned()) return;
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
        if(!finding)g.drawString(font, font.plainSubstrByWidth(title.getString(),83), 8, 5, INK, false);
        else {
            Component counter=matches.isEmpty()
                    ? findText.getValue().isBlank()?Component.empty():label("find_none","No hits")
                    : Component.translatableWithFallback(KEY+"find_count","%s/%s",selectedMatch+1,matches.size());
            g.drawString(font,counter,104-font.width(counter)/2,4,INK,false);
            g.pose().pushPose();g.pose().translate(0,0,260);
            int selected=selectedDrawerMatch();
            for(int i:matches) if(i/27==menu.page()){
                Slot s=menu.getSlot(ProjectTableMenu.drawerMenuSlot(i));
                int x=s.x,y=s.y, len=i==selected?6:4;
                int color=i==selected?0xffffca69:0xffa5ebd1;
                g.fill(x,y,x+len,y+2,color);g.fill(x,y,x+2,y+len,color);
                if(i==selected){g.fill(x+16-len,y,x+16,y+2,color);g.fill(x+14,y,x+16,y+len,color);}
                g.fill(x,y+14,x+len,y+16,color);g.fill(x,y+16-len,x+2,y+16,color);
            }
            g.pose().popPose();
        }
        if(menu.showingSides())sideEditor.renderLabels(g,font,7,74,INK);
        else if(menu.pages()>1){
            g.drawString(font,label("drawer_short","Drawer"),7,77,CREAM,false);
            g.drawCenteredString(font,Component.translatableWithFallback(KEY+"page","Page %s/%s",menu.page()+1,menu.pages()),83,77,CREAM);
        } else {
            g.drawString(font,label("drawer","Supply drawer"),8,77,CREAM,false);
            g.drawCenteredString(font,Component.translatableWithFallback(KEY+"page","Page %s/%s",1,1),100,77,CREAM);
        }
        g.drawString(font, playerInventoryTitle, 8, 147, INK, false);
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

    private static final class TableButton extends Button {
        TableButton(int x, int y, int w, int h, Component text, OnPress press) {
            super(x, y, w, h, text, press, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean focus = active && isHoveredOrFocused();
            if (!active) {
                g.fill(x, y, x + w, y + h, 0xff7f7663);
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xffa79980);
                g.drawCenteredString(Minecraft.getInstance().font, getMessage(), x + w / 2, y + (h - 8) / 2, 0xffefddbd);
                return;
            }
            g.fill(x, y, x + w, y + h, focus ? 0xffffedbc : 0xff293730);
            if (h == 14) { // The supply drawer's copper pull is its button.
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, focus ? 0xffa26f48 : 0xff805438);
                g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xffeab57c);
                g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0xff573f30);
            } else {
                g.fill(x + 1, y + 1, x + w - 1, y + h - 1, focus ? 0xff387870 : 0xff315e55);
                g.fill(x + 1, y + 1, x + w - 1, y + 2, focus ? 0xffaad1bb : 0xff79a68e);
                g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0xff23463f);
            }
            renderString(g, Minecraft.getInstance().font, 0xfffff3db);
        }
    }
}
