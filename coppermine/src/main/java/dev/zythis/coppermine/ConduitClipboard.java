package dev.zythis.coppermine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Conduit settings copied and pasted with an Omni-Tool (#231). A clip holds port settings only: directions, channels,
 * redstone control, priorities, round robin, speed and the free sample filters, for the primary port and any block-face
 * rules. It never holds items, live signals or round-robin positions, and pasting never touches a conduit's cover,
 * casing, open or closed faces, remote link or carried domains, so a paste cannot change which networks exist.
 *
 * <p>A clip covers one face or every face, and one domain or every domain. A one-face clip pastes onto whichever face is
 * selected, turned so that its rules keep their places relative to the face: a rule for the top of a furnace beside the
 * north face still targets the furnace's top beside the east face. A clip of every face pastes face for face.
 *
 * <p>The clip lives on the Omni-Tool that copied it, so each tool carries its own. Copying and pasting go through
 * {@link #copy} and {@link #paste}, which a station network explorer can reuse for other targets.
 */
public final class ConduitClipboard {
    private ConduitClipboard() {}

    public enum Scope implements StringRepresentable {
        /** One face, one domain. */
        FACE_DOMAIN,
        /** One face, every domain. */
        FACE,
        /** Every face, one domain. */
        DOMAIN,
        /** Every face, every domain. */
        CONDUIT;

        public static final Codec<Scope> CODEC = StringRepresentable.fromEnum(Scope::values);
        public boolean oneFace() { return this == FACE_DOMAIN || this == FACE; }
        public boolean oneDomain() { return this == FACE_DOMAIN || this == DOMAIN; }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
        /** The scope chosen by the Copy button's modifiers: Shift widens to every domain, Ctrl to every face. */
        public static Scope of(boolean everyFace, boolean everyDomain) {
            return everyFace ? everyDomain ? CONDUIT : DOMAIN : everyDomain ? FACE : FACE_DOMAIN;
        }
    }

    /**
     * Copied settings. {@code face} is the face copied from, used only to turn a one-face clip; {@code domain} is the
     * domain of a one-domain clip. {@code ports} maps domain, then face, to a list of saved ports.
     */
    public record Clip(Scope scope, Direction face, ConduitDomain domain, CompoundTag ports) {
        public static final Codec<Clip> CODEC = RecordCodecBuilder.create(i -> i.group(
            Scope.CODEC.fieldOf("scope").forGetter(Clip::scope),
            Direction.CODEC.fieldOf("face").forGetter(Clip::face),
            ConduitDomain.CODEC.fieldOf("domain").forGetter(Clip::domain),
            CompoundTag.CODEC.fieldOf("ports").forGetter(Clip::ports)).apply(i, Clip::new));
        public static final StreamCodec<ByteBuf, Clip> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

        /** The domains it holds settings for. */
        public List<ConduitDomain> domains() {
            var out = new ArrayList<ConduitDomain>();
            for (var d : CopperlineConduitEntity.PORTS) if (ports.contains(d.getSerializedName())) out.add(d);
            return out;
        }
        /** How many ports it sets, rules included. */
        public int size() {
            int n = 0;
            for (var d : domains()) {
                var faces = ports.getCompound(d.getSerializedName());
                for (var key : faces.getAllKeys()) n += faces.getList(key, Tag.TAG_COMPOUND).size();
            }
            return n;
        }
    }

    /** What a paste did, or would do: ports set, ports that already matched, and rules left out for want of access. */
    public record Result(int changed, int unchanged, int skippedRules) {
        public boolean any() { return changed + unchanged > 0; }
    }

    /** Copies the scope's ports from a conduit. {@code face} and {@code domain} pick the face and domain a narrow scope keeps. */
    public static Clip copy(CopperlineConduitEntity conduit, Scope scope, Direction face, ConduitDomain domain, HolderLookup.Provider r) {
        var ports = new CompoundTag();
        for (var d : CopperlineConduitEntity.PORTS) {
            if (scope.oneDomain() && d != domain) continue;
            var faces = new CompoundTag();
            for (var arm : Direction.values()) {
                if (scope.oneFace() && arm != face) continue;
                var list = new ListTag();
                var routes = conduit.routes(d, arm);
                for (int i = 0; i < routes.size(); i++) {
                    var p = routes.get(i);
                    // The primary port always goes, so a paste can switch a configured face off; empty rules do not.
                    if (i > 0 && p.isDefault(r)) continue;
                    var t = p.save(r);
                    t.putString("Target", p.target.getName());
                    t.putInt("Rule", p.rule);
                    list.add(t);
                }
                faces.put(arm.getName(), list);
            }
            ports.put(d.getSerializedName(), faces);
        }
        return new Clip(scope, face, domain, ports);
    }

    /**
     * Pastes a clip. A one-face clip lands on {@code face}; any other lands face for face. Domains the conduit does not
     * carry are left alone. A face's block-face rules are replaced only where {@code mayConfigure} allows the block
     * beside it, as in the port screen; elsewhere the face keeps its own rules and the clip's are counted as skipped.
     * Nothing else on the conduit changes. With {@code apply} false it only counts.
     */
    public static Result paste(CopperlineConduitEntity conduit, Clip clip, Direction face, Predicate<Direction> mayConfigure,
                               HolderLookup.Provider r, boolean apply) {
        int changed = 0, unchanged = 0, skipped = 0;
        for (var d : clip.domains()) {
            if (!conduit.supportsDomain(d)) continue;
            var faces = clip.ports().getCompound(d.getSerializedName());
            for (var from : Direction.values()) {
                if (!faces.contains(from.getName())) continue;
                var to = clip.scope().oneFace() ? face : from;
                if (d == ConduitDomain.ITEM && (conduit.fitted(to) || conduit.nozzle(to.getOpposite())
                        || conduit.routes(d, to).stream().anyMatch(ConduitPort::precisionBusy))) {
                    skipped++;
                    continue;
                }
                var entries = faces.getList(from.getName(), Tag.TAG_COMPOUND);
                boolean rules = mayConfigure.test(to);
                var routes = conduit.routes(d, to);
                // Compare what the face holds now with what it would hold, port by port.
                var before = new ArrayList<CompoundTag>();
                for (int i = 0; i < routes.size(); i++) if (i == 0 || rules) before.add(key(routes.get(i), r));
                var after = new ArrayList<CompoundTag>();
                for (int i = 0; i < entries.size(); i++) {
                    var t = entries.getCompound(i);
                    var target = Direction.byName(t.getString("Target"));
                    int n = t.getInt("Rule");
                    if (target == null || n < 0 || n > 15) continue;
                    boolean primary = n == 0 && target == from.getOpposite();
                    if (!primary && (!rules || d != ConduitDomain.ITEM && d != ConduitDomain.FLUID)) {
                        skipped++;
                        continue;
                    }
                    var mapped = turn(from, to, target);
                    var k = t.copy();
                    k.putString("Target", mapped.getName());
                    after.add(normal(d, k, r));
                }
                int same = 0;
                for (var k : after) if (before.contains(k)) same++;
                int moved = Math.max(after.size(), before.size()) - same;
                changed += moved;
                unchanged += same;
                if (!apply || moved == 0) continue;
                var primary = routes.getFirst();
                int cursor = primary.cursor;
                if (rules) routes.subList(1, routes.size()).clear();
                for (var k : after) {
                    var target = Direction.byName(k.getString("Target"));
                    int n = k.getInt("Rule");
                    var port = n == 0 && target == to.getOpposite() ? primary : conduit.rule(d, to, target, n);
                    port.load(k, r);
                }
                primary.cursor = cursor;
            }
        }
        if (apply && changed > 0) conduit.portsChanged();
        return new Result(changed, unchanged, skipped);
    }

    /** A port's settings with its place, as a clip holds them. */
    private static CompoundTag key(ConduitPort p, HolderLookup.Provider r) {
        var t = p.save(r);
        t.putString("Target", p.target.getName());
        t.putInt("Rule", p.rule);
        return t;
    }
    /** A clip entry as the port it makes would save, so comparisons ignore saved-format differences. */
    private static CompoundTag normal(ConduitDomain d, CompoundTag entry, HolderLookup.Provider r) {
        var target = Direction.byName(entry.getString("Target"));
        var port = new ConduitPort(d, target, entry.getInt("Rule"), false);
        port.load(entry, r);
        var t = port.save(r);
        t.putString("Target", entry.getString("Target"));
        t.putInt("Rule", entry.getInt("Rule"));
        return t;
    }

    /**
     * Where {@code d} goes when the face {@code from} is turned onto the face {@code to}: a quarter turn about the axis
     * across both, or a half turn about a horizontal axis (the vertical one for side faces) when they are opposite.
     */
    public static Direction turn(Direction from, Direction to, Direction d) {
        if (from == to) return d;
        if (from == to.getOpposite()) {
            var axis = from.getAxis() == Direction.Axis.Y ? Direction.Axis.X : Direction.Axis.Y;
            return d.getAxis() == axis ? d : d.getOpposite();
        }
        Vec3i k = from.getNormal().cross(to.getNormal()), v = d.getNormal();
        int dot = k.getX() * v.getX() + k.getY() * v.getY() + k.getZ() * v.getZ();
        Vec3i turned = k.cross(v).offset(k.multiply(dot));
        return Direction.getNearest(turned.getX(), turned.getY(), turned.getZ());
    }

    /** "the north face's items", "the north face, every kind", "every face's items" or "the whole conduit". */
    public static String describe(Scope scope, Direction face, ConduitDomain domain) {
        String kind = domain.label().toLowerCase(Locale.ROOT);
        return switch (scope) {
            case FACE_DOMAIN -> "the " + face.getName() + " face's " + kind;
            case FACE -> "the " + face.getName() + " face, every kind";
            case DOMAIN -> "every face's " + kind;
            case CONDUIT -> "the whole conduit";
        };
    }
    public static String describe(Clip clip) { return describe(clip.scope(), clip.face(), clip.domain()); }
    /** Where a clip lands: the selected face for a one-face clip, else the whole conduit. */
    public static String target(Clip clip, Direction face) {
        return clip.scope().oneFace() ? "the " + face.getName() + " face" : "this conduit";
    }

    /** The Omni-Tool a player copies with or pastes from: the main hand's, else the off hand's. */
    public static ItemStack tool(Player player) {
        if (OmniTool.is(player.getMainHandItem())) return player.getMainHandItem();
        return OmniTool.is(player.getOffhandItem()) ? player.getOffhandItem() : ItemStack.EMPTY;
    }
    public static Clip clip(ItemStack tool) {
        return tool.isEmpty() ? null : tool.get(ToolmakingContent.CONDUIT_CLIP.get());
    }
}
