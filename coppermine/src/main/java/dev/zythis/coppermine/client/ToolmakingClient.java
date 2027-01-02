package dev.zythis.coppermine.client;

import dev.zythis.coppermine.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * The Toolmaking bench screen and the Omni-Tool's native layered appearance. Core metal keeps its tint;
 * grade, installed fittings and broken condition select matching icon and held parts.
 */
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ToolmakingClient {
    private ToolmakingClient(){}
    @SubscribeEvent public static void itemModels(ModelEvent.RegisterGeometryLoaders e){
        e.register(ResourceLocation.fromNamespaceAndPath("coppermine","omni_tool"),OmniToolItemModel.LOADER);
    }
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent e){e.register(ToolmakingContent.MENU.get(),Bench::new);}
    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Item e){
        // Every icon/geometry part reserves tint index 1 for core metal; fixed materials keep their own colours.
        e.register((stack,layer)->{
            if(layer!=1)return -1;
            var m=OmniMaterial.of(OmniTool.core(stack));
            return 0xff000000|(m==null?0xe07a4a:m.color());
        },ToolmakingContent.OMNI_TOOL.get());
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent e){
        e.enqueueWork(()->ItemProperties.register(ToolmakingContent.OMNI_TOOL.get(),net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("coppermine","broken"),(stack,level,entity,seed)->OmniTool.broken(stack)?1:0));
    }
    public static final class Bench extends StationInventoryScreen<ToolmakingMenu>{
        private StationNavigation capabilities;
        @Override protected StationNavigation navigation() { return capabilities; }
        private Button coreWork, placed, equipped, previousTarget, nextTarget, reselectTarget, apply;
        private int shownSequence,renderedRevision;
        private boolean shownReady,shownShift;
        // Reserve the two rows of corner shortcuts as well as the tooltip border.
        private static final int HISTORY_MARGIN=44;
        private Slot historySlot;
        private int historyPage,historyPages;

        public Bench(ToolmakingMenu m,Inventory inv,Component title){
            super(m,inv,title);imageWidth=184;imageHeight=224;inventoryLabelY=130; // a gutter for the belt tab's scrollbar (#242)
        }
        private static Component text(String key,String fallback,Object... args){
            return Component.translatableWithFallback("gui.coppermine.toolmaking."+key,fallback,args);
        }

        @Override protected void init(){
            super.init();positionStationInventory();initStationInventory();
            capabilities=StationNavigation.forStation(leftPos-StationNavigation.WIDTH-StationNavigation.GAP,topPos,
                this::addRenderableWidget,()->menu.getCarried().isEmpty(),menu.navigation(),this::send);

            placed=addRenderableWidget(StationUi.button(text("source.placed","Placed item"),
                    b->send(ToolmakingMenu.SELECT_PLACED)).bounds(leftPos+8,topPos+18,78,18)
                    .tooltip(Tooltip.create(text("source.placed_help",
                            "Work on an item placed in the bench. Take the result to apply the work."))).build());
            equipped=addRenderableWidget(StationUi.button(text("source.equipped","Equipped item"),
                    b->send(ToolmakingMenu.SELECT_EQUIPPED)).bounds(leftPos+90,topPos+18,78,18).build());
            previousTarget=addRenderableWidget(new TargetArrow(leftPos+8,topPos+38,"‹",b->selectNeighbour(-1)));
            nextTarget=addRenderableWidget(new TargetArrow(leftPos+150,topPos+38,"›",b->selectNeighbour(1)));
            reselectTarget=addRenderableWidget(StationUi.button(Component.empty(),b->select(menu.selectedTarget()))
                    .bounds(leftPos+30,topPos+38,116,18).build());
            coreWork=addRenderableWidget(StationUi.button(Component.empty(),b->{
                if(menu.quoteReady()&&renderedRevision==menu.quoteRevision()&&menu.canChooseCoreWork())
                    send(menu.investingCore()?ToolmakingMenu.CHOOSE_REPAIR:ToolmakingMenu.CHOOSE_INVEST);
            })
                    .bounds(leftPos+8,topPos+108,78,16).build());
            apply=addRenderableWidget(StationUi.button(Component.empty(),b->{
                boolean bulk=hasShiftDown();
                if(menu.canApply()&&menu.canConfirm(renderedRevision,bulk))send(menu.action(bulk));
            })
                    .bounds(leftPos+90,topPos+108,78,16).primary().build());
            syncChoice();
        }

        public List<Rect2i> capabilityAreas(){
            return withStationInventoryArea(capabilities==null?List.of():capabilities.areas());
        }

        private void send(int action){
            if(minecraft!=null&&minecraft.gameMode!=null&&menu.getCarried().isEmpty())
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action);
        }

        private void select(EquippedWorkpiece.Source source){
            if(source!=null&&menu.canSelectTarget(source))send(ToolmakingMenu.SELECT_TARGET_BASE+source.ordinal());
        }

        private EquippedWorkpiece.Source neighbour(int direction){
            var choices=menu.availableTargets();
            if(choices.isEmpty())return null;
            int current=choices.indexOf(menu.selectedTarget());
            if(current<0)return choices.get(direction<0?choices.size()-1:0);
            return choices.get(Math.floorMod(current+direction,choices.size()));
        }

        private void selectNeighbour(int direction){select(neighbour(direction));}

        private Component targetName(EquippedWorkpiece.Source source){
            if(source==null)return text("target.none","No compatible gear equipped");
            if(source==EquippedWorkpiece.Source.STATION)
                return Component.empty().append(source.label()).append(": ").append(Component.translatable("block.coppermine.advanced_refinery"));
            var stack=minecraft==null||minecraft.player==null?ItemStack.EMPTY:source.stack(minecraft.player);
            return Component.empty().append(source.label()).append(": ").append(stack.isEmpty()
                    ?text("target.empty","Empty"):stack.getHoverName());
        }

        private void syncArrow(Button button,int direction){
            var destination=neighbour(direction);
            boolean changed=menu.status()==ToolmakingMenu.TARGET_CHANGED;
            button.visible=menu.equippedMode();
            button.active=button.visible&&destination!=null&&menu.canSelectTarget(destination)
                    &&(destination!=menu.selectedTarget()||changed);
            Component action=direction<0?text("target.previous","Previous equipped slot")
                    :text("target.next","Next equipped slot");
            button.setMessage(Component.empty().append(action).append(": ").append(targetName(destination)));
            button.setTooltip(Tooltip.create(button.getMessage()));
        }

        private void syncChoice(){
            shownSequence=menu.displaySequence();shownReady=menu.quoteReady();shownShift=hasShiftDown();
            boolean wearing=menu.equippedMode(),emptyCursor=menu.getCarried().isEmpty();
            var choices=menu.availableTargets();
            StationUi.select(placed,!wearing);StationUi.select(equipped,wearing);
            placed.active=wearing&&menu.canSelectTarget(EquippedWorkpiece.Source.PLACED);
            equipped.active=!wearing&&emptyCursor&&!choices.isEmpty()&&menu.canSelectTarget(choices.getFirst());
            equipped.setTooltip(Tooltip.create(!menu.getSlot(ToolmakingMenu.TOOL).getItem().isEmpty()
                    ?text("source.remove_placed","Return the placed item to your inventory before choosing equipped gear.")
                    :choices.isEmpty()?text("target.none","No compatible gear equipped")
                    :text("source.equipped_help","Choose a worn or held item. It stays equipped while you repair or upgrade it.")));
            syncArrow(previousTarget,-1);syncArrow(nextTarget,1);
            reselectTarget.visible=wearing&&menu.status()==ToolmakingMenu.TARGET_CHANGED;
            reselectTarget.active=reselectTarget.visible&&menu.canSelectTarget(menu.selectedTarget());
            reselectTarget.setMessage(text("target.reselect","Reselect %s",menu.selectedTarget().label()));
            reselectTarget.setTooltip(Tooltip.create(Component.empty().append(targetName(menu.selectedTarget())).append("\n")
                    .append(text("target.changed_help","The selected item changed. Choose this slot again to work on its current item."))));

            coreWork.visible=shownReady&&menu.canChooseCoreWork();
            coreWork.active=coreWork.visible&&emptyCursor;
            coreWork.setMessage(Component.translatable(menu.investingCore()?"gui.coppermine.toolmaking.choose_repair":"gui.coppermine.toolmaking.choose_invest"));
            coreWork.setTooltip(Tooltip.create(text("core_choice_help",
                    "Choose whether this material repairs the worn core or counts toward a material investment.")));
            apply.visible=wearing;apply.active=wearing&&emptyCursor&&menu.canApply()&&!menu.preview(shownShift).isEmpty();
            int cost=shownReady?menu.cost(shownShift):0;
            apply.setMessage(shownReady&&menu.status()==ToolmakingMenu.REPAIR
                    ?text("repair_cost","Repair · %s",cost)
                    :cost>0?text("apply_cost","Apply · %s",cost):text("apply","Apply"));
            apply.setTooltip(Tooltip.create(operationHelp(true)));
        }

        @Override protected void containerTick(){super.containerTick();capabilities.sync();syncChoice();}

        @Override public void setTooltipForNextRenderPass(Tooltip tip,ClientTooltipPositioner position,boolean focused){
            // Native button help can flip above the screen on a 240-high GUI. Keep its side,
            // delay and keyboard behavior, leaving room for the icons in the upper left.
            if(apply!=null&&tip==apply.getTooltip()&&EquipmentProgress.is(menu.workpiece())){
                super.setTooltipForNextRenderPass(tip,(w,h,x,y,tw,th)->{
                    var p=position.positionTooltip(w,h,x,y,tw,th);
                    int bottom=Math.max(6,h-th-6);
                    if(p.y()>=40&&p.y()<=bottom)return p;
                    return new org.joml.Vector2i(Math.clamp(p.x(),6,Math.max(6,w-tw-6)),
                        Math.clamp(apply.getY()+(apply.getHeight()-th)/2,6,bottom));
                },focused);
            }else super.setTooltipForNextRenderPass(tip,position,focused);
        }

        private Button controlAt(double x,double y){
            for(var child:children())if(child instanceof Button button&&button.visible
                    &&x>=button.getX()&&x<button.getX()+button.getWidth()
                    &&y>=button.getY()&&y<button.getY()+button.getHeight())return button;
            return null;
        }

        private boolean readOnlyWorkpiece(double x,double y){
            if(!menu.equippedMode())return false;
            for(int index:new int[]{ToolmakingMenu.TARGET_VIEW,ToolmakingMenu.RESULT}){
                var slot=menu.getSlot(index);
                if(x>=leftPos+slot.x-1&&x<leftPos+slot.x+17
                        &&y>=topPos+slot.y-1&&y<topPos+slot.y+17)return true;
            }
            return false;
        }

        @Override protected boolean overStationControls(double x,double y){
            // One gesture owner handles equipped previews, ordinary controls, and the shared personal section.
            return super.overStationControls(x,y)||controlAt(x,y)!=null||readOnlyWorkpiece(x,y);
        }

        @Override protected void slotClicked(Slot slot,int slotId,int mouseButton,ClickType type){
            if(menu.equippedMode()&&(slotId==ToolmakingMenu.TOOL||slotId==ToolmakingMenu.TARGET_VIEW||slotId==ToolmakingMenu.RESULT))return;
            if(slotId==ToolmakingMenu.RESULT&&(type==ClickType.PICKUP||type==ClickType.QUICK_MOVE)){
                boolean bulk=type==ClickType.QUICK_MOVE;
                if(menu.canConfirm(renderedRevision,bulk))send(menu.action(bulk));
                return;
            }
            super.slotClicked(slot,slotId,mouseButton,type);
        }

        @Override protected void renderBg(GuiGraphics g,float dt,int mx,int my){
            stationFrame(g, StationArt.TOOLING);capabilities.render(g,font);
            renderStationInventory(g);
            StationUi.paper(g,leftPos+6,topPos+58,164,47);
            for(var slot:menu.slots){
                if(!slot.isActive()||isStationInventorySlot(slot))continue;
                int x=leftPos+slot.x-1,y=topPos+slot.y-1;
                if(slot.index==ToolmakingMenu.RESULT)StationUi.rim(g,x-4,y-4,26,26);
                if(menu.equippedMode()&&(slot.index==ToolmakingMenu.TARGET_VIEW||slot.index==ToolmakingMenu.RESULT))
                    StationUi.ghostSlot(g,x+1,y+1);
                else StationUi.slot(g,x+1,y+1);
            }
            // A plus between tool and material, an arrow to the result.
            int px=leftPos+56,py=topPos+80;
            g.fill(px,py+3,px+8,py+5,0xff6b6b6b);g.fill(px+3,py,px+5,py+8,0xff6b6b6b);
            int ax=leftPos+98,ay=topPos+78,c=menu.preview().isEmpty()?0xff8b8b8b:0xffb87333;
            g.fill(ax,ay+4,ax+22,ay+8,c);g.fill(ax+22,ay+1,ax+25,ay+11,c);
        }

        @Override protected void renderLabels(GuiGraphics g,int mx,int my){
            StationUi.line(g,font,title,titleLabelX,titleLabelY,imageWidth-16,StationUi.INK);
            if(!menu.equippedMode()){
                var gear=menu.workpiece();
                StationUi.line(g,font,BuildersWand.is(gear)?gear.getHoverName():text("source.placed_hint","Place gear in the left slot."),8,42,160,StationUi.MUTED);
            }else if(!reselectTarget.visible){
                StationUi.line(g,font,menu.selectedTarget().label(),30,39,116,StationUi.MUTED);
                var gear=menu.workpiece();
                StationUi.line(g,font,gear.isEmpty()?text("target.empty","Empty"):gear.getHoverName(),30,49,116,StationUi.INK);
            }
            g.drawString(font,Component.translatable("gui.coppermine.toolmaking.tool"),27,96,StationUi.INK,false);
            g.drawString(font,Component.translatable("gui.coppermine.toolmaking.material"),62,96,StationUi.INK,false);
            StationUi.line(g,font,menu.equippedMode()?text("preview","Preview"):text("result","Result"),120,96,48,StationUi.INK);
            var line=hasShiftDown()&&!menu.preview(true).isEmpty()&&menu.status()!=ToolmakingMenu.REPAIR
                ?Component.literal("Batch • Uses "+menu.cost(true)+(menu.change(true)>0?" • Returns "+menu.change(true):"")):statusLine();
            if(menu.quoteReady()&&menu.status()==ToolmakingMenu.CHANGE_NEEDS_ROOM)line=text("status.43.short","Make room for change");
            boolean noGain=noMetalGain();
            if(noGain)line=text("armor.no_gain_short","No gain • Check other metals");
            StationUi.line(g,font,line,8,60,imageWidth-16,menu.preview().isEmpty()?StationUi.MUTED:0xff315f40);
            if(!menu.equippedMode()&&!noGain){
                int x=coreWork.visible?94:8;
                StationUi.line(g,font,Component.literal(coreWork.visible?"Shift • Batch":"Take result • Shift for batch"),x,112,168-x,StationUi.MUTED);
            }else if(menu.equippedMode()&&!coreWork.visible){
                StationUi.line(g,font,text("stays_equipped","Stays equipped"),8,112,78,StationUi.MUTED);
            }
        }

        private boolean noMetalGain(){
            return menu.quoteReady()&&menu.status()==ToolmakingMenu.NOTHING_TO_DO
                &&Metalwork.independent(menu.workpiece())
                &&Metalwork.payment(menu.getSlot(ToolmakingMenu.MATERIAL).getItem())!=null;
        }

        private Component statusLine(){
            if(!menu.quoteReady())return text("updating","Updating preview…");
            if(hasShiftDown()&&!menu.preview().isEmpty()&&menu.preview(true).isEmpty())
                return text("status.43.short","Make room for change");
            if(menu.status()==ToolmakingMenu.CHANGE_NEEDS_ROOM&&menu.detail()==1)
                return text("status.43.one","Make room for 1 stack of change");
            if(noMetalGain())return text("armor.no_gain","No stat or core gain from this metal. Check other materials.");
            if(menu.status()==ToolmakingMenu.NEEDS_ROOM&&EquipmentProgress.is(menu.workpiece()))
                return Component.literal("No free fitting slots");
            if(menu.status()==ToolmakingMenu.TARGET_CHANGED)return text("target.changed","Equipped item changed. Select it again.");
            if(menu.equippedMode()&&menu.status()==ToolmakingMenu.CHARGE)
                return text("charge.placed_only","Place this item in the bench to wind it.");
            if(menu.status()==ToolmakingMenu.EMPTY&&BuildersWand.is(menu.workpiece()))
                return text("wand_material","Add copper ingots or nuggets");
            if(menu.equippedMode()&&(menu.status()==ToolmakingMenu.EMPTY||menu.status()==ToolmakingMenu.NOT_TOOL))
                return menu.workpiece().isEmpty()?text("target.choose","Choose equipped gear.")
                        :text("add_material","Add a material or fitting.");
            if(menu.status()==ToolmakingMenu.ATTACH){
                var type=OmniAttachments.byOrdinal(menu.detail());
                return Component.literal("Fit ").append(type==null?Component.literal("utility"):OmniAttachments.label(type));
            }
            if(menu.status()==ToolmakingMenu.SOCKET_NEEDED)return text("socket_needed","Fit the Foldstone socket first.");
            if(menu.status()==ToolmakingMenu.SOCKET_INSTALLED)return text("socket_installed","Socket already installed.");
            if(menu.status()==ToolmakingMenu.BELT_FIT){
                var material=menu.getSlot(ToolmakingMenu.MATERIAL).getItem();
                if(material.is(FoldstoneContent.FITTING.get()))return text("socket_fit","Fit permanent workshop socket.");
                return text("fit_upgrade","Fit %s",material.getHoverName());
            }
            if(menu.status()==ToolmakingMenu.GOLEM_FIT)return Component.translatable("gui.coppermine.toolmaking.status.23");
            if(menu.status()==ToolmakingMenu.GOLEM_DENIED)return Component.translatable("gui.coppermine.toolmaking.status.24");
            if(menu.status()==ToolmakingMenu.SERVICE_FIT)return Component.literal("Fit Maintenance Fitting");
            if(menu.status()==ToolmakingMenu.TANK_FIT)return Component.literal("Fit Copper Fluid Tank ("+menu.detail()+"/"+RefineryFluidPool.MAX_TANKS+")");
            if(menu.status()==ToolmakingMenu.TANK_NEEDS_REFINERY)return Component.literal("Fit a Project Table or refinery first");
            if(menu.status()==ToolmakingMenu.TANK_NOT_EMPTY)return Component.literal("Empty the Copper Fluid Tank first");
            if(menu.status()==ToolmakingMenu.NEEDS_MODULE)return Component.literal("Needs a Toolmaking Module");
            if(menu.status()==ToolmakingMenu.REPAIR){
                var tool=menu.workpiece();
                int restored=tool.getDamageValue()-menu.preview().getDamageValue();
                return Component.translatable("gui.coppermine.toolmaking.repair_amount",Math.max(0,restored),menu.detail());
            }
            if(menu.status()==ToolmakingMenu.TREAT){
                var material=menu.getSlot(ToolmakingMenu.MATERIAL).getItem();
                if(material.getItem() instanceof EquipmentContent.Fitting)
                    return Component.translatable("gui.coppermine.toolmaking.fit_equipment",material.getHoverName());
                var treatment=OmniTreatment.of(material);
                if(treatment!=null)return Component.translatable("gui.coppermine.toolmaking.apply_treatment",
                        Component.translatable("treatment.coppermine."+treatment.treatment().getSerializedName()),menu.detail());
            }
            return Component.translatable("gui.coppermine.toolmaking.status."+menu.status(),menu.detail());
        }

        // Apply also requires a valid single preview. A batch may need less room for change.
        private boolean unavailable(boolean bulk){
            return menu.preview(bulk).isEmpty()||menu.preview().isEmpty()&&EquipmentProgress.is(menu.workpiece());
        }

        private List<Component> quoteLines(){
            boolean bulk=hasShiftDown();
            var material=menu.getSlot(ToolmakingMenu.MATERIAL).getItem();
            var lines=new ArrayList<Component>();
            if(unavailable(bulk)){lines.add(statusLine());return lines;}
            var payment=Metalwork.payment(material);
            long back=menu.change(bulk);
            int bits=menu.changeNuggets(bulk);
            if((back>0||bits>0)&&payment==null)return List.of(text("updating","Updating preview…"));
            var output=menu.preview(bulk);
            lines.addAll(EquipmentGuide.comparison(menu.workpiece(),output,material,menu.status()==ToolmakingMenu.REPAIR));
            if(lines.isEmpty()||payment==null&&OmniTreatment.of(material)==null)lines.addFirst(statusLine());
            lines.add(menu.cost(bulk)==0?text("cost.none","Uses no materials.")
                :Component.literal("Costs "+menu.cost(bulk)+" × ").append(material.getHoverName()));
            boolean investing=Metalwork.independent(output)&&payment!=null&&menu.status()!=ToolmakingMenu.REPAIR;
            if(investing){
                if(payment.value()>1)lines.add(Component.literal("Net "+(payment.value()*menu.cost(bulk)-back)+" × ").append(payment.item().getDescription()));
                if(output.getItem() instanceof EquipmentContent.Armor){
                    lines.add(EquipmentGuide.effectiveArmor(minecraft.player,menu.selectedTarget(),menu.workpiece(),output));
                    var hit=EquipmentGuide.heavyHit(minecraft.player,menu.selectedTarget(),menu.workpiece(),output);
                    if(hit!=null)lines.add(hit);
                }
            }
            var nugget=payment==null?null:Metalwork.nugget(payment.item());
            if(back>0||bits>0&&nugget!=null){
                var returns=Component.literal("Returns ");
                if(back>0)returns.append(String.format(java.util.Locale.US,"%,d",back)+" × ").append(payment.item().getDescription());
                // A block repair is priced to the nugget and hands back the nuggets it didn't spend too (#379).
                if(bits>0&&nugget!=null)returns.append((back>0?" and ":"")+bits+" × ").append(nugget.getDescription());
                lines.add(returns);
                // Change from a compressed or ordinary block comes back in the fewest items of its family (#379).
                var stacks=Metalwork.change(material,back);
                if(!stacks.isEmpty()&&(stacks.size()>1||!stacks.getFirst().is(payment.item()))){
                    var parts=Component.literal("as ");
                    for(int i=0;i<stacks.size();i++)
                        parts.append((i>0?", ":"")+stacks.get(i).getCount()+" × ").append(stacks.get(i).getHoverName());
                    lines.add(parts.withStyle(net.minecraft.ChatFormatting.GRAY));
                }
            }
            if(menu.cost(true)!=menu.cost(false)||menu.change(true)!=menu.change(false))
                lines.add(Component.literal(investing?(bulk?"Shift • Quoted batch":"Shift • Preview batch")
                    :bulk?"Shift • All affordable upgrades":"Shift-click • Apply all affordable upgrades")
                    .withStyle(net.minecraft.ChatFormatting.AQUA));
            return lines;
        }

        private Component operationHelp(boolean wearing){
            if(unavailable(hasShiftDown()))return statusLine();
            var help=Component.empty();
            for(var line:quoteLines())help.append(line).append("\n");
            return help.append(wearing?text("apply_help","Apply the work to the selected item while it remains equipped.")
                    :text("take_help","Take the result to complete the work and pay this cost."));
        }

        @Override protected List<Component> getTooltipFromContainerItem(ItemStack stack){
            boolean result=hoveredSlot!=null&&hoveredSlot.index==ToolmakingMenu.RESULT;
            if(result&&unavailable(hasShiftDown()))return List.of(statusLine());
            var shown=result?menu.preview(hasShiftDown()):stack;
            var lines=new ArrayList<>(super.getTooltipFromContainerItem(shown));
            boolean ledger=Metalwork.independent(shown);
            // If the combined card would clip, keep the ledger on Ctrl. Plain hover still
            // shows the workpiece details or the current result quote.
            if(ledger&&hasControlDown()&&hoveredSlot!=null
                    &&(result||hoveredSlot.index==ToolmakingMenu.TOOL||hoveredSlot.index==ToolmakingMenu.TARGET_VIEW)){
                int slotX=leftPos+hoveredSlot.x;
                int room=Math.max(1,Math.max(slotX,width-slotX-16)-16);
                int rows=0;
                for(var line:lines)rows+=Math.max(1,font.split(line,room).size());
                boolean paged=PistolProgression.is(shown)||shown.getItem() instanceof EquipmentContent.GearItem;
                if((rows+2)*(font.lineHeight+1)+(paged?HISTORY_MARGIN:12)>height){
                    lines.clear();
                    lines.add(shown.getHoverName());
                    if(paged){
                        var starts=new ArrayList<Integer>();
                        EquipmentGuide.history(shown,lines,starts::add);
                        pageHistory(lines,starts,room);
                    }else EquipmentGuide.history(shown,lines);
                }
            }
            if(hoveredSlot!=null&&hoveredSlot.index==ToolmakingMenu.TARGET_VIEW){
                lines.add(text("target.worn","Equipped in %s. The item stays equipped.",menu.selectedTarget().label()));
            }else if(result){
                if(!hasControlDown()){
                    lines.clear();
                    lines.add(menu.preview(hasShiftDown()).getHoverName());
                    lines.addAll(quoteLines());
                    lines.add(Component.literal(ledger?"Ctrl • Metal history":"Ctrl • Full item details").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
                }
                if(menu.equippedMode())lines.add(Component.literal("Preview • Use Apply to confirm."));
            }
            return lines;
        }

        // Only the Equipment history can own the wheel, and only while its pages are visible.
        private void pageHistory(List<Component> lines,List<Integer> starts,int room){
            if(starts.size()<2)return;
            int available=(height-HISTORY_MARGIN)/(font.lineHeight+1)-(menu.equippedMode()?2:0);
            int[] rows=new int[lines.size()+1];
            for(int i=0;i<lines.size();i++)rows[i+1]=rows[i]+Math.max(1,font.split(lines.get(i),room).size());
            if(rows[lines.size()]<=available)return;

            int header=starts.getFirst();
            int budget=available-rows[header]-1; // repeat the heading and reserve one row for the page prompt
            var pages=new ArrayList<Integer>();
            pages.add(header);
            starts.add(lines.size());
            for(int i=1;i<starts.size();i++){
                int start=starts.get(i-1);
                if(start>pages.getLast()&&rows[starts.get(i)]-rows[pages.getLast()]>budget)pages.add(start);
            }
            historyPages=pages.size();
            historyPage=Math.min(historyPage,historyPages-1);
            pages.add(lines.size());
            lines.subList(pages.get(historyPage+1),lines.size()).clear();
            lines.subList(header,pages.get(historyPage)).clear();
            lines.add(text("history_page","Scroll • Metals %s/%s",historyPage+1,historyPages)
                .copy().withStyle(net.minecraft.ChatFormatting.AQUA));
        }

        @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
            if(dy!=0&&hasControlDown()&&historyPages>1&&historySlot!=null&&historySlot==hoveredSlot
                    &&isHovering(historySlot.x,historySlot.y,16,16,x,y)){
                historyPage=Math.clamp(historyPage+(dy<0?1:-1),0,historyPages-1);
                return true;
            }
            return super.mouseScrolled(x,y,dx,dy);
        }

        @Override protected void renderTooltip(GuiGraphics g,int x,int y){
            if(!hasControlDown()||historySlot!=hoveredSlot||renderedRevision!=menu.quoteRevision())historyPage=0;
            historySlot=hoveredSlot;
            historyPages=0;
            super.renderTooltip(g,x,y);
            if(hoveredSlot!=null&&!hoveredSlot.hasItem()&&hoveredSlot.index==ToolmakingMenu.RESULT)
                g.renderTooltip(font,font.split(statusLine(),Math.min(210,width-28)),x,y);
            if(hoveredSlot!=null&&!hoveredSlot.hasItem()&&hoveredSlot.index<ToolmakingMenu.RESULT){
                var gear=menu.workpiece();
                if(hoveredSlot.index==ToolmakingMenu.MATERIAL&&EquipmentProgress.is(gear))
                    g.renderComponentTooltip(font,List.of(
                        Component.translatable("gui.coppermine.toolmaking.slot.1"),EquipmentProgress.fittingHint(gear)),x,y);
                else if(hoveredSlot.index==ToolmakingMenu.MATERIAL&&FlintlockPistol.is(gear))
                    g.renderComponentTooltip(font,List.of(
                        Component.translatable("gui.coppermine.toolmaking.slot.1"),PistolProgression.materialHint(gear)),x,y);
                else g.renderTooltip(font,Component.translatable("gui.coppermine.toolmaking.slot."+hoveredSlot.index),x,y);
            }
            if(menu.equippedMode()&&!reselectTarget.visible&&x>=leftPos+30&&x<leftPos+146&&y>=topPos+38&&y<topPos+58)
                g.renderComponentTooltip(font,List.of(targetName(menu.selectedTarget()),
                        text("target.selector_help","Use the arrows to choose another equipped slot. The selected item stays equipped.")),x,y);
            if(x>=leftPos+6&&x<leftPos+170&&y>=topPos+58&&y<topPos+71
                    ||!menu.equippedMode()&&x>=leftPos+(coreWork.visible?90:6)&&x<leftPos+170&&y>=topPos+108&&y<topPos+124)
                g.renderTooltip(font,font.split(operationHelp(menu.equippedMode()),Math.min(210,width-28)),x,y);
        }

        @Override public void render(GuiGraphics g,int mx,int my,float dt){
            // Predicted clicks and slot updates can both arrive between ticks. Refresh the cached Apply tooltip too.
            if(shownSequence!=menu.displaySequence()||shownReady!=menu.quoteReady()||shownShift!=hasShiftDown())syncChoice();
            super.render(g,mx,my,dt);renderTooltip(g,mx,my);
            renderedRevision=menu.quoteReady()?menu.quoteRevision():0;
        }

        /** Keep full slot names in native keyboard narration while drawing compact direction glyphs. */
        private static final class TargetArrow extends StationUi.StationButton{
            private final String glyph;
            TargetArrow(int x,int y,String glyph,Button.OnPress action){super(x,y,18,18,Component.empty(),action);this.glyph=glyph;}
            @Override public void renderString(GuiGraphics g,Font font,int color){
                g.drawString(font,glyph,getX()+(getWidth()-font.width(glyph))/2,getY()+(getHeight()-8)/2,color,false);
            }
        }
    }
}
