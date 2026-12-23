package com.titans.client;

import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

public class TitanRenderState extends LivingEntityRenderState {
    /** Walk cycle, radians. A footfall lands on every multiple of PI. */
    public float gait;
    /** 0..1 how strongly the walk cycle is expressed. */
    public float gaitAmount;
    /** Horizontal speed relative to sprint speed. */
    public float speedNorm;
    /** Torso yaw relative to the legs, degrees. */
    public float torsoTwist;
    /** Aim pitch, degrees (positive = looking down). */
    public float aimPitch;
    /** 1 right after a dash, decays to 0. */
    public float dashLean;
    /** True when the local player is piloting this titan in first person: hide the hull around the camera. */
    public boolean pilotView;
    public boolean occupied;
    public float hatchOpen;
    /** The gun is up and ready (the pilot has control), 0 while it hangs at the hip. */
    public float gunReady;
    public TitanGunFx gun;
    public com.titans.entity.TitanEntity titan;
    public float reloadSeconds = -1;
    public float partial;
    /** 0 clean, 1 scarred, 2 burnt; how many wounds burn; falling from orbit. */
    public int scorch, fires, caught;
    public boolean dropping;
    /** What the skeleton is posed from. */
    final TitanRig.Input rig = new TitanRig.Input();
}
