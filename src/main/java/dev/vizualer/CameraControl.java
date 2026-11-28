package dev.vizualer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.options.Perspective;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;

/** Состояние камеры: обзор 360 от 3-го лица. */
public final class CameraControl {
    public static boolean freeLookActive = false;
    private static float yaw = 0f;
    private static float pitch = 0f;
    private static float spinOffset = 0f;
    private static boolean forcedThird = false;
    private static Perspective previous = Perspective.FIRST_PERSON;

    private CameraControl() {
    }

    public static void tick(MinecraftClient mc) {
        VConfig c = VConfig.get();
        boolean down = c.freeLookKey > 0 && mc.currentScreen == null
                && InputUtil.isKeyPressed(mc.getWindow().getHandle(), c.freeLookKey);
        boolean want = c.camFreeLook && mc.player != null && down;
        if (want && !freeLookActive) {
            start(mc, c);
        } else if (!want && freeLookActive) {
            stop(mc);
        }
        if (c.camSpin && !freeLookActive) {
            spinOffset = (spinOffset + c.camSpinSpeed) % 360f;
        }
    }

    private static void start(MinecraftClient mc, VConfig c) {
        Entity e = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        yaw = e.yaw;
        pitch = e.pitch;
        if (c.camAutoThird && mc.options.getPerspective() == Perspective.FIRST_PERSON) {
            previous = mc.options.getPerspective();
            mc.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            forcedThird = true;
        }
        freeLookActive = true;
    }

    private static void stop(MinecraftClient mc) {
        freeLookActive = false;
        if (forcedThird) {
            mc.options.setPerspective(previous);
            forcedThird = false;
        }
    }

    /** Вызывается из EntityMixin вместо поворота игрока. */
    public static void rotate(double dx, double dy) {
        yaw += (float) (dx * 0.15);
        pitch = MathHelper.clamp(pitch + (float) (dy * 0.15), -90f, 90f);
    }

    /** Возвращает {yaw, pitch} для камеры 3-го лица либо null (ванильное поведение). */
    public static float[] override(Entity e, float tickDelta) {
        VConfig c = VConfig.get();
        if (freeLookActive) {
            return new float[]{yaw, pitch};
        }
        if (c.camSpin) {
            float y = MathHelper.lerp(tickDelta, e.prevYaw, e.yaw);
            float p = MathHelper.lerp(tickDelta, e.prevPitch, e.pitch);
            return new float[]{y + spinOffset + tickDelta * c.camSpinSpeed, p};
        }
        return null;
    }

    public static double distance(double original) {
        VConfig c = VConfig.get();
        return c.camCustomDistance ? c.camDistance : original;
    }
}
