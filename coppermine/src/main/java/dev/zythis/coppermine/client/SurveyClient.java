package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import dev.zythis.coppermine.SurveyContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Survey marker lasers, and the one screen that both markers and the Schematic Table open. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class SurveyClient {
    private SurveyClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(SurveyContent.MARKER_ENTITY.get(), MarkerRenderer::new);
    }

    /** Opens the screen, or refreshes it when it already shows this block. */
    public static void open(SurveyContent.StatePayload state) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof SurveyScreen screen && screen.state.pos().equals(state.pos())) screen.refresh(state);
        else minecraft.setScreen(new SurveyScreen(state));
    }

    // ---------------------------------------------------------------- lasers

    /** Blue lines to each linked marker, and a white line down and up the framed height. */
    static final class MarkerRenderer implements BlockEntityRenderer<SurveyContent.MarkerEntity> {
        MarkerRenderer(BlockEntityRendererProvider.Context context) {}

        @Override public void render(SurveyContent.MarkerEntity marker, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            var lines = buffers.getBuffer(RenderType.lines());
            var last = pose.last();
            var origin = marker.getBlockPos();
            float bottom = -marker.down(), top = marker.auto() ? 1f : marker.height();
            for (var link : marker.links()) {
                if (link.asLong() < origin.asLong()) continue; // each pair draws once
                float x = link.getX() - origin.getX() + 0.5f, y = link.getY() - origin.getY(), z = link.getZ() - origin.getZ() + 0.5f;
                line(lines, last, 0.5f, 0.5f, 0.5f, x, y + 0.5f, z, 60, 140, 255);
                // The box's floor and, at a fixed height, its roof, so the group reads as a wireframe.
                line(lines, last, 0.5f, bottom, 0.5f, x, y + bottom, z, 235, 245, 255);
                if (!marker.auto()) line(lines, last, 0.5f, top, 0.5f, x, y + top, z, 235, 245, 255);
            }
            line(lines, last, 0.5f, bottom, 0.5f, 0.5f, top, 0.5f, 235, 245, 255);
        }

        private static void line(VertexConsumer lines, PoseStack.Pose pose, float x1, float y1, float z1, float x2, float y2, float z2, int r, int g, int b) {
            float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
            float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (length < 1.0e-4f) return;
            dx /= length;
            dy /= length;
            dz /= length;
            lines.addVertex(pose, x1, y1, z1).setColor(r, g, b, 255).setNormal(pose, dx, dy, dz);
            lines.addVertex(pose, x2, y2, z2).setColor(r, g, b, 255).setNormal(pose, dx, dy, dz);
        }

        @Override public boolean shouldRenderOffScreen(SurveyContent.MarkerEntity marker) { return true; }
        @Override public int getViewDistance() { return 128; }
        @Override public AABB getRenderBoundingBox(SurveyContent.MarkerEntity marker) {
            var pos = marker.getBlockPos();
            var box = new AABB(pos.getX(), pos.getY() - Math.max(0, marker.down()), pos.getZ(),
                pos.getX() + 1, pos.getY() + 1 + Math.max(1, marker.height()), pos.getZ() + 1);
            for (BlockPos link : marker.links()) box = box.minmax(new AABB(link));
            return box;
        }
    }

    // ---------------------------------------------------------------- the screen

    static final class SurveyScreen extends Screen {
        SurveyContent.StatePayload state;
        private EditBox nameBox, downBox, heightBox;
        private Button auto, export, publish, revert, rebuild, tryRoom;
        private boolean autoHeight;

        SurveyScreen(SurveyContent.StatePayload state) {
            super(Component.literal(state.table() ? "Schematic Table" : "Survey Marker"));
            this.state = state;
            this.autoHeight = state.auto();
        }

        void refresh(SurveyContent.StatePayload next) {
            this.state = next;
            this.autoHeight = next.auto();
            if (nameBox != null && !nameBox.isFocused()) nameBox.setValue(next.name());
            if (downBox != null && !downBox.isFocused()) downBox.setValue(Integer.toString(next.down()));
            if (heightBox != null && !heightBox.isFocused()) heightBox.setValue(Integer.toString(next.height()));
            if (auto != null) auto.setMessage(autoLabel());
            refreshActions();
        }

        private void refreshActions() {
            if (export == null) return;
            boolean framed = state.box().isPresent();
            export.active = publish.active = state.exports() && framed;
            revert.active = state.exports() && state.live();
            rebuild.active = state.exports() && state.plot();
            if (tryRoom != null) tryRoom.active = state.exports() && framed;
        }

        private Component autoLabel() { return Component.literal(autoHeight ? "Height: auto" : "Height: fixed"); }

        @Override protected void init() {
            int left = width / 2 - 130, top = height / 2 - 92;
            nameBox = addRenderableWidget(new EditBox(font, left, top + 28, 260, 18, Component.literal("Schematic name")));
            nameBox.setMaxLength(200);
            nameBox.setValue(state.name());
            nameBox.setHint(Component.literal("village/homes/my_cottage"));
            downBox = addRenderableWidget(new EditBox(font, left + 44, top + 54, 36, 18, Component.literal("Down")));
            downBox.setValue(Integer.toString(state.down()));
            downBox.setFilter(s -> s.matches("-?\\d{0,3}"));
            heightBox = addRenderableWidget(new EditBox(font, left + 136, top + 54, 36, 18, Component.literal("Height")));
            heightBox.setValue(Integer.toString(state.height()));
            heightBox.setFilter(s -> s.matches("\\d{0,3}"));
            auto = addRenderableWidget(Button.builder(autoLabel(), b -> {
                autoHeight = !autoHeight;
                b.setMessage(autoLabel());
            }).bounds(left + 180, top + 53, 80, 20).build());

            int row = top + 132;
            if (state.table()) {
                button("Blueprints", "library", left + 180, top + 1, 80);
                button("Save", "save", left, row, 62);
                button("Link markers", "link", left + 66, row, 80);
                button("Select", "select", left + 150, row, 52);
                addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose()).bounds(left + 206, row, 54, 20).build());
                int step = state.dungeon() ? 53 : 66;
                int w = step - 4;
                export = button("Export", "export", left, row + 24, w);
                publish = button("Go live", "live", left + step, row + 24, w);
                revert = button("Revert", "revert", left + 2 * step, row + 24, w);
                rebuild = button("Rebuild", "rebuild", left + 3 * step, row + 24, w);
                tryRoom = state.dungeon() ? button("Try room", "tryout", left + 4 * step, row + 24, 48) : null;
                refreshActions();
            } else {
                button("Blueprints", "library", left + 180, top + 1, 80);
                button("Save", "save", left, row, 62);
                button("Link in line", "link", left + 66, row, 80);
                button("Unlink", "unlink", left + 150, row, 52);
                addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose()).bounds(left + 206, row, 54, 20).build());
            }
        }

        private Button button(String label, String action, int x, int y, int w) {
            return addRenderableWidget(Button.builder(Component.literal(label), b -> send(action)).bounds(x, y, w, 20).build());
        }

        private static int number(EditBox box, int fallback) {
            try {
                return Integer.parseInt(box.getValue());
            } catch (NumberFormatException blank) {
                return fallback;
            }
        }

        private void send(String action) {
            PacketDistributor.sendToServer(new SurveyContent.ActionPayload(state.pos(), action, nameBox.getValue(),
                number(downBox, state.down()), number(heightBox, state.height()), autoHeight));
            if (action.equals("tryout")) onClose();
        }

        @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.render(graphics, mouseX, mouseY, partialTick);
            int left = width / 2 - 130, top = height / 2 - 92;
            graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFF);
            graphics.drawString(font, "Schematic name", left, top + 17, 0xA0A0A0);
            graphics.drawString(font, "Down", left, top + 59, 0xA0A0A0);
            graphics.drawString(font, "Height", left + 92, top + 59, 0xA0A0A0);
            int y = top + 80;
            graphics.drawString(font, state.markers() == 0 ? "No survey markers linked." : state.markers() + " linked markers.", left, y, 0xE0E0E0);
            var box = state.box();
            graphics.drawString(font, box.map(b -> "Box " + b.minX() + " " + b.minY() + " " + b.minZ() + " to " + b.maxX() + " " + b.maxY() + " " + b.maxZ()
                + "  (" + b.getXSpan() + "x" + b.getYSpan() + "x" + b.getZSpan() + ")").orElse("No box: link markers along both axes."), left, y + 11, 0xE0E0E0);
            String plot = state.dungeon() ? "Underworks room draft." : state.plot() ? "A showcase plot." : "";
            graphics.drawString(font, (state.live() ? "Live in this save. " : "") + plot, left, y + 22, 0x80C0FF);
            if (!state.message().isEmpty()) {
                int line = 0;
                for (var part : font.split(Component.literal(state.message()), 260)) graphics.drawString(font, part, left, y + 34 + 10 * line++, 0xFFE080);
            }
        }

        @Override public boolean isPauseScreen() { return false; }
    }
}
