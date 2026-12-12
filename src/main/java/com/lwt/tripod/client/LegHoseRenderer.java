package com.lwt.tripod.client;

import com.lwt.tripod.block.entity.LegPartBlockEntity;
import com.lwt.tripod.registry.ModBlocks;
import com.lwt.tripod.claw.ClawState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Малює гнучку частину ноги («шланг») від керованого наконечника до її кінця
 * рядом маленьких кубів уздовж вузлів симуляції.
 */
public class LegHoseRenderer implements BlockEntityRenderer<LegPartBlockEntity> {

    private static final float CUBE = 0.5f;
    private static final double SPACING = 0.35;
    private static final int MAX_CUBES = 160;

    private final BlockRenderDispatcher blocks;
    private final ClawModel claw;

    public LegHoseRenderer(BlockEntityRendererProvider.Context context) {
        this.blocks = context.getBlockRenderDispatcher();
        this.claw = new ClawModel(context.bakeLayer(ClawModel.LAYER));
    }

    @Override
    public void render(LegPartBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        if (!be.isControllableTip()) return;
        double[] n = be.getHoseNodes();
        if (n == null) {
            // нога втягнута — клешню все одно видно на наконечнику
            Vec3 a = be.getHoseAnchor();
            renderClaw(be, new double[] {a.x, a.y, a.z}, poseStack, buffer, packedLight, packedOverlay);
            return;
        }

        BlockState state = ModBlocks.SHAFT_SOLID_SMALL.get().defaultBlockState();
        BlockPos origin = be.getBlockPos();
        int nodes = n.length / 3;
        int drawn = 0;

        for (int i = 0; i < nodes - 1 && drawn < MAX_CUBES; i++) {
            double ax = n[i * 3], ay = n[i * 3 + 1], az = n[i * 3 + 2];
            double bx = n[i * 3 + 3], by = n[i * 3 + 4], bz = n[i * 3 + 5];
            double dist = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            int steps = Math.max(1, (int) Math.ceil(dist / SPACING));
            boolean last = (i == nodes - 2);
            int count = last ? steps + 1 : steps;
            for (int s = 0; s < count && drawn < MAX_CUBES; s++) {
                double t = s / (double) steps;
                double x = ax + (bx - ax) * t - origin.getX() - CUBE / 2.0;
                double y = ay + (by - ay) * t - origin.getY() - CUBE / 2.0;
                double z = az + (bz - az) * t - origin.getZ() - CUBE / 2.0;
                poseStack.pushPose();
                poseStack.translate(x, y, z);
                poseStack.scale(CUBE, CUBE, CUBE);
                blocks.renderSingleBlock(state, poseStack, buffer, packedLight, packedOverlay);
                poseStack.popPose();
                drawn++;
            }
        }
        renderClaw(be, n, poseStack, buffer, packedLight, packedOverlay);
    }

    /** Без цього ногу й клешню не видно, коли сам наконечник поза екраном. */
    @Override
    public boolean shouldRenderOffScreen(LegPartBlockEntity be) {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(LegPartBlockEntity be) {
        return be.getRenderBoundingBox();
    }

    /** Клешня на кінці шланга: дивиться вздовж останнього сегмента, щелепи — за ClawState. */
    private void renderClaw(LegPartBlockEntity be, double[] n, PoseStack poseStack,
                            MultiBufferSource buffer, int light, int overlay) {
        int nodes = n.length / 3;
        double ex = n[(nodes - 1) * 3], ey = n[(nodes - 1) * 3 + 1], ez = n[(nodes - 1) * 3 + 2];
        Vector3f d = new Vector3f(0, 0, 1);
        if (nodes >= 2) {
            d.set((float) (ex - n[(nodes - 2) * 3]),
                  (float) (ey - n[(nodes - 2) * 3 + 1]),
                  (float) (ez - n[(nodes - 2) * 3 + 2]));
        }
        if (d.lengthSquared() < 1.0e-6f) {
            Vec3 a = be.getAimDirection();
            d.set((float) a.x, (float) a.y, (float) a.z);
        }
        d.normalize();

        BlockPos o = be.getBlockPos();
        ClawState cs = be.getClawState();

        poseStack.pushPose();
        poseStack.translate(ex - o.getX(), ey - o.getY(), ez - o.getZ());
        poseStack.mulPose(new Quaternionf().rotationTo(0f, 0f, 1f, d.x, d.y, d.z));
        poseStack.mulPose(Axis.ZP.rotationDegrees(cs.getRoll()));

        float scale = be.getClawSize().modelScale;
        poseStack.scale(scale, scale, scale);
        poseStack.translate(0.0, 0.0, 7.0 / 16.0); // зап'ясток починається з кінця ноги

        claw.setOpen(cs.getOpenFraction());
        claw.render(poseStack, buffer.getBuffer(RenderType.entityCutoutNoCull(ClawModel.TEXTURE)),
            light, overlay);

        // Захоплений блок видно між щелепами
        BlockState held = be.getGrabbedState();
        if (held != null) {
            poseStack.pushPose();
            poseStack.translate(0.0, 0.0, 0.5);
            poseStack.scale(0.45f, 0.45f, 0.45f);
            poseStack.translate(-0.5, -0.5, -0.5);
            blocks.renderSingleBlock(held, poseStack, buffer, light, overlay);
            poseStack.popPose();
        }
        poseStack.popPose();
    }
}
