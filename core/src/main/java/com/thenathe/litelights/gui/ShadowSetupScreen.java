package com.thenathe.litelights.gui;

import com.thenathe.litelights.config.EnumOption;
import com.thenathe.litelights.config.LiteLightsOptions;
import com.thenathe.litelights.config.RowState;
import com.thenathe.litelights.config.ShadowSetup;
import com.thenathe.litelights.config.ShadowSetup.Answers;
import com.thenathe.litelights.config.ShadowSetup.Distance;
import com.thenathe.litelights.config.ShadowSetup.Group;
import com.thenathe.litelights.config.ShadowSetup.Intensity;
import com.thenathe.litelights.config.ShadowSetup.Match;
import com.thenathe.litelights.config.ShadowSetup.Quality;
import com.thenathe.litelights.config.ShadowSetup.Type;
import com.thenathe.litelights.gui.widget.Ink;
import com.thenathe.litelights.gui.widget.LiteButton;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * The shadows setup, opened by its button on the General page: four questions, the answers on the left and what
 * the pointed-at one means on the right, and a last step that says what will change. What the answers stand for
 * is in {@link ShadowSetup}. Nothing is set before Apply, and Escape and Cancel leave everything as it is.
 */
public final class ShadowSetupScreen extends Screen {
    private static final String KEY = "litelights.shadow_setup.";
    private static final int PAD = 10;
    private static final int LINE = 10;
    private static final int BUTTON_H = 20;
    private static final int GAP = 4;
    private static final int BOX_PAD = 6;

    public enum Step { TYPE, QUALITY, INTENSITY, DISTANCE, SUMMARY }

    /** An answer to the question of a step. {@code name} is what tests know it by, {@code note} stands under every description. */
    private record Answer(String name, Component label, @Nullable Component tag, Component description, @Nullable Component note,
                          boolean isOffered, BooleanSupplier isChosen, Runnable choose) {
    }

    /** One for each question. */
    private static final int SUMMARY_LINES = 4;

    /** A line of the summary. {@code before} is null where nothing is known of it, or it is the same. */
    private record SummaryLine(Component label, @Nullable Component before, Component after) {
    }

    private final Screen parent;
    private final @Nullable Type typeBefore = ShadowSetup.currentType();
    private final @Nullable Answers before = typeBefore == null ? null : ShadowSetup.startingWith(typeBefore);
    private final List<LiteButton> answerButtons = new ArrayList<>();
    private Step step = Step.TYPE;
    private Type type;
    private @Nullable Quality quality;
    private @Nullable Intensity intensity;
    private @Nullable Distance distance;

    private List<Answer> answers = List.of();
    private List<SummaryLine> summary = List.of();
    private List<Component> summaryNotes = List.of();
    private List<FormattedCharSequence> question = List.of();
    private LiteButton nextButton;
    private LiteButton backButton;
    private LiteButton cancelButton;
    private int panelX;
    private int panelY;
    private int panelW;
    private int panelH;
    private int leftW;
    private int contentY;
    private int contentH;
    private int boxX;
    private int boxW;

    public ShadowSetupScreen(Screen parent) {
        super(Component.translatable(KEY + "title"));
        this.parent = parent;
        startWith(typeBefore != null && ShadowSetup.isOffered(typeBefore) ? typeBefore : Type.LITE);
    }

    private void startWith(Type chosen) {
        Answers start = ShadowSetup.startingWith(chosen);
        type = chosen;
        quality = start.quality();
        intensity = start.intensity();
        distance = start.distance();
    }

    private Answers chosenAnswers() {
        return new Answers(type, quality, intensity, distance);
    }

    @Override
    protected void init() {
        answerButtons.clear();
        panelW = Math.min(440, width - 16);
        int innerW = panelW - 2 * PAD;
        leftW = Math.min(150, innerW * 2 / 5);
        boxW = innerW - PAD - leftW;
        answers = answersOf(step);
        question = font.split(question(step), innerW);

        // The panel is as large as its fullest step, so that the buttons below stay where they are from step to step.
        int questionLines = 0;
        contentH = 5 * (BUTTON_H + GAP) - GAP;
        for (Step any : Step.values()) {
            questionLines = Math.max(questionLines, font.split(question(any), innerW).size());
            contentH = Math.max(contentH, tallestDescription(answersOf(any)));
        }
        contentH = Math.max(contentH, heightOfTypes(typeAnswers()));
        contentH = Math.max(contentH, heightOfSummary(fullestNotes()));
        int aboveContent = PAD + LINE + 4 + questionLines * LINE + 6;
        panelH = aboveContent + contentH + 8 + BUTTON_H + PAD;
        panelX = (width - panelW) / 2;
        panelY = Math.max(4, (height - panelH) / 2);
        contentY = panelY + aboveContent;

        int left = panelX + PAD;
        boxX = left + leftW + PAD;
        int y = contentY;
        for (Answer answer : answers) {
            LiteButton button = new LiteButton(left, y, leftW, BUTTON_H, answer.label(), answer.choose()).chosenWhen(answer.isChosen());
            if (isTagShown(answer)) {
                button.tag(answer.tag());
            }
            button.active = answer.isOffered();
            answerButtons.add(addRenderableWidget(button));
            y += BUTTON_H + GAP;
        }
        if (step == Step.SUMMARY) {
            summary = summaryLines();
            summaryNotes = notesOfSummary();
        }
        addFooter();
    }

