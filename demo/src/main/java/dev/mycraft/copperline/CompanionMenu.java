package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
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

public final class CompanionMenu extends AbstractContainerMenu {
    public static final int WORKBENCH=3, REFINERY=4, TOGGLE=5, PRODUCTION=6, GARDEN=7, MINE=8, FOLLOW=9;
    public static final int GEAR=4, FITTINGS=GEAR+5, CARGO=CompanionWorkshop.MAX_CARGO;
    public static final int FITTINGS_Y=72,CARGO_Y=100,PLAYER_Y=164,HOTBAR_Y=220;
    private static final int PLAYER=FITTINGS+CARGO, DATA=15;
    private final CompanionGolem golem;
    private final ContainerData data;

    public CompanionMenu(int id,Inventory inventory,RegistryFriendlyByteBuf buf){this(id,inventory,(CompanionGolem)null);}
    CompanionMenu(int id,Inventory inventory,CompanionGolem golem){
        super(CompanionContent.MENU.get(),id);
        this.golem=golem;
        var workshop=golem==null?null:golem.workshop();
        var gear=workshop==null?new ItemStackHandler(GEAR):workshop.gear;
        var professions=workshop==null?new ItemStackHandler(5):workshop.professions;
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
                    case 12->workshop.gardening?1:0;
                    case 13->workshop.heat();
                    case 14->golem.mining()?1:0;
                    default->0;
                };
            }
            @Override public void set(int index,int value){}
            @Override public int getCount(){return DATA;}
        };
        for(int i=0;i<GEAR;i++){
            final int slot=i;
            addSlot(new SlotItemHandler(gear,i,12+26*i,FITTINGS_Y){
                @Override public boolean mayPlace(ItemStack stack){return CompanionWorkshop.accepts(slot,stack);}
                @Override public int getMaxStackSize(){return 1;}
                @Override public int getMaxStackSize(ItemStack stack){return 1;}
            });
        }
        for(int i=0;i<5;i++)addSlot(new SlotItemHandler(professions,i,12+26*(i+GEAR),FITTINGS_Y));
        for(int i=0;i<CARGO;i++){
            final int slot=i;
            addSlot(new SlotItemHandler(cargo,i,43+18*(i%9),CARGO_Y+18*(i/9)){
                @Override public boolean isActive(){return slot<cargoSlots();}
                @Override public boolean mayPlace(ItemStack stack){return isActive()&&super.mayPlace(stack)&&!stack.is(CompanionContent.COMPANION.get());}
                @Override public boolean mayPickup(Player player){return isActive()&&stillValid(player);}
            });
        }
        for(int i=0;i<27;i++)addSlot(new Slot(inventory,9+i,43+18*(i%9),PLAYER_Y+18*(i/9)));
        for(int i=0;i<9;i++)addSlot(new Slot(inventory,i,43+18*i,HOTBAR_Y));
        addDataSlots(data);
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
    public boolean gardening(){return data.get(12)!=0;}
    public int heat(){return data.get(13);}
    public boolean mining(){return data.get(14)!=0;}
    private static int driveState(CompanionWorkshop workshop,CompanionGolem golem){
        var plant=workshop.refinery();
        if(plant==null||!workshop.running())return 0;
        if(HubContent.isHub(golem.level()))return 1;
        if(plant.operatingRpm()>0)return 5;
        if(plant.water.getFluidAmount()<AdvancedRefineryEntity.OPERATING||plant.lava.getFluidAmount()<AdvancedRefineryEntity.OPERATING)return 2;
        return plant.portableNeedsDrive()?3:4;
    }
    @Override public boolean stillValid(Player p){return golem==null?p.level().isClientSide:golem.canUseWorkshop(p);}

    @Override public boolean clickMenuButton(Player player,int button){
        if(!(player instanceof ServerPlayer server)||!stillValid(player)||player.containerMenu!=this||!getCarried().isEmpty())return false;
        if(button>=0&&button<3)golem.selectMode(button);
        else if(button==FOLLOW)golem.selectMode(3);
        else if(button==WORKBENCH&&golem.workshop().table()!=null)golem.openWorkbench(server);
        else if(button==REFINERY&&golem.workshop().refinery()!=null)AdvancedWorksContent.openPlant(server,golem.workshop().refinery());
        else if(button==TOGGLE&&golem.workshop().refinery()!=null)golem.workshop().toggleRefinery();
        else if(button==PRODUCTION)WorkerProductionMenu.open(server,golem);
        else if(button==GARDEN)golem.workshop().gardening=!golem.workshop().gardening;
        else if(button==MINE)golem.toggleMining();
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
        var slot=getSlot(index);
        var stack=slot.getItem();
        if(!slot.isActive()||stack.isEmpty())return ItemStack.EMPTY;
        var original=stack.copy();
        if(index<PLAYER){
            if(!moveItemStackTo(stack,PLAYER,slots.size(),true))return ItemStack.EMPTY;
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
