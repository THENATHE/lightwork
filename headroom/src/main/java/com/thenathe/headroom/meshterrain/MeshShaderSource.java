package com.thenathe.headroom.meshterrain;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline.CreateInfo;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Makes a mesh shader out of a terrain vertex shader, so there is only one place that says where a corner of a block goes
 * and what the fragment shader hears of it. Nobody has to keep a second one in step, and a shader from a resource pack works
 * too.
 *
 * <p>The vertex shader comes with its includes and defines already worked in. Its {@code main()} stays word for word as it
 * is and becomes a function, called once for each corner. Around it,
 * <ul>
 * <li>its inputs become plain variables, filled from Sodium's vertex buffer by the layout of the pipeline's attributes,
 * <li>its outputs become plain variables, copied to the output of that corner afterwards,
 * <li>its uniforms get the bindings the game gave them, as the mesh stage reads the game's own descriptor set.
 * </ul>
 */
final class MeshShaderSource {
    /** A shader that can't be used this way. The pipeline is then left as it is. */
    static final class Unsupported extends Exception {
        Unsupported(String reason) {
            super(reason);
        }
    }

    private static final String QUALIFIERS = "((?:(?:flat|smooth|noperspective|centroid|highp|mediump|lowp)\\s+)*)";
    private static final Pattern IN_OR_OUT = Pattern.compile(
            "layout\\s*\\(\\s*location\\s*=\\s*(\\d+)\\s*\\)\\s*" + QUALIFIERS + "(in|out)\\s+(\\w+)\\s+(\\w+)");
    private static final Pattern ANY_IN_OR_OUT = Pattern.compile("(?:layout\\s*\\([^)]*\\)\\s*)?(?:(?:flat|smooth|noperspective|centroid|invariant|highp|mediump|lowp)\\s+)*(?:in|out)\\b.*", Pattern.DOTALL);
    private static final Pattern UNIFORM = Pattern.compile("(?:layout\\s*\\(([^)]*)\\)\\s*)?uniform\\s+(?:(?:highp|mediump|lowp)\\s+)?(.*)", Pattern.DOTALL);
    private static final Pattern BLOCK_NAME = Pattern.compile("(\\w+)\\s*\\{.*", Pattern.DOTALL);
    private static final Pattern VARIABLE_NAME = Pattern.compile("\\w+\\s+(\\w+)");
    private static final Pattern MAIN = Pattern.compile("\\bvoid\\s+main\\s*\\(\\s*(?:void)?\\s*\\)");
    private static final Pattern BUILT_IN = Pattern.compile("\\bgl_\\w+");
    private static final Pattern OUR_NAMES = Pattern.compile("\\b(?:mesh|Mesh|MESH_)[A-Z]\\w*");

    /** Where uniforms go that the vertex shader names but doesn't read. Nothing is ever bound there. */
    private static final int UNUSED_SET = 3;

    /** What a vertex buffer element is in a shader: its type, and how it is read from the vertex, of which %d is its first word. */
    private record Element(String type, String read) {
    }

    private static final Map<GpuFormat, Element> ELEMENTS = Map.of(
            GpuFormat.RG32_UINT, new Element("uvec2", "uvec2(meshVertexWords[first + %1$du], meshVertexWords[first + %1$du + 1u])"),
            GpuFormat.RG16_UINT, new Element("uvec2", "uvec2(meshVertexWords[first + %1$du] & 0xFFFFu, meshVertexWords[first + %1$du] >> 16u)"),
            GpuFormat.RGBA8_UNORM, new Element("vec4", "unpackUnorm4x8(meshVertexWords[first + %1$du])"),
            GpuFormat.RGBA8_UINT, new Element("uvec4", "uvec4(meshVertexWords[first + %1$du]) >> uvec4(0u, 8u, 16u, 24u) & 0xFFu"));

    private final List<CreateInfo.AttribBinding> attributes;
    private final List<CreateInfo.Uniform> uniforms;
    private final Set<String> extensions = new HashSet<>();
    private final StringBuilder body = new StringBuilder();
    private final StringBuilder outputs = new StringBuilder();
    private final StringBuilder reading = new StringBuilder();
    private final StringBuilder writing = new StringBuilder();
    private int unused;

    private MeshShaderSource(List<CreateInfo.AttribBinding> attributes, List<CreateInfo.Uniform> uniforms) {
        this.attributes = attributes;
        this.uniforms = uniforms;
    }

    /**
     * {@code vertexShader} went through the preprocessor. {@code buffers} and {@code mesh} are {@code buffers.glsl} and
     * {@code terrain.mesh}.
     */
    static String generate(String vertexShader, List<CreateInfo.AttribBinding> attributes, List<CreateInfo.Uniform> uniforms,
                           String buffers, String mesh) throws Unsupported {
        MeshShaderSource source = new MeshShaderSource(attributes, uniforms);
        for (String statement : split(source.withoutDirectives(vertexShader))) {
            source.body.append(source.translate(statement)).append('\n');
        }

        StringBuilder whole = new StringBuilder("#version 460\n#extension GL_EXT_mesh_shader : require\n");
        source.extensions.stream().sorted().forEach(line -> whole.append(line).append('\n'));
        return whole.append(buffers)
                .append("\nvec4 meshPosition;\nint meshVertexIndex;\n")
                .append(source.body)
                .append(source.outputs)
                .append("\nvoid meshReadVertex(uint vertex) {\n    meshVertexIndex = int(vertex);\n    uint first = vertex * ").append(FaceGroups.VERTEX_BYTES / Integer.BYTES).append("u;\n")
                .append(source.reading)
                .append("}\n\nvoid meshWriteVertex(uint target) {\n")
                .append(source.writing)
                .append("}\n\n")
                .append(mesh)
                .toString();
    }

