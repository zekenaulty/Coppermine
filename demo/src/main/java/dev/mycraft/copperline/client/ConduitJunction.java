package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mycraft.copperline.CopperlineConduitBlock;
import dev.mycraft.copperline.CopperlineConduitEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** One spherical union, in six patches with the local socket along +Z. Geometry is
 * cached in model pixels, independently of the block-state bake and texture reloads. */
final class ConduitJunction {
    static final float SOCKET = 4.45f;
    static final float RADIUS = CopperlineConduitBlock.JUNCTION_RADIUS;
    private static final int BRASS = 0xffffbf65, COPPER = 0xffdc7841, PATINA = 0xff34756d,
            STEEL = 0xff604432, GOLD = 0xffffda8c;
    private static final Direction[] FACES = Direction.values();
    private static final int N = 16;
    private static final double STEP = Math.PI * 2 / N;

    private record Point(float x, float y, float z) {
        Point scale(float k) { return new Point(x*k, y*k, z*k); }
        Point onSphere(float radius) { return scale(radius / (float)Math.sqrt(x*x + y*y + z*z)); }
        Point plus(Point p) { return new Point(x+p.x, y+p.y, z+p.z); }
        Point minus(Point p) { return new Point(x-p.x, y-p.y, z-p.z); }
        Point cross(Point p) { return new Point(y*p.z-z*p.y, z*p.x-x*p.z, x*p.y-y*p.x); }

        void emit(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite,
                  float u, float v, Point normal, int color, int light, int overlay) {
            if (color == -1) {
                // Project the whole patch into the brushed middle of the shaft sprite.
                // Repeating a full framed tile on every facet makes a lattice of seams.
                u = .5f + x * .073f;
                v = .5f + y * .12f;
            }
            out.addVertex(pose, x/16, y/16, z/16).setColor(color).setUv(sprite.getU(u), sprite.getV(v))
                    .setOverlay(overlay).setLight(light).setNormal(pose, normal.x, normal.y, normal.z);
        }
    }

    private static Point point(double step, float r, float z) {
        return new Point((float)Math.cos(step*STEP)*r, (float)Math.sin(step*STEP)*r, z);
    }

    private record Face(Point a, Point b, Point c, Point d, Point normal, int color) {}

    private static final class Mesh {
        final List<Face> faces = new ArrayList<>();

        void quad(Point a, Point b, Point c, Point d, int color) {
            faces.add(new Face(a, b, c, d, b.minus(a).cross(c.minus(a)).onSphere(1), color));
        }

        void draw(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, int light, int overlay, int tint) {
            for (int i = 0; i < faces.size(); i++) {
                Face q = faces.get(i);
                int color = tint == -1 ? q.color : tint;
                q.a.emit(pose,out,sprite,0,0,q.normal,color,light,overlay);
                q.b.emit(pose,out,sprite,1,0,q.normal,color,light,overlay);
                q.c.emit(pose,out,sprite,1,1,q.normal,color,light,overlay);
                q.d.emit(pose,out,sprite,0,1,q.normal,color,light,overlay);
            }
        }

        void glass(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, int light,
                   int overlay, Vector3f eye, Vector3f sky) {
            for (int i = 0; i < faces.size(); i++) {
                Face q = faces.get(i);
                for (int j = 0; j < 4; j++) {
                    Point p = switch (j) { case 0 -> q.a; case 1 -> q.b; case 2 -> q.c; default -> q.d; };
                    // Radial normals keep the rim continuous across the six patch boundaries.
                    float x = eye.x - p.x, y = eye.y - p.y, z = eye.z - p.z;
                    float inv = 1 / (float)Math.sqrt(Math.max(.001f, x*x + y*y + z*z));
                    float facing = (x*p.x + y*p.y + z*p.z) * inv / RADIUS;
                    float rim = 1 - Math.min(1, Math.abs(facing));
                    float up = (p.x*sky.x + p.y*sky.y + p.z*sky.z) / RADIUS;
                    // A cool reflection on the upper, camera-facing shoulder. The back
                    // surface is dimmer, keeping the cargo and far side distinguishable.
                    float shine = Math.max(0, .78f*facing + .62f*up);
                    shine *= shine;
                    shine *= shine;
                    int alpha = facing > 0 ? (int)(28 + 76*rim*rim + 30*Math.min(1,shine*shine)) : 27;
                    int color = alpha << 24 | (facing <= 0 ? 0x377c87 : shine > .52f ? 0xe3ffff : 0x96d8e8);
                    p.emit(pose,out,sprite,.5f,.5f,q.normal,color,light,overlay);
                }
            }
        }

