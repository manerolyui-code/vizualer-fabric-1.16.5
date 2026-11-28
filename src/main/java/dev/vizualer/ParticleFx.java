package dev.vizualer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.options.Perspective;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

import java.util.Random;

/** Красивые партиклы: аура, след, удар, прыжок. */
public final class ParticleFx {
    public static final String[] TYPES = {
            "Звёздная пыль (End Rod)", "Радужная пыль", "Огонь души", "Магия (Enchant)", "Сердечки", "Ноты",
            "Фейерверк", "Дыхание дракона", "Искры радости", "Облачка", "Цветная пыль (свой цвет)"
    };
    private static final Random R = new Random();

    private ParticleFx() {
    }

    private static ParticleEffect dust(int rgb) {
        return new DustParticleEffect(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, 1.2f);
    }

    public static ParticleEffect effect(int type, long t) {
        switch (type) {
            case 0: return ParticleTypes.END_ROD;
            case 1: return dust(RenderUtil.hsv((t % 80) / 80f + R.nextFloat() * 0.08f, 0.8f, 1f));
            case 2: return ParticleTypes.SOUL_FIRE_FLAME;
            case 3: return ParticleTypes.ENCHANT;
            case 4: return ParticleTypes.HEART;
            case 5: return ParticleTypes.NOTE;
            case 6: return ParticleTypes.FIREWORK;
            case 7: return ParticleTypes.DRAGON_BREATH;
            case 8: return ParticleTypes.HAPPY_VILLAGER;
            case 9: return ParticleTypes.CLOUD;
            default: return dust(VConfig.get().particleColor);
        }
    }

    private static void spawn(ClientWorld w, ParticleEffect e, double x, double y, double z, double vx, double vy, double vz) {
        if (e == ParticleTypes.NOTE) {
            vx = R.nextInt(24) / 24.0;
            vy = 0;
            vz = 0;
        }
        w.addParticle(e, x, y, z, vx, vy, vz);
    }

    public static void tick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;
        ClientWorld w = mc.world;
        if (p == null || w == null || mc.isPaused() || p.isSpectator()) return;
        VConfig c = VConfig.get();
        long t = VizualerClient.ticks;
        boolean first = mc.options.getPerspective() == Perspective.FIRST_PERSON;
        double h = p.getHeight();

        // ---- аура
        if (c.auraEnabled && !(first && c.auraHideFirst)) {
            ParticleEffect eff = effect(c.auraType, t);
            int n = Math.max(1, c.auraAmount);
            double rad = c.auraRadius;
            for (int i = 0; i < n; i++) {
                double base = t * 0.12 + i * (Math.PI * 2.0 / n);
                double x, y, z;
                if (c.auraMode == 1) { // спираль
                    double u = ((t * 0.025) + (double) i / n) % 1.0;
                    double a = base * 1.6 + u * 6.0;
                    double rr = rad * (0.55 + 0.45 * Math.sin(u * Math.PI));
                    x = Math.cos(a) * rr;
                    z = Math.sin(a) * rr;
                    y = u * h;
                } else if (c.auraMode == 2) { // нимб
                    x = Math.cos(base * 1.3) * 0.38;
                    z = Math.sin(base * 1.3) * 0.38;
                    y = h + 0.28;
                } else { // орбита
                    x = Math.cos(base) * rad;
                    z = Math.sin(base) * rad;
                    y = h * 0.55 + Math.sin(t * 0.07 + i * 1.3) * h * 0.35;
                }
                spawn(w, eff, p.getX() + x, p.getY() + y, p.getZ() + z, 0.0, 0.004, 0.0);
            }
        }

        // ---- след
        if (c.trailEnabled) {
            Vec3d v = p.getVelocity();
            if (v.x * v.x + v.z * v.z > 0.003) {
                ParticleEffect eff = effect(c.trailType, t);
                for (int i = 0; i < c.trailAmount; i++) {
                    spawn(w, eff,
                            p.getX() + (R.nextDouble() - 0.5) * 0.5,
                            p.getY() + 0.08 + R.nextDouble() * 0.15,
                            p.getZ() + (R.nextDouble() - 0.5) * 0.5,
                            0.0, 0.01 + R.nextDouble() * 0.02, 0.0);
                }
            }
        }
    }

    /** Кольцо партиклов у ног при прыжке. */
    public static void jumpBurst(double x, double y, double z) {
        VConfig c = VConfig.get();
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null || !c.jumpPartEnabled) return;
        ParticleEffect eff = effect(c.jumpPartType, VizualerClient.ticks);
        int count = 26;
        for (int i = 0; i < count; i++) {
            double a = i * (Math.PI * 2.0 / count);
            double sp = 0.10 + R.nextDouble() * 0.06;
            spawn(w, eff, x + Math.cos(a) * 0.3, y + 0.05, z + Math.sin(a) * 0.3,
                    Math.cos(a) * sp, 0.02 + R.nextDouble() * 0.02, Math.sin(a) * sp);
        }
    }

    /** Вспышка партиклов при ударе по существу. */
    public static void hit(Entity e) {
        VConfig c = VConfig.get();
        ClientWorld w = MinecraftClient.getInstance().world;
        if (w == null) return;
        ParticleEffect eff = effect(c.hitType, VizualerClient.ticks);
        double cx = e.getX(), cy = e.getY() + e.getHeight() * 0.55, cz = e.getZ();
        for (int i = 0; i < c.hitAmount; i++) {
            spawn(w, eff,
                    cx + (R.nextDouble() - 0.5) * 0.4, cy + (R.nextDouble() - 0.5) * 0.4, cz + (R.nextDouble() - 0.5) * 0.4,
                    R.nextGaussian() * 0.18, R.nextGaussian() * 0.14 + 0.05, R.nextGaussian() * 0.18);
        }
    }
}
