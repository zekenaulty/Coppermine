package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.client.StationScreen;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import dev.mycraft.copperline.ProjectTableContent;
import dev.mycraft.copperline.ProjectTableMenu;
import dev.mycraft.copperline.client.ProjectTableScreen;
import dev.mycraft.copperline.client.DrawerReserveScreen;
import dev.mycraft.copperline.client.AdvancedWorksClient;
import dev.mycraft.copperline.client.ToolmakingClient;
import dev.mycraft.copperline.client.BeltScreen;
import dev.mycraft.copperline.client.GridCraftingClient;
import dev.mycraft.copperline.client.CompanionScreen;
import dev.mycraft.copperline.client.QuarryOrderScreen;
import dev.mycraft.copperline.client.ArtisanGolemScreen;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import java.util.List;
import java.util.Optional;

@JeiPlugin
public final class ProjectTableJEI implements IModPlugin {
    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("mycraft", "project_table");
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(RecipeTypes.CRAFTING, ProjectTableContent.ITEM.get());
    }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGlobalGuiHandler(new IGlobalGuiHandler() {
            @Override public List<Rect2i> getGuiExtraAreas() {
                return Minecraft.getInstance().screen instanceof StationScreen<?> screen
                        ? screen.portraitAreas() : List.of();
            }
        });
        registration.addGuiContainerHandler(DrawerReserveScreen.class,new IGuiContainerHandler<DrawerReserveScreen>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(DrawerReserveScreen screen) {
                return screen.capabilityAreas();
            }
        });
        registration.addGuiContainerHandler(GridCraftingClient.GridScreen.class,new IGuiContainerHandler<GridCraftingClient.GridScreen>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(GridCraftingClient.GridScreen screen) {
                return screen.capabilityAreas();
            }
        });
        registration.addGuiContainerHandler(QuarryOrderScreen.class,new IGuiContainerHandler<QuarryOrderScreen>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(QuarryOrderScreen screen) {
                return screen.capabilityAreas();
            }
        });
        registration.addGuiContainerHandler(ArtisanGolemScreen.class,new IGuiContainerHandler<ArtisanGolemScreen>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(ArtisanGolemScreen screen) {
                return screen.capabilityAreas();
            }
        });
        registration.addGuiContainerHandler(CompanionScreen.class,new IGuiContainerHandler<CompanionScreen>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(CompanionScreen screen) {
                return screen.capabilityAreas();
            }
        });
        registration.addGuiContainerHandler(BeltScreen.class,new IGuiContainerHandler<BeltScreen>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(BeltScreen screen) {
                return screen.capabilityAreas();
            }
        });
        registration.addGuiContainerHandler(ProjectTableScreen.class,new IGuiContainerHandler<ProjectTableScreen>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(ProjectTableScreen screen) {
                return screen.capabilityAreas();
            }
        });
        registration.addGuiContainerHandler(AdvancedWorksClient.PlantScreen.class,new IGuiContainerHandler<AdvancedWorksClient.PlantScreen>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(AdvancedWorksClient.PlantScreen screen) {
                return screen.capabilityAreas();
            }
        });
        registration.addGuiContainerHandler(ToolmakingClient.Bench.class,new IGuiContainerHandler<ToolmakingClient.Bench>() {
            @Override public List<net.minecraft.client.renderer.Rect2i> getGuiExtraAreas(ToolmakingClient.Bench screen) {
                return screen.capabilityAreas();
            }
        });
    }
    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        var helper = registration.getTransferHelper();
        registration.addRecipeTransferHandler(new IRecipeTransferInfo<ProjectTableMenu, RecipeHolder<CraftingRecipe>>() {
            public Class<ProjectTableMenu> getContainerClass() { return ProjectTableMenu.class; }
            public Optional<MenuType<ProjectTableMenu>> getMenuType() { return Optional.of(ProjectTableContent.MENU.get()); }
            public RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() { return RecipeTypes.CRAFTING; }
            public boolean canHandle(ProjectTableMenu menu, RecipeHolder<CraftingRecipe> recipe) { return !menu.isPinned(); }
            public IRecipeTransferError getHandlingError(ProjectTableMenu menu, RecipeHolder<CraftingRecipe> recipe) {
                return menu.isPinned() ? helper.createUserErrorWithTooltip(Component.translatable("gui.mycraft.project_table.unpin_for_jei")) : null;
            }
            public List<Slot> getRecipeSlots(ProjectTableMenu menu, RecipeHolder<CraftingRecipe> recipe) {
                return List.copyOf(menu.slots.subList(1, 10));
            }
            public List<Slot> getInventorySlots(ProjectTableMenu menu, RecipeHolder<CraftingRecipe> recipe) {
                return menu.transferInventorySlots();
            }
        });
    }
}
