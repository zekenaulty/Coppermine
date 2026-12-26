package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** One removable Battery in an optional belt fitting. Neither a second inventory view nor an FE producer. */
public final class BeltCharger {
    private BeltCharger() {}
    public static final int ENABLED=1, HANDS=2, HOTBAR=4, INVENTORY=8, BELT=16, ARMOR=32, CURIOS=64, WIND=128;
    public static final int RATE=32;

    // Keep frequently changing charge separate from the workshop's potentially large stock snapshot.
    private record Supply(int flags, int reserve, ItemContainerContents cell) {
        static final Codec<Supply> CODEC=RecordCodecBuilder.create(b->b.group(
                Codec.intRange(0,255).fieldOf("switches").forGetter(Supply::flags),
                Codec.intRange(0,PowerBatteryBlock.BASE_CAPACITY).fieldOf("reserve").forGetter(Supply::reserve),
                ItemContainerContents.CODEC.fieldOf("battery").forGetter(Supply::cell)).apply(b,Supply::new));
        boolean on(int mask){return (flags&mask)!=0;}
        int stored(){return cell.getSlots()==1?charge(cell.getStackInSlot(0)):-1;}
        Supply with(ItemStack battery){return new Supply(flags,reserve,ItemContainerContents.fromItems(List.of(battery)));}
    }
    private static final DeferredRegister<DataComponentType<?>> TYPES=DeferredRegister.create(Registries.DATA_COMPONENT_TYPE,"coppermine");
    private static final java.util.function.Supplier<DataComponentType<Supply>> POWER=TYPES.register("belt_charger",()->
            DataComponentType.<Supply>builder().persistent(Supply.CODEC)
                .networkSynchronized(StreamCodec.composite(ByteBufCodecs.VAR_INT,Supply::flags,ByteBufCodecs.VAR_INT,
                        Supply::reserve,ItemContainerContents.STREAM_CODEC,Supply::cell,Supply::new)).build());
    static void register(IEventBus bus){TYPES.register(bus);}
    private static Supply supply(ItemStack belt){return belt.is(BeltContent.BELT.get())?belt.get(POWER.get()):null;}
    public static boolean installed(ItemStack belt){return supply(belt)!=null;}
    static boolean install(ItemStack belt,ItemStack part){
        if(!belt.is(BeltContent.BELT.get())||installed(belt)||!part.is(BeltContent.CHARGER.get())||!part.isComponentsPatchEmpty())return false;
        belt.set(POWER.get(),new Supply(0,0,ItemContainerContents.EMPTY));
        return true;
    }
    public static int flags(ItemStack belt){var s=supply(belt);return s==null?0:s.flags;}
    public static int reserve(ItemStack belt){var s=supply(belt);return s==null?0:s.reserve;}
    public static int energy(ItemStack belt){var s=supply(belt);return s==null?0:Math.max(0,s.stored());}
    public static int capacity(ItemStack belt){var s=supply(belt);return s==null||s.stored()<0?0:PowerBatteryBlock.BASE_CAPACITY;}
    static void toggle(ItemStack belt,int bit){
        var s=supply(belt);
        if(s!=null&&bit>0&&bit<=WIND&&Integer.bitCount(bit)==1)belt.set(POWER.get(),new Supply(s.flags^bit,s.reserve,s.cell));
    }
    static void setReserve(ItemStack belt,int fe){
        var s=supply(belt);
        if(s!=null)belt.set(POWER.get(),new Supply(s.flags,Math.clamp(fe,0,PowerBatteryBlock.BASE_CAPACITY),s.cell));
    }

    public static boolean validBattery(ItemStack battery){return charge(battery)>=0;}
    private static int charge(ItemStack battery){
        if(battery.getCount()!=1||!battery.is(PowerContent.BATTERIES.getFirst().get().asItem()))return -1;
        var cargo=battery.get(FanModuleContent.CARGO.get());
        int allowed=(cargo==null?0:1)+(battery.has(DataComponents.CUSTOM_NAME)?1:0);
        if(battery.getComponentsPatch().size()!=allowed)return -1;
        if(cargo==null)return 0;
        var tag=cargo.copyTag();
        if(tag.size()!=1||!tag.contains("StoredEnergy",Tag.TAG_INT))return -1;
        int energy=tag.getInt("StoredEnergy");
        return energy<0||energy>PowerBatteryBlock.BASE_CAPACITY?-1:energy;
    }
    static boolean insert(ItemStack belt,ItemStack battery){
        var s=supply(belt);
        if(s==null||s.cell.getSlots()!=0||charge(battery)<0)return false;
        belt.set(POWER.get(),s.with(battery));
        return true;
    }
    static ItemStack eject(ItemStack belt){
        var s=supply(belt);
        if(s==null||s.stored()<0)return ItemStack.EMPTY;
        var result=s.cell.copyOne();
        belt.set(POWER.get(),new Supply(s.flags,s.reserve,ItemContainerContents.EMPTY));
        return result;
    }
    private static Supply paid(Supply s,int cost){
        int left=s.stored()-cost;
        if(cost<1||cost>RATE||left<s.reserve)throw new IllegalArgumentException("Invalid charging debit");
        var battery=s.cell.copyOne();
        if(left==0)battery.remove(FanModuleContent.CARGO.get());
        else {
            var data=new CompoundTag();
            data.putInt("StoredEnergy",left);
            battery.set(FanModuleContent.CARGO.get(),CustomData.of(data));
        }
        return s.with(battery);
    }

