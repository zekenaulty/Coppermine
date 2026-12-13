package dev.mycraft.copperline.worldedit.client.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.mycraft.copperline.worldedit.client.WorldEditClientNetwork;
import dev.mycraft.copperline.worldedit.client.WorldEditClientState;
import dev.mycraft.copperline.worldedit.common.network.WorldEditPreviewControlPayload;
import dev.mycraft.copperline.worldedit.common.network.WorldEditPreviewControlPayload.Axis;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

public final class WorldEditPreviewScreen extends Screen {
    private static final int PANEL_WIDTH = 180;
    private static final int BUTTON_HEIGHT = 20;
    private static final int ARROW_SIZE = 24;
    private static final int SPACING = 6;
    private static final float CAMERA_YAW_STEP = 2.5F;

    private Axis axis = Axis.X;
    private int step = 1;

    private Button upButton;
    private Button downButton;
    private Button leftButton;
    private Button rightButton;
    private Button rotateCwButton;
    private Button rotateCcwButton;
    private Button cancelButton;
    private boolean suppressCancelOnClose = false;

    public WorldEditPreviewScreen() {
        super(Component.literal("WorldEdit Preview"));
    }

    public static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!WorldEditClientState.hasPreview()) {
            return;
        }
        if (!(minecraft.screen instanceof WorldEditPreviewScreen)) {
            minecraft.setScreen(new WorldEditPreviewScreen());
        }
    }

    public static void closeIfOpen() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof WorldEditPreviewScreen screen) {
            screen.closeSilently();
        }
    }

    @Override
    protected void init() {
        int panelX = 12;
        int panelY = 12;

        CycleButton<Axis> axisButton = CycleButton.<Axis>builder(value -> Component.literal(value.name()))
                .withValues(Axis.values())
                .withInitialValue(Axis.X)
                .create(panelX, panelY, PANEL_WIDTH, BUTTON_HEIGHT, Component.literal("Axis"),
                        (button, value) -> {
                            axis = value;
                            updateTooltips();
                        });
        addRenderableWidget(axisButton);

        CycleButton<Integer> stepButton = CycleButton.<Integer>builder(value -> Component.literal(String.valueOf(value)))
                .withValues(List.of(1, 5, 10))
                .withInitialValue(1)
                .create(panelX, panelY + BUTTON_HEIGHT + SPACING, PANEL_WIDTH, BUTTON_HEIGHT, Component.literal("Step"),
                        (button, value) -> step = value);
        addRenderableWidget(stepButton);

        int crossX = panelX + PANEL_WIDTH / 2;
        int crossY = panelY + BUTTON_HEIGHT * 2 + SPACING * 3 + ARROW_SIZE;

        upButton = addRenderableWidget(Button.builder(Component.literal("^"),
                        button -> sendNudge(1))
                .bounds(crossX - ARROW_SIZE / 2, crossY - ARROW_SIZE - SPACING, ARROW_SIZE, ARROW_SIZE)
                .build());
        downButton = addRenderableWidget(Button.builder(Component.literal("v"),
                        button -> sendNudge(-1))
                .bounds(crossX - ARROW_SIZE / 2, crossY + SPACING, ARROW_SIZE, ARROW_SIZE)
                .build());
        leftButton = addRenderableWidget(Button.builder(Component.literal("<"),
                        button -> sendNudge(-1))
                .bounds(crossX - ARROW_SIZE - SPACING, crossY - ARROW_SIZE / 2, ARROW_SIZE, ARROW_SIZE)
                .build());
        rightButton = addRenderableWidget(Button.builder(Component.literal(">"),
                        button -> sendNudge(1))
                .bounds(crossX + SPACING, crossY - ARROW_SIZE / 2, ARROW_SIZE, ARROW_SIZE)
                .build());

        int rotateY = crossY + ARROW_SIZE + 2 * SPACING;
        rotateCcwButton = addRenderableWidget(Button.builder(Component.literal("Rotate CCW"),
                        button -> sendRotate(-1))
                .bounds(panelX, rotateY, PANEL_WIDTH / 2 - SPACING / 2, BUTTON_HEIGHT)
                .build());
        rotateCwButton = addRenderableWidget(Button.builder(Component.literal("Rotate CW"),
                        button -> sendRotate(1))
                .bounds(panelX + PANEL_WIDTH / 2 + SPACING / 2, rotateY, PANEL_WIDTH / 2 - SPACING / 2, BUTTON_HEIGHT)
                .build());

        int actionY = rotateY + BUTTON_HEIGHT + SPACING;
        addRenderableWidget(Button.builder(Component.literal("Confirm"),
                        button -> {
                            WorldEditClientNetwork.sendPreviewControl(WorldEditPreviewControlPayload.confirm());
                            closeSilently();
                        })
                .bounds(panelX, actionY, PANEL_WIDTH / 2 - SPACING / 2, BUTTON_HEIGHT)
                .build());
        cancelButton = addRenderableWidget(Button.builder(Component.literal("Cancel"),
                        button -> {
                            WorldEditClientNetwork.sendPreviewControl(WorldEditPreviewControlPayload.cancel());
                            closeSilently();
                        })
                .bounds(panelX + PANEL_WIDTH / 2 + SPACING / 2, actionY, PANEL_WIDTH / 2 - SPACING / 2, BUTTON_HEIGHT)
                .build());

        setInitialFocus(cancelButton);
        updateTooltips();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(this.font, this.title, this.width / 2, 16, 0xFFFFFF);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public void tick() {
        if (!WorldEditClientState.hasPreview()) {
            closeIfOpen();
            return;
        }
        handleCameraInput();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == InputConstants.KEY_A || key == InputConstants.KEY_D
                || key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT
                || key == InputConstants.KEY_W || key == InputConstants.KEY_S
                || key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) {
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (!suppressCancelOnClose) {
            WorldEditClientNetwork.sendPreviewControl(WorldEditPreviewControlPayload.cancel());
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void sendNudge(int direction) {
        int amount = Mth.clamp(step, 1, 10) * direction;
        WorldEditClientNetwork.sendPreviewControl(WorldEditPreviewControlPayload.nudge(axis, amount));
    }

    private void sendRotate(int direction) {
        WorldEditClientNetwork.sendPreviewControl(WorldEditPreviewControlPayload.rotate(axis, direction));
    }

    private void closeSilently() {
        suppressCancelOnClose = true;
        this.minecraft.setScreen(null);
    }

    private void handleCameraInput() {
        if (minecraft == null) {
            return;
        }
        boolean left = InputConstants.isKeyDown(minecraft.getWindow().getWindow(), InputConstants.KEY_A)
                || InputConstants.isKeyDown(minecraft.getWindow().getWindow(), InputConstants.KEY_LEFT);
        boolean right = InputConstants.isKeyDown(minecraft.getWindow().getWindow(), InputConstants.KEY_D)
                || InputConstants.isKeyDown(minecraft.getWindow().getWindow(), InputConstants.KEY_RIGHT);
        if (left != right) {
            float delta = right ? CAMERA_YAW_STEP : -CAMERA_YAW_STEP;
            WorldEditClientState.adjustPreviewYaw(delta);
        }

        boolean up = InputConstants.isKeyDown(minecraft.getWindow().getWindow(), InputConstants.KEY_W)
                || InputConstants.isKeyDown(minecraft.getWindow().getWindow(), InputConstants.KEY_UP);
        boolean down = InputConstants.isKeyDown(minecraft.getWindow().getWindow(), InputConstants.KEY_S)
                || InputConstants.isKeyDown(minecraft.getWindow().getWindow(), InputConstants.KEY_DOWN);
        if (up != down) {
            float delta = up ? -CAMERA_YAW_STEP : CAMERA_YAW_STEP;
            WorldEditClientState.adjustPreviewPitch(delta);
        }
    }

    private void updateTooltips() {
        String axisLabel = axis.name();
        if (upButton != null) {
            upButton.setTooltip(Tooltip.create(Component.literal("Nudge +" + axisLabel)));
        }
        if (downButton != null) {
            downButton.setTooltip(Tooltip.create(Component.literal("Nudge -" + axisLabel)));
        }
        if (leftButton != null) {
            leftButton.setTooltip(Tooltip.create(Component.literal("Nudge -" + axisLabel)));
        }
        if (rightButton != null) {
            rightButton.setTooltip(Tooltip.create(Component.literal("Nudge +" + axisLabel)));
        }
        if (rotateCwButton != null) {
            rotateCwButton.setTooltip(Tooltip.create(Component.literal("Rotate 90 CW around " + axisLabel)));
        }
        if (rotateCcwButton != null) {
            rotateCcwButton.setTooltip(Tooltip.create(Component.literal("Rotate 90 CCW around " + axisLabel)));
        }
    }
}
