package dev.vizualer;

import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Определяет, какая музыка играет на ПК.
 * Windows: фоновый PowerShell читает системные медиа-сессии (SMTC) - Spotify, Яндекс Музыка, браузеры.
 * Linux: playerctl. macOS: Spotify через osascript.
 */
public final class MediaTracker {
    public static volatile String title = "";
    public static volatile String artist = "";
    public static volatile String app = "";
    public static volatile boolean playing = false;
    public static volatile boolean present = false;
    public static volatile double duration = 0;

    private static volatile double position = 0;
    private static volatile long positionAt = 0;
    private static volatile int mode = 0; // 0 авто, 1 spotify, 2 yandex, 3 любой
    private static volatile boolean running = false;
    private static volatile int generation = 0;
    private static volatile Process process;
    private static String lastKey = "";
    private static double lastRawPos = -1;

    private static final class Session {
        String app = "";
        int status;
        String title = "";
        String artist = "";
        double pos;
        double dur;
        long lastUpdatedMs;
    }

    private MediaTracker() {
    }

    public static void setMode(int m) {
        mode = m;
    }

    public static boolean hasTrack() {
        return present && title != null && !title.isEmpty();
    }

    public static double currentPosition() {
        if (duration <= 0) return 0;
        double p = position;
        if (playing) p += Math.max(0, (System.currentTimeMillis() - positionAt) / 1000.0);
        return Math.min(p, duration);
    }

    public static synchronized void start() {
        if (running) return;
        running = true;
        final int myGen = ++generation;
        Thread t = new Thread(() -> loop(myGen), "Vizualer-Media");
        t.setDaemon(true);
        t.start();
    }

    public static synchronized void stop() {
        running = false;
        generation++;
        Process p = process;
        if (p != null) {
            try {
                p.destroyForcibly();
            } catch (Throwable ignored) {
            }
        }
        present = false;
        playing = false;
    }

    private static boolean alive(int myGen) {
        return running && generation == myGen;
    }

