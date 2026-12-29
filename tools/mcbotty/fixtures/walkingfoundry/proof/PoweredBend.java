package qa.walkingfoundry;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import io.netty.channel.embedded.EmbeddedChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PoweredBend {
    private static final BlockPos AT = new BlockPos(9, 100, 7);
    private static final BlockPos MOTOR = AT.north(2).west();
    private static final UUID OWNER = UUID.fromString("00000000-0000-4000-8000-000000000613");
    private final GameTestHelper h;
    private final ServerLevel level;
    private final String stage;
    private final ServerPlayer pilot;
    private final WalkingPilot.Crossing c;
    private String last;
    private boolean cut, savedBend;
    private long started;

    @GameTest(template = "test_room", batch = "poweredBend613", timeoutTicks = 600)
    public static void poweredBend613(GameTestHelper h) throws Exception {
        var test = new PoweredBend(h, Files.readString(Path.of("bend-stage")).strip());
        h.runAfterDelay(30, test::begin);
    }

    private PoweredBend(GameTestHelper h, String stage) {
        this.h = h;
        this.stage = stage;
        level = h.getLevel();
        var server = level.getServer();
        var info = ClientInformation.createDefault();
        var profile = new GameProfile(OWNER, "BendPilot");
        pilot = new ServerPlayer(server, level, profile, info);
        var wire = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(wire);
        NetworkRegistry.configureMockConnection(wire);
        server.getPlayerList().placeNewPlayer(wire, pilot, new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE));
        pilot.setGameMode(GameType.SURVIVAL);
        pilot.teleportTo(12.5, 101, 3.5);
        c = WalkingPilot.Crossing.of(level);
    }

    private void frame(BlockPos at, String tag) {
        var tray = new GlowItemFrame(level, at, Direction.UP);
        var nbt = tray.saveWithoutId(new CompoundTag());
        nbt.putBoolean("Fixed", true);
        tray.load(nbt);
        tray.addTag(tag);
        if (tag.equals("Feed")) tray.setItem(new ItemStack(Items.COPPER_INGOT), false);
        h.assertTrue(level.addFreshEntity(tray), "frame placement");
    }

    private void motor(int rpm) {
        level.setBlockAndUpdate(MOTOR, AllBlocks.CREATIVE_MOTOR.getDefaultState()
                .setValue(BlockStateProperties.FACING, Direction.EAST));
        ((CreativeMotorBlockEntity) level.getBlockEntity(MOTOR)).generatedSpeed.setValue(rpm);
    }

    private void build() {
        h.assertTrue(c.owner == null && !c.invalid, "expected fresh world");
        for (var pos : BlockPos.betweenClosed(AT.offset(-1, -2, -4), AT.offset(20, 4, 5)))
            h.assertTrue(level.isEmptyBlock(pos), "occupied fixture");
        // Empty the disposable test player's starter kit before introducing stock. Never on reload.
        pilot.getInventory().clearContent();
        level.setBlockAndUpdate(AT.offset(3, 0, -4), Blocks.STONE.defaultBlockState());
        for (int i : new int[]{0, 16})
            level.setBlockAndUpdate(AT.east(i).below(2), Blocks.LODESTONE.defaultBlockState());
        String[] rows = {"G+...", ".=...", ".P==.", "._.=.", "._.R."};
        for (int z = 0; z < 5; z++) for (int x = 0; x < 5; x++) {
            var block = switch (rows[z].charAt(x)) {
                case 'G' -> Blocks.GOLD_BLOCK;
                case '+' -> Blocks.GREEN_CONCRETE;
                case '=' -> Blocks.WHITE_CONCRETE;
                case 'P' -> Blocks.WAXED_COPPER_BLOCK;
                case 'R' -> Blocks.RED_CONCRETE;
                case '_' -> Blocks.AIR;
                default -> Blocks.SPRUCE_PLANKS;
            };
            level.setBlockAndUpdate(AT.offset(x, 0, z), block.defaultBlockState());
        }
        for (int i = 1; i <= 3; i++) {
            level.setBlockAndUpdate(AT.offset(0, i, 2), Blocks.IRON_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(AT.offset(2, i, 3), (i == 2 ? Blocks.WHITE_WOOL : Blocks.ORANGE_CONCRETE).defaultBlockState());
        }
        level.setBlockAndUpdate(AT.offset(1, 3, 2), Blocks.IRON_BLOCK.defaultBlockState());
        for (var pos : new BlockPos[]{AT.offset(1, 0, -1), AT.offset(13, 0, 5), AT.offset(15, 0, 5)})
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        frame(AT.offset(1, 1, -1), "Feed");
        frame(AT.offset(1, 1, 0), "Carrier");
        frame(AT.offset(13, 1, 5), "Straight");
        frame(AT.offset(15, 1, 5), "Bent");
        for (int i = 1; i <= 17; i++)
            level.setBlockAndUpdate(MOTOR.east(i), AllBlocks.GANTRY_SHAFT.getDefaultState()
                    .setValue(BlockStateProperties.FACING, Direction.EAST));
        motor(-64);
    }

    private int command(String op) {
        try {
            var source = pilot.createCommandSourceStack().withSource(level.getServer());
            return level.getServer().getCommands().getDispatcher().execute("walk719 " + op, source);
        } catch (Exception e) {
            throw new IllegalStateException(op, e);
        }
    }

    private void begin() {
        if (stage.equals("bend")) {
            build();
            h.runAfterDelay(15, () -> {
                h.assertTrue(command("gantry 9 100 7") == 1 && c.press.bend(), "bind " + c.report());
                h.assertTrue(command("advance") == 0, "unpowered advance");
                drive();
            });
            return;
        }
        h.assertTrue(!c.invalid && OWNER.equals(c.owner) && c.drive != null && !c.drive.running(), "automatic resumption or lost binding");
        trace();
        switch (stage) {
            case "wait" -> {
                h.assertTrue(c.pose == 4 && c.press.phase() == PressRun.Phase.PRESSED, "lost bend");
                drive();
            }
            case "lag" -> {
                refuse("broken tray path");
                h.succeed();
            }
            case "land" -> {
                refuse("receiver full");
                var old = tray(c.press.straight());
                var chosen = tray(c.press.bent());
                h.assertTrue(chosen.getItem().is(Items.EMERALD), "plug missing");
                chosen.setItem(ItemStack.EMPTY, false);
                h.assertTrue(command("drive") == 1, "clear receiver refused");
                // Same empty slots, opposite identities. Never divert or silently rebind.
                old.setPos(24.5, 101.03125, 12.5);
                chosen.setPos(22.5, 101.03125, 12.5);
                h.runAfterDelay(8, () -> {
                    trace();
                    h.assertTrue(c.drive.report().equals("held: replaced tray") && chosen.getItem().isEmpty()
                            && old.getItem().isEmpty() && c.pose == 12, "unloaded to changed outlet");
                    refuse("replaced tray");
                    old.setPos(22.5, 101.03125, 12.5);
                    chosen.setPos(24.5, 101.03125, 12.5);
                    drive();
                });
            }
            case "split", "stale" -> {
                refuse("wrong workpiece");
                h.runAfterDelay(12, () -> {
                    refuse("wrong workpiece");
                    h.succeed();
                });
            }
            case "away" -> {
                h.assertTrue(c.pose == 12 && c.press.phase() == PressRun.Phase.DELIVERED, "lost handoff");
                drive();
            }
            case "retry" -> {
                refuse("delivery complete");
                h.succeed();
            }
            default -> h.fail("unexpected stage");
        }
    }

    private void refuse(String expected) {
        var before = c.save(new CompoundTag(), level.registryAccess());
        try {
            c.drive.arm(pilot, c);
            h.fail("accepted " + expected);
        } catch (IllegalStateException blocked) {
            h.assertTrue(expected.equals(blocked.getMessage()), "unexpected hold: " + blocked.getMessage());
        }
        h.assertTrue(command("drive") == 0 && !c.drive.running()
                && before.equals(c.save(new CompoundTag(), level.registryAccess())), "changed receipt on refusal");
        System.out.println("BEND613 refused " + expected);
    }

    private void drive() {
        trace();
        started = h.getTick();
        h.assertTrue(command("drive") == 1, "refused drive " + c.report());
        h.runAfterDelay(1, this::observe);
    }

    private void saveReceipt() {
        // Cut this copy off after SavedData, before saving the corresponding chunks.
        // NeoForge writes via a sibling temp file. Leave the normal world dirty.
        h.assertTrue(c.isDirty(), "no new work to save");
        c.save(Path.of("receipt-first.dat").toAbsolutePath().toFile(), level.registryAccess());
        c.setDirty();
    }

    private GlowItemFrame tray(UUID id) {
        return (GlowItemFrame) level.getEntity(id);
    }

    private void trace() {
        var report = c.report();
        if (report.equals(last)) return;
        last = report;
        var run = c.press;
        var t = tray(run.carrier());
        System.out.println("BEND613 " + h.getTick() + " " + report + " | " + t.getPos().toShortString()
                + " | " + tray(run.feed()).getItem() + " / " + t.getItem()
                + " / " + tray(run.straight()).getItem() + " / " + tray(run.bent()).getItem());
    }

    private void observe() {
        trace();
        if (!cut && stage.equals("bend") && c.pose == 1) {
            h.assertTrue(h.getTick() - started == 16, "expected two 8-tick actions at -64 RPM");
            cut = true;
            tray(c.press.bent()).setItem(new ItemStack(Items.EMERALD), false);
            level.removeBlock(MOTOR, false);
            h.runAfterDelay(12, () -> {
                trace();
                h.assertTrue(c.pose == 1 && !c.drive.running() && tray(c.press.carrier()).getItem().is(Items.COPPER_INGOT), "power loss");
                motor(-128);
                h.runAfterDelay(10, this::drive);
            });
            return;
        }
        if (stage.equals("bend") && c.pose == 3 && !savedBend) {
            saveReceipt();
            savedBend = true;
        }
        if (stage.equals("bend") && c.pose == 4) {
            h.assertTrue(h.getTick() - started == 20 && c.drive.running(), "expected five 4-tick actions at -128 RPM");
            // End this JVM's test while still engaged, halfway around the mast.
            h.succeed();
            return;
        }
        if (stage.equals("wait") && !c.drive.running()) {
            h.assertTrue(c.pose == 12 && c.drive.report().equals("held: receiver full"), c.report());
            refuse("receiver full");
            h.succeed();
            return;
        }
        if (stage.equals("land") && c.press.phase() == PressRun.Phase.DELIVERED) {
            h.assertTrue(c.pose == 12, "expected aligned handoff");
            saveReceipt();
            h.assertTrue(command("stop") == 1, "stop");
            h.succeed();
            return;
        }
        if (stage.equals("away") && c.pose == 16) {
            refuse("delivery complete");
            h.succeed();
            return;
        }
        h.assertTrue(c.drive.running(), c.report());
        h.runAfterDelay(1, this::observe);
    }
}
