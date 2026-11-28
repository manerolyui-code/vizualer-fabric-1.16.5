package dev.vizualer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Все настройки мода. Хранятся в config/vizualer.json */
public class VConfig {
    private static VConfig instance = new VConfig();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static VConfig get() {
        return instance;
    }

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("vizualer.json");
    }

    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                    VConfig c = GSON.fromJson(r, VConfig.class);
                    if (c != null) instance = c;
                }
            }
        } catch (Throwable t) {
            System.err.println("[Vizualer] config load failed: " + t);
        }
        if (instance.friends == null) instance.friends = new ArrayList<>();
        save();
    }

    public static void save() {
        try {
            Path p = path();
            Files.createDirectories(p.getParent());
            try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) {
                GSON.toJson(instance, w);
            }
        } catch (Throwable t) {
            System.err.println("[Vizualer] config save failed: " + t);
        }
    }

    public static void resetAll() {
        List<String> keep = instance.friends;
        instance = new VConfig();
        instance.friends = keep;
        save();
    }

    // ---------------- клавиши (GLFW key codes) ----------------
    public int menuKey = 344;      // Right Shift
    public int friendKey = 70;     // F
    public int freeLookKey = 342;  // Left Alt
    public int spinKey = -1;       // не назначено

    // ---------------- меню ----------------
    public int menuAccent = 0x8B5CF6;
    public boolean menuRainbow = false;
    public boolean menuTooltips = true;
    public boolean menuTips = true;

    // ---------------- остров ----------------
    public boolean islandEnabled = true;
    public boolean islandTime = true;
    public boolean islandSeconds = false;
    public boolean island12h = false;
    public boolean islandDate = true;
    public boolean islandMusic = true;
    public int musicSource = 0; // 0 авто, 1 spotify, 2 yandex, 3 любой
    public boolean islandProgress = true;
    public boolean islandEqualizer = true;
    public boolean islandCollapsePaused = true;
    public int islandY = 6;
    public float islandScale = 1.0f;
    public int islandOpacity = 88;
    public int islandRadius = 9;
    public int islandAccentMode = 0; // 0 свой цвет, 1 радуга
    public int islandColor = 0x8B5CF6;

    // ---------------- обводка блока ----------------
    public boolean outlineEnabled = true;
    public int outlineMode = 1; // 0 один цвет, 1 радуга, 2 пульсация, 3 градиент
    public int outlineColor = 0x8B5CF6;
    public int outlineColor2 = 0x22D3EE;
    public float outlineSpeed = 1.0f;
    public float outlineWidth = 2.5f;
    public int outlineFill = 14;
    public int outlineAlpha = 100;
    public boolean outlineGlow = true;
    public int outlineAnim = 0; // 0 точная форма, 1 скользящая рамка
    public boolean outlineCrops = true;

    // ---------------- партиклы ----------------
    public int particleColor = 0x8B5CF6;
    public boolean auraEnabled = true;
    public int auraMode = 0;
    public int auraType = 0;
    public int auraAmount = 2;
    public float auraRadius = 0.9f;
    public boolean auraHideFirst = true;
    public boolean trailEnabled = false;
    public int trailType = 1;
    public int trailAmount = 2;
    public boolean hitEnabled = true;
    public int hitType = 6;
    public int hitAmount = 18;
    public boolean jumpPartEnabled = true;
    public int jumpPartType = 0;

    // ---------------- эффекты ----------------
    public boolean hatEnabled = true;
    public boolean hatSelf = true;
    public boolean hatOthers = true;
    public float hatScale = 1.0f;
    public int hatColorMode = 0; // 0 натуральный, 1 свой, 2 радуга
    public int hatColor = 0xD9B364;

    public boolean jumpCircle = true;
    public boolean jumpCircleLanding = true;
    public int jumpCircleMode = 1; // 0 свой цвет, 1 радуга
    public int jumpCircleColor = 0x8B5CF6;
    public float jumpCircleSize = 2.6f;
    public float jumpCircleTime = 1.0f;
    public float jumpCircleThick = 0.5f;

    // ---------------- HUD ----------------
    public boolean hpEnabled = true;
    public boolean hpPlayers = true;
    public boolean hpAnimals = true;
    public boolean hpMonsters = true;
    public boolean hpTargetOnly = false;
    public boolean hpHideFull = false;
    public float hpRange = 24f;
    public float hpScale = 1.0f;
    public boolean hpNumbers = true;

    public boolean armorEnabled = true;
    public int armorPos = 0; // 0 слева, 1 справа
    public boolean armorPercent = true;
    public boolean armorHeld = true;
    public boolean armorWarn = true;

    public boolean cropEnabled = true;
    public boolean cropPercent = true;

    public boolean hintsEnabled = true;
    public boolean hintsVitals = true;
    public boolean hintsDurability = true;
    public boolean hintsNight = true;
    public boolean hintsWeather = true;

    // ---------------- камера ----------------
    public boolean camFreeLook = true;
    public boolean camAutoThird = true;
    public boolean camSpin = false;
    public float camSpinSpeed = 1.2f;
    public boolean camCustomDistance = false;
    public float camDistance = 4.0f;

    // ---------------- друзья ----------------
    public boolean friendsEnabled = true;
    public boolean friendsBox = true;
    public boolean friendsTag = true;
    public boolean friendsNoHit = false;
    public boolean friendsMsg = true;
    public int friendsColor = 0x22C55E;
    public List<String> friends = new ArrayList<>();

    // ---------------- звуки ----------------
    public boolean uiSounds = true;
    public int uiVolume = 60;
    public int uiSoundType = 0;
    public boolean hitSound = false;
    public int hitSoundType = 1;
    public int hitSoundVolume = 50;
}
