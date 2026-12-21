package dev.zythis.coppermine;

import com.google.gson.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;

/** A bounded, data-only circuit. Templates describe it; the server owns its inputs and effects. */
final class SurveySignals {
    enum Op { AND, OR, NOT, XOR, LATCH, TOGGLE, DELAY, SEQUENCE }
    record Input(String id, BlockPos offset) {}
    record Node(String id, Op op, List<String> inputs, int ticks) {}
    record Indicator(BlockPos offset, String signal) {}
    record Guard(ResourceLocation mob, BlockPos offset, String name) {}
    record Wave(int delay, List<Guard> guards) {}
    record Box(BlockPos min, BlockPos max) {
        boolean contains(BlockPos p) {
            return p.getX() >= min.getX() && p.getX() <= max.getX()
                && p.getY() >= min.getY() && p.getY() <= max.getY()
                && p.getZ() >= min.getZ() && p.getZ() <= max.getZ();
        }
        AABB at(BlockPos origin, Rotation rotation) {
            int x0=Integer.MAX_VALUE,y0=Integer.MAX_VALUE,z0=Integer.MAX_VALUE;
            int x1=Integer.MIN_VALUE,y1=Integer.MIN_VALUE,z1=Integer.MIN_VALUE;
            for (int x : new int[]{min.getX(),max.getX()}) for (int y : new int[]{min.getY(),max.getY()})
                for (int z : new int[]{min.getZ(),max.getZ()}) {
                    var p=origin.offset(new BlockPos(x,y,z).rotate(rotation));
                    x0=Math.min(x0,p.getX()); y0=Math.min(y0,p.getY()); z0=Math.min(z0,p.getZ());
                    x1=Math.max(x1,p.getX()); y1=Math.max(y1,p.getY()); z1=Math.max(z1,p.getZ());
                }
            return new AABB(x0,y0,z0,x1+1,y1+1,z1+1);
        }
        int volume() { return (max.getX()-min.getX()+1)*(max.getY()-min.getY()+1)*(max.getZ()-min.getZ()+1); }
    }
    record Definition(String id, String title, Box bounds, Box trigger, List<Input> inputs,
                      List<Node> nodes, String solution, List<Wave> waves, Box gate,
                      List<Indicator> indicators, BlockPos outlet, String json) {
        int guards() { return waves.stream().mapToInt(w->w.guards.size()).sum(); }
        int waveMask(int wave) {
            int start=0;
            for(int i=0;i<wave;i++)start+=waves.get(i).guards.size();
            return ((1<<waves.get(wave).guards.size())-1)<<start;
        }
        int firstSlot(int wave) {
            int first=0;for(int i=0;i<wave;i++)first+=waves.get(i).guards.size();return first;
        }
    }
    private static final Set<String> MOBS=Set.of("minecraft:zombie","minecraft:husk","minecraft:drowned",
        "minecraft:skeleton","minecraft:stray","minecraft:pillager","minecraft:vindicator","minecraft:blaze",
        "coppermine:rivet_goblin","coppermine:rivet_axeman","coppermine:ratchet_marksman","coppermine:slag_warden","coppermine:escapement_colossus");
    private SurveySignals() {}

