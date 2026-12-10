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

    // Ucuncu sahis kamerasinin mesafesini (normalde 4 blok) kendi degerimizle degistirir.
    // require = 0: hedef bulunamazsa oyun cokmesin, sadece mesafe ayari calismasin.
    @ModifyArg(
            method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;clipToSpace(D)D"),
            index = 0,
            require = 0
    )
    private double fourthwallcam$distance(double original) {
        if (FourthWallCamClient.active) {
            return FourthWallCamClient.distance;
        }
        return original;
    }

    // Kamera sabitlendiyse konumu ve acisi kayitli degerlere cevirir.
    @Inject(method = "update", at = @At("TAIL"), require = 0)
    private void fourthwallcam$pin(CallbackInfo ci) {
        if (FourthWallCamClient.active && FourthWallCamClient.pinned) {
            this.setRotation(FourthWallCamClient.pinYaw, FourthWallCamClient.pinPitch);
            this.setPos(FourthWallCamClient.pinX, FourthWallCamClient.pinY, FourthWallCamClient.pinZ);
        }
    }
}
