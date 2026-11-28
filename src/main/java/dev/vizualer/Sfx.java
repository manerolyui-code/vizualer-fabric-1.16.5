package dev.vizualer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

/** Звуки интерфейса и ударов. */
public final class Sfx {
    public static final String[] NAMES = {
            "Щелчок", "Pling", "Колокольчик", "Хрустальный звон", "Арфа", "Сфера опыта", "8-бит"
    };

    public static final int CLICK = 0, ON = 1, OFF = 2, OPEN = 3, CLOSE = 4, TICK = 5;

    private Sfx() {
    }

    private static SoundEvent event(int i) {
        switch (i) {
            case 1: return SoundEvents.BLOCK_NOTE_BLOCK_PLING;
            case 2: return SoundEvents.BLOCK_NOTE_BLOCK_BELL;
            case 3: return SoundEvents.BLOCK_NOTE_BLOCK_CHIME;
            case 4: return SoundEvents.BLOCK_NOTE_BLOCK_HARP;
            case 5: return SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP;
            case 6: return SoundEvents.BLOCK_NOTE_BLOCK_BIT;
            default: return SoundEvents.UI_BUTTON_CLICK;
        }
    }

    private static void play(SoundEvent e, float pitch, float volume) {
        try {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc == null || mc.getSoundManager() == null) return;
            mc.getSoundManager().play(PositionedSoundInstance.master(e, pitch, Math.max(0f, Math.min(1f, volume))));
        } catch (Throwable ignored) {
        }
    }

    public static void ui(int kind) {
        VConfig c = VConfig.get();
        if (!c.uiSounds) return;
        SoundEvent e = event(c.uiSoundType);
        float v = c.uiVolume / 100f;
        switch (kind) {
            case ON: play(e, 1.35f, v); break;
            case OFF: play(e, 0.8f, v); break;
            case OPEN: play(e, 1.15f, v); break;
            case CLOSE: play(e, 0.7f, v); break;
            case TICK: play(e, 1.8f, v * 0.45f); break;
            default: play(e, 1.0f, v); break;
        }
    }

    /** Проверка звука из меню (работает даже если звуки меню выключены). */
    public static void preview() {
        VConfig c = VConfig.get();
        play(event(c.uiSoundType), 1.0f, c.uiVolume / 100f);
    }

    public static void hit() {
        VConfig c = VConfig.get();
        if (!c.hitSound) return;
        play(event(c.hitSoundType), 1.2f, c.hitSoundVolume / 100f);
    }

    public static void mark(boolean added) {
        VConfig c = VConfig.get();
        if (!c.uiSounds) return;
        play(event(c.uiSoundType), added ? 1.5f : 0.75f, c.uiVolume / 100f);
    }
}
