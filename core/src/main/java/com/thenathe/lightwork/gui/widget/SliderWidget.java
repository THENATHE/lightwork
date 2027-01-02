package com.thenathe.lightwork.gui.widget;

import com.thenathe.lightwork.gui.RowValue;
import com.thenathe.panelwork.widget.Slider;
import net.minecraft.network.chat.Component;

/** A stepped slider for a row: Panelwork's {@link Slider}, moving the row's value between its limits. */
public final class SliderWidget extends Slider {
    public SliderWidget(int w, int h, RowValue row) {
        super(w, h, new Model() {
            @Override
            public int min() {
                return row.min();
            }

            @Override
            public int max() {
                return row.max();
            }

            @Override
            public int step() {
                return row.step();
            }

            @Override
            public int value() {
                return row.value();
            }

            @Override
            public void set(int value) {
                row.set(value);
            }

            @Override
            public Component format(int value) {
                return row.format(value);
            }

            @Override
            public boolean isSetOnRelease() {
                return row.isSetOnRelease();
            }
        });
    }
}
