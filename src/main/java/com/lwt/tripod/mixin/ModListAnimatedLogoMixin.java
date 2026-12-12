package com.lwt.tripod.mixin;

import com.lwt.tripod.client.LwtClientSetup;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.gui.ModListScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Анімує логотип мода LWT! безпосередньо в екрані списку модів NeoForge,
 * перемикаючи кадри вертикального спрайт-листа lwt_logo_anim.png.
 */
@Mixin(value = ModListScreen.class, remap = false)
public abstract class ModListAnimatedLogoMixin {
    @Inject(method = "render", at = @At("TAIL"))
    private void lwt$renderAnimatedModBadge(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ModListScreen self = (ModListScreen) (Object) this;
        int frameCount = Math.max(1, LwtClientSetup.LOGO_FRAMES);
        if (self.width < 64) {
            return;
        }

        long frameDurationMs = Math.max(1L, LwtClientSetup.FRAME_TICKS * 50L);
        int currentFrame = (int) ((Util.getMillis() / frameDurationMs) % frameCount);

        int size = 28;
        int x = self.width - size - 14;
        int y = 10;
        int vOffset = currentFrame * 256;
        int totalHeight = frameCount * 256;

        RenderSystem.enableBlend();
        graphics.blit(
            LwtClientSetup.ANIMATED_LOGO_TEXTURE,
            x, y,
            size, size,
            0.0f, (float) vOffset,
            256, 256,
            256, totalHeight
        );
        RenderSystem.disableBlend();
    }
}
