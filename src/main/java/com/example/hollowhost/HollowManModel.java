package com.example.hollowhost;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

/** Built at 2x resolution (texture 256x256) and scaled 0.5 by the renderer. Total height ~2.4 blocks. */
public class HollowManModel extends EntityModel<HollowManEntity> implements ArmedModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(new ResourceLocation(HollowHostMod.MODID, "hollow_man"), "main");
    private final ModelPart root, head, rArm, lArm, rLeg, lLeg;

    public HollowManModel(ModelPart root) {
        this.root = root;
        this.head = root.getChild("head");
        this.rArm = root.getChild("right_arm");
        this.lArm = root.getChild("left_arm");
        this.rLeg = root.getChild("right_leg");
        this.lLeg = root.getChild("left_leg");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition r = mesh.getRoot();
        r.addOrReplaceChild("body", CubeListBuilder.create().texOffs(130, 40).addBox(-8, -32, -4, 16, 28, 8), PartPose.ZERO);
        r.addOrReplaceChild("dress", CubeListBuilder.create().texOffs(0, 130).addBox(-9, -31, -5, 18, 35, 10), PartPose.ZERO);
        PartDefinition h = r.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-7, -10, -6, 14, 20, 12), PartPose.offset(0, -42, 0));
        h.addOrReplaceChild("hair_top", CubeListBuilder.create().texOffs(60, 0).addBox(-10, -13, -6, 20, 3, 15), PartPose.ZERO);
        h.addOrReplaceChild("hair_back", CubeListBuilder.create().texOffs(0, 40).addBox(-8, -10, 5, 16, 34, 4), PartPose.ZERO);
        h.addOrReplaceChild("hair_r", CubeListBuilder.create().texOffs(44, 40).addBox(-10, -11, -6, 3, 35, 15), PartPose.ZERO);
        h.addOrReplaceChild("hair_l", CubeListBuilder.create().texOffs(84, 40).addBox(7, -11, -6, 3, 35, 15), PartPose.ZERO);
        r.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(60, 130).addBox(-2, -2, -2, 4, 38, 4), PartPose.offset(-11, -30, 0));
        r.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(80, 130).addBox(-2, -2, -2, 4, 38, 4), PartPose.offset(11, -30, 0));
        r.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(100, 130).addBox(-3, 0, -3, 6, 28, 6), PartPose.offset(-4, -4, 0));
        r.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(130, 130).addBox(-3, 0, -3, 6, 28, 6), PartPose.offset(4, -4, 0));
        return LayerDefinition.create(mesh, 256, 256);
    }

    @Override
    public void setupAnim(HollowManEntity e, float limbSwing, float limbSwingAmount, float age, float netHeadYaw, float headPitch) {
        int st = e.getState(), t = e.getStateTime();
        float sit = (st == HollowManEntity.SIT || st == HollowManEntity.TURN) ? 1f
                : st == HollowManEntity.RISE ? Mth.clamp(1f - t / 45f, 0f, 1f) : 0f;
        float s = sit * sit * (3f - 2f * sit);
        root.y = 24f * s;

        float sw = limbSwing * 0.6662f, amp = Mth.clamp(limbSwingAmount, 0f, 1f);
        float legSwing = (1f - s) * amp * 1.1f;
        rLeg.xRot = Mth.cos(sw) * legSwing - 1.45f * s;
        lLeg.xRot = Mth.cos(sw + Mth.PI) * legSwing - 1.45f * s;
        rLeg.yRot = 0.2f * s; lLeg.yRot = -0.2f * s;

        float ar = Mth.cos(sw + Mth.PI) * 0.7f * amp, al = Mth.cos(sw) * 0.7f * amp;
        boolean reach = st == HollowManEntity.CHASE || st == HollowManEntity.GRAB || st == HollowManEntity.FLIP;
        if (reach) { float w = Mth.sin(age * 0.9f) * 0.12f; ar = -1.5f + w; al = -1.5f - w; }
        if (st == HollowManEntity.KNOCK) { ar = -1.5f + Math.abs(Mth.sin(age * 0.8f)) * 0.35f; al = 0.1f; }
        float play = Mth.sin(age * 0.15f) * 0.15f;
        rArm.xRot = Mth.lerp(s, ar, -1.15f + play);
        lArm.xRot = Mth.lerp(s, al, -0.9f - play);
        rArm.zRot = 0.05f; lArm.zRot = -0.05f;

        float flip = e.isFlipped() ? 1f : 0f;
        if (st == HollowManEntity.FLIP) flip = Mth.clamp(t / 10f, 0f, 1f);
        head.zRot = Mth.PI * flip + Mth.sin(age * 0.3f) * 0.03f;
        head.yRot = netHeadYaw * (Mth.PI / 180f) * (flip > 0.5f ? -1f : 1f);
        head.xRot = Mth.clamp(headPitch, -40f, 40f) * (Mth.PI / 180f) + 0.15f * s;
        if (st == HollowManEntity.APPROACH || st == HollowManEntity.STALK) head.zRot += 0.22f;
        if (st == HollowManEntity.FLIP) { head.xRot += Mth.sin(age * 2.5f) * 0.12f; head.yRot += Mth.sin(age * 3.1f) * 0.1f; }

        limb(rArm, 0, e); limb(lArm, 1, e); limb(rLeg, 2, e); limb(lLeg, 3, e);
    }

    private void limb(ModelPart p, int idx, HollowManEntity e) {
        if ((e.getLimbs() >> idx & 1) != 0) { p.visible = true; p.xScale = p.yScale = p.zScale = 1f; }
        else if (e.getRegrowLimb() == idx) { p.visible = true; p.xScale = p.yScale = p.zScale = Mth.clamp(e.getRegrowProgress(), 0.05f, 1f); }
        else p.visible = false;
    }

    @Override
    public void renderToBuffer(PoseStack ps, VertexConsumer vc, int light, int overlay, float r, float g, float b, float a) {
        root.render(ps, vc, light, overlay, r, g, b, a);
    }

    @Override
    public void translateToHand(HumanoidArm arm, PoseStack ps) {
        (arm == HumanoidArm.RIGHT ? rArm : lArm).translateAndRotate(ps);
    }
}
