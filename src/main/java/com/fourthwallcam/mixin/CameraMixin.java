package com.fourthwallcam.mixin;

import com.fourthwallcam.FourthWallCamClient;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Camera.class)
public class CameraMixin {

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
}
