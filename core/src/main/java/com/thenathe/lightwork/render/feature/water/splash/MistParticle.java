package com.thenathe.lightwork.render.feature.water.splash;

import com.thenathe.lightwork.render.BlendMath;
import com.thenathe.lightwork.render.feature.particles.ParticleGrid;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.util.Mth;

/** Spray mist where falling water lands: rises slowly, swells and thins out. */
final class MistParticle extends SingleQuadParticle {
    private static final float GROWTH = 1.2f;

    private final float pixel;
    private final float startSize;
    private final float startAlpha;

    MistParticle(ClientLevel level, double x, double y, double z, float size, float alpha, int tint) {
        super(level, x, y, z, WaterParticleSprites.frames(WaterParticleSprites.Set.MIST)[0]);
        this.pixel = ParticleGrid.pixelSize(ParticleGrid.current().packTexels(), size * (1.0f + GROWTH));
        this.startSize = size;
        this.startAlpha = alpha;
        look(0.0f);
        this.lifetime = 40 + random.nextInt(30);
        this.gravity = -0.06f;
        this.friction = 0.94f;
        this.hasPhysics = false;
        this.xd = (random.nextFloat() - 0.5f) * 0.04f;
        this.yd = 0.02f + random.nextFloat() * 0.03f;
        this.zd = (random.nextFloat() - 0.5f) * 0.04f;
        // A quarter turn at a time, so its pixels stay square to each other's.
        this.roll = random.nextInt(4) * Mth.HALF_PI;
        this.oRoll = roll;
        setColor(BlendMath.red(tint), BlendMath.green(tint), BlendMath.blue(tint));
        setAlpha(alpha);
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) {
            return;
        }
        float progress = age / (float) lifetime;
        look(progress);
        // Fades in quickly, then out slowly.
        float fadeIn = Math.min(1.0f, progress * 6.0f);
        setAlpha(startAlpha * fadeIn * (1.0f - progress));
    }

    /** Its picture and size: whole pixels, one more at a time as it swells. */
    private void look(float progress) {
        int across = ParticleGrid.across(startSize * (1.0f + GROWTH * progress), pixel);
        quadSize = across * pixel * 0.5f;
        setSprite(WaterParticleSprites.at(WaterParticleSprites.Set.MIST, progress, across));
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }
}
