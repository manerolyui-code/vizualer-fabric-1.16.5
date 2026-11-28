package dev.vizualer.gui;

import dev.vizualer.Friends;
import dev.vizualer.MediaTracker;
import dev.vizualer.ParticleFx;
import dev.vizualer.RenderUtil;
import dev.vizualer.Sfx;
import dev.vizualer.VConfig;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.LiteralText;
import net.minecraft.text.OrderedText;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Меню Vizualer (по умолчанию открывается правым Shift). */
public class VizualerScreen extends Screen {
    private static int lastTab = 0;
    private static long lastTickSound = 0;

    private static final String[] TABS = {
            "Остров", "Обводка", "Партиклы", "Эффекты", "HUD", "Камера", "Друзья", "Звуки", "Меню"
    };
    private static final String[] TIPS = {
            "Нажмите F, глядя на игрока: он получит зелёную рамку и тег «Друг».",
            "ПКМ по переключателю значений листает варианты назад.",
            "Удерживайте Left Alt и двигайте мышь: обзор 360° вокруг персонажа.",
            "Клавишу открытия меню можно поменять во вкладке «Меню».",
            "Колесо мыши прокручивает список настроек.",
            "Наведите курсор на настройку и подождите: появится описание.",
            "Остров показывает трек из Spotify и Яндекс Музыки на вашем ПК.",
            "Зелёная обводка у посева значит, что урожай созрел.",
            "Backspace снимает назначение у необязательной клавиши.",
            "Радужная обводка и круг при прыжке особенно красивы ночью."
    };
    private static final int SIDE = 108;

    private final long openedAt = System.currentTimeMillis();
    private long lastNs = System.nanoTime();
    private float anim = 0f;
    private float ease = 0f;
    private boolean soundPlayed = false;
    private int tab;
    private final List<Setting> settings = new ArrayList<>();
    private float scroll = 0f, scrollTarget = 0f;
    private int px, py, pw, ph, cx, cy, cw, ch;
    private Setting listening, dragging, hovered;
    private long hoverSince = 0;
    private boolean confirmReset = false;

    public VizualerScreen() {
        super(new LiteralText("Vizualer"));
        this.tab = lastTab;
    }

    // ------------------------------------------------------------ служебное
    private interface FGet {
        float get();
    }

    private interface FSet {
        void set(float v);
    }

    private int acc() {
        VConfig c = VConfig.get();
        return c.menuRainbow ? RenderUtil.hsv((float) (RenderUtil.time() * 0.1), 0.6f, 1f) : (c.menuAccent & 0xFFFFFF);
    }

    private int a(int argb) {
        return RenderUtil.mulAlpha(argb, ease);
    }

    private void txt(MatrixStack m, String s, float x, float y, int color) {
        client.textRenderer.drawWithShadow(m, s, x, y, color);
    }

    private int tw(String s) {
        return client.textRenderer.getWidth(s);
    }

    private String keyName(int code) {
        if (code < 0) return "Не назначено";
        try {
            return InputUtil.fromKeyCode(code, -1).getLocalizedText().getString();
        } catch (Throwable t) {
            return "Key " + code;
        }
    }

    private void rowBg(MatrixStack m, int x, int y, int w, int h, boolean hover) {
        RenderUtil.roundRect(m, x, y, w, h, 5, a(hover ? 0x26FFFFFF : 0x12FFFFFF));
    }

    // ------------------------------------------------------------ жизненный цикл
    @Override
    protected void init() {
        pw = Math.min(width - 16, 600);
        ph = Math.max(190, Math.min(height - 62, 340));
        px = (width - pw) / 2;
        py = Math.max(44, Math.min(height - ph - 8, (height - ph) / 2 + 18));
        cx = px + SIDE + 8;
        cy = py + 30;
        cw = pw - SIDE - 18;
        ch = ph - 30 - 24;
        rebuild();
        if (!soundPlayed) {
            soundPlayed = true;
            Sfx.ui(Sfx.OPEN);
        }
    }

    private void rebuild() {
        settings.clear();
        switch (tab) {
            case 0: settings.addAll(tabIsland()); break;
            case 1: settings.addAll(tabOutline()); break;
            case 2: settings.addAll(tabParticles()); break;
            case 3: settings.addAll(tabEffects()); break;
            case 4: settings.addAll(tabHud()); break;
            case 5: settings.addAll(tabCamera()); break;
            case 6: settings.addAll(tabFriends()); break;
            case 7: settings.addAll(tabSounds()); break;
            default: settings.addAll(tabMenu()); break;
        }
        scroll = 0f;
        scrollTarget = 0f;
        dragging = null;
        listening = null;
        hovered = null;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        VConfig.save();
        Sfx.ui(Sfx.CLOSE);
        super.onClose();
    }

    @Override
    public void removed() {
        VConfig.save();
        super.removed();
    }

