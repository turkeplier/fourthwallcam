package com.fourthwallcam.mixin;

import com.fourthwallcam.FourthWallCamClient;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {

    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    // Sadece ikinci goruntu cizilirken: kamera mesafesi (otomatik selfie modu icin).
    @ModifyArg(
            method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(D)D"),
            index = 0,
            require = 0
    )
    private double fourthwallcam$distance(double original) {
        if (FourthWallCamClient.secondary) {
            return FourthWallCamClient.distance;
        }
        return original;
    }

    // Sadece ikinci goruntu cizilirken: yerlestirilmis kameranin konumu ve acisi.
    @Inject(method = "update", at = @At("TAIL"), require = 0)
    private void fourthwallcam$pose(CallbackInfo ci) {
        if (FourthWallCamClient.secondary && FourthWallCamClient.placed) {
            this.setRotation(FourthWallCamClient.camYaw, FourthWallCamClient.camPitch);
            this.setPos(FourthWallCamClient.camX, FourthWallCamClient.camY, FourthWallCamClient.camZ);
        }
    }
}
