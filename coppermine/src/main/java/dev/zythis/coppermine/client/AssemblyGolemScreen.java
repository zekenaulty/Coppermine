package dev.zythis.coppermine.client;

import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import dev.zythis.coppermine.AssemblyGolemEntity;
import dev.zythis.coppermine.AssemblyGolemMenu;
import dev.zythis.coppermine.DockedWorkerMenu;
import dev.zythis.coppermine.GolemContent;
import dev.zythis.coppermine.SelectGolemTargetPayload;
import dev.zythis.coppermine.SequencedAssemblyHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Workshop GUI for the Mechanical Assembly Golem:
 * - Ghost target slot (supports JEI drag-and-drop without an item sample, or clicking an item in player inventory)
 * - Multi-recipe variant selector when >1 Sequenced Assembly recipe produces the target item
 * - Live progress bar, step counter, yield rate, required ingredients vs Project Table stock, and idle diagnostics
 */
public final class AssemblyGolemScreen extends StationScreen<AssemblyGolemMenu> {

    /** The golem's own practice on the artwork plate (#140). */
    @Override protected StationProgress progress(){return StationProgress.worker(menu.golem());}
    public static final int W = 248;
    public static final int H = 220;

    private String statusLine = "";
    private Button clearBtn;
    private Button prevRecipeBtn;
    private Button nextRecipeBtn;

    public AssemblyGolemScreen(AssemblyGolemMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = W;
        this.imageHeight = H;
    }

    public int ghostSlotScreenX() {
        return leftPos + AssemblyGolemMenu.GHOST_SLOT_X;
    }

    public int ghostSlotScreenY() {
        return topPos + AssemblyGolemMenu.GHOST_SLOT_Y;
    }

    /** Invoked by JEI's {@code IGhostIngredientHandler} when the player drops any JEI item onto the ghost slot. */
    public void acceptJeiTarget(ItemStack stack) {
        if (!menu.mayEdit()) return;
        ItemStack payloadStack = (stack == null || stack.isEmpty()) ? ItemStack.EMPTY : stack.copyWithCount(1);
        PacketDistributor.sendToServer(new SelectGolemTargetPayload(menu.containerId,menu.golemPos(), payloadStack, Optional.empty()));
    }

    private void clickButton(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
    }

    @Override
    protected void init() {
        super.init();
        if(menu.mounted()){
            addRenderableWidget(StationUi.button(Component.literal("Golems"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,DockedWorkerMenu.BACK))
                .bounds(leftPos+183,topPos+120,58,14).build());
        }
        addRenderableWidget(StationUi.button(Component.literal("Order"),b->clickButton(dev.zythis.coppermine.WorkerProductionMenu.OPEN))
                .bounds(leftPos+5,topPos+120,36,14).build());
        prevRecipeBtn = addRenderableWidget(StationUi.button(Component.literal("<"), b -> clickButton(AssemblyGolemMenu.BTN_PREV_RECIPE))
                .bounds(leftPos + 168, topPos + 25, 16, 18)
                .build());
        prevRecipeBtn.setTooltip(Tooltip.create(Component.literal("Previous Sequenced Assembly recipe for this product")));

        nextRecipeBtn = addRenderableWidget(StationUi.button(Component.literal(">"), b -> clickButton(AssemblyGolemMenu.BTN_NEXT_RECIPE))
                .bounds(leftPos + 186, topPos + 25, 16, 18)
                .build());
        nextRecipeBtn.setTooltip(Tooltip.create(Component.literal("Next Sequenced Assembly recipe for this product")));

        clearBtn = addRenderableWidget(StationUi.button(Component.literal("Clear"), b -> clickButton(AssemblyGolemMenu.BTN_CLEAR))
                .bounds(leftPos + 205, topPos + 25, 35, 18)
                .build());
        clearBtn.setTooltip(Tooltip.create(Component.literal("Clear selected target and return any active workpiece to the Project Table")));

        syncButtons();
    }

