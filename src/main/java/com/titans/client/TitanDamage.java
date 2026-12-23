package com.titans.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.titans.entity.TitanEntity;
import com.titans.entity.TitanState;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** How a beaten Titan looks: scorched plating, sparks, smoke from the back, then fire. */
final class TitanDamage {
    private TitanDamage() {}

    /** Places on the hull that give way, in the torso's rest frame: left, up, forward. The worst burn first. */
    static final float[][] WOUNDS = {{0.35F, 7.05F, -1.25F}, {-1.25F, 6.75F, 0.25F}, {1.10F, 6.35F, 0.85F}, {-0.35F, 5.15F, 0.55F}, {0.75F, 7.45F, -0.55F}};

    static float health(TitanEntity titan) {
        return Math.clamp(titan.getHealth() / titan.getMaxHealth(), 0.0F, 1.0F);
    }

    /** 0 clean, 1 scarred, 2 burnt. */
    static int scorch(TitanEntity titan) {
        float h = health(titan);
        return titan.state() == TitanState.DOOMED || h < 0.33F ? 2 : h < 0.66F ? 1 : 0;
    }

    /** How many wounds are on fire. */
    static int fires(TitanEntity titan) {
        if (titan.isDeadOrDying() || titan.state() == TitanState.DOOMED) {
            return WOUNDS.length;
        }
        float h = health(titan);
        return h < 0.18F ? 3 : h < 0.33F ? 2 : 0;
    }

    /** Once per client tick for each Titan in view. */
    static void tick(TitanEntity titan) {
        float h = health(titan);
        RandomSource random = titan.getRandom();
        if (h < 0.75F && random.nextFloat() < 0.03F + (0.75F - h) * 0.14F) {
            Vec3 at = wound(titan, random.nextInt(WOUNDS.length));
            for (int i = 0; i < 7; i++) {
                add(titan, ParticleTypes.ELECTRIC_SPARK, at, 0.12, (random.nextDouble() - 0.5) * 1.3, random.nextDouble() * 0.9, (random.nextDouble() - 0.5) * 1.3);
            }
        }
        if (h < 0.5F && titan.tickCount % (h < 0.33F ? 2 : 4) == 0) {
            add(titan, h < 0.33F ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.LARGE_SMOKE, wound(titan, 0), 0.25, 0, 0.05, 0);
        }
        int fires = fires(titan);
        for (int i = 0; i < fires; i++) {
            if (random.nextInt(3) == 0) {
                add(titan, ParticleTypes.FLAME, wound(titan, i), 0.28, 0, 0.03, 0);
            }
            if (random.nextInt(5) == 0) {
                add(titan, ParticleTypes.LARGE_SMOKE, wound(titan, i).add(0, 0.7, 0), 0.25, 0, 0.06, 0);
            }
        }
        if (fires == WOUNDS.length) {
            if (random.nextInt(4) == 0) {
                add(titan, ParticleTypes.LAVA, wound(titan, random.nextInt(fires)), 0.2, 0, 0, 0);
            }
            if (titan.tickCount % 3 == 0) {
                add(titan, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, wound(titan, 0), 0.4, 0, 0.07, 0);
            }
        }
    }

    private static void add(TitanEntity titan, ParticleOptions what, Vec3 at, double spread, double vx, double vy, double vz) {
        RandomSource r = titan.getRandom();
        titan.level().addParticle(what, true, false, at.x + r.nextGaussian() * spread, at.y + r.nextGaussian() * spread, at.z + r.nextGaussian() * spread, vx, vy, vz);
    }

    private static Vec3 wound(TitanEntity titan, int i) {
        float[] w = WOUNDS[i];
        double yaw = Math.toRadians(titan.getYRot());
        return titan.position().add(w[0] * Math.cos(yaw) - w[2] * Math.sin(yaw), w[1] - 0.25, w[0] * Math.sin(yaw) + w[2] * Math.cos(yaw));
    }

    // ---- scorched copies of the armour texture

    /** Burns patches into the paint, scrapes some down to bare metal. */
    static NativeImage scorch(NativeImage image, int stage) {
        int w = image.getWidth(), h = image.getHeight();
        float threshold = stage == 1 ? 0.60F : 0.47F;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float u = x / (float) w, v = y / (float) h;
                float n = noise(u * 14, v * 14) * 0.5F + noise(u * 31 + 5, v * 31) * 0.3F + noise(u * 90, v * 90 + 9) * 0.2F;
                float burn = Math.clamp((n - threshold) / 0.13F, 0.0F, 1.0F);
                float rim = Math.clamp(1 - Math.abs(n - threshold + 0.02F) / 0.018F, 0.0F, 1.0F) * noise(u * 200, v * 200);
                float scratch = Math.max(0, noise(u * 420 + v * 60, v * 34) - 0.80F) * 5 * (stage == 1 ? 0.5F : 0.9F) * noise(u * 9, v * 9);
                if (burn <= 0 && rim <= 0 && scratch <= 0) {
                    continue;
                }
                int c = image.getPixel(x, y);
                float r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
                float soot = 1 - 0.84F * burn;
                r = r * soot + 10 * burn;
                g = g * soot + 7 * burn;
                b = b * soot + 6 * burn;
                float bare = Math.min(1, rim * 0.8F + scratch * (1 - burn * 0.6F));
                r += (142 - r) * bare;
                g += (134 - g) * bare;
                b += (124 - b) * bare;
                image.setPixel(x, y, c & 0xFF000000 | Math.clamp((int) r, 0, 255) << 16 | Math.clamp((int) g, 0, 255) << 8 | Math.clamp((int) b, 0, 255));
            }
        }
        return image;
    }

    private static float noise(float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(ix, iy) + (hash(ix + 1, iy) - hash(ix, iy)) * fx, b = hash(ix, iy + 1) + (hash(ix + 1, iy + 1) - hash(ix, iy + 1)) * fx;
        return a + (b - a) * fy;
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535.0F;
    }
}