    private void addFooter() {
        int y = panelY + panelH - PAD - BUTTON_H;
        Component next = Component.translatable(KEY + (step == Step.SUMMARY ? "apply" : "next"));
        int nextX = panelX + panelW - PAD - buttonWidth(next);
        Component back = Component.translatable(KEY + "back");
        Component cancel = Component.translatable(KEY + "cancel");
        nextButton = new LiteButton(nextX, y, buttonWidth(next), BUTTON_H, next, step == Step.SUMMARY ? this::apply : () -> go(1));
        nextButton.active = ShadowSetup.isOffered(type);
        addRenderableWidget(nextButton);
        backButton = new LiteButton(nextX - GAP - buttonWidth(back), y, buttonWidth(back), BUTTON_H, back, () -> go(-1));
        backButton.active = step != Step.TYPE;
        addRenderableWidget(backButton);
        cancelButton = addRenderableWidget(new LiteButton(panelX + PAD, y, buttonWidth(cancel), BUTTON_H, cancel, this::onClose));
    }

    /** In a small window there may be no room for "Not available", but the button is grey and the reason stands below. */
    private boolean isTagShown(Answer answer) {
        return answer.tag() != null && (answer.isOffered() || labelWidth(answer, true) <= leftW - 8);
    }

    private int labelWidth(Answer answer, boolean withTag) {
        return font.width(answer.label()) + (withTag ? 4 + font.width(answer.tag()) : 0);
    }

    private int buttonWidth(Component label) {
        return Math.max(60, font.width(label) + 20);
    }

    private void go(int steps) {
        step = Step.values()[step.ordinal() + steps];
        rebuildWidgets();
    }

    private void apply() {
        ShadowSetup.apply(chosenAnswers());
        onClose();
    }