    // ------------------------------------------------------------ рендер
    @Override
    public void render(MatrixStack m, int mx, int my, float delta) {
        long nowNs = System.nanoTime();
        float dt = Math.min(0.1f, (nowNs - lastNs) / 1.0e9f);
        lastNs = nowNs;
        anim = Math.min(1f, anim + dt * 6f);
        ease = 1f - (1f - anim) * (1f - anim) * (1f - anim);
        TextRenderer tr = client.textRenderer;
        VConfig cfg = VConfig.get();
        int accent = acc();
        int yoff = Math.round((1f - ease) * 14f);
        int ppy = py + yoff;

        fill(m, 0, 0, width, height, a(0x58000000));

        RenderUtil.roundRect(m, px - 2, ppy - 2, pw + 4, ph + 4, 12, a(RenderUtil.argb(accent, 0.30f)));
        RenderUtil.roundRect(m, px, ppy, pw, ph, 10, a(0xF4101016));
        RenderUtil.roundRect(m, px + 6, ppy + 6, SIDE - 6, ph - 12, 8, a(0xFF0B0B10));

        // логотип
        txt(m, "VIZUALER", px + 14, ppy + 13, a(0xFF000000 | accent));
        RenderUtil.gradient(m, px + 14, ppy + 24, px + SIDE - 8, ppy + 25, a(RenderUtil.argb(accent, 1f)), a(RenderUtil.argb(accent, 0f)), true);

        // вкладки
        for (int i = 0; i < TABS.length; i++) {
            int tx = px + 10, ty = ppy + 32 + i * 22, tw = SIDE - 14;
            boolean sel = i == tab;
            boolean hov = mx >= tx && mx < tx + tw && my >= ty && my < ty + 20;
            if (sel) {
                RenderUtil.roundRect(m, tx, ty, tw, 20, 6, a(RenderUtil.argb(accent, 0.30f)));
                RenderUtil.roundRect(m, tx, ty + 4, 2, 12, 1, a(0xFF000000 | accent));
            } else if (hov) {
                RenderUtil.roundRect(m, tx, ty, tw, 20, 6, a(0x16FFFFFF));
            }
            txt(m, TABS[i], tx + 10, ty + 6, a(sel ? 0xFFFFFFFF : 0xFFB5B5C6));
        }
        String hint = "Меню: " + keyName(cfg.menuKey);
        txt(m, hint, px + 14, ppy + ph - 17, a(0xFF7C7C92));

        // заголовок и кнопка закрытия
        txt(m, TABS[tab], cx, ppy + 12, a(0xFFFFFFFF));
        int bx = px + pw - 24, by = ppy + 8;
        boolean hovClose = mx >= bx && mx < bx + 16 && my >= by && my < by + 16;
        RenderUtil.roundRect(m, bx, by, 16, 16, 5, a(hovClose ? 0x66FF4D4D : 0x22FFFFFF));
        txt(m, "x", bx + 5.5f, by + 4, a(0xFFFFFFFF));

        // содержимое
        int total = -3;
        for (Setting s : settings) total += s.height() + 3;
        float maxScroll = Math.max(0, total - ch);
        scrollTarget = Math.max(0f, Math.min(maxScroll, scrollTarget));
        scroll += (scrollTarget - scroll) * (1f - (float) Math.exp(-18f * dt));
        scroll = Math.max(0f, Math.min(maxScroll, scroll));

        int cyy = cy + yoff;
        RenderUtil.scissor(cx - 2, cyy, cw + 6, ch);
        int yy = Math.round(cyy - scroll);
        Setting hov = null;
        for (Setting s : settings) {
            int h = s.height();
            s.rx = cx;
            s.ry = yy;
            s.rw = cw;
            if (yy + h > cyy - 2 && yy < cyy + ch + 2) {
                s.render(m, cx, yy, cw, mx, my);
                if (s.over(mx, my) && my >= cyy && my < cyy + ch && mx >= cx && mx < cx + cw) hov = s;
            }
            yy += h + 3;
        }
        RenderUtil.endScissor();
        if (hov != hovered) {
            hovered = hov;
            hoverSince = System.currentTimeMillis();
        }

        // полоса прокрутки
        if (maxScroll > 0f) {
            int sx = cx + cw + 3;
            RenderUtil.roundRect(m, sx, cyy, 3, ch, 1, a(0x22FFFFFF));
            float th = Math.max(20f, ch * (float) ch / total);
            float ty = cyy + (scroll / maxScroll) * (ch - th);
            RenderUtil.roundRect(m, sx, ty, 3, th, 1, a(RenderUtil.argb(accent, 0.9f)));
        }

        // подсказка внизу
        if (cfg.menuTips) {
            String tip = "Подсказка: " + TIPS[(int) ((System.currentTimeMillis() / 6500L) % TIPS.length)];
            RenderUtil.gradient(m, cx, ppy + ph - 23, cx + cw, ppy + ph - 22, a(0x00FFFFFF), a(0x33FFFFFF), true);
            String shown = tip;
            while (tr.getWidth(shown) > cw && shown.length() > 8) shown = shown.substring(0, shown.length() - 2);
            if (!shown.equals(tip)) shown = shown + "…";
            txt(m, shown, cx, ppy + ph - 17, a(0xFF8E8EA6));
        }

        // всплывающее описание
        if (cfg.menuTooltips && hovered != null && !hovered.desc.isEmpty() && dragging == null && listening == null
                && System.currentTimeMillis() - hoverSince > 350) {
            drawTooltip(m, hovered.desc, mx, my);
        }
    }

    private void drawTooltip(MatrixStack m, String desc, int mx, int my) {
        TextRenderer tr = client.textRenderer;
        List<OrderedText> lines = tr.wrapLines(new LiteralText(desc), 190);
        int w = 0;
        for (OrderedText l : lines) w = Math.max(w, tr.getWidth(l));
        w += 12;
        int h = lines.size() * 10 + 8;
        int tx = mx + 12, ty = my + 12;
        if (tx + w > width - 4) tx = mx - w - 12;
        if (ty + h > height - 4) ty = my - h - 8;
        RenderUtil.roundRect(m, tx - 1, ty - 1, w + 2, h + 2, 5, RenderUtil.argb(acc(), 0.6f));
        RenderUtil.roundRect(m, tx, ty, w, h, 4, 0xF2101018);
        for (int i = 0; i < lines.size(); i++) {
            tr.drawWithShadow(m, lines.get(i), tx + 6, ty + 5 + i * 10, 0xFFE6E6F0);
        }
    }