    private static void loop(int myGen) {
        while (alive(myGen)) {
            try {
                String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
                if (os.contains("win")) runWindows(myGen);
                else runPolling(os.contains("mac"), myGen);
            } catch (Throwable ignored) {
            }
            if (!alive(myGen)) break;
            try {
                Thread.sleep(4000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    // ------------------------------------------------------------ Windows
    private static Path extractScript() throws Exception {
        Path dir = FabricLoader.getInstance().getConfigDir();
        Files.createDirectories(dir);
        Path p = dir.resolve("vizualer-media.ps1");
        try (InputStream in = MediaTracker.class.getResourceAsStream("/assets/vizualer/media.ps1")) {
            if (in == null) throw new IllegalStateException("media.ps1 not found");
            Files.copy(in, p, StandardCopyOption.REPLACE_EXISTING);
        }
        return p;
    }

    private static void runWindows(int myGen) throws Exception {
        Path script = extractScript();
        ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive",
                "-WindowStyle", "Hidden", "-ExecutionPolicy", "Bypass", "-File", script.toAbsolutePath().toString());
        pb.redirectErrorStream(true);
        Process p = pb.start();
        process = p;
        try {
            p.getOutputStream().close();
        } catch (Throwable ignored) {
        }
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            List<Session> batch = new ArrayList<>();
            String line;
            while (alive(myGen) && (line = r.readLine()) != null) {
                if (line.startsWith("S|")) {
                    Session s = parseWindowsLine(line);
                    if (s != null) batch.add(s);
                } else if (line.trim().equals("E")) {
                    publish(batch);
                    batch = new ArrayList<>();
                }
            }
        } finally {
            try {
                p.destroyForcibly();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String b64(String s) {
        try {
            return new String(Base64.getDecoder().decode(s.trim()), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return "";
        }
    }

    private static Session parseWindowsLine(String line) {
        try {
            String[] p = line.split("\\|", -1);
            if (p.length < 8) return null;
            Session s = new Session();
            s.app = p[1];
            s.status = Integer.parseInt(p[2].trim());
            s.title = b64(p[3]);
            s.artist = b64(p[4]);
            s.pos = Double.parseDouble(p[5].trim());
            s.dur = Double.parseDouble(p[6].trim());
            s.lastUpdatedMs = Long.parseLong(p[7].trim());
            return s;
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------ Linux / macOS
    private static void runPolling(boolean mac, int myGen) throws Exception {
        while (alive(myGen)) {
            List<Session> batch = new ArrayList<>();
            try {
                ProcessBuilder pb;
                if (mac) {
                    String script = "if application \"Spotify\" is running then tell application \"Spotify\" to return "
                            + "(player state as string) & \"<|>\" & (name of current track) & \"<|>\" & (artist of current track) & \"<|>\" & "
                            + "(player position as integer) & \"<|>\" & ((duration of current track) as integer)";
                    pb = new ProcessBuilder("osascript", "-e", script);
                } else {
                    pb = new ProcessBuilder("playerctl", "-a", "metadata", "--format",
                            "{{playerName}}<|>{{status}}<|>{{title}}<|>{{artist}}<|>{{position}}<|>{{mpris:length}}");
                }
                pb.redirectErrorStream(true);
                Process p = pb.start();
                process = p;
                List<String> lines = new ArrayList<>();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String l;
                    while ((l = r.readLine()) != null) lines.add(l);
                }
                p.waitFor(3, TimeUnit.SECONDS);
                for (String l : lines) {
                    String[] a = l.split("<\\|>", -1);
                    Session s = new Session();
                    if (mac && a.length >= 5) {
                        s.app = "spotify";
                        s.status = a[0].toLowerCase(Locale.ROOT).contains("play") ? 4 : 5;
                        s.title = a[1];
                        s.artist = a[2];
                        s.pos = Double.parseDouble(a[3].trim());
                        s.dur = Double.parseDouble(a[4].trim()) / 1000.0;
                    } else if (!mac && a.length >= 6) {
                        s.app = a[0];
                        s.status = a[1].toLowerCase(Locale.ROOT).contains("play") ? 4 : 5;
                        s.title = a[2];
                        s.artist = a[3];
                        s.pos = parseOrZero(a[4]) / 1.0e6;
                        s.dur = parseOrZero(a[5]) / 1.0e6;
                    } else {
                        continue;
                    }
                    batch.add(s);
                }
            } catch (java.io.IOException e) {
                // команда не найдена (playerctl не установлен) - подождём подольше
                Thread.sleep(8000);
            } catch (NumberFormatException ignored) {
            }
            publish(batch);
            Thread.sleep(1500);
        }
    }

    private static double parseOrZero(String s) {
        try {
            return Double.parseDouble(s.trim());
        } catch (Throwable t) {
            return 0;
        }
    }

    // ------------------------------------------------------------ выбор сессии
    private static void publish(List<Session> list) {
        Session best = null;
        int bestScore = -1;
        int m = mode;
        for (Session s : list) {
            if (s.title == null || s.title.isEmpty()) continue;
            String id = s.app.toLowerCase(Locale.ROOT);
            boolean spot = id.contains("spotify");
            boolean yan = id.contains("yandex") || id.contains("\u044f\u043d\u0434\u0435\u043a\u0441");
            boolean music = id.contains("music") || id.contains("zvuk");
            if (m == 1 && !spot) continue;
            if (m == 2 && !yan) continue;
            if (m == 0 && !(spot || yan || music)) continue;
            int score = s.status == 4 ? 100 : (s.status == 5 ? 40 : 5);
            if (spot || yan) score += 10;
            if (score > bestScore) {
                bestScore = score;
                best = s;
            }
        }
        if (best == null) {
            present = false;
            playing = false;
            return;
        }
        long now = System.currentTimeMillis();
        String key = best.app + "|" + best.title + "|" + best.artist;
        boolean sameTrack = key.equals(lastKey);
        boolean luValid = best.lastUpdatedMs > 1000000000000L && Math.abs(now - best.lastUpdatedMs) < 6L * 3600_000L;
        double base;
        if (luValid) {
            base = best.pos + (best.status == 4 ? Math.max(0, (now - best.lastUpdatedMs) / 1000.0) : 0);
        } else if (sameTrack && Math.abs(best.pos - lastRawPos) < 0.5) {
            base = currentPosition();
        } else {
            base = best.pos;
        }
        lastRawPos = best.pos;
        lastKey = key;
        title = best.title;
        artist = best.artist;
        app = best.app;
        duration = best.dur;
        position = base;
        positionAt = now;
        playing = best.status == 4;
        present = true;
    }
}
