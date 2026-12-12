package dev.mycraft.copperline.client;

import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

/**
 * Offline geometry inspection, using the actual compiled Minecraft model baker and transform visitor.
 * Compile with the development runtime classpath and run with that classpath plus this class's output directory.
 * This exports model geometry, not an in-game screenshot or a replacement texture.
 */
public final class ClockworkModelExport {
    public static void main(String[] args) throws Exception {
        var result = new LinkedHashMap<String, Object>();
        result.put("kind", "Minecraft-baked geometry preview; flat diagnostic materials, no item render or game lighting");
        var roles = new LinkedHashMap<String, Object>();
        for (var role : BenchGolemRenderer.Role.values()) {
            var model = ClockworkGolemModel.createLayer().bakeRoot();
            var rig = new ClockworkGolemModel(model);
            rig.animate(role, 0, 0, 1, 0, 0, 0);
            var cubes = new ArrayList<Map<String, Object>>();
            var pose = new PoseStack();
            pose.scale(-1, -1, 1);
            model.visit(pose, (transform, part, index, cube) -> {
                ModelPart node = model;
                for (String child : part.split("/")) {
                    if (child.isEmpty()) continue;
                    node = node.getChild(child);
                    if (!node.visible) return;
                }
                var vertices = new ArrayList<List<Float>>();
                for (float z : new float[]{cube.minZ, cube.maxZ})
                    for (float y : new float[]{cube.minY, cube.maxY})
                        for (float x : new float[]{cube.minX, cube.maxX}) {
                            var v = transform.pose().transformPosition(new Vector3f(x / 16f, y / 16f, z / 16f));
                            vertices.add(List.of(v.x, v.y, v.z));
                        }
                String material = "steel";
                if (rig.paint.contains(node)) material = "paint";
                else if (rig.eyes.contains(node)) material = "eye";
                else if (rig.brass.contains(node)) material = "brass";
                else if (part.contains("/shoe_")) material = "tread";
                else if (part.endsWith("/glass")) material = "glass";
                cubes.add(Map.of("part", part, "index", index, "material", material, "vertices", vertices));
            });
            roles.put(role.name().toLowerCase(Locale.ROOT), cubes);
        }
        result.put("roles", roles);
        Files.writeString(Path.of(args[0]), new GsonBuilder().setPrettyPrinting().create().toJson(result) + "\n");
        System.out.println("Baked and exported " + roles.size() + " golem roles");
    }
}