    // ------------------------------------------------------------ ввод
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (listening != null) {
            listening = null;
            return true;
        }
        for (int i = 0; i < TABS.length; i++) {
            int tx = px + 10, ty = py + 32 + i * 22, tw = SIDE - 14;
            if (mx >= tx && mx < tx + tw && my >= ty && my < ty + 20) {
                if (tab != i) {
                    tab = i;
                    lastTab = i;
                    rebuild();
                    Sfx.ui(Sfx.CLICK);
                }
                return true;
            }
        }
        int bx = px + pw - 24, by = py + 8;
        if (mx >= bx && mx < bx + 16 && my >= by && my < by + 16) {
            onClose();
            return true;
        }
        if (mx >= cx && mx < cx + cw && my >= cy && my < cy + ch) {
            for (Setting s : settings) {
                if (s.over(mx, my)) {
                    s.click(mx, my, button);
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging != null) {
            dragging.drag(mx, my);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging != null) {
            dragging.release();
            dragging = null;
            VConfig.save();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        scrollTarget -= (float) amount * 28f;
        if (scrollTarget < 0f) scrollTarget = 0f;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (listening != null) {
            Setting s = listening;
            listening = null;
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) return true;
            if (s instanceof KeyBind) {
                KeyBind kb = (KeyBind) s;
                if (keyCode == GLFW.GLFW_KEY_BACKSPACE && kb.allowNone) kb.set.accept(-1);
                else kb.set.accept(keyCode);
                Sfx.ui(Sfx.ON);
                VConfig.save();
            }
            return true;
        }
        if (keyCode == VConfig.get().menuKey && System.currentTimeMillis() - openedAt > 250) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ============================================================ виджеты
    private abstract class Setting {
        final String name;
        final String desc;
        int rx, ry, rw;

        Setting(String name, String desc) {
            this.name = name;
            this.desc = desc == null ? "" : desc;
        }

        int height() {
            return 22;
        }

        abstract void render(MatrixStack m, int x, int y, int w, int mx, int my);

        boolean click(double mx, double my, int button) {
            return false;
        }

        void drag(double mx, double my) {
        }

        void release() {
        }

        boolean over(double mx, double my) {
            return mx >= rx && mx < rx + rw && my >= ry && my < ry + height();
        }
    }

    private class Header extends Setting {
        Header(String name) {
            super(name, "");
        }

        @Override
        int height() {
            return 20;
        }

        @Override
        void render(MatrixStack m, int x, int y, int w, int mx, int my) {
            txt(m, name, x + 2, y + 8, a(0xFF000000 | acc()));
            int lx = x + 6 + tw(name);
            fill(m, lx + 2, y + 12, x + w, y + 13, a(0x30FFFFFF));
        }
    }

    private class Info extends Setting {
        private List<OrderedText> cache;

        Info(String text) {
            super(text, "");
        }

        private List<OrderedText> lines() {
            if (cache == null) cache = client.textRenderer.wrapLines(new LiteralText(name), Math.max(60, cw - 24));
            return cache;
        }

        @Override
        int height() {
            return lines().size() * 10 + 8;
        }

        @Override
        void render(MatrixStack m, int x, int y, int w, int mx, int my) {
            RenderUtil.roundRect(m, x, y, w, height(), 5, a(0x0CFFFFFF));
            List<OrderedText> l = lines();
            for (int i = 0; i < l.size(); i++) {
                client.textRenderer.drawWithShadow(m, l.get(i), x + 10, y + 5 + i * 10, a(0xFF9A9AB0));
            }
        }
    }

    private class Toggle extends Setting {
        final BooleanSupplier get;
        final Consumer<Boolean> set;
        float t = -1f;

        Toggle(String name, String desc, BooleanSupplier get, Consumer<Boolean> set) {
            super(name, desc);
            this.get = get;
            this.set = set;
        }

        @Override
        void render(MatrixStack m, int x, int y, int w, int mx, int my) {
            boolean on = get.getAsBoolean();
            if (t < 0f) t = on ? 1f : 0f;
            t += ((on ? 1f : 0f) - t) * 0.3f;
            rowBg(m, x, y, w, 22, over(mx, my));
            txt(m, name, x + 8, y + 7, a(0xFFE6E6F0));
            int sx = x + w - 36, sy = y + 5;
            RenderUtil.roundRect(m, sx, sy, 26, 12, 6, a(0xFF000000 | RenderUtil.lerp(0x3A3A48, acc(), t)));
            RenderUtil.roundRect(m, sx + 2 + t * 14f, sy + 2, 8, 8, 4, a(0xFFFFFFFF));
        }

        @Override
        boolean click(double mx, double my, int button) {
            boolean v = !get.getAsBoolean();
            set.accept(v);
            Sfx.ui(v ? Sfx.ON : Sfx.OFF);
            VConfig.save();
            return true;
        }
    }

    private class Slider extends Setting {
        final float min, max, step;
        final String unit;
        final FGet get;
        final FSet set;

        Slider(String name, String desc, float min, float max, float step, String unit, FGet get, FSet set) {
            super(name, desc);
            this.min = min;
            this.max = max;
            this.step = step;
            this.unit = unit;
            this.get = get;
            this.set = set;
        }

        private String fmt(float v) {
            if (step >= 1f) return Math.round(v) + unit;
            if (step >= 0.1f) return String.format(Locale.ROOT, "%.1f", v) + unit;
            return String.format(Locale.ROOT, "%.2f", v) + unit;
        }

        @Override
        int height() {
            return 30;
        }

        @Override
        void render(MatrixStack m, int x, int y, int w, int mx, int my) {
            rowBg(m, x, y, w, 30, over(mx, my) || dragging == this);
            float v = get.get();
            float f = Math.max(0f, Math.min(1f, (v - min) / (max - min)));
            txt(m, name, x + 8, y + 5, a(0xFFE6E6F0));
            String val = fmt(v);
            txt(m, val, x + w - 8 - tw(val), y + 5, a(0xFF000000 | acc()));
            int bx = x + 8, bw = w - 16, by = y + 19;
            RenderUtil.roundRect(m, bx, by, bw, 4, 2, a(0x44FFFFFF));
            RenderUtil.roundRect(m, bx, by, Math.max(3f, bw * f), 4, 2, a(0xFF000000 | acc()));
            RenderUtil.roundRect(m, bx + bw * f - 3, by - 2, 7, 8, 3, a(0xFFFFFFFF));
        }

        @Override
        boolean click(double mx, double my, int button) {
            dragging = this;
            drag(mx, my);
            return true;
        }

        @Override
        void drag(double mx, double my) {
            float f = (float) ((mx - (rx + 8)) / (double) (rw - 16));
            f = Math.max(0f, Math.min(1f, f));
            float v = min + f * (max - min);
            v = Math.round(v / step) * step;
            v = Math.max(min, Math.min(max, v));
            float old = get.get();
            if (v != old) {
                set.set(v);
                long now = System.currentTimeMillis();
                if (now - lastTickSound > 70) {
                    lastTickSound = now;
                    Sfx.ui(Sfx.TICK);
                }
            }
        }
    }

    private class Choice extends Setting {
        final String[] opts;
        final IntSupplier get;
        final IntConsumer set;

        Choice(String name, String desc, String[] opts, IntSupplier get, IntConsumer set) {
            super(name, desc);
            this.opts = opts;
            this.get = get;
            this.set = set;
        }

        @Override
        void render(MatrixStack m, int x, int y, int w, int mx, int my) {
            rowBg(m, x, y, w, 22, over(mx, my));
            txt(m, name, x + 8, y + 7, a(0xFFE6E6F0));
            int i = Math.max(0, Math.min(opts.length - 1, get.getAsInt()));
            String cur = opts[i];
            int bw = tw(cur) + 26;
            int bx = x + w - 8 - bw;
            RenderUtil.roundRect(m, bx, y + 3, bw, 16, 5, a(RenderUtil.argb(acc(), 0.20f)));
            txt(m, "<", bx + 6, y + 7, a(0xFF8E8EA6));
            txt(m, cur, bx + 13, y + 7, a(0xFF000000 | acc()));
            txt(m, ">", bx + bw - 12, y + 7, a(0xFF8E8EA6));
        }

        @Override
        boolean click(double mx, double my, int button) {
            int n = opts.length;
            int i = get.getAsInt();
            i = button == 1 ? (i - 1 + n) % n : (i + 1) % n;
            set.accept(i);
            Sfx.ui(Sfx.CLICK);
            VConfig.save();
            return true;
        }
    }

    private class ColorPick extends Setting {
        final IntSupplier get;
        final IntConsumer set;
        boolean open = false;
        float[] hsv = new float[]{0f, 1f, 1f};
        int bar = -1;

        ColorPick(String name, String desc, IntSupplier get, IntConsumer set) {
            super(name, desc);
            this.get = get;
            this.set = set;
        }

        @Override
        int height() {
            return open ? 22 + 52 : 22;
        }

        @Override
        void render(MatrixStack m, int x, int y, int w, int mx, int my) {
            rowBg(m, x, y, w, height(), over(mx, my));
            txt(m, name, x + 8, y + 7, a(0xFFE6E6F0));
            int col = get.getAsInt() & 0xFFFFFF;
            String hex = String.format("#%06X", col);
            txt(m, hex, x + w - 8 - tw(hex), y + 7, a(0xFF9A9AB0));
            int sx = x + w - 8 - tw(hex) - 38;
            RenderUtil.roundRect(m, sx - 1, y + 4, 32, 14, 5, a(0x66FFFFFF));
            RenderUtil.roundRect(m, sx, y + 5, 30, 12, 4, a(0xFF000000 | col));
            if (open) {
                int bx = x + 8, bw = w - 16;
                for (int i = 0; i < 3; i++) {
                    int by = y + 27 + i * 15;
                    int n = Math.max(2, bw / 4);
                    for (int sgm = 0; sgm < n; sgm++) {
                        float f = sgm / (float) (n - 1);
                        int c;
                        if (i == 0) c = RenderUtil.hsv(f, 1f, 1f);
                        else if (i == 1) c = RenderUtil.hsv(hsv[0], f, hsv[2]);
                        else c = RenderUtil.hsv(hsv[0], hsv[1], f);
                        int x1 = bx + sgm * bw / n, x2 = bx + (sgm + 1) * bw / n;
                        fill(m, x1, by, x2, by + 9, a(0xFF000000 | c));
                    }
                    int mk = bx + Math.round(hsv[i] * (bw - 1));
                    fill(m, mk - 1, by - 2, mk + 2, by + 11, a(0xFF000000));
                    fill(m, mk, by - 2, mk + 1, by + 11, a(0xFFFFFFFF));
                }
            }
        }

        @Override
        boolean click(double mx, double my, int button) {
            if (open && my >= ry + 25) {
                bar = (int) Math.max(0, Math.min(2, (my - ry - 25) / 15));
                dragging = this;
                drag(mx, my);
                return true;
            }
            open = !open;
            if (open) hsv = RenderUtil.toHsv(get.getAsInt());
            Sfx.ui(Sfx.CLICK);
            return true;
        }

        @Override
        void drag(double mx, double my) {
            if (bar < 0) return;
            float f = (float) ((mx - (rx + 8)) / (double) (rw - 16));
            hsv[bar] = Math.max(0f, Math.min(1f, f));
            set.accept(RenderUtil.hsv(hsv[0], hsv[1], hsv[2]));
        }

        @Override
        void release() {
            bar = -1;
        }
    }

    private class KeyBind extends Setting {
        final IntSupplier get;
        final IntConsumer set;
        final boolean allowNone;

        KeyBind(String name, String desc, IntSupplier get, IntConsumer set, boolean allowNone) {
            super(name, desc);
            this.get = get;
            this.set = set;
            this.allowNone = allowNone;
        }

        @Override
        void render(MatrixStack m, int x, int y, int w, int mx, int my) {
            rowBg(m, x, y, w, 22, over(mx, my));
            txt(m, name, x + 8, y + 7, a(0xFFE6E6F0));
            boolean wait = listening == this;
            String s = wait ? "Нажмите клавишу..." : keyName(get.getAsInt());
            int bw = Math.max(70, tw(s) + 16);
            int bx = x + w - 8 - bw;
            RenderUtil.roundRect(m, bx, y + 3, bw, 16, 5, a(wait ? RenderUtil.argb(acc(), 0.55f) : 0x2AFFFFFF));
            txt(m, s, bx + (bw - tw(s)) / 2f, y + 7, a(wait ? 0xFFFFFFFF : (0xFF000000 | acc())));
        }

        @Override
        boolean click(double mx, double my, int button) {
            listening = this;
            Sfx.ui(Sfx.CLICK);
            return true;
        }
    }

    private class Btn extends Setting {
        final Supplier<String> label;
        final Runnable action;

        Btn(String desc, Supplier<String> label, Runnable action) {
            super("", desc);
            this.label = label;
            this.action = action;
        }

        @Override
        void render(MatrixStack m, int x, int y, int w, int mx, int my) {
            RenderUtil.roundRect(m, x, y, w, 22, 5, a(RenderUtil.argb(acc(), over(mx, my) ? 0.55f : 0.32f)));
            String s = label.get();
            txt(m, s, x + (w - tw(s)) / 2f, y + 7, a(0xFFFFFFFF));
        }

        @Override
        boolean click(double mx, double my, int button) {
            Sfx.ui(Sfx.CLICK);
            action.run();
            return true;
        }
    }

    // ------------------------------------------------------------ фабрики
    private Setting header(String t) {
        return new Header(t);
    }

    private Setting info(String t) {
        return new Info(t);
    }

    private Setting toggle(String n, String d, BooleanSupplier g, Consumer<Boolean> s) {
        return new Toggle(n, d, g, s);
    }

    private Setting slider(String n, String d, float min, float max, float step, String unit, FGet g, FSet s) {
        return new Slider(n, d, min, max, step, unit, g, s);
    }

    private Setting choice(String n, String d, String[] o, IntSupplier g, IntConsumer s) {
        return new Choice(n, d, o, g, s);
    }

    private Setting color(String n, String d, IntSupplier g, IntConsumer s) {
        return new ColorPick(n, d, g, s);
    }

    private Setting key(String n, String d, IntSupplier g, IntConsumer s, boolean allowNone) {
        return new KeyBind(n, d, g, s, allowNone);
    }

    private Setting button(String d, Supplier<String> label, Runnable r) {
        return new Btn(d, label, r);
    }

    // ============================================================ вкладки
    private List<Setting> tabIsland() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Динамический остров"));
        l.add(toggle("Показывать остров", "Плашка сверху экрана: время, дата и музыка.", () -> c.islandEnabled, v -> c.islandEnabled = v));
        l.add(toggle("Время", "Показывать текущее время.", () -> c.islandTime, v -> c.islandTime = v));
        l.add(toggle("Секунды", "Добавить секунды к времени.", () -> c.islandSeconds, v -> c.islandSeconds = v));
        l.add(toggle("12-часовой формат", "Время в формате AM/PM.", () -> c.island12h, v -> c.island12h = v));
        l.add(toggle("Дата (дд.мм)", "Показывать число и месяц, например 24.07.", () -> c.islandDate, v -> c.islandDate = v));
        l.add(header("Музыка"));
        l.add(toggle("Показывать музыку", "Определяет трек из Spotify / Яндекс Музыки, которые играют на вашем ПК.", () -> c.islandMusic, v -> c.islandMusic = v));
        l.add(choice("Источник", "Авто: Spotify, Яндекс Музыка и другие плееры с «music» в названии. Любой: включая браузеры.",
                new String[]{"Авто (Spotify/Яндекс)", "Только Spotify", "Только Яндекс Музыка", "Любой плеер"},
                () -> c.musicSource, i -> {
                    c.musicSource = i;
                    MediaTracker.setMode(i);
                }));
        l.add(toggle("Прогресс-бар", "Полоска текущей позиции в треке (если плеер сообщает длительность).", () -> c.islandProgress, v -> c.islandProgress = v));
        l.add(toggle("Эквалайзер", "Анимированные столбики вместо иконки паузы/воспроизведения.", () -> c.islandEqualizer, v -> c.islandEqualizer = v));
        l.add(toggle("Сворачивать при паузе", "Через 15 секунд паузы остров снова показывает только время и дату.", () -> c.islandCollapsePaused, v -> c.islandCollapsePaused = v));
        l.add(info("Windows 10/11: работает сразу (Spotify, Яндекс Музыка, браузеры). Linux: нужен playerctl. macOS: только Spotify."));
        l.add(header("Внешний вид"));
        l.add(slider("Отступ сверху", "Расстояние от верхнего края экрана.", 0, 60, 1, " px", () -> c.islandY, v -> c.islandY = Math.round(v)));
        l.add(slider("Масштаб", "Размер острова.", 0.6f, 1.8f, 0.1f, "x", () -> c.islandScale, v -> c.islandScale = v));
        l.add(slider("Прозрачность фона", "Насколько плотный фон у острова.", 20, 100, 1, "%", () -> c.islandOpacity, v -> c.islandOpacity = Math.round(v)));
        l.add(slider("Скругление", "Радиус скругления углов.", 3, 14, 1, " px", () -> c.islandRadius, v -> c.islandRadius = Math.round(v)));
        l.add(choice("Цвет акцента", "Цвет иконки, прогресса и рамки.", new String[]{"Свой цвет", "Радуга"}, () -> c.islandAccentMode, i -> c.islandAccentMode = i));
        l.add(color("Свой цвет", "Используется, когда выбран «Свой цвет».", () -> c.islandColor, i -> c.islandColor = i));
        return l;
    }

    private List<Setting> tabOutline() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Обводка блока"));
        l.add(toggle("Своя обводка", "Заменяет ванильную чёрную обводку блока, на который вы смотрите.", () -> c.outlineEnabled, v -> c.outlineEnabled = v));
        l.add(choice("Режим цвета", "Один цвет, бегущая радуга, пульсация или градиент между двумя цветами.",
                new String[]{"Один цвет", "Радуга", "Пульсация", "Градиент"}, () -> c.outlineMode, i -> c.outlineMode = i));
        l.add(color("Основной цвет", "Цвет для режимов «Один цвет», «Пульсация» и «Градиент».", () -> c.outlineColor, i -> c.outlineColor = i));
        l.add(color("Второй цвет", "Нужен для режима «Градиент».", () -> c.outlineColor2, i -> c.outlineColor2 = i));
        l.add(slider("Скорость анимации", "Скорость радуги, пульсации и градиента.", 0.2f, 3f, 0.1f, "x", () -> c.outlineSpeed, v -> c.outlineSpeed = v));
        l.add(slider("Толщина линий", "Толщина контура.", 1f, 6f, 0.5f, " px", () -> c.outlineWidth, v -> c.outlineWidth = v));
        l.add(slider("Прозрачность линий", "Общая прозрачность обводки.", 20, 100, 1, "%", () -> c.outlineAlpha, v -> c.outlineAlpha = Math.round(v)));
        l.add(slider("Заливка граней", "Полупрозрачная заливка граней блока. 0 = выкл.", 0, 60, 1, "%", () -> c.outlineFill, v -> c.outlineFill = Math.round(v)));
        l.add(toggle("Свечение", "Мягкое свечение вокруг линий.", () -> c.outlineGlow, v -> c.outlineGlow = v));
        l.add(choice("Анимация", "Точная форма блока или плавно скользящая рамка между блоками.",
                new String[]{"Точная форма", "Скользящая рамка"}, () -> c.outlineAnim, i -> c.outlineAnim = i));
        l.add(toggle("Подсвечивать посевы", "Зелёная обводка у созревшей культуры, жёлто-оранжевая у растущей.", () -> c.outlineCrops, v -> c.outlineCrops = v));
        return l;
    }

