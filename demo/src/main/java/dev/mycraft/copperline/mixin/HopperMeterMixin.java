package dev.mycraft.copperline.mixin;

import dev.mycraft.copperline.KilnMeter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.function.BooleanSupplier;

/** Observe only the vanilla hopper's synchronous transfer. Player inventory clicks cannot count as transfers. */
@Mixin(HopperBlockEntity.class)
public abstract class HopperMeterMixin implements KilnMeter {
    @Unique private byte copperline$mode; // 0 undiscovered after load, 1 idle, 2 taking a sample
    @Unique private int copperline$outputBefore, copperline$chestBefore;
    @Unique private FurnaceBlockEntity copperline$furnace;
    @Unique private ChestBlockEntity copperline$chest;

    @Override public void copperline$startMeter() {copperline$mode=2;}

    @Inject(method="tryMoveItems",at=@At("HEAD"))
    private static void copperline$observeBefore(Level level,BlockPos pos,BlockState state,HopperBlockEntity hopper,
            BooleanSupplier pull,CallbackInfoReturnable<Boolean> ci) {
        var m=(HopperMeterMixin)(Object)hopper;
        if(m.copperline$mode==0)m.copperline$mode=(byte)(hopper.getPersistentData().getBoolean("CopperlineWatching")?2:1);
        if(m.copperline$mode!=2 || level.isClientSide)return;
        var d=hopper.getPersistentData();
        if (!(level.getBlockEntity(pos.above()) instanceof FurnaceBlockEntity f)
                || !(level.getBlockEntity(pos.below()) instanceof ChestBlockEntity c)
                || !d.getString("CopperlineBatch").equals(f.getPersistentData().getString("CopperlineBatch"))
                || !d.getString("CopperlineBatch").equals(c.getPersistentData().getString("CopperlineBatch"))) {
            m.copperline$mode=1;d.remove("CopperlineWatching");hopper.setChanged();return;
        }
        m.copperline$furnace=f;m.copperline$chest=c;
        m.copperline$outputBefore=f.getItem(2).is(Items.STONE)?f.getItem(2).getCount():0;
        m.copperline$chestBefore=c.countItem(Items.STONE);
    }

    @Inject(method="tryMoveItems",at=@At("RETURN"))
    private static void copperline$observeAfter(Level level,BlockPos pos,BlockState state,HopperBlockEntity hopper,
            BooleanSupplier pull,CallbackInfoReturnable<Boolean> ci) {
        var m=(HopperMeterMixin)(Object)hopper;
        if(m.copperline$furnace==null)return;
        var f=m.copperline$furnace;var c=m.copperline$chest;
        m.copperline$furnace=null;m.copperline$chest=null;
        if(!ci.getReturnValueZ()) return;
        int taken=m.copperline$outputBefore-(f.getItem(2).is(Items.STONE)?f.getItem(2).getCount():0);
        int sent=c.countItem(Items.STONE)-m.copperline$chestBefore;
        if(taken<=0&&sent<=0)return;
        var d=hopper.getPersistentData();
        // Vanilla pushes before pulling. Match outbound units only to previously observed furnace pulls.
        int pulled=d.getInt("CopperlinePulled"), delivered=d.getInt("CopperlineDelivered");
        delivered+=Math.min(Math.max(0,sent),Math.max(0,pulled-delivered));
        pulled+=Math.max(0,taken);
        d.putInt("CopperlinePulled",pulled);d.putInt("CopperlineDelivered",delivered);
        if(delivered>=d.getInt("CopperlineTarget")){d.remove("CopperlineWatching");m.copperline$mode=1;}
        hopper.setChanged();
    }
}