    private String withoutDirectives(String shader) throws Unsupported {
        StringBuilder code = new StringBuilder();
        for (String line : shader.split("\n")) {
            String trimmed = line.strip();
            if (trimmed.startsWith("#extension")) {
                extensions.add(trimmed);
            } else if (!trimmed.startsWith("#")) {
                code.append(line).append('\n');
            } else if (!trimmed.matches("#(?:version|line|pragma)?\\b.*|#")) {
                throw new Unsupported("it still has \"" + trimmed + "\" in it");
            }
        }
        return code.toString();
    }

    /** The declarations and functions of a shader, each with the semicolon or brace that ends it. */
    static List<String> split(String code) throws Unsupported {
        List<String> statements = new ArrayList<>();
        int start = 0;
        int depth = 0;
        boolean isFunction = false;
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '{') {
                isFunction = depth == 0 ? code.substring(start, i).stripTrailing().endsWith(")") : isFunction;
                depth++;
            } else if (c == '}') {
                depth--;
            }
            if (depth < 0) {
                throw new Unsupported("its braces don't match");
            }
            if (depth == 0 && (c == ';' || c == '}' && isFunction)) {
                statements.add(code.substring(start, i + 1).strip());
                start = i + 1;
                isFunction = false;
            }
        }
        if (depth != 0 || !code.substring(start).isBlank()) {
            throw new Unsupported("it ends in the middle of something");
        }
        return statements;
    }

    private String translate(String statement) throws Unsupported {
        Matcher ours = OUR_NAMES.matcher(statement);
        if (ours.find()) {
            throw new Unsupported("it uses the name " + ours.group());
        }
        if (statement.endsWith("}")) {
            return translateFunction(statement);
        }
        String declaration = statement.substring(0, statement.length() - 1).strip();
        Matcher variable = IN_OR_OUT.matcher(declaration);
        if (variable.matches()) {
            int location = Integer.parseInt(variable.group(1));
            String type = variable.group(4);
            String name = variable.group(5);
            if (variable.group(3).equals("in")) {
                addInput(location, type, name);
            } else {
                addOutput(location, variable.group(2), type, name);
            }
            return type + " " + name + ";";
        }
        if (ANY_IN_OR_OUT.matcher(declaration).matches()) {
            throw new Unsupported("it has the input or output \"" + declaration + "\"");
        }
        Matcher uniform = UNIFORM.matcher(declaration);
        return uniform.matches() ? translateUniform(declaration, uniform.group(1), uniform.group(2).strip()) : withoutBuiltIns(statement);
    }

    private static String translateFunction(String function) throws Unsupported {
        return MAIN.matcher(withoutBuiltIns(function)).replaceFirst("void meshVertexMain()");
    }

    /** The position and the number of the vertex are what a mesh shader has too, under names of its own. */
    private static String withoutBuiltIns(String code) throws Unsupported {
        String translated = code.replaceAll("\\bgl_Position\\b", "meshPosition").replaceAll("\\bgl_VertexIndex\\b", "meshVertexIndex");
        Matcher builtIn = BUILT_IN.matcher(translated);
        if (builtIn.find()) {
            throw new Unsupported("it uses " + builtIn.group());
        }
        return translated;
    }

    private void addInput(int location, String type, String name) throws Unsupported {
        for (CreateInfo.AttribBinding attribute : attributes) {
            Element element = ELEMENTS.get(attribute.format());
            if (attribute.location() == location && element != null && element.type().equals(type) && attribute.offset() % Integer.BYTES == 0) {
                reading.append("    ").append(name).append(" = ").append(element.read().formatted(attribute.offset() / Integer.BYTES)).append(";\n");
                return;
            }
        }
        throw new Unsupported("its input " + type + " " + name + " is not in the vertex format");
    }

    private void addOutput(int location, String qualifiers, String type, String name) {
        outputs.append("layout(location = ").append(location).append(") ").append(qualifiers).append("out ").append(type).append(" meshOut_").append(name).append("[").append(FaceGroups.QUADS * 4).append("];\n");
        writing.append("    meshOut_").append(name).append("[target] = ").append(name).append(";\n");
    }

    private String translateUniform(String declaration, String layout, String rest) throws Unsupported {
        if (layout != null && layout.contains("push_constant")) {
            return declaration + ";";
        }
        Matcher name = BLOCK_NAME.matcher(rest);
        boolean isBlock = name.matches();
        if (!isBlock) {
            name = VARIABLE_NAME.matcher(rest);
            if (!name.matches()) {
                throw new Unsupported("it has the uniform \"" + declaration + "\"");
            }
        }
        String others = layout == null ? "" : layout.replaceAll("\\s*\\b(?:set|binding)\\s*=\\s*\\d+\\s*,?", "").strip().replaceAll(",$", "") + ", ";
        return "layout(" + (others.equals(", ") ? "" : others) + place(name.group(1)) + ") uniform " + rest + ";";
    }

    private String place(String uniform) {
        for (CreateInfo.Uniform known : uniforms) {
            if (known.name().equals(uniform)) {
                return "set = 0, binding = " + known.binding();
            }
        }
        return "set = " + UNUSED_SET + ", binding = " + unused++;
    }
}
