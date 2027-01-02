package com.thenathe.litelights.render.feature.shapes;

import com.google.common.base.Suppliers;
import com.mojang.math.Transformation;
import com.thenathe.litelights.api.VulkanOnly;
import com.thenathe.litelights.render.RenderSettingsAccess;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.dispatch.BlockModelRotation;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.cuboid.ItemModelGenerator;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * A mace with a head: the heavy core it is made from, as its block is loaded, on the handle in the mace's own picture. In the
 * inventory it is the picture alone, and so is a mace that a resource pack gives a model of its own.
 */
public final class MaceModel implements ItemModel {
    private static final float WHOLE_PICTURE = 0.99F;
    /** The picture shows the head from a corner, which makes a cube look wider than its sides are. */
    private static final float SIDE_OF_HEAD = 0.85F;

    private final ItemModel flat;
    private final List<BakedQuad> flatQuads;
    private final ModelRenderProperties properties;
    private final Matrix4fc transformation;
    /** Made when a mace is first drawn, as other models and pictures are still loading before. */
    private final Supplier<@Nullable Shape> shape = Suppliers.memoize(this::makeShape);

    private MaceModel(ItemModel flat, List<BakedQuad> flatQuads, ModelRenderProperties properties, Matrix4fc transformation) {
        this.flat = flat;
        this.flatQuads = flatQuads;
        this.properties = properties;
        this.transformation = transformation;
    }

    public static void register() {
        ModelLoadingPlugin.register(context -> {
            if (VulkanOnly.switchedOff()) {
                return;
            }
            context.modifyItemModelAfterBake().register(ModelModifier.WRAP_PHASE, (model, bake) -> {
                boolean isMace = bake.itemId().equals(BuiltInRegistries.ITEM.getKey(Items.MACE));
                return isMace && bake.sourceModel() instanceof CuboidItemModelWrapper.Unbaked source
                    ? wrapped(model, source, bake.bakingContext().blockModelBaker(), bake.transformation()) : model;
            });
        });
    }

    private static ItemModel wrapped(ItemModel model, CuboidItemModelWrapper.Unbaked source, ModelBaker baker, Matrix4fc transformation) {
        ResolvedModel resolved = baker.getModel(source.model());
        if (!isFlatPicture(resolved)) {
            return model;
        }
        TextureSlots textures = resolved.getTopTextureSlots();
        List<BakedQuad> quads = resolved.bakeTopGeometry(textures, baker, BlockModelRotation.IDENTITY).getAll();
        ModelRenderProperties properties = ModelRenderProperties.fromResolvedModel(baker, resolved, textures);
        return new MaceModel(model, quads, properties, Transformation.compose(transformation, source.transformation()));
    }

    private static boolean isFlatPicture(ResolvedModel model) {
        for (ResolvedModel step = model; step != null; step = step.parent()) {
            if (step.wrapped().geometry() != null) {
                return step.wrapped() instanceof ItemModelGenerator;
            }
        }
        return false;
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext displayContext,
                       @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        boolean isShaped = displayContext != ItemDisplayContext.GUI && RenderSettingsAccess.current().shapes().mace();
        Shape shaped = isShaped ? shape.get() : null;
        if (shaped == null) {
            flat.update(output, item, resolver, displayContext, level, owner, seed);
            return;
        }
        output.appendModelIdentityElement(this);
        if (item.hasFoil()) {
            output.setAnimated();
            output.appendModelIdentityElement(ItemStackRenderState.FoilType.STANDARD);
        }
        addLayer(output, item, displayContext, shaped.handle(), transformation);
        addLayer(output, item, displayContext, shaped.head(), new Matrix4f(transformation).mul(shaped.headPlace()));
    }

    private void addLayer(ItemStackRenderState output, ItemStack item, ItemDisplayContext displayContext, List<BakedQuad> quads, Matrix4fc place) {
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        if (item.hasFoil()) {
            layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
        }
        layer.setExtents(() -> CuboidItemModelWrapper.computeExtents(quads));
        layer.setLocalTransform(place);
        properties.applyToLayer(layer, displayContext);
        layer.setQuads(ItemQuads.split(quads));
    }

    private @Nullable Shape makeShape() {
        BakedQuad front = pictureTowards(Direction.SOUTH);
        BakedQuad back = pictureTowards(Direction.NORTH);
        TexelMask picture = front == null || back == null ? null : SheetQuads.maskOf(front);
        MaceParts parts = picture == null ? null : MaceParts.of(picture);
        List<BakedQuad> core = heavyCore();
        if (parts == null || core.isEmpty()) {
            return null;
        }
        List<BakedQuad> handle = handle(front, back, parts);
        return handle == null ? null : new Shape(handle, core, headPlace(parts, core));
    }

    static @Nullable List<BakedQuad> handle(BakedQuad front, BakedQuad back, MaceParts parts) {
        // as thick as it is wide, where the game makes it one pixel thick
        float half = parts.handleWidth() / 2.0F;
        float outFront = half - (front.position0().z() - 0.5F);
        float outBack = half - (0.5F - back.position0().z());
        List<BakedQuad> walls = SheetQuads.walls(front, parts.handle(), outFront, outFront - half * 2.0F);
        if (walls == null) {
            return null;
        }
        List<BakedQuad> handle = new ArrayList<>(walls);
        handle.addAll(SheetQuads.drawnTexels(front, parts.handle(), outFront));
        handle.addAll(SheetQuads.drawnTexels(back, parts.handle(), outBack));
        return handle;
    }

    /** The one quad with the whole picture on it, or null if there are several, one over the other. */
    private @Nullable BakedQuad pictureTowards(Direction side) {
        BakedQuad found = null;
        for (BakedQuad quad : flatQuads) {
            boolean isWhole = quad.direction() == side && quad.position0().distance(quad.position2()) > WHOLE_PICTURE * Math.sqrt(2.0);
            if (isWhole && found != null) {
                return null;
            }
            found = isWhole ? quad : found;
        }
        return found;
    }

    private static List<BakedQuad> heavyCore() {
        List<BlockStateModelPart> parts = new ArrayList<>();
        Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(Blocks.HEAVY_CORE.defaultBlockState())
            .collectParts(RandomSource.create(0L), parts);
        List<BakedQuad> quads = new ArrayList<>();
        for (BlockStateModelPart part : parts) {
            quads.addAll(part.getQuads(null));
            for (Direction direction : Direction.values()) {
                quads.addAll(part.getQuads(direction));
            }
        }
        return quads;
    }

    /** The core, upright on the handle, with about the bulk of the head in the picture. */
    private static Matrix4f headPlace(MaceParts parts, List<BakedQuad> core) {
        Vector3f least = new Vector3f(Float.MAX_VALUE);
        Vector3f most = new Vector3f(-Float.MAX_VALUE);
        for (BakedQuad quad : core) {
            for (int corner = 0; corner < BakedQuad.VERTEX_COUNT; corner++) {
                Vector3fc place = quad.position(corner);
                least.min(place);
                most.max(place);
            }
        }
        Vector3f middle = new Vector3f(least).add(most).div(2.0F);
        Vector3f size = most.sub(least, new Vector3f());
        float scale = SIDE_OF_HEAD * parts.size() / Math.max(size.y(), Math.max(size.x(), size.z()));
        return new Matrix4f()
            .translate(parts.across(), 1.0F - parts.down(), 0.5F)
            .rotateZ((float) (-Math.PI / 4.0))
            .scale(scale)
            .translate(-middle.x(), -middle.y(), -middle.z());
    }

    private record Shape(List<BakedQuad> handle, List<BakedQuad> head, Matrix4fc headPlace) {
    }
}
