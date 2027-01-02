package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.math.Transformation;
import dev.zythis.coppermine.FlintlockAppearance;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Native layered item geometry, with a real chamber gear indexed by loading and firing. The pistol and the shotgun share
 * it, each with its own folder of parts; both turn the gear about the same axle.
 */
final class FlintlockItemModel implements IUnbakedGeometry<FlintlockItemModel> {
    private static final List<String> COMMON=List.of("body","mastery_3","mastery_7",
        "core_bronze","core_iron","core_steel","core_diamond","core_netherite","repair",
        "barrel","action","sight","loader");
    private static final List<String> MOVING=List.of("gear","cock_down","cock_up","broken");
    static final IGeometryLoader<FlintlockItemModel> LOADER=(json,context)->new FlintlockItemModel("flintlock",List.of("magazine","laser"));
    static final IGeometryLoader<FlintlockItemModel> SHOTGUN=(json,context)->new FlintlockItemModel("shotgun",List.of("laser","double"));
    private static final int CACHE_LIMIT=512;
    private static final float GEAR_X=6f/16-.5f,GEAR_Y=9.35f/16-.5f;
    private final String folder;
    private final List<String> parts;

    private FlintlockItemModel(String folder,List<String> fittings) {
        this.folder=folder;
        var all=new ArrayList<String>(COMMON);all.addAll(fittings);all.addAll(MOVING);
        parts=List.copyOf(all);
    }

    private ResourceLocation part(String name,boolean gui) {
        return ResourceLocation.fromNamespaceAndPath("coppermine","item/"+folder+"/"+name+(gui?"_gui":"_held"));
    }

    @Override public void resolveParents(Function<ResourceLocation,UnbakedModel> models,IGeometryBakingContext context) {
        for(var name:parts)for(boolean gui:new boolean[]{false,true})models.apply(part(name,gui)).resolveParents(models);
    }

    @Override public BakedModel bake(IGeometryBakingContext context,ModelBaker baker,
                                     Function<Material,TextureAtlasSprite> sprites,ModelState state,ItemOverrides overrides) {
        if(!context.getRootTransform().isIdentity())
            state=UnbakedGeometryHelper.composeRootTransformIntoModelState(state,context.getRootTransform());
        Map<String,BakedModel> gui=new LinkedHashMap<>(),held=new LinkedHashMap<>();
        for(int i=0;i<parts.size();i++) {
            var name=parts.get(i);
            held.put(name,Objects.requireNonNull(baker.bake(part(name,false),state,sprites),name+" held model"));
            var offset=new Transformation(new Vector3f(0,0,i*.0005f),null,null,null);
            var iconState=new SimpleModelState(state.getRotation().compose(offset),state.isUvLocked());
            gui.put(name,Objects.requireNonNull(baker.bake(part(name,true),iconState,sprites),name+" icon model"));
        }
        var gears=new ArrayList<BakedModel>(FlintlockAppearance.GEAR_FRAMES);
        for(int frame=0;frame<FlintlockAppearance.GEAR_FRAMES;frame++) {
            // ModelState rotations act about block center. Move that origin to
            // the chamber axle, rotate, and return it; the rest of the gun is fixed.
            float angle=(float)(Math.PI*2*frame/FlintlockAppearance.GEAR_FRAMES);
            var spin=new Transformation(new Matrix4f().translation(GEAR_X,GEAR_Y,0).rotateZ(angle).translate(-GEAR_X,-GEAR_Y,0));
            var gearState=new SimpleModelState(state.getRotation().compose(spin),state.isUvLocked());
            gears.add(Objects.requireNonNull(baker.bake(part("gear",false),gearState,sprites),"chamber gear "+frame));
        }
        return new Root(gui,held,List.copyOf(gears),context.getTransforms(),sprites.apply(context.getMaterial("particle")),baker,sprites);
    }

    private final class Root extends BakedModelWrapper<BakedModel> {
        private final Map<String,BakedModel> gui,held;
        private final List<BakedModel> gears;
        private final ItemTransforms transforms;
        private final TextureAtlasSprite particle;
        private final ItemOverrides overrides;
        private final Map<FlintlockAppearance.State,Perspectives> views=new LinkedHashMap<>(32,.75f,true) {
            @Override protected boolean removeEldestEntry(Map.Entry<FlintlockAppearance.State,Perspectives> entry) {
                return size()>CACHE_LIMIT;
            }
        };

