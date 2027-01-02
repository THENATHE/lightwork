package com.thenathe.vibrancyvulkanized.air;

import com.thenathe.litelights.api.ArrivalBudget;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

/**
 * Reads the air of sections that have no mesh from the blocks of the world. Sodium only builds what it gets to from the
 * camera, which leaves out most of the rock, and with all of that open every cave would connect to the next. Once there is a
 * mesh, what was found out with it counts.
 */
final class UnbuiltAir {
    /** Copying the blocks of one takes about a microsecond. */
    private static final int READ_PER_FRAME = 128;

    private record Blocks(AirMap.Section section, int request, PalettedContainer<BlockState> states) {
    }

    private record Answer(AirMap.Section section, int request, SectionAir air) {
    }

    private final AirMap map;
    private final ArrayDeque<AirMap.Section> waiting = new ArrayDeque<>();
    private final Queue<Answer> answers = new ConcurrentLinkedQueue<>();

    UnbuiltAir(AirMap map) {
        this.map = map;
    }

    /** For a section that is new, or whose blocks changed. */
    void ask(int x, int y, int z) {
        AirMap.Section section = map.find(x, y, z);

        if (section != null && !section.isBuilt && !section.isWaiting) {
            section.isWaiting = true;
            waiting.add(section);
        }
    }

    /** Once a frame. */
    void update(ClientLevel level) {
        for (Answer answer = answers.poll(); answer != null; answer = answers.poll()) {
            // the blocks could have changed again since they were copied
            if (answer.section.request == answer.request) {
                map.setUnbuilt(answer.section, answer.air);
            }
        }

        if (waiting.isEmpty()) {
            return;
        }

        List<Blocks> read = new ArrayList<>();

        try (ArrivalBudget.Part part = ArrivalBudget.shared().begin(Math.min(waiting.size(), READ_PER_FRAME), ArrivalBudget.shared().frame())) {
            while (!waiting.isEmpty() && read.size() < READ_PER_FRAME && part.hasRoom()) {
                AirMap.Section section = waiting.poll();
                section.isWaiting = false;

                if (!section.isGone && !section.isBuilt) {
                    section.request++;
                    read(level, section, read);
                }
            }
        }

        if (!read.isEmpty()) {
            ClosedStates states = ClosedStates.with(Minecraft.getInstance().getModelManager().getBlockStateModelSet());
            Util.backgroundExecutor().execute(() -> read.forEach(blocks -> answers.add(work(blocks, states))));
        }
    }

    private void read(ClientLevel level, AirMap.Section section, List<Blocks> read) {
        LevelChunk chunk = level.getChunkSource().getChunk(section.x, section.z, false);
        int index = level.getSectionIndexFromSectionY(section.y);

        if (chunk == null || index < 0 || index >= chunk.getSectionsCount()) {
            map.setUnbuilt(section, SectionAir.OPEN);
            return;
        }

        LevelChunkSection blocks = chunk.getSection(index);

        if (blocks.hasOnlyAir()) {
            map.setUnbuilt(section, SectionAir.OPEN);
        } else {
            read.add(new Blocks(section, section.request, blocks.getStates().copy()));
        }
    }

    private static Answer work(Blocks blocks, ClosedStates states) {
        return new Answer(blocks.section, blocks.request, SectionAir.of(states.of(blocks.states::get)));
    }
}
