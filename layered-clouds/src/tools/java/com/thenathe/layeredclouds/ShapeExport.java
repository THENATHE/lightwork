package com.thenathe.layeredclouds;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Deflater;

/**
 * Writes the shape viewer: one HTML file holding clouds of every kind for every {@link FairClouds.Shapes} value, cell for
 * cell as the library answers them, and the page that draws them. Run with {@code ./gradlew shapeViewer
 * -Pshapes.out=<folder>}. A new {@code Shapes} value is picked up by itself.
 *
 * <p>Before it writes, it reads its own data back and compares a share of it with the build the mod is given
 * ({@link ShapeCheck}); a difference stops it.
 */
public final class ShapeExport {
    /** The shape set the mod asks for now (Lightwork's {@code SharedCloudChoice.fairCloudsNow}), which the page opens with. */
    private static final FairClouds.Shapes TODAY = FairClouds.Shapes.ONE_NINE;
    /** The mod's default rows; the shape sets differ only in what they make of them. */
    private static final FairClouds SETTINGS = FairClouds.ONE_FOUR_DEFAULTS;
    private static final List<ShapeWeather> SKIES = List.of(ShapeWeather.CLEAR, ShapeWeather.CLEAR, ShapeWeather.CLEAR, ShapeWeather.CLEAR,
        ShapeWeather.RAIN, ShapeWeather.THUNDER, ShapeWeather.THUNDER, ShapeWeather.ONE_STORM, ShapeWeather.ONE_STORM);
    /** This many clouds of each kind and shape set are compared with the mod's build. */
    private static final int CHECKED_PER_KIND = 3;
    private static final String PAGE = "/shape-viewer/";
    private static final String FILE = "cloud-shapes.html";

    private final int samplesPerKind;
    private final int skiesSearched;
    private final ShapeCheck check = new ShapeCheck();
    private final List<Pack> packs = new ArrayList<>();
    /** Every distinct cloud written so far by its bytes, so shape sets that share a cloud share its data. */
    private final Map<String, Blob> blobs = new LinkedHashMap<>();

    /** Clouds deflated together: one kind of one shape set, or one sky, so the page unpacks only what it shows. */
    private static final class Pack {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    }

    private record Blob(int number, int pack, int offset, CloudCells cells, CloudCells.Faces faces) {
    }

