package dev.zythis.coppermine.client;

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
import net.minecraft.client.model.geom.builders.MaterialDefinition;

/** Sample the actual baked faces without starting Minecraft or touching a save. */
public final class TextureProbe implements VertexConsumer {
    private final List<String> rows = new ArrayList<>();
    private boolean strict = true;  // the pilot trace refuses UVs outside the texture; the all-layer trace records them
    private String key;
    private int vertex;

    private void trace(String rig, LayerDefinition layer) {
        trace(rig, layer.bakeRoot());
    }

    private void trace(String rig, net.minecraft.client.model.geom.ModelPart root) {
        int before = rows.size();
        root.visit(new PoseStack(), (pose, path, index, cube) -> {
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
        if (strict && !(0 <= u && u <= 1 && 0 <= v && v <= 1)) throw new IllegalStateException("Unexpected UV at " + key);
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

    /** The texture size a layer's UVs are normalized by, read from its definition (Mojang names in this dev setup). */
    private static int[] textureSize(LayerDefinition layer) {
        try {
            var field = LayerDefinition.class.getDeclaredField("material");
            field.setAccessible(true);
            var material = (MaterialDefinition) field.get(layer);
            var x = MaterialDefinition.class.getDeclaredField("xTexSize");
            var y = MaterialDefinition.class.getDeclaredField("yTexSize");
            x.setAccessible(true);
            y.setAccessible(true);
            return new int[] {x.getInt(material), y.getInt(material)};
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read a layer's texture size", e);
        }
    }

    /** Every vanilla model factory that needs no game state: each public static method in the client model and
     *  renderer packages that returns a LayerDefinition and takes nothing, a CubeDeformation or a boolean. The rig is
     *  Class.method(arguments). Factories that reach the registries (the Ender Dragon's renderer) need the full mod
     *  loader and are reported as skipped, as are empty layers. Writes the faces CSV and a -sizes.csv beside it. */
    private static void traceAll(String csv) throws IOException {
        var probe = new TextureProbe();
        probe.strict = false;  // fins and feet that reach past the texture edge are real; the reader clips them
        var sizes = new ArrayList<String>();
        var loader = TextureProbe.class.getClassLoader();
        var names = new ArrayList<String>();
        var source = CreeperModel.class.getProtectionDomain().getCodeSource().getLocation();
        try (var jar = new java.util.jar.JarFile(Path.of(source.toURI()).toFile())) {
            jar.stream().map(java.util.jar.JarEntry::getName)
                    .filter(n -> n.endsWith(".class") && !n.contains("$")
                            && (n.startsWith("net/minecraft/client/model/") || n.startsWith("net/minecraft/client/renderer/")))
                    .forEach(n -> names.add(n.substring(0, n.length() - 6).replace('/', '.')));
        } catch (java.net.URISyntaxException e) {
            throw new IOException(e);
        }
        Collections.sort(names);
        for (var name : names) {
            Class<?> type;
            try {
                type = Class.forName(name, false, loader);
            } catch (Throwable e) {
                continue;
            }
            for (var method : type.getDeclaredMethods()) {
                int mods = method.getModifiers();
                var mesh = method.getReturnType() == net.minecraft.client.model.geom.builders.MeshDefinition.class;
                if (!java.lang.reflect.Modifier.isStatic(mods) || !java.lang.reflect.Modifier.isPublic(mods)
                        || !(mesh || method.getReturnType() == LayerDefinition.class)) continue;
                var params = method.getParameterTypes();
                List<Object[]> calls = new ArrayList<>();
                if (params.length == 0) calls.add(new Object[0]);
                else if (params.length == 1 && params[0] == CubeDeformation.class) calls.add(new Object[] {CubeDeformation.NONE});
                else if (params.length == 1 && params[0] == boolean.class) {
                    calls.add(new Object[] {false});
                    calls.add(new Object[] {true});
                } else if (params.length == 2 && params[0] == CubeDeformation.class && params[1] == float.class) {
                    calls.add(new Object[] {CubeDeformation.NONE, 0.0F});
                } else if (params.length == 2 && params[0] == CubeDeformation.class && params[1] == boolean.class) {
                    calls.add(new Object[] {CubeDeformation.NONE, false});
                    calls.add(new Object[] {CubeDeformation.NONE, true});
                } else continue;
                for (var arguments : calls) {
                    var flag = java.util.Arrays.stream(arguments).filter(a -> a instanceof Boolean).findFirst();
                    var rig = type.getSimpleName() + "." + method.getName() + flag.map(b -> "(" + b + ")").orElse("");
                    int before = probe.rows.size();
                    try {
                        // A bare mesh has no texture size of its own: bake it at 64 x 64 and say so, so the reader
                        // turns its UVs back into texels at 64 x 64 and checks them against the PNG.
                        var result = method.invoke(null, arguments);
                        var layer = mesh ? LayerDefinition.create((net.minecraft.client.model.geom.builders.MeshDefinition) result, 64, 64)
                                : (LayerDefinition) result;
                        var size = textureSize(layer);
                        probe.trace(rig, layer);
                        sizes.add(rig + "," + size[0] + "," + size[1] + "," + (mesh ? "assumed" : "declared"));
                    } catch (Throwable e) {
                        probe.rows.subList(before, probe.rows.size()).clear();
                        var cause = e instanceof java.lang.reflect.InvocationTargetException t ? t.getCause() : e;
                        System.out.println("skipped " + rig + ": " + cause);
                    }
                }
            }
        }
        Collections.sort(probe.rows);
        Collections.sort(sizes);
        probe.rows.add(0, "Rig,Part,Cube,Face,Corner,U,V,X,Y,Z,NormalX,NormalY,NormalZ");
        sizes.add(0, "Rig,Width,Height,Size");
        var output = Path.of(csv).toAbsolutePath();
        Files.createDirectories(output.getParent());
        Files.writeString(output, String.join("\n", probe.rows) + "\n", StandardOpenOption.CREATE_NEW);
        Files.writeString(Path.of(csv.replaceAll("\\.csv$", "") + "-sizes.csv").toAbsolutePath(),
                String.join("\n", sizes) + "\n", StandardOpenOption.CREATE_NEW);
    }

    /** Coppermine's own creatures, wearables and armour (#504), traced like the vanilla layers into the same two CSVs.
     *  These factories sit in this package, so package-private ones are reachable. The rotor harness builds its mesh
     *  in its constructor, so it is made with no renderer and its root read back. The bestiary's liveries
     *  (rivet_axeman, ratchet_marksman, slag_warden) are drawn on the game's illager and iron golem models, which the
     *  vanilla trace already holds. */
    private static void traceCoppermine(String csv) throws IOException {
        var probe = new TextureProbe();
        probe.strict = false;
        var sizes = new ArrayList<String>();
        var layers = new java.util.LinkedHashMap<String, java.util.function.Supplier<LayerDefinition>>();
        layers.put("AssemblyGolemRenderer.createBodyLayer", AssemblyGolemRenderer::createBodyLayer);
        layers.put("ClockworkGolemModel.createLayer", ClockworkGolemModel::createLayer);
        layers.put("ChopperRenderer.geometry", ChopperRenderer::geometry);
        layers.put("WorkBeltLayer.mesh", WorkBeltLayer::mesh);
        layers.put("DungeonBestiaryClient.colossus", DungeonBestiaryClient::colossus);
        layers.put("DungeonBestiaryClient.goblin", DungeonBestiaryClient::goblin);
        layers.put("ClockworkArmorModel.createLayer", ClockworkArmorModel::createLayer);
        for (var entry : layers.entrySet()) {
            var layer = entry.getValue().get();
            var size = textureSize(layer);
            probe.trace(entry.getKey(), layer);
            sizes.add(entry.getKey() + "," + size[0] + "," + size[1] + ",declared");
        }
        try {
            var harness = new RotorHarnessLayer(null);
            var root = RotorHarnessLayer.class.getDeclaredField("root");
            root.setAccessible(true);
            probe.trace("RotorHarnessLayer.root", (net.minecraft.client.model.geom.ModelPart) root.get(harness));
            sizes.add("RotorHarnessLayer.root,64,64,declared");  // LayerDefinition.create(mesh, 64, 64) in its constructor
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read the rotor harness's model", e);
        }
        Collections.sort(probe.rows);
        Collections.sort(sizes);
        probe.rows.add(0, "Rig,Part,Cube,Face,Corner,U,V,X,Y,Z,NormalX,NormalY,NormalZ");
        sizes.add(0, "Rig,Width,Height,Size");
        var output = Path.of(csv).toAbsolutePath();
        Files.createDirectories(output.getParent());
        Files.writeString(output, String.join("\n", probe.rows) + "\n", StandardOpenOption.CREATE_NEW);
        Files.writeString(Path.of(csv.replaceAll("\\.csv$", "") + "-sizes.csv").toAbsolutePath(),
                String.join("\n", sizes) + "\n", StandardOpenOption.CREATE_NEW);
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 1 && args[1].equals("all")) {
            traceAll(args[0]);
            return;
        }
        if (args.length > 1 && args[1].equals("coppermine")) {
            traceCoppermine(args[0]);
            return;
        }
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
