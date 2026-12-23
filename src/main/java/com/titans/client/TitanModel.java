package com.titans.client;

import com.titans.TitansMod;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/**
 * Phase-1 stand-in body: an original heavy frame made of boxes, built at 1/4 scale
 * (the renderer scales it x4, so 32 model units = 8 blocks). Its job is to show the gait,
 * torso twist and lean clearly while movement feel is tuned. The custom mesh engine replaces it later.
 *
 * Model space: -Y is up, -Z is forward, ground is at y = 24.
 */
public class TitanModel extends EntityModel<TitanRenderState> {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(Identifier.fromNamespaceAndPath(TitansMod.MODID, "titan"), "main");

    private static final float HIP_Y = 7.0F; // feet bottom out at model y = 24 (ground): 7 + 1 + 7.5 + 7 + 1.5 + 0 = 24
    private static final int OPTIC_U = 112, OPTIC_V = 112;

    private final ModelPart hips, torso, hull, head;
    private final ModelPart leftThigh, leftShin, leftFoot, rightThigh, rightShin, rightFoot;
    private final ModelPart leftArm, leftForearm, rightArm, rightForearm;

    public TitanModel(ModelPart root) {
        super(root);
        this.hips = root.getChild("hips");
        this.leftThigh = this.hips.getChild("left_thigh");
        this.leftShin = this.leftThigh.getChild("left_shin");
        this.leftFoot = this.leftShin.getChild("left_foot");
        this.rightThigh = this.hips.getChild("right_thigh");
        this.rightShin = this.rightThigh.getChild("right_shin");
        this.rightFoot = this.rightShin.getChild("right_foot");
        this.torso = this.hips.getChild("torso");
        this.hull = this.torso.getChild("hull");
        this.head = this.torso.getChild("head");
        this.leftArm = this.torso.getChild("left_arm");
        this.leftForearm = this.leftArm.getChild("left_forearm");
        this.rightArm = this.torso.getChild("right_arm");
        this.rightForearm = this.rightArm.getChild("right_forearm");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        PartDefinition hips = root.addOrReplaceChild("hips",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-5.0F, -2.0F, -3.5F, 10.0F, 4.0F, 7.0F)      // pelvis block
                        .texOffs(0, 0).addBox(-3.0F, -3.0F, 1.5F, 6.0F, 3.0F, 3.0F),       // rear actuator housing
                PartPose.offset(0.0F, HIP_Y, 0.0F));

        addLeg(hips, "left", 5.5F, false);
        addLeg(hips, "right", -5.5F, true);

        PartDefinition torso = hips.addOrReplaceChild("torso", CubeListBuilder.create(),
                PartPose.offset(0.0F, -1.5F, 0.0F));