    /** For the keyboard: the chosen answer, or Apply once there is nothing left to answer. */
    @Override
    protected void setInitialFocus() {
        GuiEventListener first = nextButton;
        for (int i = 0; i < answers.size(); i++) {
            if (answers.get(i).isChosen().getAsBoolean() && answers.get(i).isOffered()) {
                first = answerButtons.get(i);
            }
        }
        setInitialFocus(first);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    // The questions

    private static Component question(Step step) {
        return Component.translatable(KEY + key(step) + ".question");
    }

    private List<Answer> answersOf(Step asked) {
        return switch (asked) {
            case TYPE -> typeAnswers();
            case QUALITY -> qualityAnswers();
            case INTENSITY -> intensityAnswers();
            case DISTANCE -> distanceAnswers();
            case SUMMARY -> List.of();
        };
    }

    private List<Answer> typeAnswers() {
        List<Answer> found = new ArrayList<>();
        for (Type each : Type.values()) {
            RowState state = ShadowSetup.stateOf(each);
            boolean isOffered = ShadowSetup.isOffered(each);
            Component tag = isOffered ? null : Component.translatable(KEY + "not_available");
            found.add(new Answer(key(each), name(each), tag, Component.translatable(KEY + "type." + key(each) + ".description"),
                    isOffered ? null : reason(state), isOffered, () -> type == each, () -> chooseType(each)));
        }
        return found;
    }

    private void chooseType(Type chosen) {
        if (type != chosen) {
            startWith(chosen);
        }
        nextButton.active = true;
    }

    private List<Answer> qualityAnswers() {
        List<Answer> found = new ArrayList<>();
        for (Quality each : Quality.values()) {
            Component tag = type == Type.RAY_TRACED && each == Quality.LOW ? Component.translatable(KEY + "recommended") : null;
            found.add(new Answer(key(each), name(each), tag, Component.translatable(KEY + "quality." + key(type) + "." + key(each) + ".description"),
                    null, true, () -> quality == each, () -> quality = each));
        }
        // The rows of another type that aren't set yet are nothing the player has tuned.
        if (type == typeBefore) {
            Match<Quality> match = ShadowSetup.matchingQuality(type);
            addOwn(found, match, name(match.step()), null, () -> quality == null, () -> quality = null);
        }
        return found;
    }

    private List<Answer> intensityAnswers() {
        List<Answer> found = new ArrayList<>();
        for (Intensity each : Intensity.values()) {
            found.add(new Answer(key(each), name(each), null, Component.translatable(KEY + "intensity." + key(each) + ".description"), null, true,
                    () -> intensity == each, () -> intensity = each));
        }
        Match<Intensity> match = ShadowSetup.matchingIntensity(type);
        addOwn(found, match, name(match.step()), null, () -> intensity == null, () -> intensity = null);
        return found;
    }

    private List<Answer> distanceAnswers() {
        Component note = type == Type.RAY_TRACED ? Component.translatable(KEY + "distance.ray_traced.note") : null;
        List<Answer> found = new ArrayList<>();
        for (Distance each : Distance.values()) {
            Component description = type == Type.RAY_TRACED
                    ? Component.translatable(KEY + "distance.ray_traced.description", each.blocks(), each.tracedLampBlocks())
                    : Component.translatable(KEY + "distance.description", each.blocks(), each.mobBlocksInSun(), each.mobBlocksByLamps());
            found.add(new Answer(key(each), name(each), Component.translatable(KEY + "distance." + key(each)), description, note, true,
                    () -> distance == each, () -> distance = each));
        }
        Match<Distance> match = ShadowSetup.matchingDistance(type);
        addOwn(found, match, name(match.step()), note, () -> distance == null, () -> distance = null);
        return found;
    }

    /** For settings that are at none of the steps: keep them. */
    private void addOwn(List<Answer> found, Match<?> match, Component closest, @Nullable Component note, BooleanSupplier isChosen, Runnable choose) {
        if (!match.isExact()) {
            found.add(new Answer("custom", Component.translatable(KEY + "custom"), Component.translatable(KEY + "custom.tag"),
                    Component.translatable(KEY + "custom.description", closest, match.differences()), note, true, isChosen, choose));
        }
    }

    // The summary

    private List<SummaryLine> summaryLines() {
        Component typeWas = LiteLightsOptions.LIGHTING_MODE.choiceLabel(LiteLightsOptions.LIGHTING_MODE.get());
        return List.of(
                line("type", type == typeBefore ? null : typeWas, name(type)),
                // the steps of another type mean something else
                line("quality", type == typeBefore ? nameOrCustom(before.quality()) : null, nameOrCustom(quality)),
                line("intensity", before == null ? null : nameOrCustom(before.intensity()), nameOrCustom(intensity)),
                line("distance", before == null ? null : nameOrCustom(before.distance()), nameOrCustom(distance)));
    }

    private static SummaryLine line(String key, @Nullable Component before, Component after) {
        boolean isSame = before != null && before.getString().equals(after.getString());
        return new SummaryLine(Component.translatable(KEY + key), isSame ? null : before, after);
    }

    private List<Component> notesOfSummary() {
        List<Component> notes = new ArrayList<>();
        Map<Group, Integer> counts = ShadowSetup.changesByGroup(chosenAnswers());
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        if (total == 0) {
            notes.add(Component.translatable(KEY + "summary.nothing"));
        } else {
            notes.add(countNote(total, counts));
        }
        if (ShadowSetup.stateOf(type) instanceof RowState.RestartNeeded restart) {
            notes.add(Component.translatableWithFallback(restart.text(), restart.text()));
        }
        notes.add(Component.translatable(KEY + "summary.rest"));
        return notes;
    }

    private static Component countNote(int total, Map<Group, Integer> counts) {
        String parts = counts.entrySet().stream()
                .map(entry -> Component.translatable(KEY + "group." + key(entry.getKey()), entry.getValue()).getString())
                .collect(Collectors.joining(", "));
        return Component.translatable(KEY + (total == 1 ? "summary.one" : "summary.many"), total, parts);
    }

    /** With a change in every group, whatever is chosen so far. */
    private static List<Component> fullestNotes() {
        Map<Group, Integer> counts = new EnumMap<>(Group.class);
        for (Group group : Group.values()) {
            counts.put(group, 10);
        }
        return List.of(countNote(10 * counts.size(), counts), Component.translatable(KEY + "summary.rest"));
    }

    // Names

    private static String key(Enum<?> value) {
        return EnumOption.storedName(value);
    }

    private static Component name(Type type) {
        return Component.translatable("litelights.option.lighting.mode." + key(type));
    }

    private static Component name(Quality quality) {
        return Component.translatable(KEY + "quality." + key(quality));
    }

    private static Component name(Intensity intensity) {
        return Component.translatable(KEY + "intensity." + key(intensity));
    }

    private static Component name(Distance distance) {
        return Component.translatable(KEY + "distance.blocks", distance.blocks());
    }

    private static Component nameOrCustom(@Nullable Enum<?> chosen) {
        return switch (chosen) {
            case Quality quality -> name(quality);
            case Intensity intensity -> name(intensity);
            case Distance distance -> name(distance);
            case null, default -> Component.translatable(KEY + "custom");
        };
    }

    private static Component reason(RowState state) {
        String text = switch (state) {
            case RowState.Unavailable unavailable -> unavailable.reason();
            case RowState.Failed failed -> failed.reason();
            default -> KEY + "not_available";
        };
        return Component.translatableWithFallback(text, text);
    }

    // Drawing

    private int tallestDescription(List<Answer> described) {
        int tallest = 0;
        for (Answer answer : described) {
            tallest = Math.max(tallest, BOX_PAD + LINE + 2 + descriptionHeight(answer) + BOX_PAD);
        }
        return tallest;
    }

    private int descriptionHeight(Answer answer) {
        int lines = split(answer.description()).size();
        return lines * LINE + (answer.note() == null ? 0 : 4 + split(answer.note()).size() * LINE);
    }

    private List<FormattedCharSequence> split(Component text) {
        return font.split(text, boxW - 2 * BOX_PAD);
    }

    /** The answer the pointer or the keyboard is at, else the chosen one. */
    private @Nullable Answer described() {
        for (int i = 0; i < answers.size(); i++) {
            if (Ink.hot(answerButtons.get(i))) {
                return answers.get(i);
            }
        }
        return answers.stream().filter(answer -> answer.isChosen().getAsBoolean()).findFirst().orElse(null);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        graphics.fill(0, 0, width, height, Theme.WORLD_DIM_DOCKED);
        Surfaces.panel(graphics, panelX, panelY, panelW, panelH);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int x = panelX + PAD;
        int y = panelY + PAD;
        graphics.text(font, title, x, y, Theme.TITLE, true);
        Component place = Component.translatable(KEY + "step", step.ordinal() + 1, Step.values().length);
        graphics.text(font, place, panelX + panelW - PAD - font.width(place), y, Theme.CAPTION, false);
        drawLines(graphics, question, x, y + LINE + 4, Theme.TEXT_DIM);

        if (step == Step.SUMMARY) {
            drawSummary(graphics);
            return;
        }
        Answer answer = described();
        if (answer != null) {
            drawDescription(graphics, answer);
        }
        if (step == Step.TYPE) {
            drawReasons(graphics);
        }
    }

    private void drawDescription(GuiGraphicsExtractor graphics, Answer answer) {
        Surfaces.framed(graphics, boxX, contentY, boxW, contentH, Theme.WELL, Theme.CARD_EDGE);
        int x = boxX + BOX_PAD;
        int y = contentY + BOX_PAD;
        graphics.text(font, answer.label(), x, y, Theme.TEXT_STRONG, true);
        y = drawLines(graphics, split(answer.description()), x, y + LINE + 2, Theme.TEXT);
        if (answer.note() != null) {
            drawLines(graphics, split(answer.note()), x, y + 4, Theme.NOTICE);
        }
    }

    /** Below the types, why some can't be chosen, as the keyboard can't point at those. */
    private void drawReasons(GuiGraphicsExtractor graphics) {
        int y = contentY + answers.size() * (BUTTON_H + GAP) + 2;
        for (Answer answer : answers) {
            if (answer.isOffered() || answer.note() == null) {
                continue;
            }
            List<FormattedCharSequence> lines = splitReason(answer);
            y = drawLines(graphics, lines, panelX + PAD, y, Theme.NOTICE) + 2;
        }
    }

    private List<FormattedCharSequence> splitReason(Answer answer) {
        return font.split(Component.translatable(KEY + "why_not", answer.label(), answer.note()), leftW);
    }

    /** The buttons of the types with the reasons below them. */
    private int heightOfTypes(List<Answer> types) {
        int height = types.size() * (BUTTON_H + GAP) + 2;
        for (Answer type : types) {
            if (!type.isOffered() && type.note() != null) {
                height += splitReason(type).size() * LINE + 2;
            }
        }
        return height;
    }

    private void drawSummary(GuiGraphicsExtractor graphics) {
        int left = panelX + PAD;
        int innerW = panelW - 2 * PAD;
        Surfaces.framed(graphics, left, contentY, innerW, contentH, Theme.WELL, Theme.CARD_EDGE);
        int x = left + BOX_PAD;
        int valueX = x + summary.stream().mapToInt(line -> font.width(line.label())).max().orElse(0) + 12;
        int y = contentY + BOX_PAD;
        for (SummaryLine line : summary) {
            graphics.text(font, line.label(), x, y, Theme.TEXT_DIM, false);
            int afterX = valueX;
            if (line.before() != null) {
                Component from = Component.translatable(KEY + "summary.from", line.before());
                graphics.text(font, from, valueX, y, Theme.TEXT_DIM, false);
                afterX += font.width(from);
            }
            graphics.text(font, line.after(), afterX, y, line.before() != null ? Theme.CHANGED : Theme.TEXT_STRONG, false);
            y += LINE + 2;
        }
        y += 4;
        for (List<FormattedCharSequence> note : splitNotes(summaryNotes)) {
            y = drawLines(graphics, note, x, y, Theme.TEXT) + 4;
        }
    }

    private int heightOfSummary(List<Component> notes) {
        int noteLines = splitNotes(notes).stream().mapToInt(lines -> lines.size() * LINE + 4).sum();
        return BOX_PAD + SUMMARY_LINES * (LINE + 2) + 4 + noteLines - 4 + BOX_PAD;
    }

    private List<List<FormattedCharSequence>> splitNotes(List<Component> notes) {
        return notes.stream().map(note -> font.split(note, panelW - 2 * PAD - 2 * BOX_PAD)).toList();
    }

    /** Returns where the next line goes. */
    private int drawLines(GuiGraphicsExtractor graphics, List<FormattedCharSequence> lines, int x, int y, int colour) {
        for (FormattedCharSequence line : lines) {
            graphics.text(font, line, x, y, colour, false);
            y += LINE;
        }
        return y;
    }

    // For QA

    public Step step() {
        return step;
    }

    /** The middle of an answer's button by its name in lower case, or null while there is no such answer. */
    public int @Nullable [] answerPoint(String name) {
        for (int i = 0; i < answers.size(); i++) {
            if (answers.get(i).name().equals(name)) {
                return middle(answerButtons.get(i));
            }
        }
        return null;
    }

    public List<String> answerNames() {
        return answers.stream().map(Answer::name).toList();
    }

    public String chosenAnswer() {
        return answers.stream().filter(answer -> answer.isChosen().getAsBoolean()).map(Answer::name).findFirst().orElse("");
    }

    /** The texts of the description box as they are shown now, or those of the summary. */
    public String shownText() {
        if (step == Step.SUMMARY) {
            String lines = summary.stream().map(line -> line.label().getString() + ": "
                    + (line.before() == null ? "" : line.before().getString() + " > ") + line.after().getString()).collect(Collectors.joining("\n"));
            return lines + "\n" + summaryNotes.stream().map(Component::getString).collect(Collectors.joining("\n"));
        }
        Answer answer = described();
        return answer == null ? "" : answer.description().getString() + (answer.note() == null ? "" : "\n" + answer.note().getString());
    }

    public int[] nextPoint() {
        return middle(nextButton);
    }

    public int[] backPoint() {
        return middle(backButton);
    }

    public int[] cancelPoint() {
        return middle(cancelButton);
    }

    /** What doesn't fit where it is drawn, empty if everything does. */
    public List<String> cutOff() {
        List<String> cut = new ArrayList<>();
        if (panelX < 0 || panelY < 0 || panelX + panelW > width || panelY + panelH > height) {
            cut.add("the panel, " + panelW + " x " + panelH + " in " + width + " x " + height);
        }
        for (Answer answer : answers) {
            int labelW = labelWidth(answer, isTagShown(answer));
            if (labelW > leftW - 8) {
                cut.add("the button " + answer.name() + ", " + labelW + " in " + (leftW - 8));
            }
        }
        if (step == Step.SUMMARY) {
            int needed = heightOfSummary(summaryNotes);
            if (needed > contentH) {
                cut.add("the summary, " + needed + " in " + contentH);
            }
        }
        return cut;
    }

    private static int[] middle(LiteButton button) {
        return new int[] {button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2};
    }
}
