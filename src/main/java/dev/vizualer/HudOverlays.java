package dev.vizualer;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CocoaBlock;
import net.minecraft.block.CropBlock;
import net.minecraft.block.NetherWartBlock;
import net.minecraft.block.StemBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Property;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** HUD: HP существ, метки друзей, прочность брони, рост культур, подсказки. */
public final class HudOverlays {

    public static final class CropInfo {
        public String name;
        public int age;
        public int max;
        public boolean ripe;
        public float frac;
    }

    private static final class Target {
        LivingEntity e;
        boolean showHp;
        boolean friend;
    }

    private static final class Hint {
        String text;
        int color;
        float alpha;
    }

    private static final List<Target> targets = new ArrayList<>();
    private static final Map<String, Hint> hints = new LinkedHashMap<>();
    private static final Set<String> activeHints = new HashSet<>();
    private static long lastNs = System.nanoTime();

    private HudOverlays() {
    }

    // ------------------------------------------------------------ культуры
    public static CropInfo cropAt(ClientWorld w, BlockPos pos) {
        if (w == null || pos == null) return null;
        BlockState s = w.getBlockState(pos);
        Block b = s.getBlock();
        if (!(b instanceof CropBlock || b instanceof NetherWartBlock || b instanceof CocoaBlock
                || b instanceof SweetBerryBushBlock || b instanceof StemBlock)) {
            return null;
        }
        for (Property<?> p : s.getProperties()) {
            if (p instanceof IntProperty && p.getName().equals("age")) {
                IntProperty ip = (IntProperty) p;
                int age = s.get(ip);
                int max = 0;
                for (Integer v : ip.getValues()) max = Math.max(max, v);
                if (max <= 0) return null;
                CropInfo ci = new CropInfo();
                ci.name = b.getName().getString();
                ci.age = age;
                ci.max = max;
                ci.ripe = age >= max;
                ci.frac = Math.min(1f, age / (float) max);
                return ci;
            }
        }
        return null;
    }

    // ------------------------------------------------------------ тик
    private static void addHint(String text, int color) {
        activeHints.add(text);
        Hint h = hints.get(text);
        if (h == null) {
            h = new Hint();
            h.text = text;
            h.alpha = 0f;
            hints.put(text, h);
        }
        h.color = color;
    }

    private static float durability(ItemStack s) {
        return (s.getMaxDamage() - s.getDamage()) / (float) s.getMaxDamage();
    }

    public static void tick(MinecraftClient mc) {
        VConfig c = VConfig.get();
        ClientWorld w = mc.world;
        ClientPlayerEntity p = mc.player;
        targets.clear();
        activeHints.clear();
        if (w == null || p == null) return;

        // --- существа с HP и метки друзей
        boolean needHp = c.hpEnabled;
        boolean needFriend = c.friendsEnabled && c.friendsTag && !c.friends.isEmpty();
        if (needHp || needFriend) {
            Vec3d cam = mc.gameRenderer.getCamera().getPos();
            double range = c.hpRange;
            for (net.minecraft.entity.Entity ent : w.getEntities()) {
                if (!(ent instanceof LivingEntity)) continue;
                LivingEntity le = (LivingEntity) ent;
                if (le == p || !le.isAlive() || le.isSpectator() || le.isInvisible() || le instanceof ArmorStandEntity) continue;
                double d2 = le.squaredDistanceTo(cam);
                boolean friend = needFriend && Friends.isFriend(le) && d2 <= 64.0 * 64.0;
                boolean showHp = false;
                if (needHp && d2 <= range * range) {
                    boolean isPlayer = le instanceof PlayerEntity;
                    boolean isMonster = le instanceof Monster;
                    boolean typeOk = isPlayer ? c.hpPlayers : (isMonster ? c.hpMonsters : c.hpAnimals);
                    if (typeOk) {
                        showHp = true;
                        if (c.hpTargetOnly && le != mc.targetedEntity) showHp = false;
                        if (c.hpHideFull && le.getHealth() >= le.getMaxHealth() - 0.01f) showHp = false;
                    }
                }
                if (!showHp && !friend) continue;
                Vec3d to = new Vec3d(le.getX(), le.getY() + le.getHeight() * 0.85, le.getZ());
                boolean visible = w.raycast(new RaycastContext(cam, to, RaycastContext.ShapeType.COLLIDER,
                        RaycastContext.FluidHandling.NONE, p)).getType() == HitResult.Type.MISS;
                if (!visible) continue; // никакого просмотра сквозь стены
                Target t = new Target();
                t.e = le;
                t.showHp = showHp;
                t.friend = friend;
                targets.add(t);
            }
        }

        // --- подсказки
        if (c.hintsEnabled && !p.isSpectator()) {
            if (c.hintsVitals && !p.isCreative()) {
                if (p.getHealth() <= 6f) addHint("Мало здоровья: будьте осторожны", 0xFF4D4D);
                if (p.getHungerManager().getFoodLevel() <= 6) addHint("Вы проголодались: пора поесть", 0xFFA94D);
            }
            if (c.hintsDurability) {
                int n = 0;
                List<ItemStack> check = new ArrayList<>();
                for (int i = 0; i < 4; i++) check.add(p.inventory.armor.get(i));
                check.add(p.getMainHandStack());
                for (ItemStack s : check) {
                    if (n >= 2) break;
                    if (!s.isEmpty() && s.isDamageable() && durability(s) < 0.12f) {
                        addHint("Скоро сломается: " + s.getName().getString() + " (" + Math.round(durability(s) * 100f) + "%)", 0xFFD24D);
                        n++;
                    }
                }
            }
            if (c.hintsNight && w.getRegistryKey() == World.OVERWORLD) {
                long t = w.getTimeOfDay() % 24000L;
                if (t >= 12000L && t < 13000L) addHint("Скоро ночь: подготовьте укрытие", 0x7DB6FF);
                else if (t >= 13000L && t < 14500L) addHint("Наступила ночь: пора в кровать", 0x9D8CFF);
            }
            if (c.hintsWeather && w.isThundering()) {
                addHint("Гроза: держитесь подальше от открытых мест", 0x7DB6FF);
            }
        }
    }

