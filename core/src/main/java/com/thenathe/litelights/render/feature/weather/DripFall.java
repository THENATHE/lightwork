package com.thenathe.litelights.render.feature.weather;

import com.thenathe.litelights.render.feature.particles.ParticleKind;

/**
 * How a drip gets to where it lands: the lifetime, hanging included, and the small push at the
 * start that bring it there exactly as its life ends, whole ticks being too coarse alone.
 */
record DripFall(int lifetime, float startSpeed) {
    /** The fall over this many blocks. */
    static DripFall over(double height) {
        double gravity = ParticleKind.RAIN_DRIP.gravity;
        double drag = ParticleKind.RAIN_DRIP.drag;
        // What the fall alone covers in so many ticks, and what a push of 1 at the start adds to it.
        double fallen = 0.0;
        double pushed = 0.0;
        double speed = 0.0;
        double push = 1.0;
        int ticks = 0;
        while (true) {
            double nextSpeed = (speed + gravity) * drag;
            if (ticks > 0 && fallen + nextSpeed > height) {
                break;
            }
            speed = nextSpeed;
            push *= drag;
            fallen += speed;
            pushed += push;
            ticks++;
        }
        double start = Math.max(0.0, (height - fallen) / pushed);
        // One more: the drip is gone, and splashes, on the tick after it got there.
        return new DripFall(ParticleKind.RAIN_DRIP.hangTicks + ticks + 1, (float) -start);
    }
}