    private List<Setting> tabParticles() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Аура вокруг игрока"));
        l.add(toggle("Включить ауру", "Партиклы кружатся вокруг вас.", () -> c.auraEnabled, v -> c.auraEnabled = v));
        l.add(choice("Форма", "Орбита вокруг тела, спираль снизу вверх или нимб над головой.",
                new String[]{"Орбита", "Спираль", "Нимб"}, () -> c.auraMode, i -> c.auraMode = i));
        l.add(choice("Тип частиц", "Какие частицы использовать.", ParticleFx.TYPES, () -> c.auraType, i -> c.auraType = i));
        l.add(slider("Количество", "Сколько частиц создаётся за тик.", 1, 8, 1, "", () -> c.auraAmount, v -> c.auraAmount = Math.round(v)));
        l.add(slider("Радиус", "Радиус ауры в блоках.", 0.4f, 2f, 0.1f, "", () -> c.auraRadius, v -> c.auraRadius = v));
        l.add(toggle("Скрывать в 1-м лице", "Чтобы частицы не мешали обзору.", () -> c.auraHideFirst, v -> c.auraHideFirst = v));
        l.add(header("След при ходьбе"));
        l.add(toggle("Включить след", "Частицы остаются за вами при движении.", () -> c.trailEnabled, v -> c.trailEnabled = v));
        l.add(choice("Тип частиц", "Частицы следа.", ParticleFx.TYPES, () -> c.trailType, i -> c.trailType = i));
        l.add(slider("Количество", "Частиц за тик.", 1, 6, 1, "", () -> c.trailAmount, v -> c.trailAmount = Math.round(v)));
        l.add(header("Удар по существу"));
        l.add(toggle("Вспышка при ударе", "Красивый взрыв частиц при попадании.", () -> c.hitEnabled, v -> c.hitEnabled = v));
        l.add(choice("Тип частиц", "Частицы при ударе.", ParticleFx.TYPES, () -> c.hitType, i -> c.hitType = i));
        l.add(slider("Количество", "Сколько частиц в одной вспышке.", 6, 60, 1, "", () -> c.hitAmount, v -> c.hitAmount = Math.round(v)));
        l.add(header("Прыжок"));
        l.add(toggle("Кольцо частиц при прыжке", "Частицы расходятся от ног при прыжке.", () -> c.jumpPartEnabled, v -> c.jumpPartEnabled = v));
        l.add(choice("Тип частиц", "Частицы прыжка.", ParticleFx.TYPES, () -> c.jumpPartType, i -> c.jumpPartType = i));
        l.add(header("Цвет"));
        l.add(color("Цвет пыли", "Используется в типе «Цветная пыль (свой цвет)».", () -> c.particleColor, i -> c.particleColor = i));
        return l;
    }

    private List<Setting> tabEffects() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Китайская шляпа"));
        l.add(toggle("Включить шляпу", "Соломенная шляпа-доули на голове.", () -> c.hatEnabled, v -> c.hatEnabled = v));
        l.add(toggle("На мне", "Видна от 3-го лица (F5).", () -> c.hatSelf, v -> c.hatSelf = v));
        l.add(toggle("На других игроках", "Шляпа отображается и на остальных игроках.", () -> c.hatOthers, v -> c.hatOthers = v));
        l.add(slider("Размер", "Масштаб шляпы.", 0.6f, 1.6f, 0.05f, "x", () -> c.hatScale, v -> c.hatScale = v));
        l.add(choice("Цвет", "Натуральная солома, свой цвет или радуга.", new String[]{"Натуральный", "Свой цвет", "Радуга"}, () -> c.hatColorMode, i -> c.hatColorMode = i));
        l.add(color("Свой цвет шляпы", "Оттенок для режима «Свой цвет».", () -> c.hatColor, i -> c.hatColor = i));
        l.add(header("Круг при прыжке"));
        l.add(toggle("Включить круг", "Под ногами рисуется кольцо, которое растекается и исчезает.", () -> c.jumpCircle, v -> c.jumpCircle = v));
        l.add(toggle("Круг при приземлении", "Небольшое кольцо после падения.", () -> c.jumpCircleLanding, v -> c.jumpCircleLanding = v));
        l.add(choice("Цвет", "Свой цвет или бегущая радуга.", new String[]{"Свой цвет", "Радуга"}, () -> c.jumpCircleMode, i -> c.jumpCircleMode = i));
        l.add(color("Свой цвет круга", "Для режима «Свой цвет».", () -> c.jumpCircleColor, i -> c.jumpCircleColor = i));
        l.add(slider("Максимальный радиус", "До какого радиуса растекается круг.", 1f, 6f, 0.1f, " бл.", () -> c.jumpCircleSize, v -> c.jumpCircleSize = v));
        l.add(slider("Длительность", "Сколько секунд живёт круг.", 0.4f, 2.5f, 0.1f, " с", () -> c.jumpCircleTime, v -> c.jumpCircleTime = v));
        l.add(slider("Толщина", "Ширина мягкого кольца.", 0.2f, 1.2f, 0.05f, "", () -> c.jumpCircleThick, v -> c.jumpCircleThick = v));
        return l;
    }

    private List<Setting> tabHud() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Здоровье существ"));
        l.add(toggle("Показывать HP", "Полоска здоровья над игроками и животными. Сквозь стены не показывается.", () -> c.hpEnabled, v -> c.hpEnabled = v));
        l.add(toggle("Игроки", "HP игроков.", () -> c.hpPlayers, v -> c.hpPlayers = v));
        l.add(toggle("Животные и жители", "HP мирных существ.", () -> c.hpAnimals, v -> c.hpAnimals = v));
        l.add(toggle("Монстры", "HP враждебных мобов.", () -> c.hpMonsters, v -> c.hpMonsters = v));
        l.add(toggle("Только цель в прицеле", "Показывать HP только у существа, на которое вы смотрите.", () -> c.hpTargetOnly, v -> c.hpTargetOnly = v));
        l.add(toggle("Скрывать при полном HP", "Не показывать полоску у здоровых существ.", () -> c.hpHideFull, v -> c.hpHideFull = v));
        l.add(toggle("Числа", "Текст «12.5/20» на полоске.", () -> c.hpNumbers, v -> c.hpNumbers = v));
        l.add(slider("Дальность", "Максимальная дистанция показа.", 8, 48, 1, " бл.", () -> c.hpRange, v -> c.hpRange = Math.round(v)));
        l.add(slider("Масштаб", "Размер полосок.", 0.6f, 1.8f, 0.1f, "x", () -> c.hpScale, v -> c.hpScale = v));
        l.add(header("Прочность брони"));
        l.add(toggle("Показывать броню", "Список прочности надетой брони.", () -> c.armorEnabled, v -> c.armorEnabled = v));
        l.add(choice("Положение", "С какой стороны экрана список.", new String[]{"Слева", "Справа"}, () -> c.armorPos, i -> c.armorPos = i));
        l.add(toggle("В процентах", "Проценты вместо числа оставшейся прочности.", () -> c.armorPercent, v -> c.armorPercent = v));
        l.add(toggle("Предмет в руке", "Показывать и прочность инструмента в руке.", () -> c.armorHeld, v -> c.armorHeld = v));
        l.add(toggle("Предупреждение", "Мигание при прочности ниже 15%.", () -> c.armorWarn, v -> c.armorWarn = v));
        l.add(header("Рост культур"));
        l.add(toggle("Показывать рост", "Пшеница, морковь, картофель, свёкла, адский нарост, какао, ягоды, стебли.", () -> c.cropEnabled, v -> c.cropEnabled = v));
        l.add(toggle("Проценты", "Показывать процент роста.", () -> c.cropPercent, v -> c.cropPercent = v));
        l.add(header("Подсказки"));
        l.add(toggle("Контекстные подсказки", "Небольшие плашки под островом.", () -> c.hintsEnabled, v -> c.hintsEnabled = v));
        l.add(toggle("Здоровье и голод", "Предупреждать о низком HP и голоде.", () -> c.hintsVitals, v -> c.hintsVitals = v));
        l.add(toggle("Прочность", "Предупреждать, что броня или инструмент скоро сломаются.", () -> c.hintsDurability, v -> c.hintsDurability = v));
        l.add(toggle("Закат и ночь", "Напоминать о наступлении ночи.", () -> c.hintsNight, v -> c.hintsNight = v));
        l.add(toggle("Гроза", "Предупреждать о грозе.", () -> c.hintsWeather, v -> c.hintsWeather = v));
        return l;
    }

    private List<Setting> tabCamera() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Обзор 360° от 3-го лица"));
        l.add(toggle("Свободный обзор", "Пока вы держите клавишу, мышь вращает камеру вокруг персонажа, а сам он не поворачивается.", () -> c.camFreeLook, v -> c.camFreeLook = v));
        l.add(key("Клавиша (удерживать)", "Удерживайте эту клавишу и двигайте мышью. Нажмите и выберите новую.", () -> c.freeLookKey, i -> c.freeLookKey = i, false));
        l.add(toggle("Авто 3-е лицо", "Сам включает вид от 3-го лица на время обзора и возвращает обратно.", () -> c.camAutoThird, v -> c.camAutoThird = v));
        l.add(header("Авто-вращение"));
        l.add(toggle("Вращать камеру", "Камера плавно кружит вокруг вас (в 3-м лице).", () -> c.camSpin, v -> c.camSpin = v));
        l.add(key("Клавиша переключения", "Быстро включает/выключает вращение. Backspace снимает назначение.", () -> c.spinKey, i -> c.spinKey = i, true));
        l.add(slider("Скорость", "Градусов за тик.", 0.2f, 4f, 0.1f, "°", () -> c.camSpinSpeed, v -> c.camSpinSpeed = v));
        l.add(header("Дистанция"));
        l.add(toggle("Своя дистанция камеры", "Менять расстояние камеры в 3-м лице.", () -> c.camCustomDistance, v -> c.camCustomDistance = v));
        l.add(slider("Дистанция", "Расстояние от игрока до камеры.", 1.5f, 12f, 0.5f, " бл.", () -> c.camDistance, v -> c.camDistance = v));
        l.add(info("Переключайте вид клавишей F5. Если свободный обзор начинается в 1-м лице, он сам перейдёт в 3-е и вернётся обратно."));
        return l;
    }

    private List<Setting> tabFriends() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Друзья"));
        l.add(toggle("Включить метки друзей", "Нажмите клавишу, глядя на игрока, чтобы пометить его.", () -> c.friendsEnabled, v -> c.friendsEnabled = v));
        l.add(key("Клавиша метки", "По умолчанию F. Если вы не смотрите на игрока, F работает как обычно (смена рук).", () -> c.friendKey, i -> c.friendKey = i, false));
        l.add(toggle("Рамка вокруг друга", "Зелёная рамка. Сквозь стены не видна.", () -> c.friendsBox, v -> c.friendsBox = v));
        l.add(toggle("Тег над головой", "Плашка «Друг» и имя цветом метки.", () -> c.friendsTag, v -> c.friendsTag = v));
        l.add(toggle("Сообщение при отметке", "Короткое сообщение над хотбаром.", () -> c.friendsMsg, v -> c.friendsMsg = v));
        l.add(toggle("Не бить друзей", "Отменять удар по другу.", () -> c.friendsNoHit, v -> c.friendsNoHit = v));
        l.add(color("Цвет метки", "По умолчанию зелёный.", () -> c.friendsColor, i -> c.friendsColor = i));
        l.add(header("Игроки: клик добавляет или убирает из друзей"));

        Map<String, String> names = new TreeMap<>();
        for (String f : c.friends) names.put(f, f);
        if (client != null && client.getNetworkHandler() != null) {
            for (PlayerListEntry e : client.getNetworkHandler().getPlayerList()) {
                String n = e.getProfile().getName();
                if (client.player != null && n.equalsIgnoreCase(client.player.getEntityName())) continue;
                names.put(n.toLowerCase(Locale.ROOT), n);
            }
        }
        if (names.isEmpty()) {
            l.add(info("Игроков рядом нет. Подойдите к игроку и нажмите клавишу метки либо откройте меню, когда на сервере есть люди."));
        }
        for (Map.Entry<String, String> en : names.entrySet()) {
            final String low = en.getKey();
            l.add(toggle(en.getValue(), "Друг ли этот игрок.", () -> Friends.isFriendName(low), v -> {
                if (v != Friends.isFriendName(low)) Friends.toggleName(low);
            }));
        }
        l.add(button("Удалить всех друзей из списка.", () -> "Очистить список друзей", () -> {
            c.friends.clear();
            VConfig.save();
            rebuild();
        }));
        return l;
    }

    private List<Setting> tabSounds() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Звуки меню"));
        l.add(toggle("Звуки интерфейса", "Клики, переключатели, открытие меню и метка друга.", () -> c.uiSounds, v -> c.uiSounds = v));
        l.add(choice("Звук", "Какой звук использовать для интерфейса.", Sfx.NAMES, () -> c.uiSoundType, i -> c.uiSoundType = i));
        l.add(slider("Громкость", "Громкость звуков интерфейса.", 0, 100, 1, "%", () -> c.uiVolume, v -> c.uiVolume = Math.round(v)));
        l.add(button("Проиграть выбранный звук.", () -> "Проверить звук", Sfx::preview));
        l.add(header("Звук удара"));
        l.add(toggle("Звук при ударе", "Дополнительный звук, когда вы бьёте существо.", () -> c.hitSound, v -> c.hitSound = v));
        l.add(choice("Звук удара", "Тип звука.", Sfx.NAMES, () -> c.hitSoundType, i -> c.hitSoundType = i));
        l.add(slider("Громкость удара", "Громкость звука удара.", 0, 100, 1, "%", () -> c.hitSoundVolume, v -> c.hitSoundVolume = Math.round(v)));
        return l;
    }

    private List<Setting> tabMenu() {
        final VConfig c = VConfig.get();
        List<Setting> l = new ArrayList<>();
        l.add(header("Управление"));
        l.add(key("Клавиша открытия меню", "Нажмите на кнопку и затем на любую клавишу, чтобы назначить её. Esc отменяет. По умолчанию правый Shift.", () -> c.menuKey, i -> c.menuKey = i, false));
        l.add(info("Подсказка: этой же клавишей меню закрывается. Если назначите клавишу, которая нужна в игре, она перестанет работать как обычно."));
        l.add(header("Оформление меню"));
        l.add(color("Цвет акцента", "Основной цвет меню.", () -> c.menuAccent, i -> c.menuAccent = i));
        l.add(toggle("Радужный акцент", "Цвет меню плавно переливается.", () -> c.menuRainbow, v -> c.menuRainbow = v));
        l.add(toggle("Описания при наведении", "Показывать всплывающие описания настроек.", () -> c.menuTooltips, v -> c.menuTooltips = v));
        l.add(toggle("Советы внизу", "Показывать ротацию подсказок внизу меню.", () -> c.menuTips, v -> c.menuTips = v));
        l.add(header("Конфиг"));
        l.add(button("Настройки хранятся в config/vizualer.json.", () -> "Сохранить настройки сейчас", VConfig::save));
        l.add(button("Вернуть все настройки по умолчанию (друзья сохранятся).",
                () -> confirmReset ? "Нажмите ещё раз для подтверждения!" : "Сбросить все настройки",
                () -> {
                    if (!confirmReset) {
                        confirmReset = true;
                    } else {
                        confirmReset = false;
                        VConfig.resetAll();
                        MediaTracker.setMode(VConfig.get().musicSource);
                        rebuild();
                    }
                }));
        return l;
    }
}
