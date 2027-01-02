package com.thenathe.lightwork.render.feature.water.splash;

import com.thenathe.lightwork.render.BlendMath;
import com.thenathe.lightwork.render.feature.particles.ParticleGrid;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;

/**
 * A water droplet thrown up by a splash or a waterfall: flies, falls, shrinks through its frames
 * and disappears when it drops back into water or lands.
 */
final class DropletParticle extends SingleQuadParticle {
    /** The largest half size a splash throws up, for the size of its pixels. */
    private static final float LARGEST = 0.12f;

    private final int across;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    DropletParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, float size, int tint) {
        super(level, x, y, z, WaterParticleSprites.frames(WaterParticleSprites.Set.DROPLET)[0]);
        this.xd = xd;
        this.yd = yd;
        this.zd = zd;
        this.gravity = 1.0f;
        this.friction = 0.97f;
        float pixel = ParticleGrid.pixelSize(ParticleGrid.current().packTexels(), LARGEST);
        this.across = ParticleGrid.across(size, pixel);
        this.quadSize = across * pixel * 0.5f;
        setSprite(WaterParticleSprites.at(WaterParticleSprites.Set.DROPLET, 0.0f, across));
        this.lifetime = 20 + random.nextInt(12);
        setSize(0.05f, 0.05f);
        setColor(BlendMath.red(tint), BlendMath.green(tint), BlendMath.blue(tint));
    }

    @Override
    public void tick() {
        super.tick();
        if (removed) {
            return;
        }
        setSprite(WaterParticleSprites.at(WaterParticleSprites.Set.DROPLET, age / (float) lifetime, across));
        if (yd < 0.0 && (onGround || isBackInWater())) {
            remove();
        }
    }

    private boolean isBackInWater() {
        cursor.set(x, y, z);
        var fluid = level.getFluidState(cursor);
        return fluid.is(FluidTags.WATER) && y < cursor.getY() + fluid.getHeight(level, cursor);
    }

    @Override
    protected Layer getLayer() {
        return Layer.OPAQUE;
    }
}
