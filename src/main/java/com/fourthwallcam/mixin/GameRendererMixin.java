package com.fourthwallcam.mixin;

import com.fourthwallcam.CamStream;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Shadow
    public abstract void renderWorld(float tickDelta, long limitTime, MatrixStack matrices);

    // Normal ekran cizilmeden once, dunyayi kameranin gozunden ayri bir yuzeye cizer.
    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void fourthwallcam$secondaryView(float tickDelta, long startTime, boolean tick, CallbackInfo ci) {
        if (!tick) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        if (!CamStream.beginSecondary(client)) {
            return;
        }
        boolean ok = false;
        try {
            this.renderWorld(tickDelta, startTime, new MatrixStack());
            ok = true;
        } catch (Throwable t) {
            CamStream.fail(t);
        } finally {
            CamStream.endSecondary(client, ok);
        }
    }
}
