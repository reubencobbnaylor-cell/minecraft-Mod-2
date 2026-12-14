package com.example.hollowhost;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemInHandRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class HollowManRenderer extends MobRenderer<HollowManEntity, HollowManModel> {
    private static final ResourceLocation TEX = new ResourceLocation(HollowHostMod.MODID, "textures/entity/hollow_man.png");

    public HollowManRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new HollowManModel(ctx.bakeLayer(HollowManModel.LAYER)), 0.5f);
        this.addLayer(new DollLayer(this, ctx.getItemInHandRenderer()));
    }

    @Override protected void scale(HollowManEntity e, PoseStack ps, float pt) { ps.scale(0.5f, 0.5f, 0.5f); }
    @Override public ResourceLocation getTextureLocation(HollowManEntity e) { return TEX; }

    /** Draws the stitched doll at the end of his right hand. */
    static class DollLayer extends RenderLayer<HollowManEntity, HollowManModel> {
        private final ItemInHandRenderer items;
        DollLayer(RenderLayerParent<HollowManEntity, HollowManModel> parent, ItemInHandRenderer items) { super(parent); this.items = items; }

        @Override
        public void render(PoseStack ps, MultiBufferSource buf, int light, HollowManEntity e, float a, float b, float c, float d, float f, float g) {
            ItemStack s = e.getMainHandItem();
            if (s.isEmpty()) return;
            ps.pushPose();
            getParentModel().translateToHand(HumanoidArm.RIGHT, ps);
            ps.translate(0, 34f / 16f, 0);
            ps.mulPose(Axis.XP.rotationDegrees(-90f));
            ps.mulPose(Axis.YP.rotationDegrees(180f));
            ps.scale(2f, 2f, 2f);
            items.renderItem(e, s, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, ps, buf, light);
            ps.popPose();
        }
    }
}