    // ------------------------------------------------------------ рендер
    public static void render(MatrixStack m, float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        VConfig c = VConfig.get();
        long nowNs = System.nanoTime();
        float dt = Math.min(0.1f, (nowNs - lastNs) / 1.0e9f);
        lastNs = nowNs;
        renderTargets(m, td, mc, c);
        renderCrop(m, mc, c);
        renderArmor(m, mc, c);
        renderHints(m, mc, c, dt);
    }

    private static void renderTargets(MatrixStack m, float td, MinecraftClient mc, VConfig c) {
        if (targets.isEmpty()) return;
        TextRenderer tr = mc.textRenderer;
        for (Target t : targets) {
            LivingEntity e = t.e;
            if (!e.isAlive()) continue;
            double x = MathHelper.lerp(td, e.prevX, e.getX());
            double y = MathHelper.lerp(td, e.prevY, e.getY());
            double z = MathHelper.lerp(td, e.prevZ, e.getZ());
            float[] s = WorldVisuals.project(x, y + e.getHeight() + 0.45, z);
            if (s == null) continue;
            double dist = Math.sqrt(e.squaredDistanceTo(WorldVisuals.camX, WorldVisuals.camY, WorldVisuals.camZ));
            float sc = (float) MathHelper.clamp(1.25 - dist / 40.0, 0.6, 1.2) * c.hpScale;

            m.push();
            m.translate(s[0], s[1], 0);
            m.scale(sc, sc, 1f);
            float cursor = 0f;

            if (t.showHp) {
                float hp = e.getHealth(), max = Math.max(1f, e.getMaxHealth());
                float ratio = MathHelper.clamp(hp / max, 0f, 1f);
                int col = RenderUtil.hsv(ratio * 0.33f, 0.85f, 1f);
                float barW = 46f, barH = 6f;
                float bx = -barW / 2f, by = cursor - barH - 1f;
                RenderUtil.roundRect(m, bx - 1, by - 1, barW + 2, barH + 2, 2, 0xB0000000);
                RenderUtil.gradient(m, bx, by, bx + Math.max(1f, barW * ratio), by + barH,
                        RenderUtil.argb(RenderUtil.lerp(col, 0xFFFFFF, 0.3f), 1f), RenderUtil.argb(col, 1f), false);
                if (c.hpNumbers) {
                    float abs = e.getAbsorptionAmount();
                    String txt = String.format(Locale.ROOT, "%.1f/%.0f", hp, max) + (abs > 0.5f ? " +" + Math.round(abs) : "");
                    m.push();
                    m.translate(0f, by + 0.5f, 0f);
                    m.scale(0.62f, 0.62f, 1f);
                    RenderUtil.textCentered(m, txt, 0f, 0f, 0xFFFFFFFF);
                    m.pop();
                }
                cursor = by - 2f;
            }

            String name = e.getName().getString();
            int nameCol = t.friend ? (0xFF000000 | c.friendsColor) : (e instanceof PlayerEntity ? 0xFFFFFFFF : 0xFFCFCFD8);
            m.push();
            m.translate(0f, cursor, 0f);
            m.scale(0.85f, 0.85f, 1f);
            RenderUtil.textCentered(m, name, 0f, -9f, nameCol);
            m.pop();
            cursor -= 11f;

            if (t.friend) {
                String tag = "Друг";
                float w = tr.getWidth(tag) * 0.75f + 10f;
                RenderUtil.roundRect(m, -w / 2f, cursor - 11f, w, 11f, 5, RenderUtil.argb(c.friendsColor, 0.88f));
                m.push();
                m.translate(0f, cursor - 9f, 0f);
                m.scale(0.75f, 0.75f, 1f);
                RenderUtil.textCentered(m, tag, 0f, 0f, 0xFF08150C);
                m.pop();
            }
            m.pop();
        }
    }