        Root(Map<String,BakedModel> gui,Map<String,BakedModel> held,List<BakedModel> gears,ItemTransforms transforms,
             TextureAtlasSprite particle,ModelBaker baker,Function<Material,TextureAtlasSprite> sprites) {
            super(held.get("body"));
            this.gui=Map.copyOf(gui);this.held=Map.copyOf(held);this.gears=gears;this.transforms=transforms;this.particle=particle;
            this.overrides=new ItemOverrides(baker,baker.getModel(part("body",false)),List.of(),sprites) {
                @Override public BakedModel resolve(BakedModel original,ItemStack stack,ClientLevel level,LivingEntity entity,int seed) {
                    boolean using=entity!=null&&entity.isUsingItem()
                        &&(entity.getUseItem()==stack||ItemStack.isSameItemSameComponents(entity.getUseItem(),stack));
                    float partial=Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
                    long time=level!=null?level.getGameTime():entity!=null?entity.level().getGameTime():-1;
                    var state=FlintlockAppearance.of(stack,using,using?entity.getTicksUsingItem():0,time,partial);
                    return view(state);
                }
            };
        }

        private Perspectives view(FlintlockAppearance.State state) {
            var cached=views.get(state);if(cached!=null)return cached;
            var icons=new ArrayList<BakedModel>();var models=new ArrayList<BakedModel>();
            for(String name:state.parts()) {
                // A part this weapon has no art for (a fitting only the other weapon takes) is not drawn.
                if(!gui.containsKey(name))continue;
                icons.add(Objects.requireNonNull(gui.get(name),name));
                models.add(name.equals("gear")?gears.get(state.gearFrame()):Objects.requireNonNull(held.get(name),name));
            }
            var result=new Perspectives(new View(List.copyOf(icons),transforms,true,state),
                new View(List.copyOf(models),transforms,false,state),particle);
            views.put(state,result);return result;
        }

        @Override public boolean usesBlockLight(){return false;}
        @Override public boolean isGui3d(){return true;}
        @Override public boolean isCustomRenderer(){return false;}
        @Override public TextureAtlasSprite getParticleIcon(){return particle;}
        @Override public ItemOverrides getOverrides(){return overrides;}
        @Override public ItemTransforms getTransforms(){return transforms;}
        @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack poses,boolean leftHand) {
            return view(FlintlockAppearance.State.IDLE).applyTransform(context,poses,leftHand);
        }
    }

    /** The chosen view is immutable; rendering a GUI never changes a held item's perspective. */
    private static final class Perspectives extends BakedModelWrapper<BakedModel> {
        private final View gui,held;
        private final TextureAtlasSprite particle;
        Perspectives(View gui,View held,TextureAtlasSprite particle){super(held);this.gui=gui;this.held=held;this.particle=particle;}
        @Override public boolean usesBlockLight(){return false;}
        @Override public boolean isGui3d(){return true;}
        @Override public boolean isCustomRenderer(){return false;}
        @Override public TextureAtlasSprite getParticleIcon(){return particle;}
        @Override public ItemOverrides getOverrides(){return ItemOverrides.EMPTY;}
        @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack poses,boolean leftHand) {
            return (context==ItemDisplayContext.GUI?gui:held).applyTransform(context,poses,leftHand);
        }
    }

    private static final class View extends BakedModelWrapper<BakedModel> {
        private final List<BakedModel> passes;
        private final ItemTransforms transforms;
        private final boolean gui;
        private final FlintlockAppearance.State state;
        View(List<BakedModel> passes,ItemTransforms transforms,boolean gui,FlintlockAppearance.State state) {
            super(passes.getFirst());this.passes=passes;this.transforms=transforms;this.gui=gui;this.state=state;
        }
        @Override public boolean usesBlockLight(){return !gui;}
        @Override public boolean isGui3d(){return !gui;}
        @Override public boolean isCustomRenderer(){return false;}
        @Override public ItemOverrides getOverrides(){return ItemOverrides.EMPTY;}
        @Override public ItemTransforms getTransforms(){return transforms;}
        @Override public List<BakedModel> getRenderPasses(ItemStack stack,boolean fabulous){return passes;}
        @Override public BakedModel applyTransform(ItemDisplayContext context,PoseStack poses,boolean leftHand) {
            transforms.getTransform(context).apply(leftHand,poses);
            if(context.firstPerson()) {
                poses.translate(-state.recoil()*.005,-state.reloadTilt()*.003,0);
                poses.mulPose(Axis.ZP.rotationDegrees(state.recoil()*.85f-state.reloadTilt()));
                poses.mulPose(Axis.XP.rotationDegrees(state.reloadTilt()*(leftHand?-1.1f:1.1f)));
            }
            return this;
        }
    }
}
