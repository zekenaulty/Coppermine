package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ReturnFreightGameTests {
    @GameTest(template="test_room", timeoutTicks=120)
    public static void eitherEndMaySendFirst(GameTestHelper h) {
        var l=h.getLevel();
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"FreightWitness"));
        var home=h.absolutePos(new BlockPos(2,2,2)); var far=home.south(112);
        l.getChunkAt(far);
        CopperlineGameTests.station(l,home); CopperlineGameTests.station(l,far);
        try {
            CopperlineGameTests.use(p,home,Items.COPPER_INGOT,1);
            CopperlineGameTests.use(p,far,Items.COPPER_INGOT,1);
            var d=Copperline.data(p);
            // This scenario starts with a tuned line. The longer gameplay test actually earns both gates.
            Copperline.record(p,Copperline.AGE); Copperline.record(p,Copperline.TUNED); d.putBoolean("attuned",true);
            var a=(BarrelBlockEntity)l.getBlockEntity(home); var b=(BarrelBlockEntity)l.getBlockEntity(far);
            b.setItem(0,new ItemStack(Items.CARROT,12));
            CopperlineGameTests.use(p,far,Items.REDSTONE,1);
            h.assertTrue("field".equals(d.getString("firstDirection")) && "provisions".equals(d.getString("firstCargoKind"))
                    && a.countItem(Items.CARROT)==8 && !Copperline.has(p,Copperline.RETURN_FREIGHT),"wrong first direction or cargo class");
            // Both display names can be identical. The immutable role key still identifies the return.
            p.setPos(home.getX()+.5,home.getY(),home.getZ()+1); Copperline.nameStation(p,"home","Mile End");
            p.setPos(far.getX()+.5,far.getY(),far.getZ()+1); Copperline.nameStation(p,"field","Mile End");
            CopperlineGameTests.use(p,far,Items.REDSTONE,1);
            h.assertTrue(a.countItem(Items.CARROT)==12 && !Copperline.has(p,Copperline.RETURN_FREIGHT),"two outbound loads counted as a return");
            for(int i=0;i<b.getContainerSize();i++)b.setItem(i,new ItemStack(Items.STONE,64));
            h.assertTrue(CopperlineGameTests.use(p,home,Items.REDSTONE,1)==1 && !Copperline.has(p,Copperline.RETURN_FREIGHT),
                    "failed reverse transfer spent dust or earned a stamp");
            b.clearContent();
            CopperlineGameTests.use(p,home,Items.REDSTONE,1);
            h.assertTrue(b.countItem(Items.CARROT)==8 && a.countItem(Items.CARROT)==4 && Copperline.has(p,Copperline.RETURN_FREIGHT),
                    "same ordinary cargo on a genuine reverse leg failed");
            String book=String.join(" ",Journal.content(p).pages().stream().map(page->page.raw().getString()).toList());
            h.assertTrue(book.contains("Provisions on the first ticket") && book.contains("Both freight columns"),
                    "personal journal omitted the actual first cargo category or return stamp");
            h.assertTrue("8 × Carrot".equals(d.getString("firstCargo")) && "field".equals(d.getString("firstDirection")),
                    "later loads rewrote the first receipt");

            var old=new CompoundTag(); old.putString("firstFrom","Mile End"); old.putString("firstTo","Mile End");
            old.putLong("firstDestination",home.asLong());
            h.assertTrue(Copperline.isReturnLeg(old,"home","field",home,far) && old.getString("firstDirection").equals("field"),
                    "old receipt's measured first destination was not recognized");
            var relocated=new CompoundTag(); relocated.putLong("firstDestination",home.west(999).asLong());
            h.assertTrue(!Copperline.isReturnLeg(relocated,"field","home",far,home)
                    && !Copperline.isReturnLeg(relocated,"field","home",far,home)
                    && Copperline.isReturnLeg(relocated,"home","field",home,far),"unknown old direction needs an observed pair");
        } finally {
            l.setBlockAndUpdate(far.above(),Blocks.AIR.defaultBlockState()); l.setBlockAndUpdate(far,Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }
}