        // The hull: broad, forward-hunched chest with a heavy back module and a sloped front plate.
        torso.addOrReplaceChild("hull",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-7.0F, -10.5F, -5.0F, 14.0F, 10.0F, 10.0F)   // core
                        .texOffs(0, 0).addBox(-6.0F, -9.5F, -6.5F, 12.0F, 7.0F, 1.5F)      // front armor plate
                        .texOffs(0, 0).addBox(-5.0F, -11.5F, 3.0F, 10.0F, 9.0F, 4.5F)      // back module / reactor
                        .texOffs(0, 0).addBox(-4.0F, -1.0F, -4.0F, 8.0F, 2.0F, 7.0F)       // waist ring
                        .texOffs(0, 0).addBox(-8.5F, -11.0F, -3.0F, 3.0F, 3.0F, 7.0F)      // left shoulder yoke
                        .texOffs(0, 0).addBox(5.5F, -11.0F, -3.0F, 3.0F, 3.0F, 7.0F),      // right shoulder yoke
                PartPose.rotation(0.12F, 0.0F, 0.0F));

        // Low sensor head sunk between the yokes.
        torso.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.5F, -2.5F, -3.0F, 5.0F, 2.5F, 4.5F)
                        .texOffs(OPTIC_U, OPTIC_V).addBox(-2.0F, -1.9F, -3.35F, 4.0F, 0.9F, 0.4F), // optic strip
                PartPose.offset(0.0F, -10.5F, -2.5F));

        addArm(torso, "left", 9.0F, false);
        addArm(torso, "right", -9.0F, true);

        return LayerDefinition.create(mesh, 128, 128);
    }

    private static void addLeg(PartDefinition hips, String side, float x, boolean mirror) {
        PartDefinition thigh = hips.addOrReplaceChild(side + "_thigh",
                CubeListBuilder.create().mirror(mirror)
                        .texOffs(0, 0).addBox(-2.0F, -1.0F, -2.5F, 4.0F, 8.5F, 5.0F)
                        .texOffs(0, 0).addBox(-2.6F, -1.5F, -3.0F, 5.2F, 3.5F, 6.0F),        // hip actuator
                PartPose.offset(x, 1.0F, 0.0F));
        PartDefinition shin = thigh.addOrReplaceChild(side + "_shin",
                CubeListBuilder.create().mirror(mirror)
                        .texOffs(0, 0).addBox(-1.8F, 0.0F, -2.0F, 3.6F, 7.0F, 4.0F)
                        .texOffs(0, 0).addBox(-2.2F, -1.0F, -3.0F, 4.4F, 3.0F, 2.0F),        // knee guard
                PartPose.offset(0.0F, 7.5F, 0.0F));
        shin.addOrReplaceChild(side + "_foot",
                CubeListBuilder.create().mirror(mirror)
                        .texOffs(0, 0).addBox(-2.6F, 0.0F, -4.5F, 5.2F, 1.5F, 7.5F),
                PartPose.offset(0.0F, 7.0F, 0.0F));
    }

    private static void addArm(PartDefinition torso, String side, float x, boolean mirror) {
        PartDefinition arm = torso.addOrReplaceChild(side + "_arm",
                CubeListBuilder.create().mirror(mirror)
                        .texOffs(0, 0).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 7.5F, 4.0F)
                        .texOffs(0, 0).addBox(mirror ? -3.5F : -1.5F, -3.5F, -3.5F, 5.0F, 4.0F, 7.0F), // shoulder pad
                PartPose.offset(x, -9.0F, -0.5F));
        CubeListBuilder forearm = CubeListBuilder.create().mirror(mirror)
                .texOffs(0, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 7.5F, 5.0F)
                .texOffs(0, 0).addBox(-2.0F, 7.5F, -2.0F, 4.0F, 3.0F, 4.0F);                  // fist / hand block
        if (mirror) {
            // right forearm carries the primary weapon, barrel pointing forward
            forearm.texOffs(0, 0).addBox(-1.5F, 3.0F, -11.0F, 3.0F, 3.0F, 10.0F)
                    .texOffs(0, 0).addBox(-2.0F, 2.5F, -3.0F, 4.0F, 4.5F, 5.0F);
        }
        arm.addOrReplaceChild(side + "_forearm", forearm, PartPose.offset(0.0F, 6.5F, 0.0F));
    }

    @Override
    public void setupAnim(TitanRenderState s) {
        super.setupAnim(s);
        float g = s.gait;
        float amp = s.gaitAmount;
        float sp = Math.clamp(s.speedNorm, 0.0F, 1.2F);
        float swing = (0.38F + 0.22F * sp) * amp;     // longer strides at speed
        float lift = (0.55F + 0.35F * sp) * amp;

        // ---- legs: left heel-strike at g = 0, right at g = PI
        float c = Mth.cos(g), sn = Mth.sin(g);
        this.leftThigh.xRot = -c * swing;
        this.rightThigh.xRot = c * swing;
        this.leftShin.xRot = Math.max(0.0F, -sn) * lift;   // left knee folds while it swings forward
        this.rightShin.xRot = Math.max(0.0F, sn) * lift;
        this.leftFoot.xRot = -(this.leftThigh.xRot + this.leftShin.xRot);  // keep soles flat
        this.rightFoot.xRot = -(this.rightThigh.xRot + this.rightShin.xRot);

        // ---- hips: drop on contact, sway toward the planted leg, breathing when idle
        float contact = 1.0F - Math.abs(sn);               // 1 at footfall
        this.hips.y += contact * 0.55F * amp + Mth.sin(s.ageInTicks * 0.06F) * 0.12F * (1.0F - amp);
        this.hips.zRot = sn * 0.035F * amp;

        // ---- torso: twist toward aim, lean into speed and dashes, counter-sway
        this.torso.yRot = s.torsoTwist * Mth.DEG_TO_RAD;
        this.torso.xRot = 0.06F * sp + 0.22F * s.dashLean + Math.clamp(s.aimPitch, -40.0F, 40.0F) * Mth.DEG_TO_RAD * 0.25F;
        this.torso.zRot = -this.hips.zRot * 1.4F;

        // ---- head tracks remaining aim pitch
        this.head.xRot = Math.clamp(s.aimPitch, -45.0F, 45.0F) * Mth.DEG_TO_RAD * 0.5F;

        // ---- arms: left counter-swings, right holds the weapon on target
        this.leftArm.xRot = c * 0.18F * amp - 0.1F;
        this.leftArm.zRot = -0.06F;
        this.leftForearm.xRot = -0.35F - Math.max(0.0F, c) * 0.15F * amp;
        float aim = Math.clamp(s.aimPitch, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
        this.rightArm.xRot = -0.55F + aim * 0.6F;
        this.rightArm.zRot = 0.05F;
        this.rightForearm.xRot = -0.95F + aim * 0.4F;

        // ---- pilot view: hide the hull and head so the cockpit camera isn't inside geometry
        this.hull.visible = !s.pilotView;
        this.head.visible = !s.pilotView;
    }
}