    static Definition read(String text) {
        if(text==null||text.length()>32768)throw new IllegalArgumentException("Schematic exceeds its bounded size");
        JsonObject root=JsonParser.parseString(text).getAsJsonObject();
        if(integer(root,"schema")!=1)throw new IllegalArgumentException("Unsupported survey schematic revision");
        String id=string(root,"id"),title=string(root,"title");
        if(ResourceLocation.tryParse(id)==null||title.length()>64)throw new IllegalArgumentException("Invalid schematic identity");
        Box bounds=box(root.getAsJsonArray("bounds")),trigger=box(root.getAsJsonArray("trigger"));
        if(bounds.max.getY()-bounds.min.getY()>31||!bounds.contains(trigger.min)||!bounds.contains(trigger.max))
            throw new IllegalArgumentException("Trigger must fit inside the authored room");
        var inputs=new ArrayList<Input>();var names=new HashSet<String>();
        for(var entry:root.getAsJsonArray("inputs")) {
            var item=entry.getAsJsonObject();String key=key(item,"id");var at=point(item.getAsJsonArray("offset"));
            if(!names.add(key)||!bounds.contains(at))throw new IllegalArgumentException("Duplicate or misplaced signal source "+key);
            inputs.add(new Input(key,at));
        }
        if(inputs.isEmpty()||inputs.size()>8)throw new IllegalArgumentException("One to eight signal sources are supported");
        var unordered=new LinkedHashMap<String,Node>();
        for(var entry:root.getAsJsonArray("nodes")) {
            var item=entry.getAsJsonObject();String key=key(item,"id");
            if(!names.add(key))throw new IllegalArgumentException("Duplicate signal "+key);
            Op op=Op.valueOf(string(item,"op").toUpperCase(Locale.ROOT));var refs=new ArrayList<String>();
            for(var ref:item.getAsJsonArray("inputs"))refs.add(ref.getAsString());
            int ticks=item.has("ticks")?integer(item,"ticks"):0;
            if(refs.isEmpty()||refs.size()>8||new HashSet<>(refs).size()!=refs.size())throw new IllegalArgumentException("Invalid inputs for "+key);
            if(EnumSet.of(Op.NOT,Op.LATCH,Op.TOGGLE,Op.DELAY).contains(op)&&refs.size()!=1)
                throw new IllegalArgumentException(op+" requires one input");
            if(op==Op.DELAY&&(ticks<10||ticks>1200))throw new IllegalArgumentException("Delay must be 10 to 1200 loaded ticks");
            unordered.put(key,new Node(key,op,List.copyOf(refs),ticks));
        }
        if(unordered.isEmpty()||unordered.size()>32)throw new IllegalArgumentException("One to thirty-two logic nodes are supported");
        for(var node:unordered.values())for(var ref:node.inputs)if(!names.contains(ref))throw new IllegalArgumentException("Unknown signal "+ref);
        var sorted=new ArrayList<Node>();var visited=new HashSet<String>();var visiting=new HashSet<String>();
        for(var key:unordered.keySet())sort(key,unordered,visited,visiting,sorted);
        String solution=string(root,"solution");if(!names.contains(solution))throw new IllegalArgumentException("Missing solution signal");
        var waves=new ArrayList<Wave>();int guards=0;
        for(var entry:root.getAsJsonArray("waves")) {
            var item=entry.getAsJsonObject();int delay=integer(item,"delay");
            if(delay<20||delay>200)throw new IllegalArgumentException("Wave warning must last 20 to 200 ticks");
            var roster=new ArrayList<Guard>();
            for(var entity:item.getAsJsonArray("guards")) {
                var guard=entity.getAsJsonObject();String mob=string(guard,"mob");var at=point(guard.getAsJsonArray("offset"));
                String name=guard.has("name")?string(guard,"name"):"";
                if(!MOBS.contains(mob)||!bounds.contains(at)||name.length()>64)throw new IllegalArgumentException("Invalid guardian anchor or type");
                roster.add(new Guard(ResourceLocation.parse(mob),at,name));
            }
            if(roster.isEmpty()||roster.size()>4)throw new IllegalArgumentException("Each wave requires one to four guardians");
            guards+=roster.size();waves.add(new Wave(delay,List.copyOf(roster)));
        }
        if(waves.isEmpty()||waves.size()>4||guards>12)throw new IllegalArgumentException("Encounter exceeds its finite roster");
        var gateObject=root.getAsJsonObject("gate");var gate=new Box(point(gateObject.getAsJsonArray("min")),point(gateObject.getAsJsonArray("max")));
        valid(gate);if(gate.volume()>48||!bounds.contains(gate.min)||!bounds.contains(gate.max))throw new IllegalArgumentException("Gate exceeds its reserved room bounds");
        var indicators=new ArrayList<Indicator>();
        for(var entry:root.getAsJsonArray("indicators")) {
            var item=entry.getAsJsonObject();var at=point(item.getAsJsonArray("offset"));String signal=string(item,"signal");
            if(!bounds.contains(at)||!names.contains(signal))throw new IllegalArgumentException("Invalid indicator binding");
            indicators.add(new Indicator(at,signal));
        }
        if(indicators.size()>16)throw new IllegalArgumentException("Too many indicators");
        var outlet=point(root.getAsJsonArray("outlet"));if(!bounds.contains(outlet))throw new IllegalArgumentException("Outlet is outside room");
        return new Definition(id,title,bounds,trigger,List.copyOf(inputs),List.copyOf(sorted),solution,List.copyOf(waves),gate,List.copyOf(indicators),outlet,text);
    }
    private static void sort(String id,Map<String,Node> nodes,Set<String> done,Set<String> active,List<Node> ordered) {
        if(done.contains(id)||!nodes.containsKey(id))return;
        if(!active.add(id))throw new IllegalArgumentException("Cyclic signal graph at "+id);
        for(var input:nodes.get(id).inputs)sort(input,nodes,done,active,ordered);
        active.remove(id);done.add(id);ordered.add(nodes.get(id));
    }
    private static String string(JsonObject obj,String key) { return obj.get(key).getAsString(); }
    private static int integer(JsonObject obj,String key) { return integer(obj.get(key)); }
    private static int integer(JsonElement value) {
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())
            throw new IllegalArgumentException("Expected an integer");
        try { return value.getAsBigDecimal().intValueExact(); }
        catch(ArithmeticException error) { throw new IllegalArgumentException("Expected a bounded integer",error); }
    }
    private static String key(JsonObject obj,String name) {
        String value=string(obj,name);if(!value.matches("[a-z][a-z0-9_]{0,47}"))throw new IllegalArgumentException("Invalid signal name");return value;
    }
    private static BlockPos point(JsonArray values) {
        if(values==null||values.size()!=3)throw new IllegalArgumentException("Expected a three-coordinate anchor");
        int x=integer(values.get(0)),y=integer(values.get(1)),z=integer(values.get(2));
        if(x< -64||x>64||y< -64||y>64||z< -64||z>64)throw new IllegalArgumentException("Anchor outside bounded template");
        return new BlockPos(x,y,z);
    }
    private static Box box(JsonArray v) {
        if(v==null||v.size()!=6)throw new IllegalArgumentException("Expected six bounds coordinates");
        var a=new JsonArray();var b=new JsonArray();for(int i=0;i<3;i++){a.add(v.get(i));b.add(v.get(i+3));}
        var result=new Box(point(a),point(b));valid(result);return result;
    }
    private static void valid(Box box) {
        if(box.min.getX()>box.max.getX()||box.min.getY()>box.max.getY()||box.min.getZ()>box.max.getZ()
            ||box.max.getX()-box.min.getX()>64||box.max.getZ()-box.min.getZ()>64)
            throw new IllegalArgumentException("Invalid bounded volume");
    }

    /** Edge history and state are saved together; a held source never becomes a new pulse after reload. */
    static Map<String,Boolean> evaluate(Definition def,Set<String> powered,CompoundTag state,int elapsed) {
        var values=new LinkedHashMap<String,Boolean>();var previous=state.getCompound("Previous");
        var memory=Copperline.child(state,"Memory");var counters=Copperline.child(state,"Counters");
        for(var input:def.inputs)values.put(input.id,powered.contains(input.id));
        for(var node:def.nodes) {
            var levels=node.inputs.stream().map(key->values.getOrDefault(key,false)).toList();
            boolean on=levels.getFirst();boolean edge=on&&!previous.getBoolean(node.inputs.getFirst());
            boolean result=switch(node.op) {
                case AND -> levels.stream().allMatch(Boolean::booleanValue);
                case OR -> levels.stream().anyMatch(Boolean::booleanValue);
                case NOT -> !on;
                case XOR -> levels.stream().filter(Boolean::booleanValue).count()%2==1;
                case LATCH -> { boolean held=memory.getBoolean(node.id)||on;memory.putBoolean(node.id,held);yield held; }
                case TOGGLE -> { boolean held=memory.getBoolean(node.id)^edge;memory.putBoolean(node.id,held);yield held; }
                case DELAY -> {
                    int ticks=on?Math.min(node.ticks,Math.max(0,counters.getInt(node.id))+Math.clamp(elapsed,0,20)):0;
                    counters.putInt(node.id,ticks);yield ticks>=node.ticks;
                }
                case SEQUENCE -> {
                    int progress=Math.clamp(counters.getInt(node.id),0,node.inputs.size());
                    if(progress<node.inputs.size()) {
                        var edges=new ArrayList<Integer>();
                        for(int i=0;i<node.inputs.size();i++)if(levels.get(i)&&!previous.getBoolean(node.inputs.get(i)))edges.add(i);
                        if(!edges.isEmpty())progress=edges.size()==1?(edges.getFirst()==progress?progress+1:edges.getFirst()==0?1:0):0;
                        counters.putInt(node.id,progress);
                    }
                    yield progress==node.inputs.size();
                }
            };
            values.put(node.id,result);
        }
        var next=new CompoundTag();values.forEach(next::putBoolean);state.put("Previous",next);
        return values;
    }
}
