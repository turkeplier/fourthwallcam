package com.fourthwallcam;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class FourthWallCamClient implements ClientModInitializer {

    // Yayin acik mi
    public static boolean streaming = false;

    // Sadece ikinci goruntu cizilirken true (mixin'ler okur)
    public static boolean secondary = false;

    // Kamera ayarlari
    public static float distance = 2.0f;
    public static int camFov = 70;

    // Yerlestirilmis kamera
    public static boolean placed = false;
    public static double camX;
    public static double camY;
    public static double camZ;
    public static float camYaw;
    public static float camPitch;

    private static KeyBinding toggleKey;
    private static KeyBinding placeKey;
    private static KeyBinding frontKey;
    private static KeyBinding releaseKey;
    private static KeyBinding distUpKey;
    private static KeyBinding distDownKey;
    private static KeyBinding fovUpKey;
    private static KeyBinding fovDownKey;

    @Override
    public void onInitializeClient() {
        toggleKey = register("key.fourthwallcam.toggle", GLFW.GLFW_KEY_V);
        placeKey = register("key.fourthwallcam.place", GLFW.GLFW_KEY_B);
        frontKey = register("key.fourthwallcam.front", GLFW.GLFW_KEY_N);
        releaseKey = register("key.fourthwallcam.release", GLFW.GLFW_KEY_G);
        distUpKey = register("key.fourthwallcam.dist_up", GLFW.GLFW_KEY_UP);
        distDownKey = register("key.fourthwallcam.dist_down", GLFW.GLFW_KEY_DOWN);
        fovUpKey = register("key.fourthwallcam.fov_up", GLFW.GLFW_KEY_RIGHT);
        fovDownKey = register("key.fourthwallcam.fov_down", GLFW.GLFW_KEY_LEFT);

        ClientTickEvents.END_CLIENT_TICK.register(FourthWallCamClient::onTick);
    }

    private static KeyBinding register(String name, int key) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyBinding(name, InputUtil.Type.KEYSYM, key, "category.fourthwallcam"));
    }

    private static void msg(MinecraftClient client, String text) {
        if (client.player != null) {
            client.player.sendMessage(Text.literal(text), true);
        }
    }

    private static void onTick(MinecraftClient client) {
        while (toggleKey.wasPressed()) {
            streaming = !streaming;
            if (streaming) {
                CamStream.reset();
                CamStream.startServer();
                msg(client, "Fourth Wall Cam ACIK - OBS adresi: http://127.0.0.1:" + CamStream.PORT + "/");
            } else {
                msg(client, "Fourth Wall Cam KAPALI");
            }
        }

        String err = CamStream.lastError;
        if (err != null) {
            CamStream.lastError = null;
            msg(client, err);
        }

        ClientPlayerEntity player = client.player;
        if (player == null) {
            return;
        }

        while (placeKey.wasPressed()) {
            Vec3d eye = player.getEyePos();
            camX = eye.x;
            camY = eye.y;
            camZ = eye.z;
            camYaw = player.getYaw();
            camPitch = player.getPitch();
            placed = true;
            msg(client, "Kamera bulundugun yere, baktigin yone yerlestirildi");
        }

        while (frontKey.wasPressed()) {
            Vec3d eye = player.getEyePos();
            Vec3d look = player.getRotationVec(1.0f);
            camX = eye.x + look.x * distance;
            camY = eye.y + look.y * distance;
            camZ = eye.z + look.z * distance;
            camYaw = player.getYaw() + 180.0f;
            camPitch = -player.getPitch();
            placed = true;
            msg(client, "Kamera onune yerlestirildi, sana bakiyor");
        }

        while (releaseKey.wasPressed()) {
            placed = false;
            msg(client, "Kamera serbest: seni takip ediyor");
        }

        if (distUpKey.isPressed()) {
            distance = Math.min(8.0f, distance + 0.04f);
        }
        if (distDownKey.isPressed()) {
            distance = Math.max(0.6f, distance - 0.04f);
        }
        if (fovUpKey.isPressed()) {
            camFov = Math.min(110, camFov + 1);
        }
        if (fovDownKey.isPressed()) {
            camFov = Math.max(30, camFov - 1);
        }
    }
}
