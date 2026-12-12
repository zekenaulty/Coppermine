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
        for (String role : List.of("assembly", "mixer", "press", "artisan", "gardener")) {
            var model = ClockworkGolemModel.createLayer().bakeRoot();
            var torso = model.getChild("torso");
            var head = torso.getChild("neck").getChild("head");
            for (String side : List.of("shoulder_l", "shoulder_r")) {
                var upper = torso.getChild(side).getChild("upper");
                upper.xRot = (float) Math.toRadians(-15);
                upper.getChild("fore").xRot = (float) Math.toRadians(-50);
            }
            var cubes = new ArrayList<Map<String, Object>>();
            var pose = new PoseStack();
            pose.scale(-1, -1, 1);
            model.visit(pose, (transform, part, index, cube) -> {
                for (String candidate : List.of("assembly", "mixer", "press", "artisan", "gardener"))
                    if (part.contains("/role_" + candidate) && !candidate.equals(role)) return;
                if (part.contains("assembly_loupe") && !role.equals("assembly")) return;
                var vertices = new ArrayList<List<Float>>();
                for (float z : new float[]{cube.minZ, cube.maxZ})
                    for (float y : new float[]{cube.minY, cube.maxY})
                        for (float x : new float[]{cube.minX, cube.maxX}) {
                            var v = transform.pose().transformPosition(new Vector3f(x / 16f, y / 16f, z / 16f));
                            vertices.add(List.of(v.x, v.y, v.z));
                        }
                String material = "body";
                if (part.contains("tread")) material = "tread";
                else if (part.endsWith("/hip") || part.contains("drive_guards") || part.endsWith("/neck")
                        || part.endsWith("/upper") || part.endsWith("/fore") || part.endsWith("/grip")) material = "steel";
                if (part.contains("mechanism") || part.contains("/brass") || part.contains("_gear")
                        || part.contains("_cog") || part.contains("link_rods") || part.contains("neck_rods")
                        || part.contains("/piston") || part.contains("assembly_loupe")) material = "brass";
                if (part.endsWith("/paint") || part.endsWith("/plate") || part.endsWith("/pad") || part.contains("brow_")) material = "paint";
                if (part.contains("pupil_")) material = "eye";
                if (part.endsWith("/head") && cube.minZ < -3) material = "glass";
                cubes.add(Map.of("part", part, "index", index, "material", material, "vertices", vertices));
            });
            roles.put(role, cubes);
        }
        result.put("roles", roles);
        Files.writeString(Path.of(args[0]), new GsonBuilder().setPrettyPrinting().create().toJson(result) + "\n");
        System.out.println("Baked and exported " + roles.size() + " golem roles");
    }
}
