package com.fourthwallcam;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.render.Camera;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class FourthWallCamClient implements ClientModInitializer {

    // Mixin tarafindan okunur
    public static boolean active = false;
    public static float distance = 1.8f;

    // Sabitlenen kamera
    public static boolean pinned = false;
    public static double pinX;
    public static double pinY;
    public static double pinZ;
    public static float pinYaw;
    public static float pinPitch;

    private static int fov = 70;

    // Kamera modu kapaninca geri yuklenecek ayarlar
    private static boolean savedHud;
    private static Perspective savedPerspective;
    private static int savedFov;

    private static KeyBinding toggleKey;
    private static KeyBinding pinKey;
    private static KeyBinding distUpKey;
    private static KeyBinding distDownKey;
    private static KeyBinding fovUpKey;
    private static KeyBinding fovDownKey;

    @Override
    public void onInitializeClient() {
        toggleKey = register("key.fourthwallcam.toggle", GLFW.GLFW_KEY_V);
        pinKey = register("Fourth Wall Cam: kamerayi sabitle/birak", GLFW.GLFW_KEY_B);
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

    private static void onTick(MinecraftClient client) {
        // Dunyadan cikildiysa ayarlari geri yukle
        if (client.player == null || client.world == null) {
            if (active) {
                deactivate(client);
            }
            return;
        }

        while (toggleKey.wasPressed()) {
            if (active) {
                deactivate(client);
            } else {
                activate(client);
            }
        }

        while (pinKey.wasPressed()) {
            if (!active) {
                continue;
            }
            if (pinned) {
                pinned = false;
            } else {
                pinCamera(client);
            }
        }

        if (!active) {
            return;
        }

        if (distUpKey.isPressed()) {
            distance = Math.min(8.0f, distance + 0.04f);
        }
        if (distDownKey.isPressed()) {
            distance = Math.max(0.6f, distance - 0.04f);
        }
        if (fovUpKey.isPressed()) {
            fov = Math.min(110, fov + 1);
        }
        if (fovDownKey.isPressed()) {
            fov = Math.max(30, fov - 1);
        }

        client.options.getFov().setValue(fov);
    }

    private static void pinCamera(MinecraftClient client) {
        Camera camera = client.gameRenderer.getCamera();
        Vec3d pos = camera.getPos();
        pinX = pos.x;
        pinY = pos.y;
        pinZ = pos.z;
        pinYaw = camera.getYaw();
        pinPitch = camera.getPitch();
        pinned = true;
    }

    private static void activate(MinecraftClient client) {
        GameOptions options = client.options;
        savedHud = options.hudHidden;
        savedPerspective = options.getPerspective();
        savedFov = options.getFov().getValue();

        options.hudHidden = true;
        options.setPerspective(Perspective.THIRD_PERSON_FRONT);
        options.getFov().setValue(fov);
        pinned = false;
        active = true;
    }

    private static void deactivate(MinecraftClient client) {
        GameOptions options = client.options;
        options.hudHidden = savedHud;
        options.setPerspective(savedPerspective);
        options.getFov().setValue(savedFov);
        pinned = false;
        active = false;
    }
}