        // A ring can be an annulus, a cylindrical sleeve or a conical bevel.
        void ring(float r1, float z1, float r2, float z2, int color) {
            for (int i=0; i<N; i++)
                quad(point(i,r1,z1), point(i,r2,z2), point(i+1,r2,z2), point(i+1,r1,z1), color);
        }
    }

    private static final Mesh SHELL = new Mesh(), DOME = new Mesh(), RIBS = new Mesh(),
            MOUTH = new Mesh(), CAP = new Mesh(), SEAT = new Mesh(), SMALL = crown(2.56f,BRASS),
            LARGE = crown(3.48f,COPPER), KEYS = new Mesh(), OUTER_KEYS = new Mesh();

    // Neighboring patches share the normalized edge of a cube. A socket replaces only
    // the circular cap, so even a three-axis corner has a continuous skin.
    private static Point seam(int i) {
        Point p = point(i,1,1);
        return new Point(p.x,p.y,Math.max(Math.abs(p.x),Math.abs(p.y))).onSphere(RADIUS);
    }

    static {
        float r = (float)Math.sqrt(RADIUS*RADIUS-SOCKET*SOCKET);
        for (int i=0; i<N; i++) {
            SHELL.quad(point(i,r,SOCKET),seam(i),seam(i+1),point(i+1,r,SOCKET),-1);
            if (i%4 != 2) continue;
            Point outer = seam(i).onSphere(RADIUS+.04f);
            for (int side : new int[]{-1,1}) {
                Point edge = seam(i+side).minus(seam(i)).scale(.085f);
                RIBS.quad(point(i,r,SOCKET+.04f),outer,outer.plus(edge),
                        point(i+.12*side,r,SOCKET+.04f),COPPER);
                CAP.quad(point(i,1.94f,5.27f),point(i,r,SOCKET+.04f),
                        point(i+.12*side,r,SOCKET+.04f),point(i+.18*side,1.94f,5.27f),COPPER);
            }
        }
        DOME.ring(1.82f,5.24f,r,SOCKET,-1);
        DOME.ring(0,RADIUS,1.82f,5.24f,-1);
        CAP.ring(1.58f,5.36f,1.92f,5.28f,PATINA);
        CAP.ring(1.89f,5.3f,2.02f,5.23f,BRASS);
        // A raised bezel, dark recessed wall and narrow brass lip give the joint
        // depth. Only the two actual cargo-gear mounts have seats on the glass.
        SEAT.ring(1.41f,5.45f,1.41f,5.21f,STEEL);
        SEAT.ring(1.41f,5.45f,1.73f,5.45f,PATINA);
        SEAT.ring(1.73f,5.45f,1.86f,5.38f,GOLD);
        SEAT.ring(1.86f,5.38f,1.86f,5.17f,COPPER);
        MOUTH.ring(2.89f,4.61f,3.48f,4.61f,PATINA);
        MOUTH.ring(2.89f,4.31f,2.89f,4.61f,STEEL);
        MOUTH.ring(3.48f,4.33f,2.89f,4.31f,PATINA);
        MOUTH.ring(2.89f,4.31f,3.04f,4.29f,BRASS);
        MOUTH.ring(3.48f,4.61f,3.48f,4.33f,COPPER);
        MOUTH.ring(3.39f,4.62f,3.49f,4.62f,GOLD);
        MOUTH.ring(2.88f,4.62f,3.01f,4.62f,BRASS);
        for (int i=0; i<N; i+=4) {
            KEYS.quad(point(i-.33,2.12f,2.85f),point(i+.33,2.12f,2.85f),
                    point(i+.33,2.02f,4.49f),point(i-.33,2.02f,4.49f),COPPER);
            OUTER_KEYS.quad(point(i-.33,3.14f,3.82f),point(i+.33,3.14f,3.82f),
                    point(i+.33,2.04f,4.49f),point(i-.33,2.04f,4.49f),BRASS);
        }
    }

