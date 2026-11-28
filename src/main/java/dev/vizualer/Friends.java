package dev.vizualer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.LiteralText;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Список друзей и метка по клавише F. */
public final class Friends {
    private Friends() {
    }

    public static boolean isFriendName(String name) {
        if (name == null) return false;
        return VConfig.get().friends.contains(name.toLowerCase(Locale.ROOT));
    }

    public static boolean isFriend(Entity e) {
        if (!(e instanceof PlayerEntity)) return false;
        return isFriendName(e.getEntityName());
    }

    /** true - теперь друг, false - удалён. */
    public static boolean toggleName(String name) {
        List<String> f = VConfig.get().friends;
        String n = name.toLowerCase(Locale.ROOT);
        boolean now;
        if (f.contains(n)) {
            f.remove(n);
            now = false;
        } else {
            f.add(n);
            now = true;
        }
        VConfig.save();
        return now;
    }

    /** Игрок, на которого направлен взгляд (до maxDist блоков, без стен между). */
    public static PlayerEntity findLooked(MinecraftClient mc, double maxDist) {
        Entity cam = mc.getCameraEntity();
        if (cam == null || mc.world == null) return null;
        Vec3d from = cam.getCameraPosVec(1.0F);
        Vec3d dir = cam.getRotationVec(1.0F);
        Vec3d to = from.add(dir.multiply(maxDist));
        double limit = maxDist;
        HitResult br = mc.world.raycast(new RaycastContext(from, to,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, cam));
        if (br.getType() != HitResult.Type.MISS) limit = br.getPos().distanceTo(from);
        PlayerEntity best = null;
        double bestD = limit;
        for (PlayerEntity p : mc.world.getPlayers()) {
            if (p == mc.player || p.isSpectator()) continue;
            Box box = p.getBoundingBox().expand(0.25);
            Optional<Vec3d> hit = box.raycast(from, to);
            if (hit.isPresent()) {
                double d = hit.get().distanceTo(from);
                if (d < bestD) {
                    bestD = d;
                    best = p;
                }
            }
        }
        return best;
    }

    /** Нажатие клавиши друга. true - событие обработано (ванильное действие отменяется). */
    public static boolean tryMarkTarget(MinecraftClient mc) {
        PlayerEntity p = findLooked(mc, 40.0);
        if (p == null || mc.player == null) return false;
        boolean now = toggleName(p.getEntityName());
        Sfx.mark(now);
        if (VConfig.get().friendsMsg) {
            mc.player.sendMessage(new LiteralText(now
                    ? "\u00a7aДруг добавлен: \u00a7f" + p.getEntityName()
                    : "\u00a7cУдалён из друзей: \u00a7f" + p.getEntityName()), true);
        }
        return true;
    }
}
