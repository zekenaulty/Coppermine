package dev.mycraft.copperline;

import dev.mycraft.copperline.StationExplorer.Scene;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Orthographic station-space projection. Drawing and hit testing share this transform, including after zoom. */
public final class StationExplorerCamera {
    private final Quaternionf view = new Quaternionf();
    private float yaw, pitch, x, y, scale = 30;
    public record Hit(BlockPos offset, Direction side) {}

    public Quaternionf view() { return view; }
    public float x() { return x; }
    public float y() { return y; }
    public float scale() { return scale; }

    public void pan(float dx, float dy) {
        x += dx;
        y += dy;
    }

    public void zoom(float mx, float my, float factor) {
        float next = Mth.clamp(scale * factor, 2, 96);
        x = mx + (x - mx) * next / scale;
        y = my + (y - my) * next / scale;
        scale = next;
    }

    public void orbit(BlockPos pivot, float horizontal, float vertical) {
        var before = project(new Vector3f(pivot.getX(), pivot.getY(), pivot.getZ()));
        yaw += horizontal;
        pitch = Mth.clamp(pitch + vertical, -1.5f, 1.5f);
        view.rotationX(pitch).rotateY(yaw);
        var after = project(new Vector3f(pivot.getX(), pivot.getY(), pivot.getZ()));
        pan(before.x - after.x, before.y - after.y);
    }

    public void focus(BlockPos pos, float centerX, float centerY, float size) {
        scale = size;
        var point = project(new Vector3f(pos.getX(), pos.getY(), pos.getZ()));
        pan(centerX - point.x, centerY - point.y);
    }

    public void home(Scene scene, float centerX, float centerY, int width, int height) {
        yaw = -Mth.PI / 4;
        pitch = (float)Math.atan(1 / Math.sqrt(2));
        view.rotationX(pitch).rotateY(yaw);
        var min = new Vector3f(Float.POSITIVE_INFINITY);
        var max = new Vector3f(Float.NEGATIVE_INFINITY);
        if (scene.nodes().isEmpty()) return;
        for (var node : scene.nodes()) {
            var pos = node.offset();
            var point = view.transform(new Vector3f(pos.getX(), pos.getY(), pos.getZ()));
            min.min(point);
            max.max(point);
        }
        scale = Math.min(64, Math.min(width / (max.x - min.x + 2), height / (max.y - min.y + 2)));
        x = centerX - (min.x + max.x) * scale / 2;
        y = centerY + (min.y + max.y) * scale / 2;
    }

    /** Transforms the supplied world vector into GUI coordinates in place. */
    public Vector3f project(Vector3f point) {
        return view.transform(point).mul(scale, -scale, 1).add(x, y, 0);
    }

    public Hit pick(Scene scene, double mx, double my) {
        var origin = view.transformInverse(new Vector3f((float)(mx - x) / scale, (float)(y - my) / scale, 0));
        var ray = view.transformInverse(new Vector3f(0, 0, 1)); // toward viewer
        float nearest = Float.NEGATIVE_INFINITY;
        Hit result = null;
        for (var node : scene.nodes()) {
            var pos = node.offset();
            var local = new Vector3f(origin).sub(pos.getX(), pos.getY(), pos.getZ());
            for (var side : Direction.values()) {
                int axis = side.getAxis().ordinal(), sign = side.getAxisDirection().getStep();
                if (ray.get(axis) * sign < .00001f) continue;
                float t = (sign * .5f - local.get(axis)) / ray.get(axis);
                if (t <= nearest) continue;
                var hit = new Vector3f(local).fma(t, ray).absolute();
                if (Math.max(Math.max(hit.x, hit.y), hit.z) > .5001f) continue;
                nearest = t;
                result = new Hit(pos, side);
            }
        }
        return result;
    }
}
