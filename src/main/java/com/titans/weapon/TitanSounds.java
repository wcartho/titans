package com.titans.weapon;

import com.titans.TitansMod;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The synthesised XO-16 sounds (see tools/make_xo16_sounds.py). */
public final class TitanSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, TitansMod.MODID);

    public static final Supplier<SoundEvent> SHOT = register("xo16.shot");
    public static final Supplier<SoundEvent> SPIN_UP = register("xo16.spin_up");
    public static final Supplier<SoundEvent> SPIN_DOWN = register("xo16.spin_down");
    public static final Supplier<SoundEvent> DRY = register("xo16.dry");
    public static final Supplier<SoundEvent> MAG_RELEASE = register("xo16.mag_release");
    public static final Supplier<SoundEvent> MAG_DROP = register("xo16.mag_drop");
    public static final Supplier<SoundEvent> MAG_IN = register("xo16.mag_in");
    public static final Supplier<SoundEvent> CHARGE_PULL = register("xo16.charge_pull");
    public static final Supplier<SoundEvent> CHARGE_RELEASE = register("xo16.charge_release");
    public static final Supplier<SoundEvent> SERVO = register("xo16.servo");

    public static final Supplier<SoundEvent> POD_OPEN = register("arsenal.pod_open");
    public static final Supplier<SoundEvent> ROCKET_LAUNCH = register("arsenal.rocket_launch");
    public static final Supplier<SoundEvent> ROCKET_MOTOR = register("arsenal.rocket_motor");
    public static final Supplier<SoundEvent> SWORD_DRAW = register("arsenal.sword_draw");
    public static final Supplier<SoundEvent> SWORD_SWING = register("arsenal.sword_swing");
    public static final Supplier<SoundEvent> SWORD_HIT = register("arsenal.sword_hit");
    public static final Supplier<SoundEvent> THRUSTER = register("arsenal.thruster");
    public static final Supplier<SoundEvent> SWORD_BLOCK = register("arsenal.sword_block");
    public static final Supplier<SoundEvent> TITANFALL_IMPACT = register("arsenal.titanfall_impact");
    public static final Supplier<SoundEvent> TITAN_STEP = register("arsenal.titan_step");
    public static final Supplier<SoundEvent> RADIO_BEEP = register("arsenal.radio_beep");
    public static final Supplier<SoundEvent> REPAIR = register("arsenal.repair");
    public static final Supplier<SoundEvent> BATTERY = register("arsenal.battery");

    public static final Supplier<SoundEvent> ALARM = register("arsenal.alarm");

    public static final Supplier<SoundEvent> VORTEX_START = register("arsenal.vortex_start");
    public static final Supplier<SoundEvent> VORTEX_CATCH = register("arsenal.vortex_catch");
    public static final Supplier<SoundEvent> VORTEX_END = register("arsenal.vortex_end");
    public static final Supplier<SoundEvent> SMOKE = register("arsenal.smoke");
    public static final Supplier<SoundEvent> CORE = register("arsenal.core");

    private TitanSounds() {}

    private static Supplier<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(TitansMod.MODID, name)));
    }
}