    private static Mesh crown(float pitch, int metal) {
        Mesh m = new Mesh();
        m.ring(pitch-.5f,pitch+.42f,pitch-.5f,pitch+.12f,STEEL);
        m.ring(pitch-.5f,pitch+.12f,pitch-.1f,pitch+.12f,metal);
        m.ring(pitch-.1f,pitch+.12f,pitch-.1f,pitch+.42f,PATINA);
        m.ring(pitch-.1f,pitch+.42f,pitch-.5f,pitch+.42f,metal);
        // Teeth lean inward at 45 degrees, alternating with the opposite crown.
        for (int i=0; i<N; i++) {
            Point a=point(i-.22,pitch-.37f,pitch+.14f), b=point(i+.22,pitch-.37f,pitch+.14f);
            Point c=point(i+.22,pitch-.1f,pitch+.32f), d=point(i-.22,pitch-.1f,pitch+.32f);
            Point e=point(i-.17,pitch-.06f,pitch-.14f), f=point(i+.17,pitch-.06f,pitch-.14f);
            Point g=point(i+.17,pitch+.17f,pitch+.07f), h=point(i-.17,pitch+.17f,pitch+.07f);
            m.quad(a,b,f,e,metal);
            m.quad(e,f,g,h,i%4 == 0 ? GOLD : metal);
            m.quad(h,g,c,d,metal);
            m.quad(a,e,h,d,STEEL);
            m.quad(b,c,g,f,STEEL);
        }
        return m;
    }

    private static void orient(PoseStack pose, Direction face) {
        pose.pushPose();
        pose.translate(.5,.5,.5);
        pose.mulPose(face.getRotation());
        pose.mulPose(Axis.XP.rotationDegrees(-90));
    }

    static void draw(CopperlineConduitEntity be, PoseStack pose, MultiBufferSource buffers,
                     TextureAtlasSprite copper, TextureAtlasSprite white, int light, int overlay,
                     float angle, boolean clear, boolean nearby, Direction mount) {
        BlockState state = be.getBlockState();
        var out = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        boolean two = be.doubleCrown();
        int engaged = 0;
        for (var face : FACES) {
            if (be.shaftOpen(face) && CopperlineConduitBlock.connected(state, face))
                engaged |= 1 << face.getAxis().ordinal();
        }
        boolean hasX = (engaged & (1 << Direction.Axis.X.ordinal())) != 0;
        boolean hasY = (engaged & (1 << Direction.Axis.Y.ordinal())) != 0;
        boolean hasZ = (engaged & (1 << Direction.Axis.Z.ordinal())) != 0;
        for (var side : FACES) {
            orient(pose, side);
            boolean arm = CopperlineConduitBlock.connected(state,side);
            if (!clear) {
                SHELL.draw(pose.last(),out,copper,light,overlay,-1);
                if (!arm) DOME.draw(pose.last(),out,copper,light,overlay,-1);
                RIBS.draw(pose.last(),out,white,light,overlay,-1);
                if (!arm) CAP.draw(pose.last(),out,white,light,overlay,-1);
            } else if (!arm && side == mount) {
                SEAT.draw(pose.last(),out,white,light,overlay,-1);
            }
            if (arm) MOUTH.draw(pose.last(),out,white,light,overlay,-1);
            if (arm && clear && nearby && be.shaftOpen(side) && Integer.bitCount(engaged) > 1) {
                // The renderer and Create share one sign convention. Local +Z points outward.
                pose.mulPose(Axis.ZP.rotation(angle * side.getAxisDirection().getStep() * be.getRotationSpeedModifier(side)));
                boolean small = !two || hasZ && side.getAxis() != Direction.Axis.Y;
                boolean large = two && hasY && side.getAxis() != Direction.Axis.Z;
                if (small) KEYS.draw(pose.last(),out,white,light,overlay,-1);
                if (large) OUTER_KEYS.draw(pose.last(),out,white,light,overlay,-1);
                if (side.getAxis() != (two || hasX ? Direction.Axis.X : Direction.Axis.Z))
                    pose.mulPose(Axis.ZP.rotationDegrees(11.25f));
                if (small) SMALL.draw(pose.last(),out,white,light,overlay,-1);
                if (large) LARGE.draw(pose.last(),out,white,light,overlay,-1);
            }
            pose.popPose();
        }
    }

