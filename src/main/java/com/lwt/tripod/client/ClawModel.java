package com.lwt.tripod.client;

import com.lwt.tripod.LwtMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

/**
 * 3D-модель клешні: долоня + дві щелепи з гачками.
 * Клешня дивиться вздовж +Z; щелепи розкриваються навколо осі Y.
 */
public class ClawModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
        ResourceLocation.fromNamespaceAndPath(LwtMod.MOD_ID, "claw"), "main");
    public static final ResourceLocation TEXTURE =
        ResourceLocation.fromNamespaceAndPath(LwtMod.MOD_ID, "textures/entity/claw.png");

    /** Максимальний кут розкриття кожної щелепи (радіани). */
    private static final float MAX_OPEN = 0.75f;

    private final ModelPart root;
    private final ModelPart jawLeft;
    private final ModelPart jawRight;

    public ClawModel(ModelPart root) {
        this.root = root;
        this.jawLeft = root.getChild("jaw_l");
        this.jawRight = root.getChild("jaw_r");
    }

    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        root.addOrReplaceChild("palm",
            CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -3.0F, -5.0F, 8.0F, 6.0F, 5.0F),
            PartPose.ZERO);
        root.addOrReplaceChild("wrist",
            CubeListBuilder.create().texOffs(0, 26).addBox(-2.5F, -2.5F, -7.0F, 5.0F, 5.0F, 2.0F),
            PartPose.ZERO);

        // права щелепа (x>0): палець + гачок всередину
        root.addOrReplaceChild("jaw_r",
            CubeListBuilder.create()
                .texOffs(0, 12).addBox(-1.0F, -2.5F, 0.0F, 2.0F, 5.0F, 8.0F)
                .texOffs(50, 0).addBox(-3.0F, -2.0F, 6.0F, 4.0F, 4.0F, 3.0F),
            PartPose.offset(3.0F, 0.0F, 0.0F));
        // ліва щелепа (x<0): дзеркально
        root.addOrReplaceChild("jaw_l",
            CubeListBuilder.create()
                .texOffs(0, 12).addBox(-1.0F, -2.5F, 0.0F, 2.0F, 5.0F, 8.0F)
                .texOffs(50, 0).addBox(-1.0F, -2.0F, 6.0F, 4.0F, 4.0F, 3.0F),
            PartPose.offset(-3.0F, 0.0F, 0.0F));

        return LayerDefinition.create(mesh, 64, 32);
    }

    /** @param openFraction 0 = закрита, 1 = повністю відкрита */
    public void setOpen(float openFraction) {
        float a = Math.max(0.0f, Math.min(1.0f, openFraction)) * MAX_OPEN;
        jawRight.yRot = a;
        jawLeft.yRot = -a;
    }

    public void render(PoseStack poseStack, VertexConsumer consumer, int light, int overlay) {
        root.render(poseStack, consumer, light, overlay, -1);
    }
}
