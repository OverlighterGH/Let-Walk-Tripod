package com.lwt.tripod.client;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.entity.TripodWalkerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class TripodWalkerRenderer extends EntityRenderer<TripodWalkerEntity> {
    private static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(LwtMod.MOD_ID, "textures/entity/tripod_walker.png");

    private final TripodWalkerModel model;

    public TripodWalkerRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.1f;
        this.model = new TripodWalkerModel(context.bakeLayer(TripodWalkerModel.LAYER));
    }

    @Override
    public void render(TripodWalkerEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - entityYaw));
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.translate(0.0F, -1.501F, 0.0F);

        this.model.setupAnim(entity, 0.0F, 0.0F, entity.tickCount + partialTick, 0.0F, 0.0F);
        VertexConsumer consumer = buffer.getBuffer(this.model.renderType(TEXTURE));
        this.model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, -1);

        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(TripodWalkerEntity entity) {
        return TEXTURE;
    }
}