    private static final class Cursor {
        long lastTick=Long.MIN_VALUE;
        int next, group, last;
        String status="idle";
        ItemStack belt=ItemStack.EMPTY;
        CustomData snapshot;
        UUID id;
        CountedTableDrawer stock;

        // A bare belt has no live drawer. Decode a read-only view once per stock snapshot.
        CountedTableDrawer stock(ServerPlayer player){
            if(stock==null)stock=BeltContent.storage(BeltContent.read(belt),player.registryAccess());
            return stock;
        }

        UUID identify(ItemStack worn){
            if(worn!=belt||snapshot!=worn.get(DataComponents.CUSTOM_DATA)){
                stock=null;
                id=BeltContent.identify(worn);
                belt=worn;
                snapshot=belt.get(DataComponents.CUSTOM_DATA);
            }
            return id;
        }
    }
    // Server-thread only. Neither world saves nor item copies need to retain the scheduling cursor.
    private static final Map<ServerPlayer,Cursor> WEARERS=new WeakHashMap<>();
    private static final Set<UUID> USED=new HashSet<>();
    private static long budgetTick=Long.MIN_VALUE;
    static void clear(){WEARERS.clear();USED.clear();}
    static void forget(ServerPlayer player){WEARERS.remove(player);}
    static int lastTarget(ServerPlayer player){
        var c=WEARERS.get(player);
        return c!=null&&c.belt==BeltContent.worn(player)?c.last:0;
    }
    static String status(ServerPlayer player){
        var belt=BeltContent.worn(player);
        var s=supply(belt);
        if(s==null||!s.on(ENABLED))return "idle";
        int stored=s.stored();
        if(stored<0)return "missing";
        if(stored<=s.reserve)return "reserve";
        var c=WEARERS.get(player);
        return c==null||c.belt!=belt?"paused":c.status;
    }

    private static boolean active(ServerPlayer player,ItemStack belt){
        return player.isAlive()&&!player.isSpectator()&&!FoldGallery.inside(player)&&belt.getCount()==1&&BeltContent.worn(player)==belt
                &&BeltChargingCurios.activeBelt(player,belt);
    }
    private static boolean editing(ServerPlayer player,ItemStack item){
        return player.containerMenu instanceof ToolmakingMenu bench&&bench.equippedMode()&&bench.selectedTarget().stack(player)==item;
    }

    static void tick(ServerPlayer player){
        var belt=BeltContent.worn(player);
        var s=supply(belt);
        if(s==null||!s.on(ENABLED)||!active(player,belt))return;
        int budget=Math.min(RATE,s.stored()-s.reserve);
        if(budget<=0)return;
        var cursor=WEARERS.computeIfAbsent(player,p->new Cursor());
        long now=player.serverLevel().getServer().overworld().getGameTime();
        if(now==cursor.lastTick)return;
        cursor.lastTick=now;
        cursor.status="paused";
        if(!player.containerMenu.getCarried().isEmpty()||editing(player,belt))return;
        if(now!=budgetTick){USED.clear();budgetTick=now;}
        if(!USED.add(cursor.identify(belt)))return;
        var pulse=new Pulse(player,belt,s,cursor,budget);
        cursor.status=pulse.deliver()?"charging":"no_target";
    }

    private static boolean unlocked(ServerPlayer player,int index){
        for(var slot:player.containerMenu.slots){
            if(slot.container!=player.getInventory()||slot.getContainerSlot()!=index)continue;
            if(!slot.isActive()||!slot.mayPickup(player))return false;
            if(player.containerMenu instanceof StationPlayerMenu station&&station.playerInventory()!=null
                    &&station.playerInventory().locked(slot))return false;
        }
        return true;
    }

    /** At most one committed recipient per tick. Advance past that physical address, even for a partial fill. */
    private static final class Pulse {
        final ServerPlayer player;
        final ItemStack belt;
        final Supply source;
        final AbstractContainerMenu menu;
        final Cursor cursor;
        final int selected, budget;
        final CustomData snapshot;

