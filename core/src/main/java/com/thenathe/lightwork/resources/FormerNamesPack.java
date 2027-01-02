package com.thenathe.lightwork.resources;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.thenathe.lightwork.api.FormerNames;
import com.thenathe.lightwork.api.LightworkMod;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.IoSupplier;
import org.jspecify.annotations.Nullable;

/**
 * A resource pack that changes Lightwork's assets where they were up to 2.2.3, in {@code assets/litelights},
 * {@code assets/vibrancy} and so on. It is read as if those files were in {@code assets/lightwork}, except where the pack has
 * a file of the same name there too. The ids inside them are read as the present ones, and so are the names of Lightwork's
 * functions, defines and uniforms in a shader. Under their own ids they can still
 * be read as well, as the pack's other files may name them.
 */
public final class FormerNamesPack implements PackResources {
    /** The folder of the files that Lightwork lists in every namespace, where one that is there twice would count twice. */
    private static final String LISTED_BY_LIGHTWORK = "rtx";
    private static final Set<String> TEXT_FILES = Set.of("json", "mcmeta", "properties");
    private static final Set<String> SHADERS = Set.of("glsl", "vsh", "fsh", "comp");

    private final PackResources pack;
    /** The former namespaces it has files in. */
    private final List<String> former;

    private FormerNamesPack(PackResources pack, List<String> former) {
        this.pack = pack;
        this.former = former;
    }

    /** The same packs, with those that use a former name read through this class. */
    public static List<PackResources> read(List<PackResources> packs) {
        List<PackResources> read = new ArrayList<>(packs.size());
        for (PackResources pack : packs) {
            List<String> former = pack.getNamespaces(PackType.CLIENT_RESOURCES).stream().filter(FormerNames.NAMESPACES::contains).sorted().toList();
            read.add(former.isEmpty() ? pack : new FormerNamesPack(pack, former));
        }
        return read;
    }

    @Override
    public @Nullable IoSupplier<InputStream> getResource(PackType type, Identifier location) {
        IoSupplier<InputStream> present = pack.getResource(type, location);
        if (type != PackType.CLIENT_RESOURCES || !location.getNamespace().equals(LightworkMod.NAMESPACE)) {
            return present;
        }
        List<IoSupplier<InputStream>> files = new ArrayList<>();
        for (String namespace : former) {
            IoSupplier<InputStream> file = pack.getResource(type, Identifier.fromNamespaceAndPath(namespace, location.getPath()));
            if (file != null) {
                files.add(file);
            }
        }
        if (files.isEmpty()) {
            return present;
        }
        if (isLanguage(location)) {
            return () -> languageOf(files, present);
        }
        return present != null ? present : renamed(location, files.getFirst());
    }

    @Override
    public void listResources(PackType type, String namespace, String directory, ResourceOutput output) {
        if (type != PackType.CLIENT_RESOURCES || !namespace.equals(LightworkMod.NAMESPACE)) {
            boolean isOurs = directory.equals(LISTED_BY_LIGHTWORK) || directory.startsWith(LISTED_BY_LIGHTWORK + "/");
            if (!isOurs || !former.contains(namespace)) {
                pack.listResources(type, namespace, directory, output);
            }
            return;
        }
        Set<Identifier> listed = new HashSet<>();
        pack.listResources(type, namespace, directory, (location, file) -> {
            listed.add(location);
            output.accept(location, file);
        });
        for (String name : former) {
            pack.listResources(type, name, directory, (location, file) -> {
                Identifier present = LightworkMod.id(location.getPath());
                if (listed.add(present)) {
                    output.accept(present, renamed(present, file));
                }
            });
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> namespaces = pack.getNamespaces(type);
        if (type != PackType.CLIENT_RESOURCES) {
            return namespaces;
        }
        Set<String> present = new HashSet<>(namespaces);
        present.add(LightworkMod.NAMESPACE);
        return present;
    }

    private static IoSupplier<InputStream> renamed(Identifier location, IoSupplier<InputStream> file) {
        String name = location.getPath();
        String extension = name.substring(name.lastIndexOf('.') + 1);
        if (SHADERS.contains(extension)) {
            return () -> stream(FormerNames.inShader(text(file)));
        }
        return TEXT_FILES.contains(extension) ? () -> stream(FormerNames.inText(text(file))) : file;
    }

    private static boolean isLanguage(Identifier location) {
        return location.getPath().startsWith("lang/") && location.getPath().endsWith(".json");
    }

    /** One language file of all the former ones, whose texts had other keys too. */
    private static InputStream languageOf(List<IoSupplier<InputStream>> files, @Nullable IoSupplier<InputStream> present) throws IOException {
        JsonObject texts = new JsonObject();
        for (IoSupplier<InputStream> file : files) {
            for (Map.Entry<String, JsonElement> entry : json(file).entrySet()) {
                texts.add(FormerNames.textKey(entry.getKey()), entry.getValue());
            }
        }
        if (present != null) {
            json(present).entrySet().forEach(entry -> texts.add(entry.getKey(), entry.getValue()));
        }
        return stream(texts.toString());
    }

    private static JsonObject json(IoSupplier<InputStream> file) throws IOException {
        try {
            return JsonParser.parseString(text(file)).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException broken) {
            throw new IOException("Not a language file", broken);
        }
    }

    private static String text(IoSupplier<InputStream> file) throws IOException {
        try (InputStream stream = file.get()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static InputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public @Nullable IoSupplier<InputStream> getRootResource(String... path) {
        return pack.getRootResource(path);
    }

    @Override
    public <T> @Nullable T getMetadataSection(MetadataSectionType<T> type) throws IOException {
        return pack.getMetadataSection(type);
    }

    @Override
    public PackLocationInfo location() {
        return pack.location();
    }

    @Override
    public void close() {
        pack.close();
    }
}