    static void glass(CopperlineConduitEntity be, PoseStack pose, MultiBufferSource buffers,
                      TextureAtlasSprite white, int light, int overlay, Vec3 camera, Direction mount, boolean nearby) {
        var glass = buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        var center = Vec3.atCenterOf(be.getBlockPos());
        var view = camera == null ? pose.last().normal().getRow(2, new Vector3f()).normalize().mul(64)
                : camera.subtract(center).scale(16).toVector3f();
        var eye = new Vector3f();
        var sky = new Vector3f();
        for (var side : FACES) {
            orient(pose,side);
            var inverse = side.getRotation().rotateX(-(float)Math.PI / 2).conjugate();
            inverse.transform(eye.set(view));
            inverse.transform(sky.set(0,1,0));
            SHELL.glass(pose.last(),glass,white,light,overlay,eye,sky);
            if (!CopperlineConduitBlock.connected(be.getBlockState(),side))
                DOME.glass(pose.last(),glass,white,light,overlay,eye,sky);
            pose.popPose();
        }
        if (nearby && view.lengthSquared() > RADIUS * RADIUS) {
            pose.pushPose();
            pose.translate(.5, .5, .5);
            glints(be.getBlockState(), mount, view, pose.last(), glass, white, overlay);
            pose.popPose();
        }
    }

    // Two short reflected strips on the near hemisphere. Clip them against
    // occupied sockets and the cargo dial instead of drawing through metal.
    private static void glints(BlockState state, Direction mount, Vector3f view, PoseStack.Pose pose,
                               VertexConsumer out, TextureAtlasSprite white, int overlay) {
        float horizon = (float)Math.acos(RADIUS / view.length());
        view.normalize();
        var right = new Vector3f(0, 1, 0).cross(view);
        if (right.lengthSquared() < .001f) right.set(1, 0, 0);
        right.normalize();
        var up = new Vector3f(view).cross(right);
        var radial = new Vector3f();
        var vertex = new Vector3f();
        for (int strip = 0; strip < 2; strip++) {
            float angle = horizon * (strip == 0 ? .71f : .81f);
            int steps = strip == 0 ? 7 : 3;
            for (int i = 0; i < steps; i++) {
                float start = 1.96f + i*.105f;
                radial.set(up).mul((float)Math.sin(start)).fma((float)Math.cos(start), right);
                vertex.set(view).mul((float)Math.cos(angle)).fma((float)Math.sin(angle), radial);
                Direction face = Direction.getNearest(vertex.x, vertex.y, vertex.z);
                double depth = Math.abs(face.getAxis().choose(vertex.x, vertex.y, vertex.z)) * RADIUS;
                if ((depth > SOCKET - .25f && CopperlineConduitBlock.connected(state,face))
                        || (face == mount && depth > 5.08f)) continue;
                int color = strip == 0 ? 0xa6edffff : 0x75c6f6ff;
                for (int j = 0; j < 4; j++) {
                    float a = start + (j == 1 || j == 2 ? .0525f : -.0525f);
                    float t = angle + (j >= 2 ? .016f : -.016f);
                    radial.set(up).mul((float)Math.sin(a)).fma((float)Math.cos(a), right);
                    vertex.set(view).mul((float)Math.cos(t)).fma((float)Math.sin(t), radial);
                    float r = (RADIUS + .022f) / 16;
                    out.addVertex(pose, vertex.x*r, vertex.y*r, vertex.z*r).setColor(color)
                            .setUv(white.getU(.5f),white.getV(.5f)).setOverlay(overlay)
                            .setLight(0xf000f0).setNormal(pose,vertex.x,vertex.y,vertex.z);
                }
            }
        }
    }
}