        Pulse(ServerPlayer player,ItemStack belt,Supply source,Cursor cursor,int budget){
            this.player=player;this.belt=belt;this.source=source;this.cursor=cursor;this.budget=budget;
            menu=player.containerMenu;
            selected=player.getInventory().selected;
            snapshot=belt.get(DataComponents.CUSTOM_DATA);
        }

        boolean current(){
            return player.containerMenu==menu&&menu.getCarried().isEmpty()&&player.getInventory().selected==selected
                    &&active(player,belt)&&supply(belt)==source&&belt.get(DataComponents.CUSTOM_DATA)==snapshot
                    &&!editing(player,belt);
        }
        boolean deliver(){
            var accessories=source.on(CURIOS)?BeltChargingCurios.targets(player):List.<BeltChargingCurios.Target>of();
            int total=42+accessories.size();
            for(int i=0;i<total;i++){
                int slot=(cursor.next+i)%total;
                if(slot<41){
                    int group=slot==selected||slot==40?HANDS:slot<9?HOTBAR:slot<36?INVENTORY:ARMOR;
                    if(!source.on(group)||!equipment(slot,null))continue;
                }else if(slot==41){
                    if(!source.on(BELT)||!drawer())continue;
                }else if(!equipment(-1,accessories.get(slot-42)))continue;
                cursor.last=slot==selected||slot==40?HANDS:slot<9?HOTBAR:slot<36?INVENTORY:slot<40?ARMOR:slot==41?BELT:CURIOS;
                cursor.next=(slot+1)%total;
                player.getInventory().setChanged();
                return true;
            }
            return false;
        }

        boolean equipment(int index,BeltChargingCurios.Target accessory){
            var inventory=player.getInventory();
            var item=accessory==null?inventory.getItem(index):accessory.stack();
            if(item.isEmpty()||item==belt||editing(player,item)
                    ||(FlightHarness.active(player)&&item==FlightHarness.equipped(player))
                    ||(accessory==null&&!unlocked(player,index)))return false;
            var original=item.copy();
            var result=BeltChargingTarget.stage(item,budget,source.on(WIND));
            if(result==null||!current()||!ItemStack.matches(original,item)||editing(player,item))return false;
            var replacement=paid(source,result.cost());
            if(accessory!=null){
                if(!accessory.replace(item,result.stack()))return false;
            }else{
                if(inventory.getItem(index)!=item||!unlocked(player,index))return false;
                inventory.setItem(index,result.stack());
            }
            belt.set(POWER.get(),replacement);
            return true;
        }

        boolean drawer(){
            try{
                return checkStock(BeltWorkshop.live(player,belt));
            }catch(IllegalArgumentException invalidStock){
                // Missing optional item types or malformed stock must never cost FE or log a player out.
                return false;
            }
        }
        boolean checkStock(BeltWorkshop workshop){
            var table=workshop.table();
            if(!workshop.accessible(player)||table!=null&&!StorageTransfer.tableUnlocked(player,table))return false;
            long revision=table==null?0:table.revision();
            var drawer=table==null?cursor.stock(player):table.beltStorage();
            // Scan a bounded number of occupied addresses. Never charge a counted group's representative.
            int first=-1;
            for(int checked=0;checked<8;checked++){
                int i=drawer.nextOccupied(cursor.group);
                if(i<0)i=drawer.nextOccupied(0);
                if(i<0||i==first)break;
                if(first<0)first=i;
                cursor.group=i+1;
                if(table!=null&&drawer.count(i)<=table.protectedUnits(drawer.preview(i)))continue;
                var unit=drawer.withdraw(i,1,true);
                var result=BeltChargingTarget.stage(unit,budget,source.on(WIND));
                if(result==null||!BeltContent.fits(result.stack()))continue;
                // Work on a private copy only after finding a receiver. Splitting a counted
                // group may need a free address, and the charged group may already be full.
                var staged=drawer.resize(drawer.size());
                if(!ItemStack.matches(unit,staged.withdraw(i,1,false))||!staged.deposit(i,result.stack(),false).isEmpty())continue;
                var data=BeltContent.read(belt);
                data.put("Stock",staged.save(player.registryAccess()));
                if(!current()||!workshop.accessible(player)||workshop.table()!=table
                        ||table!=null&&(table.revision()!=revision||!StorageTransfer.tableUnlocked(player,table)))return false;
                var replacement=paid(source,result.cost());
                belt.set(POWER.get(),replacement);
                BeltContent.write(belt,data);
                return true;
            }
            return false;
        }
    }
}
