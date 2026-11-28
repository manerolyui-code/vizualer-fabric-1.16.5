package dev.vizualer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.util.math.MatrixStack;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Динамический остров сверху: время, дата и музыка. */
public final class IslandHud {
    private static float curW = 90f;
    private static float curH = 20f;
    private static float pulse = 0f;
    private static long lastNs = System.nanoTime();
    private static String lastKey = "";
    private static long keyChangedMs = 0;
    private static long pausedSinceMs = 0;

    /** Нижняя граница острова (для подсказок под ним). */
    public static int bottom = 0;

    private static final DateTimeFormatter F24 = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter F24S = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter F12 = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter F12S = DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.ENGLISH);
    private static final DateTimeFormatter FD = DateTimeFormatter.ofPattern("dd.MM");

    private IslandHud() {
    }

    public static void render(MatrixStack m, float td) {
        VConfig c = VConfig.get();
        if (!c.islandEnabled) {
            bottom = 0;
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth();
        long nowNs = System.nanoTime();
        float dt = Math.min(0.1f, (nowNs - lastNs) / 1.0e9f);
        lastNs = nowNs;
        long nowMs = System.currentTimeMillis();
        float k = 1f - (float) Math.exp(-13f * dt);

        LocalDateTime ldt = LocalDateTime.now();
        String time = "";
        if (c.islandTime) {
            DateTimeFormatter f = c.island12h ? (c.islandSeconds ? F12S : F12) : (c.islandSeconds ? F24S : F24);
            time = ldt.format(f);
        }
        String date = c.islandDate ? ldt.format(FD) : "";

        boolean hasTrack = c.islandMusic && MediaTracker.hasTrack();
        boolean playing = MediaTracker.playing;
        if (hasTrack && !playing) {
            if (pausedSinceMs == 0) pausedSinceMs = nowMs;
        } else {
            pausedSinceMs = 0;
        }
        boolean collapsed = c.islandCollapsePaused && hasTrack && !playing && pausedSinceMs != 0 && nowMs - pausedSinceMs > 15000;
        boolean expanded = hasTrack && !collapsed;
        String title = expanded ? MediaTracker.title : "";
        String artist = expanded ? MediaTracker.artist : "";
        if (expanded) {
            String key = title + "\u0001" + artist;
            if (!key.equals(lastKey)) {
                lastKey = key;
                keyChangedMs = nowMs;
                pulse = 1f;
            }
        } else {
            lastKey = "";
        }
        pulse = Math.max(0f, pulse - dt * 2.2f);

        int timeW = tr.getWidth(time), dateW = tr.getWidth(date);
        int rightW = Math.max(timeW, dateW);
        boolean showProg = expanded && c.islandProgress && MediaTracker.duration > 0;
        final int pad = 10;
        float tw, th;
        int textW = 0;
        if (expanded) {
            int titleW = tr.getWidth(title), artistW = tr.getWidth(artist);
            textW = Math.min(Math.max(Math.max(titleW, artistW), 50), 112);
            tw = 7 + 22 + 8 + textW + (rightW > 0 ? 12 + rightW : 0) + pad;
            tw = Math.max(tw, 150f);
            th = showProg ? 38f : 32f;
        } else {
            int gap = (timeW == 0 || dateW == 0) ? 0 : 14;
            int content = timeW + dateW + gap;
            if (content == 0) content = tr.getWidth("Vizualer");
            tw = content + 24;
            th = 20f;
        }
        tw += pulse * 14f;
        curW += (tw - curW) * k;
        curH += (th - curH) * k;

        float sc = c.islandScale;
        float top = c.islandY;
        int accent = RenderUtil.accent(c.islandAccentMode == 1, c.islandColor, 0f);
        float op = c.islandOpacity / 100f;
        int radius = Math.min(c.islandRadius, (int) (curH / 2f));

        m.push();
        m.translate(sw / 2f, top, 0f);
        m.scale(sc, sc, 1f);
        float left = -curW / 2f;

        RenderUtil.roundRect(m, left - 2, -1, curW + 4, curH + 4, radius + 2, 0x16000000);
        RenderUtil.roundRect(m, left - 1, -1, curW + 2, curH + 2, radius + 1, RenderUtil.argb(accent, 0.38f * op));
        RenderUtil.roundRect(m, left, 0, curW, curH, radius, RenderUtil.argb(0x0A0A10, op));

        if (expanded) {
            float ix = left + 7, iy = 5;
            RenderUtil.roundRect(m, ix, iy, 22, 22, 6, RenderUtil.argb(accent, 0.22f));
            if (c.islandEqualizer) drawEq(m, ix + 2, iy + 2, 18, 18, accent, playing);
            else drawPlayIcon(m, ix + 6, iy + 5, 11, 12, accent, playing);

            float tx = left + 7 + 22 + 8;
            float region = curW - (7 + 22 + 8) - pad - (rightW > 0 ? 12 + rightW : 0);
            float titleY = 6, artistY = 17;
            marquee(m, tr, title, tx, titleY, region, 0xFFFFFFFF, sc, sw, top, nowMs - keyChangedMs);
            marquee(m, tr, artist, tx, artistY, region, 0xFFA6A6B4, sc, sw, top, nowMs - keyChangedMs);

            if (!time.isEmpty()) tr.drawWithShadow(m, time, left + curW - pad - timeW, titleY, 0xFFFFFFFF);
            if (!date.isEmpty()) tr.drawWithShadow(m, date, left + curW - pad - dateW, artistY, RenderUtil.argb(accent, 1f) | 0xFF000000);

            if (showProg) {
                float x0 = left + 10, w = curW - 20, y = curH - 8;
                float frac = (float) Math.max(0.0, Math.min(1.0, MediaTracker.currentPosition() / MediaTracker.duration));
                RenderUtil.roundRect(m, x0, y, w, 3, 1, 0x44FFFFFF);
                float fw = Math.max(2f, w * frac);
                RenderUtil.gradient(m, x0, y, x0 + fw, y + 3, RenderUtil.argb(accent, 1f), RenderUtil.argb(RenderUtil.lerp(accent, 0xFFFFFF, 0.5f), 1f), true);
                RenderUtil.roundRect(m, x0 + fw - 2, y - 1, 5, 5, 2, 0xFFFFFFFF);
            }
        } else {
            int gap = (timeW == 0 || dateW == 0) ? 0 : 14;
            int content = timeW + dateW + gap;
            float y = (curH - 8f) / 2f;
            if (content == 0) {
                RenderUtil.text(m, "Vizualer", -tr.getWidth("Vizualer") / 2f, y, RenderUtil.argb(accent, 1f) | 0xFF000000);
            } else {
                float x = left + (curW - content) / 2f;
                if (timeW > 0) {
                    tr.drawWithShadow(m, time, x, y, 0xFFFFFFFF);
                    x += timeW;
                }
                if (gap > 0) {
                    DrawableHelper.fill(m, Math.round(x + gap / 2f - 1), Math.round(curH / 2f - 1), Math.round(x + gap / 2f + 1), Math.round(curH / 2f + 1),
                            RenderUtil.argb(accent, 0.9f));
                    x += gap;
                }
                if (dateW > 0) {
                    tr.drawWithShadow(m, date, x, y, dateW > 0 && timeW > 0 ? RenderUtil.argb(accent, 1f) | 0xFF000000 : 0xFFFFFFFF);
                }
            }
        }
        m.pop();
        bottom = Math.round(top + curH * sc) + 5;
    }

    private static void marquee(MatrixStack m, TextRenderer tr, String s, float x, float y, float region, int color,
                                float sc, int sw, float top, long sinceMs) {
        int w = tr.getWidth(s);
        if (w <= region) {
            tr.drawWithShadow(m, s, x, y, color);
            return;
        }
        float cycle = w + 28f;
        float wait = Math.max(0f, sinceMs - 1500) / 1000f;
        float off = (wait * 24f) % cycle;
        float sx = sw / 2f + sc * x;
        float sy = top + sc * y - 1;
        RenderUtil.scissor(sx, sy, region * sc, 11 * sc);
        tr.drawWithShadow(m, s, x - off, y, color);
        tr.drawWithShadow(m, s, x - off + cycle, y, color);
        RenderUtil.endScissor();
    }

    private static void drawEq(MatrixStack m, float x, float y, float w, float h, int color, boolean playing) {
        double t = RenderUtil.time();
        int bars = 4, bw = 3, gap = 2;
        float total = bars * bw + (bars - 1) * gap;
        float sx = x + (w - total) / 2f;
        for (int i = 0; i < bars; i++) {
            float f = playing ? (float) (0.5 + 0.5 * Math.sin(t * (5.0 + i * 1.7) + i * 1.9)) : 0.12f;
            float bh = 3f + f * (h - 6f);
            RenderUtil.roundRect(m, sx + i * (bw + gap), y + h - 2 - bh, bw, bh, 1, RenderUtil.argb(color, 1f));
        }
    }

    private static void drawPlayIcon(MatrixStack m, float x, float y, float w, float h, int color, boolean playing) {
        int col = RenderUtil.argb(color, 1f);
        if (playing) { // иконка паузы
            DrawableHelper.fill(m, Math.round(x), Math.round(y), Math.round(x + 3), Math.round(y + h), col);
            DrawableHelper.fill(m, Math.round(x + 7), Math.round(y), Math.round(x + 10), Math.round(y + h), col);
        } else { // треугольник "играть"
            int hh = Math.round(h);
            for (int i = 0; i < hh; i++) {
                float f = 1f - Math.abs(i - hh / 2f + 0.5f) / (hh / 2f);
                int len = Math.max(1, Math.round(w * f));
                DrawableHelper.fill(m, Math.round(x), Math.round(y) + i, Math.round(x) + len, Math.round(y) + i + 1, col);
            }
        }
    }
}
