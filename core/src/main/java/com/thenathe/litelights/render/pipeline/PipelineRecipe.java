package com.thenathe.litelights.render.pipeline;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendEquation;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.BlendOp;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PolygonMode;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPassLayout;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.thenathe.litelights.mixin.render.RenderPipelineInvoker;
import com.thenathe.litelights.mixin.render.VertexFormatInvoker;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Everything a pipeline is compiled from, with the formats it draws into, as one line of text. Two pipelines with the same
 * line compile to the same thing, whoever made them, so a line from an earlier session is enough to compile a pipeline
 * before the code that owns it has run.
 */
public record PipelineRecipe(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
    private static final Map<String, UniformType> UNIFORM_TYPES = new HashMap<>();

    static {
        for (UniformType type : UniformType.values()) {
            UNIFORM_TYPES.put(type.name(), type);
        }
    }

    /** The line, or null for the few pipelines it has no words for: passes with several parts, and stencils. */
    public static @Nullable String write(RenderPipeline pipeline, RenderPassLayout.Subpass subpass) {
        RenderPassLayout layout = subpass.renderPassLayout();
        DepthStencilState depth = pipeline.getDepthStencilState();
        if (layout.subpasses().size() != 1 || !layout.equals(PassLayouts.ofFormats(layout.attachmentFormats())) || depth != null && depth.stencilTest() != null) {
            return null;
        }
        JsonObject line = new JsonObject();
        line.addProperty("location", pipeline.getLocation().toString());
        line.add("formats", names(layout.attachmentFormats()));
        JsonObject shaders = new JsonObject();
        pipeline.getShaders().forEach((type, shader) -> shaders.addProperty(type.name(), shader.toString()));
        line.add("shaders", shaders);
        JsonObject values = new JsonObject();
        new TreeMap<>(pipeline.getShaderDefines().values()).forEach(values::addProperty);
        line.add("values", values);
        JsonArray flags = new JsonArray();
        new TreeSet<>(pipeline.getShaderDefines().flags()).forEach(flags::add);
        line.add("flags", flags);
        line.add("uniforms", uniforms(pipeline.getBindGroupLayouts()));
        JsonArray targets = new JsonArray();
        pipeline.getColorTargetStates().forEach(target -> targets.add(target == null ? JsonNull.INSTANCE : target(target)));
        line.add("targets", targets);
        if (depth != null) {
            JsonArray state = new JsonArray();
            state.add(depth.depthTest().name());
            state.add(depth.writeDepth());
            state.add(depth.depthBiasScaleFactor());
            state.add(depth.depthBiasConstant());
            line.add("depth", state);
        }
        line.addProperty("polygons", pipeline.getPolygonMode().name());
        line.addProperty("cull", pipeline.isCull());
        JsonArray vertices = new JsonArray();
        pipeline.getVertexFormatBindings().forEach(format -> vertices.add(format == null ? JsonNull.INSTANCE : vertexFormat(format)));
        line.add("vertices", vertices);
        line.addProperty("topology", pipeline.getPrimitiveTopology().name());
        line.addProperty("constants", pipeline.pushConstantSize());
        return line.toString();
    }

    /** The pipeline a line stands for, or null if the line can't be read. Nobody else gets to hear of the pipeline. */
    public static @Nullable PipelineRecipe read(String text) {
        try {
            JsonObject line = JsonParser.parseString(text).getAsJsonObject();
            Map<ShaderType, Identifier> shaders = new EnumMap<>(ShaderType.class);
            line.getAsJsonObject("shaders").asMap()
                .forEach((type, shader) -> shaders.put(ShaderType.valueOf(type), Identifier.parse(shader.getAsString())));
            Map<String, String> values = new TreeMap<>();
            line.getAsJsonObject("values").asMap().forEach((name, value) -> values.put(name, value.getAsString()));
            TreeSet<String> flags = new TreeSet<>();
            line.getAsJsonArray("flags").forEach(flag -> flags.add(flag.getAsString()));
            List<GpuFormat> formats = line.getAsJsonArray("formats").asList().stream().map(format -> GpuFormat.valueOf(format.getAsString())).toList();
            JsonArray depth = line.getAsJsonArray("depth");
            RenderPipeline pipeline = PipelineVariants.unlisted(() -> RenderPipelineInvoker.litelights$create(
                Identifier.parse(line.get("location").getAsString()),
                shaders,
                new ShaderDefines(values, flags),
                List.of(readUniforms(line.getAsJsonObject("uniforms"))),
                line.getAsJsonArray("targets").asList().stream().map(PipelineRecipe::readTarget).toArray(ColorTargetState[]::new),
                depth == null ? null : new DepthStencilState(CompareOp.valueOf(depth.get(0).getAsString()), depth.get(1).getAsBoolean(),
                    depth.get(2).getAsFloat(), depth.get(3).getAsFloat()),
                PolygonMode.valueOf(line.get("polygons").getAsString()),
                line.get("cull").getAsBoolean(),
                line.getAsJsonArray("vertices").asList().stream().map(PipelineRecipe::readVertexFormat).toArray(VertexFormat[]::new),
                PrimitiveTopology.valueOf(line.get("topology").getAsString()),
                line.get("constants").getAsInt()));
            return new PipelineRecipe(pipeline, PassLayouts.only(PassLayouts.ofFormats(formats)));
        } catch (JsonParseException | IllegalArgumentException | IllegalStateException | NullPointerException | IndexOutOfBoundsException
                 | ClassCastException | UnsupportedOperationException unreadable) {
            return null;
        }
    }

    private static JsonArray names(List<? extends Enum<?>> choices) {
        JsonArray names = new JsonArray();
        choices.forEach(choice -> names.add(choice.name()));
        return names;
    }

    /** By name and in one group: the game puts the groups in another order each session, and numbers the uniforms by its shaders. */
    private static JsonObject uniforms(Collection<BindGroupLayout> layouts) {
        Map<String, String> uniforms = new TreeMap<>();
        for (BindGroupLayout layout : layouts) {
            for (BindGroupLayout.UniformDescription uniform : layout.uniforms()) {
                uniforms.put(uniform.name(), uniform.gpuFormat() == null ? uniform.type().name() : uniform.gpuFormat().name());
            }
        }
        JsonObject written = new JsonObject();
        uniforms.forEach(written::addProperty);
        return written;
    }

    private static BindGroupLayout readUniforms(JsonObject written) {
        List<BindGroupLayout.UniformDescription> uniforms = new ArrayList<>();
        written.asMap().forEach((name, value) -> {
            UniformType type = UNIFORM_TYPES.get(value.getAsString());
            uniforms.add(type != null ? new BindGroupLayout.UniformDescription(name, type)
                : new BindGroupLayout.UniformDescription(name, GpuFormat.valueOf(value.getAsString())));
        });
        return new BindGroupLayout(uniforms);
    }

    private static JsonObject target(ColorTargetState target) {
        JsonObject written = new JsonObject();
        written.addProperty("writes", target.writeMask());
        target.blendFunction().ifPresent(blend -> written.add("blend", names(List.of(
            blend.color().sourceFactor(), blend.color().destFactor(), blend.color().op(),
            blend.alpha().sourceFactor(), blend.alpha().destFactor(), blend.alpha().op()))));
        return written;
    }

    private static @Nullable ColorTargetState readTarget(JsonElement written) {
        if (written.isJsonNull()) {
            return null;
        }
        JsonObject target = written.getAsJsonObject();
        JsonArray blend = target.getAsJsonArray("blend");
        return new ColorTargetState(blend == null ? Optional.empty() : Optional.of(new BlendFunction(readBlend(blend, 0), readBlend(blend, 3))),
            target.get("writes").getAsInt());
    }

    private static BlendEquation readBlend(JsonArray blend, int from) {
        return new BlendEquation(BlendFactor.valueOf(blend.get(from).getAsString()), BlendFactor.valueOf(blend.get(from + 1).getAsString()),
            BlendOp.valueOf(blend.get(from + 2).getAsString()));
    }

    private static JsonObject vertexFormat(VertexFormat format) {
        JsonObject written = new JsonObject();
        written.addProperty("size", format.getVertexSize());
        written.addProperty("step", format.getStepRate());
        JsonArray elements = new JsonArray();
        for (VertexFormatElement element : format.getElements()) {
            JsonArray one = new JsonArray();
            one.add(element.name());
            one.add(element.offset());
            one.add(element.format().name());
            elements.add(one);
        }
        written.add("elements", elements);
        return written;
    }

    private static @Nullable VertexFormat readVertexFormat(JsonElement written) {
        if (written.isJsonNull()) {
            return null;
        }
        JsonObject format = written.getAsJsonObject();
        List<VertexFormatElement> elements = format.getAsJsonArray("elements").asList().stream().map(JsonElement::getAsJsonArray)
            .map(one -> new VertexFormatElement(one.get(0).getAsString(), one.get(1).getAsInt(), GpuFormat.valueOf(one.get(2).getAsString())))
            .toList();
        return VertexFormatInvoker.litelights$create(elements, format.get("size").getAsInt(), format.get("step").getAsInt());
    }
}
