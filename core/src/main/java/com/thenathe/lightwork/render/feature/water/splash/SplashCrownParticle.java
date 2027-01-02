package com.thenathe.lightwork.render.feature.water.splash;

import com.thenathe.lightwork.render.BlendMath;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Quaternionf;

/**
 * The Advanced splash's rising water: a plume with two side jets that shoots up from the landing
 * point and falls back. Like the ring, its quad keeps one size and the water grows by stepping
 * through frames drawn at the blocks' pixel size ({@link WaterParticleSprites} for other packs). It stands upright and turns only about the
 * vertical to face the camera, so it never tips over when seen from above.
 */
final class SplashCrownParticle extends SingleQuadParticle {
    private final TextureAtlasSprite[] frames;
    private final float halfSide;
    private final int peak;
    private final int riseTicks;
    private final Quaternionf upright = new Quaternionf();

    SplashCrownParticle(ClientLevel level, double x, double surfaceY, double z, int peak, int riseTicks, int fallTicks, int tint) {
        super(level, x, surfaceY, z, WaterParticleSprites.frames(WaterParticleSprites.Set.CROWN)[0]);
        this.frames = WaterParticleSprites.frames(WaterParticleSprites.Set.CROWN);
        this.halfSide = WaterParticleSprites.halfSide(WaterParticleSprites.Set.CROWN, frames[0]);
        // The sprite stands on its bottom row: the quad's centre sits half its height above the water.
        setPos(x, surfaceY + halfSide - 1.0 / 16.0, z);
        this.yo = this.y;
        this.peak = peak;
        this.riseTicks = riseTicks;
        this.lifetime = riseTicks + fallTicks;
        this.quadSize = halfSide;
        this.hasPhysics = false;
        this.gravity = 0.0f;
        this.xd = 0.0;
        this.yd = 0.0;
        this.zd = 0.0;
        // The box holds the quad as it turns to the camera, below its centre too, so culling by box
        // (Particle Core's Bounding Box mode) keeps a plume whose middle is just off screen. It never
        // moves, so the particle's position is never taken back from the box's bottom.
        double middle = this.y;
        setBoundingBox(new AABB(x - halfSide, middle - halfSide, z - halfSide, x + halfSide, middle + halfSide, z + halfSide));
        setColor(BlendMath.red(tint), BlendMath.green(tint), BlendMath.blue(tint));
        setAlpha(0.95f);
    }

    /** The height the water has reached, as a frame index; rises fast, falls back more slowly. */
    private int frameAt(float time) {
        float height;
        if (time < riseTicks) {
            float rise = time / riseTicks;
            height = 1.0f - (1.0f - rise) * (1.0f - rise);
        } else {
            float fall = Math.clamp((time - riseTicks) / (float) (lifetime - riseTicks), 0.0f, 1.0f);
            height = 1.0f - fall * fall;
        }
        return Math.clamp(Math.round(height * peak), 0, frames.length - 1);
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) {
            float left = (lifetime - age) / (float) Math.max(1, lifetime - riseTicks);
            setAlpha(0.95f * Math.clamp(left * 2.0f, 0.0f, 1.0f));
        }
    }

    @Override
    public float getQuadSize(float partialTick) {
        return halfSide;
    }

    @Override
    public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
        if (alpha <= 0.0f) {
            return;
        }
        setSprite(frames[frameAt(age + partialTick)]);
        upright.rotationY(Mth.PI - camera.yRot() * Mth.DEG_TO_RAD);
        extractRotatedQuad(state, camera, upright, partialTick);
    }

    @Override
    protected Layer getLayer() {
        return Layer.TRANSLUCENT;
    }
}