    /** The hover report, led by the whole status line when the page had to cut a step's description. */
    private List<Component> statusReport() {
        var report = menu.golem().workReport();
        if (font.width(statusLine) <= W - 20 || statusLine.equals(menu.golem().reportAction())) return report;
        var full = new ArrayList<Component>(report);
        full.add(Math.min(1, full.size()), Component.literal(statusLine));
        return full;
    }

    private void syncButtons() {
        boolean editable = menu.mayEdit();
        boolean multi = menu.recipeCount() > 1;
        prevRecipeBtn.active = editable && multi;
        nextRecipeBtn.active = editable && multi;
        prevRecipeBtn.visible = multi;
        nextRecipeBtn.visible = multi;
        clearBtn.active = editable && !menu.targetStack().isEmpty();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        syncButtons();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (menu.mayEdit()) {
            // Right-clicking the ghost target slot clears it; left-clicking with a carried stack sets it.
            int gx = ghostSlotScreenX();
            int gy = ghostSlotScreenY();
            if (mx >= gx - 1 && mx < gx + 17 && my >= gy - 1 && my < gy + 17) {
                if (button == 1 && !menu.targetStack().isEmpty()) {
                    clickButton(AssemblyGolemMenu.BTN_CLEAR);
                    return true;
                }
                ItemStack carried = menu.getCarried();
                if (button == 0 && !carried.isEmpty()) {
                    acceptJeiTarget(carried);
                    return true;
                }
            }
            // Left-clicking any stack in the read-only player inventory palette assigns that item as the target.
            if (button == 0) {
                for (int i = 0; i < menu.slots.size(); i++) {
                    var slot = menu.getSlot(i);
                    if (mx >= leftPos + slot.x - 1 && mx < leftPos + slot.x + 17
                            && my >= topPos + slot.y - 1 && my < topPos + slot.y + 17) {
                        if (slot.hasItem()) {
                            clickButton(AssemblyGolemMenu.BTN_SAMPLE_BASE + slot.getContainerSlot());
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private static void drawSlotTray(GuiGraphics g, int x, int y, boolean brassHighlight) {
        if(brassHighlight) StationUi.ghostSlot(g,x,y);
        else StationUi.slot(g,x,y);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTicks, int mx, int my) {
        int x = leftPos;
        int y = topPos;

        // Outer slate-brass workshop frame & parchment body
        stationFrame(g, StationArt.ASSEMBLY);
        g.fill(x + 4, y + 4, x + W - 4, y + 19, 0xe0354f48);

        // Target & Progress upper panel
        g.fill(x + 6, y + 22, x + W - 6, y + 60, 0x90e1d6b9);
        drawSlotTray(g, x + AssemblyGolemMenu.GHOST_SLOT_X, y + AssemblyGolemMenu.GHOST_SLOT_Y, true);
        ItemStack target = menu.targetStack();
        if (!target.isEmpty()) {
            g.renderItem(target, x + AssemblyGolemMenu.GHOST_SLOT_X, y + AssemblyGolemMenu.GHOST_SLOT_Y);
        }

        // Progress bar track (x+38 .. x+162, y+34 .. y+43)
        int barX = x + 38;
        int barY = y + 35;
        int barW = menu.recipeCount() > 1 ? 124 : 160;
        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + 8, 0xff4b4c40);
        int totalSteps = menu.totalSteps();
        double fraction=totalSteps<=0?0:(menu.completedSteps()*1000.0+menu.stepPermille())/(totalSteps*1000.0);
        StationUi.progress(g,barX,barY,barW,7,fraction,
                menu.status()==AssemblyGolemEntity.Status.WORKING?StationUi.COPPER:0xff8d7b52);

        // Required Ingredients vs Project Table Stock card
        g.fill(x + 6, y + 63, x + W - 6, y + 123, 0x90ece2c8);

        // Player inventory backing & slots
        g.fill(x + 38, y + 133, x + 210, y + H - 5, 0xffa69a81);
        for (var slot : menu.slots) {
            drawSlotTray(g, x + slot.x, y + slot.y, false);
        }

        // Render ingredient icons inside the Requirements card
        RecipeHolder<SequencedAssemblyRecipe> holder = menu.clientResolvedRecipe();
        if (holder != null) {
            List<SequencedAssemblyHelper.Requirement> reqs =
                    SequencedAssemblyHelper.consolidateRequirements(holder.value());
            long sec = System.currentTimeMillis() / 1000L;
            for (int i = 0; i < reqs.size(); i++) {
                var req = reqs.get(i);
                int col = i % 2;
                int row = i / 2;
                int rx = x + 10 + col * 116;
                int ry = y + 75 + row * 12;
                ItemStack icon = requirementIcon(req, sec);
                if (!icon.isEmpty()) {
                    g.pose().pushPose();
                    g.pose().translate(rx, ry - 1, 0);
                    g.pose().scale(0.65f, 0.65f, 1.0f);
                    g.renderItem(icon, 0, 0);
                    g.pose().popPose();
                }
            }
        }
    }

    private static ItemStack requirementIcon(SequencedAssemblyHelper.Requirement req, long tickSec) {
        if (req.isFluid()) {
            FluidStack[] fluids = req.fluidIngredient().getFluids();
            if (fluids.length > 0) {
                var bucket = fluids[0].getFluid().getBucket();
                if (bucket != Items.AIR) return new ItemStack(bucket);
            }
            return new ItemStack(Items.BUCKET);
        }
        ItemStack[] stacks = req.itemIngredient().getItems();
        if (stacks.length == 0) return ItemStack.EMPTY;
        return stacks[(int) Math.floorMod(tickSec, stacks.length)];
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        int rpm = menu.rpm();
        int su = (int) Math.round(rpm * GolemContent.ASSEMBLY_GOLEM_STRESS);
        String powerText = rpm > 0 ? (rpm + " RPM · " + su + " SU") : "0 RPM";
        StationUi.line(g,font,menu.golem()==null?title:menu.golem().learningSummary(),9,7,W-22-font.width(powerText),StationUi.PANEL_TEXT);
        g.drawString(font, powerText, W - 9 - font.width(powerText), 7, rpm > 0 ? 0xffaee6c5 : 0xffd8c7a0, false);

        ItemStack target = menu.targetStack();
        RecipeHolder<SequencedAssemblyRecipe> holder = menu.clientResolvedRecipe();
        if (target.isEmpty()) {
            StationUi.line(g,font,StationUi.text("choose_target","Drag from JEI or choose below"),38,25,160,StationUi.MUTED);
        } else {
            String suffix="";
            if (menu.recipeCount() > 1) {
                suffix=" (" + (menu.recipeIndex() + 1) + "/" + menu.recipeCount() + ")";
            } else if (holder != null) {
                float chance = holder.value().getOutputChance();
                if (chance < 0.999f) {
                    suffix=String.format(Locale.ROOT, " · %.0f%%", chance * 100f);
                }
            }
            int width=menu.recipeCount()>1?124:160;
            String titleLine=font.plainSubstrByWidth(target.getHoverName().getString(),Math.max(0,width-font.width(suffix)))+suffix;
            g.drawString(font, titleLine, 38, 25, 0xff213e31, false);
        }

        // Status / step line
        var st = menu.status();
        // A docked worker keeps its working status when the belt stops, but nothing moves until it starts again (#551).
        boolean working = st == AssemblyGolemEntity.Status.WORKING
                && !(menu.golem() != null && menu.golem().beltMounted() && menu.golem().workRpm() == 0);
        int statusColor = working ? 0xff1e6840 : 0xff7a4116;
        statusLine = menu.golem()==null?st.label():menu.golem().reportAction();
        if (working && holder != null) {
            int seqLen = Math.max(1, holder.value().getSequence().size());
            int curStep = menu.completedSteps();
            int loopNum = (curStep / seqLen) + 1;
            var spec = SequencedAssemblyHelper.describeStep(holder.value(), curStep);
            statusLine = "Loop " + loopNum + "/" + holder.value().getLoops()
                    + " · Step " + (curStep + 1) + "/" + menu.totalSteps()
                    + " · " + spec.description().getString();
        } else if (st!=AssemblyGolemEntity.Status.MISSING_STEP&&holder != null && menu.totalSteps() > 0 && menu.completedSteps() > 0) {
            statusLine = "Step " + menu.completedSteps() + "/" + menu.totalSteps() + " · " + statusLine;
        }
        StationUi.line(g, font, Component.literal(statusLine), 10, 48, W - 20, statusColor);

        // Requirements header & live stock rows
        g.drawString(font, StationUi.text("requirements","Requirements · stock / batch"), 10, 65, 0xff363d33, false);
        if (holder == null) {
            StationUi.status(g,font,Component.literal(target.isEmpty()
                    ? "No product selected. Open JEI on the right and drag an item into the brass slot."
                    : "No Sequenced Assembly recipe produces this item."),10,82,W-20,3,StationUi.MUTED);
        } else {
            List<SequencedAssemblyHelper.Requirement> reqs =
                    SequencedAssemblyHelper.consolidateRequirements(holder.value());
            long sec = System.currentTimeMillis() / 1000L;
            for (int i = 0; i < reqs.size(); i++) {
                var req = reqs.get(i);
                int avail = menu.availableForRow(i);
                int need = req.amountNeeded();
                boolean ok = avail >= need;
                int col = i % 2;
                int row = i / 2;
                int rx = 23 + col * 116;
                int ry = 76 + row * 12;

                String name = requirementLabel(req, sec);
                String qty = req.isFluid()
                        ? (avail + "/" + need + "mB")
                        : (req.keepOnly() ? (avail >= 1 ? "Tool OK" : "0/1 tool") : (avail + "/" + need));
                int maxNameW = 104 - font.width(qty);
                g.drawString(font, font.plainSubstrByWidth(name, Math.max(24, maxNameW)), rx, ry, 0xff2f332b, false);
                g.drawString(font, qty, 10 + (col + 1) * 116 - 4 - font.width(qty), ry,
                        ok ? 0xff1f6b3b : 0xff9e3818, false);
            }
        }

        g.drawString(font, StationUi.text("inventory_reference","Inventory · click to choose"), 43, 125, 0xff363d33, false);
    }

    private static String requirementLabel(SequencedAssemblyHelper.Requirement req, long sec) {
        if (req.isFluid()) {
            FluidStack[] fluids = req.fluidIngredient().getFluids();
            return fluids.length > 0 ? fluids[0].getHoverName().getString() : "Fluid";
        }
        ItemStack icon = requirementIcon(req, sec);
        return icon.isEmpty() ? "Ingredient" : icon.getHoverName().getString();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTicks) {
        super.render(g, mx, my, partialTicks);
        renderTooltip(g, mx, my);
        if(menu.golem()!=null&&mx>=leftPos+8&&mx<leftPos+W-8&&my>=topPos+45&&my<topPos+62)
            g.renderComponentTooltip(font,statusReport(),mx,my);
        StationUi.learningTooltip(g,font,menu.golem(),leftPos+9,topPos+7,W-18,mx,my);

        int gx = ghostSlotScreenX();
        int gy = ghostSlotScreenY();
        if (mx >= gx - 1 && mx < gx + 17 && my >= gy - 1 && my < gy + 17) {
            ItemStack target = menu.targetStack();
            if (!target.isEmpty()) {
                List<Component> lines = getTooltipFromItem(minecraft, target);
                var holder = menu.clientResolvedRecipe();
                if (holder != null) {
                    lines.add(Component.literal("Recipe: " + holder.id()).withStyle(ChatFormatting.DARK_GRAY));
                }
                lines.add(Component.literal("Right-click or press Clear to unassign").withStyle(ChatFormatting.GOLD));
                g.renderComponentTooltip(font, lines, mx, my);
            } else {
                g.renderComponentTooltip(font, List.of(
                        Component.literal("Target Product (Ghost Slot)").withStyle(ChatFormatting.GOLD),
                        Component.literal("Drag any Sequenced Assembly item from JEI here,").withStyle(ChatFormatting.GRAY),
                        Component.literal("or click an item in your inventory below.").withStyle(ChatFormatting.GRAY)
                ), mx, my);
            }
        }
    }
}