    private static void renderCrop(MatrixStack m, MinecraftClient mc, VConfig c) {
        if (!c.cropEnabled || mc.world == null) return;
        HitResult hit = mc.crosshairTarget;
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return;
        CropInfo ci = cropAt(mc.world, ((BlockHitResult) hit).getBlockPos());
        if (ci == null) return;
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        int col = ci.ripe ? 0x22E55E : RenderUtil.lerp(0xFF5A3C, 0xFFD23C, ci.frac);
        String status = ci.ripe ? "Созрело" : "Растёт";
        if (c.cropPercent) status += " " + Math.round(ci.frac * 100f) + "%";
        int w = Math.max(128, Math.max(tr.getWidth(ci.name), tr.getWidth(status)) + 40), h = 28;
        int x = sw / 2 - w / 2, y = sh / 2 + 22;
        RenderUtil.roundRect(m, x - 1, y - 1, w + 2, h + 2, 7, RenderUtil.argb(col, 0.5f));
        RenderUtil.roundRect(m, x, y, w, h, 6, 0xDD101018);
        tr.drawWithShadow(m, ci.name, x + 8, y + 5, 0xFFFFFFFF);
        tr.drawWithShadow(m, status, x + w - 8 - tr.getWidth(status), y + 5, 0xFF000000 | col);
        RenderUtil.roundRect(m, x + 8, y + 18, w - 16, 4, 1, 0x44FFFFFF);
        float fw = Math.max(2f, (w - 16) * ci.frac);
        RenderUtil.gradient(m, x + 8, y + 18, x + 8 + fw, y + 22,
                RenderUtil.argb(RenderUtil.lerp(col, 0xFFFFFF, 0.35f), 1f), RenderUtil.argb(col, 1f), true);
    }

    private static void renderArmor(MatrixStack m, MinecraftClient mc, VConfig c) {
        if (!c.armorEnabled || mc.player == null) return;
        List<ItemStack> list = new ArrayList<>();
        for (int i = 3; i >= 0; i--) {
            ItemStack s = mc.player.inventory.armor.get(i);
            if (!s.isEmpty() && s.isDamageable()) list.add(s);
        }
        if (c.armorHeld) {
            ItemStack hand = mc.player.getMainHandStack();
            if (!hand.isEmpty() && hand.isDamageable()) list.add(hand);
        }
        if (list.isEmpty()) return;
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth(), sh = mc.getWindow().getScaledHeight();
        int rowH = 22, w = 70;
        int total = list.size() * rowH - 2;
        int x = c.armorPos == 0 ? 6 : sw - w - 6;
        int y = sh / 2 - total / 2;
        boolean blink = (System.currentTimeMillis() / 350L) % 2L == 0L;
        for (ItemStack s : list) {
            float pct = durability(s);
            int col = RenderUtil.hsv(pct * 0.33f, 0.85f, 1f);
            boolean low = c.armorWarn && pct < 0.15f;
            if (low && blink) col = 0xFF3030;
            RenderUtil.roundRect(m, x, y, w, rowH - 2, 5, low && blink ? 0xAA3A0A0A : 0x99000000);
            mc.getItemRenderer().renderGuiItemIcon(s, x + 3, y + 2);
            String txt = c.armorPercent ? Math.round(pct * 100f) + "%" : String.valueOf(s.getMaxDamage() - s.getDamage());
            tr.drawWithShadow(m, txt, x + 24, y + 3, 0xFF000000 | col);
            RenderUtil.roundRect(m, x + 24, y + 13, w - 30, 3, 1, 0x44FFFFFF);
            RenderUtil.roundRect(m, x + 24, y + 13, Math.max(2f, (w - 30) * pct), 3, 1, RenderUtil.argb(col, 1f));
            y += rowH;
        }
    }

    private static void renderHints(MatrixStack m, MinecraftClient mc, VConfig c, float dt) {
        if (hints.isEmpty()) return;
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth();
        float k = 1f - (float) Math.exp(-9f * dt);
        float y = (c.islandEnabled ? IslandHud.bottom : 8) + 1f;
        int shown = 0;
        Iterator<Hint> it = hints.values().iterator();
        while (it.hasNext()) {
            Hint h = it.next();
            boolean on = c.hintsEnabled && activeHints.contains(h.text);
            h.alpha += ((on ? 1f : 0f) - h.alpha) * k;
            if (!on && h.alpha < 0.03f) {
                it.remove();
                continue;
            }
            if (shown >= 3 || h.alpha < 0.05f) continue;
            int w = tr.getWidth(h.text) + 26;
            float x = sw / 2f - w / 2f;
            RenderUtil.roundRect(m, x, y, w, 16, 7, RenderUtil.argb(0x0A0A10, 0.8f * h.alpha));
            RenderUtil.roundRect(m, x + 7, y + 6, 4, 4, 2, RenderUtil.argb(h.color, h.alpha));
            tr.drawWithShadow(m, h.text, x + 16, y + 4, RenderUtil.argb(0xF0F0F8, h.alpha));
            y += 19;
            shown++;
        }
    }
}
