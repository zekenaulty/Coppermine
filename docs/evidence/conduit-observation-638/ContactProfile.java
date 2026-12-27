package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Arrays;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Scratch testmod only. No gameplay registry, UI or save hooks. */
@EventBusSubscriber(modid = "coppermine")
public final class ContactProfile {
    static final BlockPos START = new BlockPos(3, 91, 3);
    static final int WARM = 40, SAMPLE = 200, FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    static final com.sun.management.ThreadMXBean MX = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    static final Path OUTPUT = Path.of("contacts.csv");
    record Run(ConduitDomain domain, int nodes, int rules, String mode, int watches) {}
    static final ArrayDeque<Run> QUEUE = new ArrayDeque<>();
    static final StringBuilder CSV = new StringBuilder(1 << 20);
    static final int[] delivered = new int[16];
    static Run run;
    static int tick, built, walks, visits, probes, commits, initial, beforeA, beforeB;
    static long start, bytes, cpu, routeNs, routeStart, pullStart, pullNs, pullBytes, alloc;
    static CopperlineConduitEntity pull, left, right;
    static Vessel source, a, b;
    static boolean measuring;

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("contacts").requires(s -> s.hasPermission(4)).executes(c -> {
            var l = c.getSource().getServer().overworld();
            if (!l.getServer().isDedicatedServer() || l.getSeed() != 637639 || run != null || Files.exists(OUTPUT)
                    || !l.getServer().getPlayerList().getPlayers().isEmpty()
                    || !Files.isRegularFile(Path.of(".mcbotty-disposable"))
                    || !Files.isRegularFile(Path.of("contact-disposable-ok"))) throw new IllegalStateException("Requires fresh fixture");
            for (var pos : BlockPos.betweenClosed(START.west().north(), START.offset(15, 1, 15)))
                if (!l.hasChunkAt(pos) || !l.isEmptyBlock(pos)) throw new IllegalStateException("Need loaded air at " + pos);
            CSV.append("domain,nodes,rules,mode,watches,tick,time,ns,cpu,alloc,pullNs,pullBytes,routeNs,walks,visits,probes,commits,out,a,b,byRule\n");
            for (var d : new ConduitDomain[]{ConduitDomain.ITEM, ConduitDomain.FLUID}) {
                for (int n : new int[]{12,184}) {
                    for (int r : new int[]{1,2,4,8,16}) {
                        for (String mode : new String[]{"whole","split","empty","full","copies"}) {
                            if (r != 1 && r != 16 && !mode.equals("whole")) continue;
                            if (r == 1 && mode.equals("copies")) continue;
                            QUEUE.add(new Run(d,n,r,mode,0));
                        }
                    }
                }
            }
            for(int n:new int[]{12,184}) {
                for(int rules:new int[]{1,16}) {
                    for (String mode:new String[]{"empty","full","whole","split"}) {
                        for(int count:new int[]{1,16})QUEUE.add(new Run(ConduitDomain.ITEM,n,rules,mode,count));
                    }
                }
            }
            int ticks = QUEUE.size() * (WARM + SAMPLE);
            next(l);
            c.getSource().sendSuccess(() -> Component.literal("CONTACTS started " + ticks), false);
            return 1;
        }));
    }

    static boolean mode(String m) { return run.mode.equals(m); }
    static boolean item() { return run.domain == ConduitDomain.ITEM; }
    static BlockPos node(int i) { return START.offset(i % 16, 0, i / 16); }

    record Vessel(BlockPos at, ChestBlockEntity chest, ChestBlockEntity extra, RefineryFluidPool pool) {
        static Vessel place(ServerLevel l, BlockPos at, boolean debit) {
            if (!item()) {
                l.setBlock(at, ProjectTableContent.BLOCK.get().defaultBlockState(), FLAGS);
                var table = (ProjectTableEntity) l.getBlockEntity(at);
                var pool = table.fluidPool();
                if (pool.installTanks(new ItemStack(AllBlocks.FLUID_TANK.get().asItem(),32),32) != 32
                        || l.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP) == null)
                    throw new IllegalStateException("Need 32 tanks");
                return new Vessel(at,null,null,pool);
            }
            var state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.WEST);
            l.setBlock(at,state.setValue(ChestBlock.TYPE,debit ? ChestType.LEFT : ChestType.SINGLE),FLAGS);
            if (debit) l.setBlock(at.north(),state.setValue(ChestBlock.TYPE,ChestType.RIGHT),FLAGS);
            var handler = l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.EAST);
            if (handler == null || handler.getSlots() != (debit?54:27)) throw new IllegalStateException("Chest size");
            return new Vessel(at,(ChestBlockEntity)l.getBlockEntity(at),debit?(ChestBlockEntity)l.getBlockEntity(at.north()):null,null);
        }

        int total() {
            if (pool != null) return pool.usedVolume();
            int sum=0;
            for (int i=0;i<27;i++) sum+=chest.getItem(i).getCount()+(extra==null?0:extra.getItem(i).getCount());
            return sum;
        }
        void inject(int amount, boolean split) {
            if (pool == null) {
                for (int slot=0;slot<(extra==null?27:54);slot++) {
                    int n=Math.min(split?32:64,amount);
                    (slot<27?chest:extra).setItem(slot%27,n==0?ItemStack.EMPTY:new ItemStack(Items.IRON_INGOT,n));
                    amount-=n;
                }
                if (amount!=0) throw new IllegalStateException("Excess items");
            } else {
                while (!pool.isEmpty()) if (pool.drain(Integer.MAX_VALUE, EXECUTE).isEmpty()) throw new IllegalStateException("Cannot clear");
                int lava=split?amount/2:0;
                if (amount>0) pool.fill(new FluidStack(Fluids.WATER,amount-lava),EXECUTE);
                if (lava>0) pool.fill(new FluidStack(Fluids.LAVA,lava),EXECUTE);
                if (total()!=amount) throw new IllegalStateException("Excess fluid");
            }
        }

        void clear(ServerLevel l) {
            inject(0,false);
            l.setBlock(at,Blocks.AIR.defaultBlockState(),FLAGS|Block.UPDATE_SUPPRESS_DROPS);
            if (extra!=null) l.setBlock(at.north(),Blocks.AIR.defaultBlockState(),FLAGS|Block.UPDATE_SUPPRESS_DROPS);
        }
    }

    static void next(ServerLevel l) {
        for(var view:views) {
            var state=view.read(l);
            int n=state.ticks()/5;
            for(var f:state.sources()) {
                boolean flowing=mode("whole")||mode("split");
                if(f.pulses()<n||f.pulses()>n+1||f.limit()!=64*f.pulses()
                        ||f.accepted()+f.elsewhere()!=(flowing?64*f.pulses():0)
                        ||f.fullPulses()!=(flowing?f.pulses():0)
                        ||f.empty()!=(mode("empty")?f.pulses():0))
                    throw new IllegalStateException("Window disagreed "+state);
            }
            view.close();
        }
        views.clear();
        run = QUEUE.poll();
        if (run==null) {
            try { Files.writeString(OUTPUT,CSV,StandardOpenOption.CREATE_NEW); }
            catch (java.io.IOException e) { throw new IllegalStateException(e); }
            System.out.println("CONTACTS finished");
            return;
        }
        tick=-WARM;
        if (built>0) {
            source.clear(l);a.clear(l);b.clear(l);
            for(int i=0;i<built;i++) l.setBlock(node(i),Blocks.AIR.defaultBlockState(),FLAGS);
        }
        System.out.println("CONTACTS " +run);
        built=run.nodes;
        for(int i=0;i<built;i++) l.setBlock(node(i),SolarThermalContent.CONDUIT.get().defaultBlockState(),FLAGS);
        pull=(CopperlineConduitEntity) l.getBlockEntity(START);
        left=(CopperlineConduitEntity) l.getBlockEntity(node(6));
        right=(CopperlineConduitEntity) l.getBlockEntity(node(11));
        source=Vessel.place(l,START.west(),true);
        a=Vessel.place(l,left.getBlockPos().above(),false);
        b=Vessel.place(l,right.getBlockPos().north(),false);
        for (int i=0;i<run.rules;i++) {
            var p=pull.rule(run.domain,Direction.WEST,Direction.EAST,i);
            p.extract=true;p.extractChannel=mode("copies")?0:i;
            p.control=ConduitPort.Control.ALWAYS;p.speed=ConduitPort.speeds(run.domain)-1;
            if (i==0||!mode("copies")) {
                left.rule(run.domain,Direction.UP,Direction.DOWN,i).insert=true;
                right.rule(run.domain,Direction.NORTH,Direction.SOUTH,i).insert=true;
            }
        }
        left.portsChanged();right.portsChanged();pull.portsChanged();
    }

    static final java.util.List<ConduitObservation.Window> views=new java.util.ArrayList<>();
    @SubscribeEvent
    public static void pre(ServerTickEvent.Pre e) {
        if (run==null) return;
        int supply = item()?run.rules*64:Math.min(256000,run.rules*20000);
        source.inject(mode("empty")?0:supply,mode("split"));
        a.inject(mode("full")?(item()?1728:256000):0,false);
        b.inject(mode("full")?(item()?1728:256000):0,false);
        initial=source.total();beforeA=a.total();beforeB=b.total();
        if(tick==0 && run.watches>0) {
            var l=e.getServer().overworld();
            var sources=new java.util.ArrayList<ConduitObservation.Endpoint>();
            for(int i=0;i<run.rules;i++) sources.add(new ConduitObservation.Endpoint(
                    START,Direction.WEST,Direction.EAST,i,i));
            for(int i=0;i<run.watches;i++) {
                int key=i%run.rules;
                var receiver=new ConduitObservation.Endpoint(left.getBlockPos(),Direction.UP,Direction.DOWN,key,key);
                var view=ConduitObservation.watch(l,receiver,sources,SAMPLE);
                if(view==null)throw new IllegalStateException("Missing view");
                views.add(view);
            }
        }
        Arrays.fill(delivered,0);
        probes=walks=visits=commits=0;
        pullNs=alloc=routeNs=0;
        measuring=true;
        bytes=MX.getCurrentThreadAllocatedBytes();
        cpu=MX.getCurrentThreadCpuTime();
        start=System.nanoTime();
    }

    static void begin(CopperlineConduitEntity be) {
        if (!measuring||be!=pull)return;
        pullStart=System.nanoTime();pullBytes=MX.getCurrentThreadAllocatedBytes();
    }
    static void end(CopperlineConduitEntity be) {
        if (!measuring||be!=pull)return;
        pullNs=System.nanoTime()-pullStart;alloc=MX.getCurrentThreadAllocatedBytes()-pullBytes;
    }
    static void route() { routeStart=System.nanoTime();walks++; }
    static String vector(){
        var v=new StringBuilder();
        for(int i=0;i<run.rules;i++) { if(i>0)v.append('/'); v.append(delivered[i]); }
        return v.toString();
    }
    @SubscribeEvent
    public static void post(ServerTickEvent.Post e){
        if(!measuring)return;
        long ns=System.nanoTime()-start, cpuNs=MX.getCurrentThreadCpuTime()-cpu, allocated=MX.getCurrentThreadAllocatedBytes()-bytes;
        measuring=false;
        int out=initial-source.total(), da=a.total()-beforeA, db=b.total()-beforeB;
        if (out!=da+db || out!=Arrays.stream(delivered).sum() || da<0 || db<0) throw new IllegalStateException("Imbalance "+run);
        if(tick>=0) CSV.append(run.domain+","+run.nodes+","+run.rules+","+run.mode+","+run.watches+","+tick+","+
                e.getServer().overworld().getGameTime()+","+ns+","+cpuNs+","+allocated+","+pullNs+","+alloc+","+routeNs+","+
                walks+","+visits+","+probes+","+commits+","+out+","+da+","+db+","+vector()+"\n");
        if(++tick==SAMPLE)next(e.getServer().overworld());
    }
}
