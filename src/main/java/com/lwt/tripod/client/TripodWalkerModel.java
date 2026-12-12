package com.lwt.tripod.client;

import com.lwt.tripod.LwtMod;
import com.lwt.tripod.entity.TripodWalkerEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Проста процедурна модель трипода: корпус, кабіна та три ноги, рознесені на 120°. */
public class TripodWalkerModel extends EntityModel<TripodWalkerEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
        ResourceLocation.fromNamespaceAndPath(LwtMod.MOD_ID, "tripod_walker"), "main");

    private static final float LEG_SPLAY = 0.25f;

    private final ModelPart root;
    private final ModelPart[] hips = new ModelPart[3];
    private final ModelPart[] legs = new ModelPart[3];

    public TripodWalkerModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.root = root;
        for (int i = 0; i < 3; i++) {
            this.hips[i] = root.getChild("hip_" + i);
            this.legs[i] = this.hips[i].getChild("leg");
        }
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("body",
            CubeListBuilder.create().texOffs(0, 0).addBox(-14.0F, -56.0F, -14.0F, 28.0F, 16.0F, 28.0F),
            PartPose.ZERO);
        root.addOrReplaceChild("cockpit",
            CubeListBuilder.create().texOffs(64, 0).addBox(-6.0F, -62.0F, -6.0F, 12.0F, 6.0F, 12.0F),
            PartPose.ZERO);

        for (int i = 0; i < 3; i++) {
            float yaw = (float) (i * (Math.PI * 2.0 / 3.0));
            PartDefinition hip = root.addOrReplaceChild("hip_" + i,
                CubeListBuilder.create(),
                PartPose.offsetAndRotation(0.0F, -40.0F, 0.0F, 0.0F, yaw, 0.0F));
            hip.addOrReplaceChild("leg",
                CubeListBuilder.create().texOffs(i * 16, 44).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 66.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 10.0F, LEG_SPLAY, 0.0F, 0.0F));
        }

        return LayerDefinition.create(mesh, 128, 128);
    }

    @Override
    public void setupAnim(TripodWalkerEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        for (int i = 0; i < 3; i++) {
            float swing = 0.0F;
            if (entity.isWalking()) {
                swing = Mth.sin((float) (entity.getLegPhase(i) * Math.PI * 2.0)) * 0.3F;
            }
            this.legs[i].xRot = LEG_SPLAY + swing;
        }
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight,
                               int packedOverlay, int color) {
        this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
