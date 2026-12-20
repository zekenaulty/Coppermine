package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.model.CreeperModel;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;

/** Sample the actual baked faces without starting Minecraft or touching a save. */
public final class TextureProbe implements VertexConsumer {
    private final List<String> rows = new ArrayList<>();
    private String key;
    private int vertex;

    private void trace(String rig, LayerDefinition layer) {
        int before = rows.size();
        layer.bakeRoot().visit(new PoseStack(), (pose, path, index, cube) -> {
            if (!path.matches("[a-zA-Z0-9_./-]*")) throw new IllegalStateException("Unexpected model path " + path);
            key = rig + "," + path + "," + index + ",";
            vertex = 0;
            cube.compile(pose, this, 0, 0, 0xffffffff);
            if (vertex == 0 || vertex % 4 != 0) throw new IllegalStateException("Incomplete faces at " + key);
        });
        if (rows.size() == before) throw new IllegalStateException("Empty rig " + rig);
        System.out.println(rig + " emitted " + (rows.size() - before) / 4 + " faces");
    }

    @Override
    public void addVertex(float x, float y, float z, int tint, float u, float v, int overlay, int light,
                          float nx, float ny, float nz) {
        // Preserve winding, repeated regions and fractional UVs, including mirrored parts.
        if (!(0 <= u && u <= 1 && 0 <= v && v <= 1)) throw new IllegalStateException("Unexpected UV at " + key);
        rows.add(key + vertex / 4 + "," + vertex % 4 + "," + u + "," + v + ","
                + x + "," + y + "," + z + "," + nx + "," + ny + "," + nz);
        vertex++;
    }

    // Cube.compile emits complete vertices. Refuse a changed pipeline instead of losing attributes.
    @Override public VertexConsumer addVertex(float x, float y, float z) { throw new UnsupportedOperationException(); }
    @Override public VertexConsumer setColor(int r, int g, int b, int a) { throw new UnsupportedOperationException(); }
    @Override public VertexConsumer setUv(float u, float v) { throw new UnsupportedOperationException(); }
    @Override public VertexConsumer setUv1(int u, int v) { throw new UnsupportedOperationException(); }
    @Override public VertexConsumer setUv2(int u, int v) { throw new UnsupportedOperationException(); }
    @Override public VertexConsumer setNormal(float x, float y, float z) { throw new UnsupportedOperationException(); }

    public static void main(String[] args) throws IOException {
        var probe = new TextureProbe();
        // LayerDefinitions in 1.21.1 uses a 64x64 villager mesh and a 2-unit charged shell.
        probe.trace("villager", LayerDefinition.create(VillagerModel.createBodyModel(), 64, 64));
        probe.trace("creeper", CreeperModel.createBodyLayer(CubeDeformation.NONE));
        probe.trace("creeper_armor", CreeperModel.createBodyLayer(new CubeDeformation(2)));
        probe.trace("bench_golem", ClockworkGolemModel.createLayer());
        Collections.sort(probe.rows);
        probe.rows.add(0, "Rig,Part,Cube,Face,Corner,U,V,X,Y,Z,NormalX,NormalY,NormalZ");
        var output = Path.of(args[0]).toAbsolutePath();
        Files.createDirectories(output.getParent());
        Files.writeString(output, String.join("\n", probe.rows) + "\n", StandardOpenOption.CREATE_NEW);
    }
}
