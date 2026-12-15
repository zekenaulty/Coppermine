package dev.mycraft.copperline;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.network.PacketDistributor;

/** Reuse the placed menus, including their JEI targets. Belt views have an unregistered client mirror.
 * Only the current server menu can address its corresponding live worker or pot. */
public abstract class DockedWorkerMenu extends AbstractContainerMenu {
    public static final int BACK=91,BUCKET=92,POTS=93;
    private long nextUpdate;
    private CompoundTag previous;
    protected DockedWorkerMenu(MenuType<?> type,int id){super(type,id);}
    abstract BlockEntity subject();
    public final boolean mounted(){
        return subject() instanceof AbstractMechanicalGolemEntity w?w.beltMounted():
                subject() instanceof GardenPotEntity p&&p.beltMounted();
    }
    final boolean validDock(Player p){
        if(p.level().isClientSide)return true;
        if(subject() instanceof AbstractMechanicalGolemEntity w)return w.dockValid(p);
        return subject() instanceof GardenPotEntity pot&&pot.docks!=null&&pot.docks.valid(p)&&pot.docks.contains(pot);
    }
    static boolean open(ServerPlayer sp,BeltDocks docks,int garden,int slot){
        if(!docks.valid(sp)||!sp.containerMenu.getCarried().isEmpty()||slot<0||slot>=4||garden< -1||garden>=4)return false;
        BlockEntity entity=garden<0?docks.worker(slot):docks.pot(garden,slot);
        if(entity==null)return false;
        if(entity instanceof GardenerGolemEntity g)g.learnFittings(sp);
        Component name=entity instanceof AbstractMechanicalGolemEntity w?w.getName():entity.getBlockState().getBlock().getName();
        return sp.openMenu(new StationMenuProvider((id,inv,p)->switch(entity){
            case ProcessGolemEntity process -> new ProcessGolemMenu(id,inv,process);
            case AssemblyGolemEntity assembly -> new AssemblyGolemMenu(id,inv,assembly);
            case ArtisanGolemEntity artisan -> new ArtisanGolemMenu(id,inv,artisan);
            case GardenerGolemEntity gardener -> new GardenerGolemMenu(id,inv,gardener);
            case GardenPotEntity pot -> new GardenPotMenu(id,inv,pot);
            default -> throw new IllegalArgumentException("Unsupported dock");
        },name),buf->{
            buf.writeBlockPos(entity.getBlockPos());buf.writeInt(garden);buf.writeInt(slot);
            ItemStack.STREAM_CODEC.encode(buf,docks.icon(garden,slot));
        }).isPresent();
    }
    static <T extends BlockEntity> T mirror(Inventory inv,RegistryFriendlyByteBuf buf,Class<T> type){
        if(!buf.isReadable())return null; // placed menu only sends BlockPos
        int garden=buf.readInt(),slot=buf.readInt();var item=ItemStack.STREAM_CODEC.decode(buf);
        if(garden<0){
            var w=BeltDocks.create(inv.player.level(),item,slot);w.bindDock(null,slot);return type.cast(w);
        }
        var pot=BeltDocks.createPot(inv.player.level(),item,slot);pot.bindDock(null,garden);return type.cast(pot);
    }
    @Override public void broadcastChanges(){
        super.broadcastChanges();
        if(!mounted()||subject().getLevel().isClientSide)return;
        var e=subject();
        var docks=e instanceof AbstractMechanicalGolemEntity w?w.docks:((GardenPotEntity)e).docks;
        var player=docks.host.player();
        if(player.containerMenu!=this||!validDock(player)||player.level().getGameTime()<nextUpdate)return;
        nextUpdate=player.level().getGameTime()+5;
        var data=new CompoundTag();
        if(e instanceof AbstractMechanicalGolemEntity w){
            w.write(data,player.registryAccess(),true);
            data.remove("Buffer");
        }else data=e.saveCustomOnly(player.registryAccess());
        if(!data.equals(previous)){
            previous=data;
            PacketDistributor.sendToPlayer(player,new CoordinatorMenu.View(containerId,data));
        }
    }
    final void readDockView(CompoundTag data){
        if(!mounted()||!subject().getLevel().isClientSide)return;
        var regs=subject().getLevel().registryAccess();
        if(subject() instanceof AbstractMechanicalGolemEntity w)w.read(data,regs,true);
        else subject().loadCustomOnly(data,regs);
    }
    @Override public boolean clickMenuButton(Player p,int action){
        if(!mounted()||p.containerMenu!=this||!(p instanceof ServerPlayer sp)||!validDock(p))return false;
        if(action==BUCKET){
            var tank=switch(subject()){
                case ProcessGolemEntity w -> w.tank;
                case ArtisanGolemEntity w -> w.tank;
                case GardenPotEntity pot -> pot.waterPort;
                default -> null;
            };
            var item=getCarried();
            if(tank==null||item.isEmpty()||item.getCount()!=1)return false;
            var result=FluidUtil.tryEmptyContainer(item.copy(),tank,1000,sp,true);
            if(!result.isSuccess())result=FluidUtil.tryFillContainer(item.copy(),tank,1000,sp,true);
            if(!result.isSuccess())return false;
            setCarried(result.getResult());nextUpdate=0;broadcastChanges();return true;
        }
        if(!getCarried().isEmpty())return false;
        if(action==POTS&&subject() instanceof GardenerGolemEntity g)return BeltDockMenu.open(sp,g.docks,g.dockSlot);
        if(action!=BACK)return false;
        if(subject() instanceof GardenPotEntity pot)return BeltDockMenu.open(sp,pot.docks,pot.dockSlot);
        return BeltDockMenu.open(sp,((AbstractMechanicalGolemEntity)subject()).docks,-1);
    }
}
