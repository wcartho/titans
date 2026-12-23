package com.titans.client;

import com.titans.entity.TitanEntity;
import com.titans.network.TitanPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client reaction to rounds: where they landed. The gun's own motion is driven by the synced shot counter. */
public final class TitanShots {
    private TitanShots() {}

    public static void onShot(TitanPayloads.ShotFx msg, IPayloadContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity e = mc.level.getEntity(msg.titan());
        if (!(e instanceof TitanEntity titan)) {
            return;
        }
        Vec3 hit = new Vec3(msg.hit());
        Vec3 normal = new Vec3(msg.normal());
        TitanGunFx.of(titan).addTracer(hit);
        if (msg.kind() == 2 && TitanCamera.pilotedTitan() == titan) {
            TitanGunFx.of(titan).hitMarker = 1.0F;
        }
        if (msg.kind() == 1) {
            for (int i = 0; i < 3; i++) {
                Vec3 s = normal.scale(0.12 + 0.1 * mc.level.getRandom().nextDouble()).add(
                        (mc.level.getRandom().nextDouble() - 0.5) * 0.18, (mc.level.getRandom().nextDouble() - 0.5) * 0.18,
                        (mc.level.getRandom().nextDouble() - 0.5) * 0.18);
                mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, hit.x, hit.y, hit.z, s.x, s.y, s.z);
            }
            var state = mc.level.getBlockState(net.minecraft.core.BlockPos.containing(hit.subtract(normal.scale(0.05))));
            if (!state.isAir()) {
                for (int i = 0; i < 4; i++) {
                    mc.level.addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, state),
                            hit.x, hit.y, hit.z, normal.x * 0.15 + (mc.level.getRandom().nextDouble() - 0.5) * 0.2,
                            normal.y * 0.15 + mc.level.getRandom().nextDouble() * 0.12, normal.z * 0.15 + (mc.level.getRandom().nextDouble() - 0.5) * 0.2);
                }
            }
            mc.level.addParticle(ParticleTypes.POOF, hit.x + normal.x * 0.1, hit.y + normal.y * 0.1, hit.z + normal.z * 0.1,
                    normal.x * 0.03, normal.y * 0.03 + 0.01, normal.z * 0.03);
        } else if (msg.kind() == 2) {
            mc.level.addParticle(ParticleTypes.CRIT, hit.x, hit.y, hit.z, normal.x * 0.2, normal.y * 0.2 + 0.1, normal.z * 0.2);
        }
    }
}
