package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbquests.quest.QuestObjectBase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.UUID;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class PostmarkGameTests {
    static boolean compass(ServerPlayer p, BlockPos at, boolean denied) {
        return compass(p, at, denied, new ItemStack(Items.COMPASS));
    }
    static boolean compass(ServerPlayer p, BlockPos at, boolean denied, ItemStack held) {
        p.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 1.2);
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        var click = new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, at,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        if (denied) click.setUseItem(TriState.FALSE);
        NeoForge.EVENT_BUS.post(click);
        return click.isCanceled();
    }

    @GameTest(template="test_room", timeoutTicks=120)
    public static void postmarkReadout(GameTestHelper h) {
        var l = h.getLevel();
        var p = CopperlineGameTests.actor(l, new GameProfile(UUID.randomUUID(), "PostReader"));
        var other = CopperlineGameTests.actor(l, new GameProfile(UUID.randomUUID(), "PostVisitor"));
        var copper = h.absolutePos(new BlockPos(2,2,2));
        var amethyst = copper.east(2);
        var later = copper.west();
        l.setBlockAndUpdate(copper, Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState());
        l.setBlockAndUpdate(amethyst, Blocks.BUDDING_AMETHYST.defaultBlockState());
        l.setBlockAndUpdate(later, Blocks.AMETHYST_BLOCK.defaultBlockState());
        compass(p, amethyst, true);
        h.assertTrue(!Copperline.has(p,"postmark/amethyst"), "denied use recorded a sample");
        compass(p, amethyst, false);
        h.assertTrue(Copperline.has(p,"postmark/amethyst") && !Copperline.has(p,Postmark.SIGNAL), "first mark was not independent");
        compass(p, later, false);
        compass(p, copper, false);
        // The same FTB decoder used for item rewards must retain the vanilla ID and custom display name.
        var stack = new CompoundTag();
        stack.putString("id","minecraft:compass"); stack.putInt("count",1);
        var components = new CompoundTag();
        components.putString("minecraft:custom_name", "{\"text\":\"Ada’s Survey Compass\",\"italic\":false}");
        stack.put("components",components);
        ItemStack reward = QuestObjectBase.itemOrMissingFromNBT(stack, l.registryAccess());
        h.assertTrue(reward.is(Items.COMPASS) && reward.getHoverName().getString().equals("Ada’s Survey Compass"),
                "FTB's 1.21.1 item decoder lost the survey compass identity/name");
        compass(other, copper, false, reward);
        h.assertTrue(!Copperline.has(other,Postmark.SIGNAL), "personal discovery leaked to another player");
        compass(other, amethyst, false);
        h.assertTrue(Copperline.has(p, Postmark.SIGNAL) && Copperline.has(other, Postmark.SIGNAL), "both orders must unlock the readout");
        h.assertTrue(!Copperline.has(p,Copperline.AGE) && p.getMainHandItem().is(Items.COMPASS)
                && l.getBlockState(amethyst).is(Blocks.BUDDING_AMETHYST), "survey spent a tool, sample, or advanced mandatory age");
        var pages = new ArrayList<Filterable<Component>>();
        Postmark.appendPages(p, pages);
        var record = String.join("\n", pages.stream().map(page -> page.raw().getString()).toList());
        h.assertTrue(pages.size()==2 && record.contains(Copperline.coords(amethyst)) && record.contains(Copperline.coords(copper))
                && !record.contains(Copperline.coords(later)), "journal lost the measured first readings");

        var home = copper.south(2);
        var far = home.north(112);
        CopperlineGameTests.station(l, home);
        try {
            // Set up this test endpoint in a loaded chunk, then register both stations through normal inspection.
            l.getChunkAt(far);
            CopperlineGameTests.station(l, far);
            CopperlineGameTests.use(p, home, Items.COPPER_INGOT,1);
            CopperlineGameTests.use(p, far, Items.COPPER_INGOT,1);
            var receiver = (BarrelBlockEntity) l.getBlockEntity(far);
            receiver.setItem(0,new ItemStack(Items.TORCH,5));
            h.assertTrue(compass(p,home,false), "compass click on owner's signed station did not activate readout");
            String signal = Postmark.diagnostic(p,Copperline.HOME);
            h.assertTrue(signal.contains("26 of 27 slots empty") && receiver.getItem(0).getCount()==5, "receiver report changed or miscounted its inventory");
            h.assertTrue(Postmark.diagnostic(p,Copperline.FIELD).contains("27 of 27 slots empty"), "reverse receiver query failed");
            compass(other, home, false);
            h.assertTrue(!Copperline.data(other).contains(Copperline.HOME), "compass signed someone else's station");
            // Model a recorded partner whose chunk is not in memory; do not generate a distant test chunk.
            var unknown = home.offset(1_000_000,0,0);
            h.assertTrue(!Postmark.loaded(l, unknown), "test expected a cold chunk");
            Copperline.data(p).putLong(Copperline.FIELD,unknown.asLong());
            String absent = Postmark.diagnostic(p,Copperline.HOME);
            h.assertTrue(absent.contains("Signal unknown") && !absent.contains("slots empty") && !Postmark.loaded(l,unknown),
                    "unloaded receiver leaked a capacity or was loaded");
        } finally {
            l.setBlockAndUpdate(far.above(), Blocks.AIR.defaultBlockState());
            l.setBlockAndUpdate(far, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }
}
