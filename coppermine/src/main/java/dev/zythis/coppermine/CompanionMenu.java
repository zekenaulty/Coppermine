package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class CompanionMenu extends AbstractContainerMenu implements StorageTransferMenu {
    public static final int WORKBENCH=3, REFINERY=4, TOGGLE=5;
    public static final int PRODUCTION=6, GARDEN=7, MINE=8, FOLLOW=9, COMPRESS=10, LINK=11, CLEAR_LINKS=12;
    public static final int GEAR=CompanionWorkshop.EQUIPMENT_SLOTS, FITTINGS=GEAR+CompanionWorkshop.PROFESSIONS;
    public static final int CARGO=CompanionWorkshop.MAX_CARGO, MAX_LINKS=CompanionGolem.MAX_LINKS;
    public static final int HEAT_CAPACITY=CompanionWorkshop.HEAT_CAPACITY;
    public static final int WIDTH=252, FITTINGS_Y=66,CARGO_Y=94,PLAYER_Y=164,HOTBAR_Y=219;
    private static final int PLAYER=FITTINGS+CARGO, DATA=31, UNLINK=20;
    // Each linked site gets a stable button for the lifetime of this menu. A delayed second click on a removed
    // row must never unlink the next site. The block position uses four words for vanilla short-sized data slots.
    private static final int WORDS=5, ACTIVE=0x4000;
    private final List<CompanionWork> openedLinks;
    private final ContainerData route=new SimpleContainerData(MAX_LINKS*WORDS);
    private final CompanionGolem golem;
    private final TransferDock transferDock;
    private final ContainerData data;
    private final ServerPlayer operator;
    private String pocketGuide;

    private record PocketGuide(int menuId,String text) implements CustomPacketPayload {
        static final Type<PocketGuide> TYPE=new Type<>(Copperline.id("companion_pockets"));
        static final StreamCodec<RegistryFriendlyByteBuf,PocketGuide> CODEC=StreamCodec.of(
                (buf,msg)->{buf.writeVarInt(msg.menuId);buf.writeUtf(msg.text,256);},
                buf->new PocketGuide(buf.readVarInt(),buf.readUtf(256)));
        @Override public Type<PocketGuide> type(){return TYPE;}
    }
    static void registerPocketGuide(RegisterPayloadHandlersEvent event){
        event.registrar("1").playToClient(PocketGuide.TYPE,PocketGuide.CODEC,
                (msg,context)->context.enqueueWork(()->{
                    if(context.player().containerMenu instanceof CompanionMenu menu&&menu.containerId==msg.menuId)
                        menu.pocketGuide=msg.text;
                }));
    }

    public CompanionMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buf){this(id,inventory,null,buf.readUtf());}
    CompanionMenu(int id,Inventory inventory,CompanionGolem golem){
        this(id,inventory,golem,golem!=null && inventory.player instanceof ServerPlayer owner
                ?MiningSkill.companionInfo(golem.workshop().skills,owner):"");
    }
    CompanionMenu(int id,Inventory inventory,CompanionGolem golem,String pocketGuide){
        super(CompanionContent.MENU.get(),id);
        this.golem=golem;
        this.operator=golem!=null&&inventory.player instanceof ServerPlayer owner?owner:null;
        this.pocketGuide=pocketGuide;
        var workshop=golem==null?null:golem.workshop();
        openedLinks=golem==null?List.of():List.copyOf(golem.links());
        var gear=workshop==null?new ItemStackHandler(GEAR):workshop.gear;
        var professions=workshop==null?new ItemStackHandler(CompanionWorkshop.PROFESSIONS):workshop.professions;
        var cargo=workshop==null?new ItemStackHandler(CARGO):workshop.cargo;
        data=workshop==null?new SimpleContainerData(DATA):new ContainerData(){
            @Override public int get(int index){
                var battery=workshop.battery();
                return switch(index){
                    case 0->golem.modeIndex();
                    case 1->workshop.cargoSlots();
                    case 2->workshop.table()==null?0:workshop.refinery()==null?1:2;
                    case 3->workshop.running()?1:0;
                    case 4->battery.isEmpty()?-1:(int)(100L*DriveBattery.charge(battery)/DriveBattery.capacity(battery));
                    case 5->workshop.hearthFitted()?1:0;
                    case 6->workshop.skills.level(GolemSkills.Discipline.SALVAGE);
                    case 7->workshop.skills.level(GolemSkills.Discipline.GUARDING);
                    case 8->workshop.skills.level(GolemSkills.Discipline.SCOUTING);
                    case 9->workshop.skills.level(GolemSkills.Discipline.TOOLMAKING);
                    case 10->workshop.refinery()==null?0:Math.round(workshop.refinery().operatingRpm());
                    case 11->driveState(workshop,golem);
                    case 12->workshop.skills.level(GolemSkills.Discipline.MINING);
                    case 13->golem.workState();
                    case 14,15,16,17,18->workshop.skills.rank(SkillTrees.node(TALENTS[index-14]).orElse(null));
                    case 19->workshop.gardening?1:0;
                    case 20->workshop.heat();
                    case 21->golem.mining()?1:0;
                    case 22->golem.compressing()?1:0;
                    case 23->operator!=null&&CompanionWork.selected(operator)==golem?1:0;
                    // Reward ranks use the 40-rank trade curve. Slot 12 is only the worker's speed level.
                    case 24->MiningSkill.rank(workshop.skills.experience(GolemSkills.Discipline.MINING));
                    case 25->operator!=null?MiningSkill.rank(operator):0;
                    case 26->operator!=null&&ProgressionConfig.capByOperator(operator.server)?1:0;
                    // Append the three mining nodes after the existing five talent counters.
                    case 27,28,29->workshop.skills.rank(SkillTrees.node(TALENTS[5+index-27]).orElse(null))&0xffff;
                    case 30->workshop.skills.rank(SkillTrees.node("mining_prospecting_mastery").orElse(null))>>>16;
                    default->0;
                };
            }
            @Override public void set(int index,int value){}
            @Override public int getCount(){return DATA;}
        };
        for(int i=0;i<FITTINGS;i++){
            boolean fitting=i<GEAR;
            int socket=fitting?i:i-GEAR;
            addSlot(new SlotItemHandler(fitting?gear:professions,socket,8+18*i,FITTINGS_Y){
                @Override public boolean mayPlace(ItemStack stack){
                    return fitting?CompanionWorkshop.accepts(socket,stack):CompanionWorkshop.profession(stack)==socket;
                }
                @Override public int getMaxStackSize(){return 1;}
                @Override public int getMaxStackSize(ItemStack stack){return 1;}
            });
        }
        for(int i=0;i<CARGO;i++){
            final int slot=i;
            addSlot(new SlotItemHandler(cargo,i,8+18*(i%9),CARGO_Y+18*(i/9)){
                @Override public boolean isActive(){return slot<cargoSlots();}
                @Override public boolean mayPlace(ItemStack stack){return isActive()&&super.mayPlace(stack)&&!stack.is(CompanionContent.COMPANION.get());}
                @Override public boolean mayPickup(Player player){return isActive()&&stillValid(player);}
            });
        }
        for(int i=0;i<27;i++)addSlot(new Slot(inventory,9+i,8+18*(i%9),PLAYER_Y+18*(i/9)));
        for(int i=0;i<9;i++)addSlot(new Slot(inventory,i,8+18*i,HOTBAR_Y));
        addDataSlots(data);
        for(int i=0;i<openedLinks.size();i++){
            long pos=openedLinks.get(i).pos.asLong();
            for(int word=0;word<4;word++)route.set(i*WORDS+1+word,(int)(pos>>>(16*word))&0xffff);
        }
        refreshRoute();
        addDataSlots(route);
        transferDock=new TransferDock(this,inventory.player,()->golem==null?null:StorageTransfer.companion(golem),
            ()->golem!=null&&golem.isAlive(),WIDTH);
        addSlot(transferDock.slot());addDataSlots(transferDock.data());
    }

    public int mode(){return data.get(0);}
    public int cargoSlots(){return data.get(1);}
    public int workshopTier(){return data.get(2);}
    public boolean running(){return data.get(3)!=0;}
    public int charge(){return data.get(4);}
    public boolean hearth(){return data.get(5)!=0;}
    public int skill(int index){return data.get(6+index);}
    public int rpm(){return data.get(10);}
    public int driveState(){return data.get(11);}
    public int mining(){return data.get(12);}
    public boolean gardening(){return data.get(19)!=0;}
    public int heat(){return data.get(20);}
    public boolean laserMining(){return data.get(21)!=0;}
    public boolean compressing(){return data.get(22)!=0;}
    public boolean linking(){return data.get(23)!=0;}
    public int workerRank(){return data.get(24);}
    public int operatorRank(){return data.get(25);}
    public boolean capped(){return data.get(26)!=0;}
    public int pocketRank(){return capped()?Math.min(workerRank(),operatorRank()):workerRank();}
    public String pocketGuide(){return pocketGuide;}

    private void refreshRoute(){
        if(golem==null)return;
        var current=golem.links();
        for(int i=0;i<openedLinks.size();i++){
            var site=openedLinks.get(i);
            int type=current.contains(site)?CompanionWork.SITES.indexOf(site.site)+1:0;
            route.set(i*WORDS,type|(site==golem.work()?ACTIVE:0));
        }
    }
    public record Link(int removeButton,String site,String task,BlockPos pos,boolean active){}
    public List<Link> links(){
        var sites=new ArrayList<Link>();
        for(int i=0;i<MAX_LINKS;i++){
            int entry=route.get(i*WORDS),type=(entry&~ACTIVE)-1;
            if(type<0||type>=CompanionWork.SITES.size())continue;
            long pos=0;
            for(int word=0;word<4;word++)pos|=(long)(route.get(i*WORDS+1+word)&0xffff)<<(16*word);
            var site=CompanionWork.SITES.get(type);
            String task=site==CompanionWork.TABLE?"Unload here when storage is tight."
                    :site==CompanionWork.POT?"Fit a Gardener to tend this pot."
                    :site==CompanionWork.CRANK?"Keeps this crank turning while it works here. It stops when the companion leaves."
                    :pocketGuide;
            sites.add(new Link(UNLINK+i,site.label(),task,BlockPos.of(pos),(entry&ACTIVE)!=0));
        }
        return sites;
    }
    /** Empty sockets show tinted examples. These never enter an item handler or the cursor. */
    public static List<ItemStack> fittingGuides(){
        return List.of(new ItemStack(ToolmakingContent.OMNI_TOOL.get()),new ItemStack(EquipmentContent.CELL.get()),
                new ItemStack(WaterMillContent.ADVANCED_COMPACT.get()),new ItemStack(SolarThermalContent.SOLAR_PANEL.get()),
                new ItemStack(ArtisanGolemContent.ITEM.get()),new ItemStack(GolemContent.ASSEMBLY_GOLEM_ITEM.get()),
                new ItemStack(ProcessGolemContent.MIXER_ITEM.get()),new ItemStack(ProcessGolemContent.PRESS_ITEM.get()),
                new ItemStack(GardenContent.GARDENER_ITEM.get()));
    }
    /** The player-tree nodes a companion can buy, shown with their ranks. */
    public static final String[] TALENTS={"mining_rhythm","combat_guard","combat_slayer","combat_execution","exploration_stride",
            "mining_prospector","mining_rich_seams","mining_prospecting_mastery"};
    public int talentRank(int index){
        if(index<5)return data.get(14+index);
        int low=data.get(27+index-5)&0xffff;
        return index==7?low|(data.get(30)<<16):low;
    }
    /** What assigned work is doing, or null when the companion has none. */
    public String workLabel(){
        int state=data.get(13);
        var all=CompanionWork.Status.values();
        return state<=0||state>all.length||all[state-1].ends()?null:all[state-1].label;
    }
    private static int driveState(CompanionWorkshop workshop,CompanionGolem golem){
        var plant=workshop.refinery();
        if(plant==null||!workshop.running())return 0;
        if(HubContent.isHub(golem.level()))return 1;
        if(plant.operatingRpm()>0)return 5;
        if(plant.water.getFluidAmount()<AdvancedRefineryEntity.OPERATING||plant.lava.getFluidAmount()<AdvancedRefineryEntity.OPERATING)return 2;
        return plant.portableNeedsDrive()?3:4;
    }
    @Override public boolean stillValid(Player p){return golem==null?p.level().isClientSide:golem.canUseWorkshop(p);}
    @Override public TransferDock transferDock(){return transferDock;}
    @Override public void broadcastChanges(){
        refreshRoute();transferDock.refresh();super.broadcastChanges();
        // A witnessed firing may finish with the controls open, without either rank changing.
        if(operator!=null&&operator.tickCount%20==0){
            var guide=MiningSkill.companionInfo(golem.workshop().skills,operator);
            if(!guide.equals(pocketGuide)){
                pocketGuide=guide;
                if(operator.containerMenu==this)PacketDistributor.sendToPlayer(operator,new PocketGuide(containerId,guide));
            }
        }
    }
    @Override public void removed(Player player){super.removed(player);if(!player.level().isClientSide)clearContainer(player,transferDock.items());}

    @Override public boolean clickMenuButton(Player player,int button){
        if(TransferDock.handles(button))return transferDock.click(player,button);
        if(!(player instanceof ServerPlayer server)||!stillValid(player)||player.containerMenu!=this||!getCarried().isEmpty())return false;
        if(button>=0&&button<3)golem.selectMode(button);
        else if(button==FOLLOW)golem.selectMode(3);
        else if(button==PRODUCTION)WorkerProductionMenu.open(server,golem);
        else if(button==GARDEN)golem.workshop().gardening=!golem.workshop().gardening;
        else if(button==MINE)golem.toggleMining();
        else if(button==COMPRESS)golem.toggleCompression();
        else if(button==LINK){
            CompanionWork.select(server,golem);
            if(CompanionWork.selected(server)==golem){server.closeContainer();return true;}
        }else if(button==CLEAR_LINKS)golem.release(server.serverLevel());
        else if(button>=UNLINK&&button<UNLINK+openedLinks.size()){
            int index=golem.links().indexOf(openedLinks.get(button-UNLINK));
            if(index<0||!golem.unlink(index))return false;
        }else if(button==WORKBENCH&&golem.workshop().table()!=null)golem.openWorkbench(server);
        else if(button==REFINERY&&golem.workshop().refinery()!=null)AdvancedWorksContent.openPlant(server,golem.workshop().refinery());
        else if(button==TOGGLE&&golem.workshop().refinery()!=null)golem.workshop().toggleRefinery();
        else return false;
        broadcastChanges();
        return true;
    }

    @Override public void clicked(int index,int button,net.minecraft.world.inventory.ClickType type,Player player){
        if(!stillValid(player)||index>=0&&(index>=slots.size()||!getSlot(index).isActive()))return;
        super.clicked(index,button,type,player);
    }

    @Override public ItemStack quickMoveStack(Player player,int index){
        if(!stillValid(player)||index<0||index>=slots.size())return ItemStack.EMPTY;
        if(index==transferDock.slotIndex())return transferDock.quickMoveOut(player,s->moveItemStackTo(s,PLAYER,PLAYER+36,true));
        var slot=getSlot(index);
        var stack=slot.getItem();
        if(!slot.isActive()||stack.isEmpty())return ItemStack.EMPTY;
        var original=stack.copy();
        if(index<PLAYER){
            if(!moveItemStackTo(stack,PLAYER,PLAYER+36,true))return ItemStack.EMPTY;
        }else{
            moveItemStackTo(stack,0,FITTINGS,false);
            if(!stack.isEmpty())moveItemStackTo(stack,FITTINGS,FITTINGS+cargoSlots(),false);
            if(stack.getCount()==original.getCount())return ItemStack.EMPTY;
        }
        if(stack.isEmpty())slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }
}
