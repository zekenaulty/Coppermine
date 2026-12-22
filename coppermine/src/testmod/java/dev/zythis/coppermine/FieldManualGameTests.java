package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #386: every personal copy of Ada's field manual opens on use and carries the whole manual. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class FieldManualGameTests {
    /** A survival player whose connection records what the server sends, standing in for the client. */
    static final class Reader extends ServerPlayer {
        final List<Packet<?>> sent=new ArrayList<>();
        Reader(GameTestHelper h) {
            super(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),"ManualQA"),ClientInformation.createDefault());
            var wire=new Connection(PacketFlow.SERVERBOUND);new EmbeddedChannel(wire);
            connection=new ServerGamePacketListenerImpl(server,wire,this,CommonListenerCookie.createInitial(getGameProfile(),false)) {
                @Override public void send(Packet<?> packet){sent.add(packet);}
            };
            setGameMode(GameType.SURVIVAL);setShiftKeyDown(false);
        }
        List<InteractionHand> booksOpened() {
            var hands=new ArrayList<InteractionHand>();for(var packet:sent)collect(packet,hands);return hands;
        }
        private static void collect(Packet<?> packet,List<InteractionHand> hands) {
            if(packet instanceof ClientboundBundlePacket bundle)for(var nested:bundle.subPackets())collect(nested,hands);
            else if(packet instanceof ClientboundOpenBookPacket open)hands.add(open.getHand());
        }
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void everyPersonalCopyOfTheFieldManualOpensWithItsPages(GameTestHelper h) {
        var level=h.getLevel();var reader=new Reader(h);
        List<Component> expected=WorkshopManual.content().getPages(false);
        h.assertTrue(expected.size()>=30&&expected.getFirst().getString().startsWith("THE MILLWRIGHT"),
            "the manual's own text lost its pages: "+expected.size());
        for(var page:expected)h.assertTrue(!page.getString().isBlank(),"the manual has a blank page");

        // The lecterns hold a vanilla written book with the same text.
        h.assertTrue(pages(h,WorkshopManual.book(),"the lectern copy").equals(expected),"the lectern copy differs from the manual");

        // Starter copy: the Hub welcome grant and /coppermine guide both hand out this item through give().
        WorkshopManual.give(reader);
        var starter=find(h,reader);
        h.assertTrue(pages(h,starter,"the starter copy").equals(expected),"the starter copy differs from the manual");
        WorkshopManual.give(reader);
        h.assertTrue(count(reader)==1,"a second grant handed out another manual");
        read(h,reader,starter,InteractionHand.MAIN_HAND,"the starter copy");

        // The copy a player carries home survives a save and a trip over the network with every page.
        var saved=ItemStack.parse(level.registryAccess(),starter.save(level.registryAccess())).orElseThrow();
        h.assertTrue(pages(h,saved,"the saved copy").equals(expected),"a saved manual lost its pages");
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),level.registryAccess());
        ItemStack.STREAM_CODEC.encode(buf,starter);
        var synced=ItemStack.STREAM_CODEC.decode(buf);buf.release();
        h.assertTrue(pages(h,synced,"the synced copy").equals(expected),"the client's copy lost its pages");

        // The command gives a lost manual back.
        reader.getInventory().clearContent();
        h.assertTrue(level.getServer().getCommands().getDispatcher().getRoot().getChild(Copperline.COMMAND)!=null,"/"+Copperline.COMMAND+" is not registered");
        level.getServer().getCommands().performPrefixedCommand(reader.createCommandSourceStack(),Copperline.COMMAND+" guide");
        var guide=find(h,reader);
        read(h,reader,guide,InteractionHand.OFF_HAND,"the /"+Copperline.COMMAND+" guide copy");

        // A crafted replacement: book and copper ingot.
        var recipe=(CraftingRecipe)level.getRecipeManager().byKey(Copperline.id("workshop_manual")).orElseThrow().value();
        var grid=CraftingInput.of(2,1,List.of(new ItemStack(Items.BOOK),new ItemStack(Items.COPPER_INGOT)));
        h.assertTrue(recipe.matches(grid,level),"book and copper no longer craft the manual");
        var crafted=recipe.assemble(grid,level.registryAccess());
        h.assertTrue(crafted.is(HubContent.MANUAL.get())&&pages(h,crafted,"the crafted copy").equals(expected),"the crafted copy differs from the manual");
        read(h,reader,crafted,InteractionHand.MAIN_HAND,"the crafted copy");
        h.succeed();
    }

    /** Uses the copy through the server's own item-use path and expects the client to be told to open it in that hand. */
    private static void read(GameTestHelper h,Reader reader,ItemStack copy,InteractionHand hand,String what) {
        reader.getInventory().clearContent();
        var held=copy.copy();reader.setItemInHand(hand,held);reader.sent.clear();
        reader.gameMode.useItem(reader,h.getLevel(),held,hand);
        h.assertTrue(reader.booksOpened().equals(List.of(hand)),what+" did not open in the "+hand+": "+reader.booksOpened());
        h.assertTrue(reader.getItemInHand(hand).is(HubContent.MANUAL.get()),what+" left the "+hand+" when read");
        reader.setItemInHand(hand,ItemStack.EMPTY);
    }
    private static List<Component> pages(GameTestHelper h,ItemStack stack,String what) {
        WrittenBookContent content=stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        h.assertTrue(content!=null,what+" carries no pages");
        h.assertTrue("Millwright's Field Manual".equals(content.title().raw())&&"Ada Pike".equals(content.author()),what+" has the wrong title or author");
        return content.getPages(false);
    }
    private static ItemStack find(GameTestHelper h,ServerPlayer player) {
        var inv=player.getInventory();
        for(int i=0;i<inv.getContainerSize();i++)if(inv.getItem(i).is(HubContent.MANUAL.get()))return inv.getItem(i);
        throw new net.minecraft.gametest.framework.GameTestAssertException("no field manual was given");
    }
    private static int count(ServerPlayer player) {
        var inv=player.getInventory();int n=0;
        for(int i=0;i<inv.getContainerSize();i++)if(inv.getItem(i).is(HubContent.MANUAL.get()))n+=inv.getItem(i).getCount();
        return n;
    }
}