    private ShapeExport(int samplesPerKind, int skiesSearched) {
        this.samplesPerKind = samplesPerKind;
        this.skiesSearched = skiesSearched;
    }

    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args[0]);
        String page = new ShapeExport(Integer.parseInt(args[1]), Integer.parseInt(args[2])).page(args[3]);
        Files.createDirectories(folder);
        Path file = folder.resolve(FILE);
        Files.writeString(file, page);
        System.out.printf(Locale.ROOT, "%s: %.1f MB%n", file, Files.size(file) / 1.0e6);
    }

    private String page(String libraryVersion) throws IOException {
        Map<FairClouds.Shapes, Map<ShapeKind, List<ShapeSamples.Sample>>> chosen = chosen();
        String sets = joined(Arrays.stream(FairClouds.Shapes.values()).map(shapes -> set(shapes, chosen.get(shapes))).toList());
        String kinds = joined(Arrays.stream(ShapeKind.values()).map(kind -> String.format("{\"id\":\"%s\",\"grid\":%d,\"label\":%s,\"about\":%s}",
            kind, kind.grid, quoted(kind.label), quoted(kind.about))).toList());
        String weathers = joined(Arrays.stream(ShapeWeather.values()).map(weather -> String.format("{\"id\":\"%s\",\"label\":%s,\"about\":%s}",
            weather, quoted(weather.label), quoted(weather.about))).toList());
        String grids = joined(LayeredLevels.GRIDS.stream().map(grid -> String.format("{\"cell\":%d,\"bottom\":%d,\"steps\":%d}", grid.cell(),
            grid.bottom(), grid.steps())).toList());
        String clouds = joined(blobs.values().stream().map(ShapeExport::blob).toList());
        System.out.println(check.result());
        String manifest = String.format(Locale.ROOT, "{\"library\":%s,\"step\":%d,\"groundBelow\":%.0f,\"settings\":%s,\"check\":%s,\"grids\":[%s],"
                + "\"kinds\":[%s],\"weathers\":[%s],\"sets\":[%s],\"clouds\":[%s]}", quoted(libraryVersion), LayeredLevels.STEP, ShapeSky.GROUND_BELOW,
            quoted(settings()), quoted(check.result()), grids, kinds, weathers, sets, clouds);
        StringBuilder data = new StringBuilder("<script type=\"application/json\" id=\"manifest\">").append(manifest.replace("<", "\\u003c"))
            .append("</script>\n");
        for (int pack = 0; pack < packs.size(); pack++) {
            data.append("<script type=\"text/plain\" id=\"pack-").append(pack).append("\">").append(deflated(packs.get(pack).bytes.toByteArray()))
                .append("</script>\n");
        }
        return resource("page.html").replace("/* page.css */", resource("page.css")).replace("<!-- data -->", data)
            .replace("/* cells.js */", resource("cells.js")).replace("/* facts.js */", resource("facts.js"))
            .replace("/* render.js */", resource("render.js")).replace("/* page.js */", resource("page.js"));
    }

    /** Clouds of every kind for every shape set, the ones most sets have first, so that two sets can be compared cloud by cloud. */
    private Map<FairClouds.Shapes, Map<ShapeKind, List<ShapeSamples.Sample>>> chosen() {
        Map<FairClouds.Shapes, ShapeSamples> found = new LinkedHashMap<>();
        Map<String, Integer> setsWith = new HashMap<>();
        for (FairClouds.Shapes shapes : FairClouds.Shapes.values()) {
            ShapeSamples samples = new ShapeSamples(SETTINGS.withShapes(shapes), SETTINGS.withShapes(FairClouds.Shapes.ONE_FOUR), 3 * samplesPerKind);
            for (int skyNumber = 1; skyNumber <= skiesSearched; skyNumber++) {
                samples.search(skyNumber);
            }
            samples.found().values().forEach(kind -> kind.forEach(sample -> setsWith.merge(identity(sample), 1, Integer::sum)));
            found.put(shapes, samples);
        }
        Map<FairClouds.Shapes, Map<ShapeKind, List<ShapeSamples.Sample>>> chosen = new LinkedHashMap<>();
        found.forEach((shapes, samples) -> {
            Map<ShapeKind, List<ShapeSamples.Sample>> kinds = new LinkedHashMap<>();
            samples.found().forEach((kind, all) -> {
                System.out.printf("%s %s: %d found%n", shapes, kind, all.size());
                if (all.size() < samplesPerKind) {
                    throw new IllegalStateException("Only " + all.size() + " of " + kind + " for " + shapes + ": search more skies (-Pshapes.skies)");
                }
                // The most widely shared first, then in an order that mixes the skies and the places in them.
                all.sort(Comparator.comparing((ShapeSamples.Sample sample) -> -setsWith.get(identity(sample)))
                    .thenComparing(sample -> LayeredNoise.mix(identity(sample).hashCode())));
                kinds.put(kind, all.subList(0, samplesPerKind));
            });
            chosen.put(shapes, kinds);
        });
        return chosen;
    }

    private static String identity(ShapeSamples.Sample sample) {
        return sample.kind() + " " + sample.skyNumber() + " " + sample.place();
    }

    private String set(FairClouds.Shapes shapes, Map<ShapeKind, List<ShapeSamples.Sample>> chosen) {
        FairClouds fair = SETTINGS.withShapes(shapes);
        List<String> kinds = new ArrayList<>();
        chosen.forEach((kind, samples) -> {
            packs.add(new Pack());
            List<String> written = new ArrayList<>();
            for (int index = 0; index < samples.size(); index++) {
                ShapeSamples.Sample sample = samples.get(index);
                Blob blob = write(sample.cells());
                if (index < CHECKED_PER_KIND) {
                    check.cloud(fair, sample, readBack(blob));
                }
                written.add(sample(sample, blob));
            }
            kinds.add(quoted(kind.name()) + ":[" + joined(written) + "]");
        });
        List<String> skies = new ArrayList<>();
        Map<ShapeWeather, Integer> skyNumbers = new HashMap<>();
        for (ShapeWeather weather : SKIES) {
            ShapeSky sky = ShapeSky.of(skyNumbers.merge(weather, 1, Integer::sum), weather, fair);
            packs.add(new Pack());
            List<Blob> levels = sky.levels().stream().map(this::write).toList();
            List<Blob> fromGround = sky.fromGround().stream().map(this::write).toList();
            check.sky(fair, sky, levels.stream().map(this::readBack).toList(), false);
            check.sky(fair, sky, fromGround.stream().map(this::readBack).toList(), true);
            skies.add(String.format("{\"weather\":\"%s\",\"sky\":%d,\"levels\":%s,\"fromGround\":%s}", weather, sky.skyNumber(),
                levels.stream().map(Blob::number).toList(), fromGround.stream().map(Blob::number).toList()));
        }
        return String.format("{\"id\":\"%s\",\"label\":%s,\"today\":%s,\"samples\":{%s},\"skies\":[%s]}", shapes, quoted(label(shapes)),
            shapes == TODAY, joined(kinds), joined(skies));
    }

    private static String sample(ShapeSamples.Sample sample, Blob blob) {
        StringBuilder json = new StringBuilder(String.format(Locale.ROOT,
            "{\"cloud\":%d,\"sky\":%d,\"weather\":\"%s\",\"place\":%s,\"x\":%.0f,\"z\":%.0f,\"bodies\":%d,\"flatColumns\":%d", blob.number,
            sample.skyNumber(), sample.weather(), quoted(sample.place()), sample.cells().middleX(), sample.cells().middleZ(), sample.bodies(),
            sample.flatColumns()));
        ShapeSamples.Origin body = sample.body();
        if (body != null) {
            json.append(String.format(Locale.ROOT, ",\"latticeX\":%d,\"latticeZ\":%d,\"lift\":%.2f", body.latticeX(), body.latticeZ(), body.lift()));
            if (!body.storm()) {
                json.append(String.format(Locale.ROOT, ",\"rank\":%.3f", body.rank()));
            }
        }
        return json.append('}').toString();
    }

    private static String blob(Blob blob) {
        CloudCells cells = blob.cells;
        return String.format("[%d,%d,%d,%d,%d,%d,%d,%d,%d]", blob.pack, blob.offset, cells.grid(), cells.minX(), cells.minZ(), cells.width(),
            cells.depth(), blob.faces.count(), blob.faces.sum());
    }

    /** Puts a cloud in the last pack, unless the same one is written already. */
    private Blob write(CloudCells cells) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        cells.write(bytes);
        String same = cells.grid() + " " + cells.minX() + " " + cells.minZ() + " " + cells.width() + " " + cells.depth() + " "
            + bytes.toString(StandardCharsets.ISO_8859_1);
        return blobs.computeIfAbsent(same, ignored -> {
            Pack pack = packs.getLast();
            Blob blob = new Blob(blobs.size(), packs.size() - 1, pack.bytes.size(), cells, cells.faces());
            pack.bytes.writeBytes(bytes.toByteArray());
            return blob;
        });
    }

    /** A written cloud as the file has it. */
    private CloudCells readBack(Blob blob) {
        CloudCells written = blob.cells;
        CloudCells read = CloudCells.read(packs.get(blob.pack).bytes.toByteArray(), blob.offset, written.grid(), written.minX(), written.minZ(),
            written.width(), written.depth());
        if (!read.sameAs(written)) {
            throw new IllegalStateException("A cloud read back from the export differs from the one written");
        }
        return read;
    }

    private static String settings() {
        return String.format("density %d %% shared over the levels, largest %d %%, size variation %d %%, tall clouds %d %%, clear patches %d %%",
            SETTINGS.density(), SETTINGS.largest(), SETTINGS.variation(), SETTINGS.tall(), SETTINGS.clearPatches());
    }

    /** ONE_NINE as "1.9 (today)": the version the shapes came with. */
    private static String label(FairClouds.Shapes shapes) {
        List<String> digits = List.of("ZERO", "ONE", "TWO", "THREE", "FOUR", "FIVE", "SIX", "SEVEN", "EIGHT", "NINE", "TEN");
        List<String> parts = Arrays.stream(shapes.name().split("_"))
            .map(part -> digits.contains(part) ? Integer.toString(digits.indexOf(part)) : part.toLowerCase(Locale.ROOT)).toList();
        return String.join(".", parts) + (shapes == TODAY ? " (today)" : "");
    }

    private static String deflated(byte[] bytes) {
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        deflater.setInput(bytes);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[1 << 16];
        while (!deflater.finished()) {
            out.write(buffer, 0, deflater.deflate(buffer));
        }
        deflater.end();
        return Base64.getEncoder().encodeToString(out.toByteArray());
    }

    private static String quoted(String text) {
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private static String joined(List<String> parts) {
        return String.join(",", parts);
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = ShapeExport.class.getResourceAsStream(PAGE + name)) {
            if (in == null) {
                throw new IOException("No " + PAGE + name + " beside the exporter");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
