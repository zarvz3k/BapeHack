package com.bapehack;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * ClickGUI w stylu CatLean.
 *
 * Caly interfejs jest rysowany w prawdziwych pikselach framebuffera (macierz skalowana o 1/guiScale),
 * dzieki czemu zaokraglenia, obwodki i cienie sa antyaliasowane niezaleznie od GUI Scale.
 * Logika (klikniecia, bindy, edycja, picker) jest taka sama jak w poprzedniej wersji.
 */
public class BapeHackScreen extends Screen {

    private static final String[] CAT = {"PvP", "Visual", "Utility"};
    private static final int[][] CATMODS = {{3, 4, 5}, {0, 6, 8}, {2, 7, 1, 9}};
    private static final int N = 10; // liczba modulow (BapeHackClient.MODULE_NAMES.length)

    // wymiary w "jednostkach layoutu" (1 jednostka = 1 piksel GUI przy fit = 1)
    private static final float CW = 150f, GAP = 10f, HEAD = 30f, CARD_H = 22f, STEP = 26f;
    private static final float PICK_H = 72f;
    private static final float TOTAL_W = 3 * CW + 2 * GAP;

    private static final int TEXT = 0xE9ECF1, TEXT_DIM = 0x8C93A0;
    private static final int PANEL_BG = 0xB80B0E13;

    private static final Identifier FONT_ID = Identifier.of("bapehack", "ui");
    private static Boolean customFont = null;

    // ===================== ustawienia =====================
    private static final class Setting {
        int type; // 0 check, 1 slider, 2 color, 3 text
        String label;
        BooleanSupplier gb; Consumer<Boolean> sb;
        Supplier<Float> gf; Consumer<Float> sf; float min, max, step;
        IntSupplier gc; IntConsumer sc; boolean alpha;
        Supplier<String> gs; Consumer<String> ss; int maxLen;
        float anim, hov; // animacje przelacznika / hovera
        float pos; // pozycja podswietlenia w wyborze (0 = lewa, 1 = prawa)
        int dec = 1; String suf = ""; // format wartosci suwaka
        String[] opts; IntSupplier gi; IntConsumer si; boolean open; float expand; // wybor (type 4)

        static Setting check(String l, BooleanSupplier g, Consumer<Boolean> s) {
            Setting x = new Setting(); x.type = 0; x.label = l; x.gb = g; x.sb = s; x.anim = g.getAsBoolean() ? 1f : 0f; return x;
        }
        static Setting slider(String l, float min, float max, float step, Supplier<Float> g, Consumer<Float> s) {
            Setting x = new Setting(); x.type = 1; x.label = l; x.min = min; x.max = max; x.step = step; x.gf = g; x.sf = s; return x;
        }
        static Setting color(String l, boolean alpha, IntSupplier g, IntConsumer s) {
            Setting x = new Setting(); x.type = 2; x.label = l; x.alpha = alpha; x.gc = g; x.sc = s; return x;
        }
        static Setting percent(String l, float min, float max, Supplier<Float> g, Consumer<Float> s) {
            Setting x = slider(l, min, max, 1f, g, s); x.dec = 0; x.suf = "%"; return x;
        }
        static Setting choice(String l, String[] opts, IntSupplier g, IntConsumer s) {
            Setting x = new Setting(); x.type = 4; x.label = l; x.opts = opts; x.gi = g; x.si = s; x.pos = g.getAsInt(); return x;
        }
        static Setting text(String l, int maxLen, Supplier<String> g, Consumer<String> s) {
            Setting x = new Setting(); x.type = 3; x.label = l; x.maxLen = maxLen; x.gs = g; x.ss = s; return x;
        }
    }

    private static final class Hit {
        final float x, y, w, h;
        final int kind, a, b;
        Hit(float x, float y, float w, float h, int kind, int a, int b) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.kind = kind; this.a = a; this.b = b;
        }
    }

    private final List<List<Setting>> settings = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();

    // ===================== stan =====================
    private float ga = 0f;
    private boolean closing = false;
    private long animStart = Util.getMeasuringTimeMs();
    private long lastFrame = animStart;
    private long nowMs = animStart;
    private float dtCur = 0f;

    // skala renderowania
    private double gs = 2.0;   // GUI scale (piksele framebuffera na piksel GUI)
    private float fit = 1f;    // dopasowanie do malego okna
    private float S = 2f;      // piksele framebuffera na jednostke layoutu

    private int openMod = -1;
    private boolean wantOpen = false;
    private float openAnim = 0f;
    private int openColor = -1;
    private float colorAnim = 0f;

    private int bindingId = -1;
    private int flashId = -1;
    private long flashUntil = 0;
    private final float[] slide = new float[N];
    private final float[] hov = new float[N];
    private final float[] onA = new float[N];
    private final long[] shake = new long[N];

    // edycja tekstu / liczb
    private Setting editS = null;
    private int editKind = 0; // 1 wartosc suwaka, 2 tekst, 3 kanal koloru
    private int editCh = 0;
    private final StringBuilder buf = new StringBuilder();

    // picker
    private Setting pickSet = null;
    private float pickH, pickS, pickV;
    private int pickA = 255;

    // przeciaganie
    private int dragKind = 0;
    private Hit dragHit = null;
    private Setting dragSet = null;

    public BapeHackScreen() {
        super(Text.literal("BapeHack"));
        for (int i = 0; i < N; i++) {
            settings.add(new ArrayList<>());
            onA[i] = (i == 8 || BapeHackClient.isEnabled(i)) ? 1f : 0f;
        }

        List<Setting> he = settings.get(0);
        he.add(Setting.check("Ukryj Wagony", () -> BapeHackClient.hideMinecarts, v -> BapeHackClient.hideMinecarts = v));
        he.add(Setting.check("Bez kolizji wagonów", () -> BapeHackClient.noMinecartHit, v -> BapeHackClient.noMinecartHit = v));
        he.add(Setting.check("Ukryj Banery", () -> BapeHackClient.hideBanners, v -> BapeHackClient.hideBanners = v));
        he.add(Setting.check("Ukryj Obrazy", () -> BapeHackClient.hidePaintings, v -> BapeHackClient.hidePaintings = v));

        List<Setting> np = settings.get(2);
        np.add(Setting.text("Ukryj nick", 32, () -> BapeHackClient.nameHide, v -> BapeHackClient.nameHide = v));
        np.add(Setting.text("Zamień nick", 48, () -> BapeHackClient.nameReplace, v -> BapeHackClient.nameReplace = v));

        settings.get(4).add(Setting.slider("Opóźnienie", 1, 20, 1,
                () -> (float) BapeHackClient.getDripDelay(), v -> BapeHackClient.setDripDelay(Math.round(v))));

        List<Setting> pt = settings.get(6);
        pt.add(Setting.slider("Grubość", 1, 9, 0.1f, () -> BapeHackClient.pearlThickness, v -> BapeHackClient.pearlThickness = v));
        pt.add(Setting.slider("Czas", 1, 120, 1, () -> BapeHackClient.pearlDuration, v -> BapeHackClient.pearlDuration = v));
        pt.add(Setting.color("Kolor", true, () -> BapeHackClient.pearlColor, v -> BapeHackClient.pearlColor = v));

        settings.get(8).add(Setting.color("Kolor", false, () -> BapeHackClient.guiColor, v -> BapeHackClient.guiColor = v));

        List<Setting> az = settings.get(9);
        az.add(Setting.choice("Sprawdź:", new String[]{"Opis", "Chat"},
                () -> BapeHackClient.zmiankaMode, v -> BapeHackClient.zmiankaMode = v));
        az.add(Setting.percent("Wymagany bonus", 0, 60,
                () -> (float) BapeHackClient.zmiankaPercent,
                v -> BapeHackClient.zmiankaPercent = Math.max(0, Math.min(60, Math.round(v)))));
        Setting rate = Setting.slider("Zużycie/s", 1, 20, 1,
                () -> (float) BapeHackClient.zmiankaRate,
                v -> BapeHackClient.zmiankaRate = Math.max(1, Math.min(20, Math.round(v))));
        rate.dec = 0;
        az.add(rate);
    }

    // =====================================================================
    //  WARSTWA ZALEZNA OD WERSJI MINECRAFTA
    //  1.21.2 - 1.21.5: MatrixStack (ponizej).
    //  1.21.6 - 1.21.8: zamien na Matrix3x2fStack:
    //     push -> c.getMatrices().pushMatrix();   pop -> c.getMatrices().popMatrix();
    //     translate -> c.getMatrices().translate(x, y);   scale -> c.getMatrices().scale(s, s);
    // =====================================================================
    private static void mPush(DrawContext c) { c.getMatrices().push(); }
    private static void mPop(DrawContext c) { c.getMatrices().pop(); }
    private static void mTranslate(DrawContext c, float x, float y) { c.getMatrices().translate(x, y, 0f); }
    private static void mScale(DrawContext c, float s) { c.getMatrices().scale(s, s, 1f); }

    // ===================== pomocnicze =====================
    private int acc() { return BapeHackClient.guiColor & 0xFFFFFF; }
    private static float sm(float t) { t = Math.max(0f, Math.min(1f, t)); return t * t * (3 - 2 * t); }
    private static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }
    private static boolean in(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private static double clamp01(double v) { return Math.max(0.0, Math.min(1.0, v)); }

    private int col(int argb, float f) {
        int a = (int) (((argb >>> 24) & 255) * f * ga);
        a = Math.max(0, Math.min(255, a));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ra = (int) (((a >>> 24) & 255) + ((((b >>> 24) & 255) - ((a >>> 24) & 255)) * t));
        int rr = (int) (((a >> 16) & 255) + ((((b >> 16) & 255) - ((a >> 16) & 255)) * t));
        int rg = (int) (((a >> 8) & 255) + ((((b >> 8) & 255) - ((a >> 8) & 255)) * t));
        int rb = (int) ((a & 255) + (((b & 255) - (a & 255)) * t));
        return (ra << 24) | (rr << 16) | (rg << 8) | rb;
    }

    private static float[] toHsv(int rgb) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        int mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b));
        float v = mx / 255f, s = mx == 0 ? 0 : (mx - mn) / (float) mx, h = 0;
        if (mx != mn) {
            float d = mx - mn;
            if (mx == r) h = ((g - b) / d) % 6f;
            else if (mx == g) h = (b - r) / d + 2;
            else h = (r - g) / d + 4;
            h /= 6f;
            if (h < 0) h += 1f;
        }
        return new float[]{h, s, v};
    }

    private static String shortKey(int code) {
        return switch (code) {
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
            case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            default -> BapeHackClient.keyName(code).toUpperCase();
        };
    }

    private static int rowH(int type) {
        return switch (type) { case 0 -> 20; case 1 -> 32; case 2 -> 20; case 4 -> 20; default -> 34; };
    }

    private float settingsHeight(int mod) {
        List<Setting> l = settings.get(mod);
        float sh = 0;
        for (int i = 0; i < l.size(); i++) {
            sh += rowH(l.get(i).type);
            if (l.get(i).type == 4) sh += 22 * sm(l.get(i).expand);
            if (i == openColor) sh += (PICK_H + 4) * sm(colorAnim);
        }
        return sh;
    }

    private boolean hasSettings(int id) { return !settings.get(id).isEmpty(); }
    private static boolean contains(int[] a, int v) { for (int x : a) if (x == v) return true; return false; }

    // =====================================================================
    //  PRYMITYWY RENDERUJACE (piksele framebuffera, antyaliasing)
    // =====================================================================

    // cache: dla kazdej pary (promien, grubosc obwodki) lista "runow" pikseli rogu
    private static final Map<Integer, int[][]> CORNERS = new HashMap<>();

    private static int cornerAlpha(int px, int py, int r, int t) {
        double qx = r - (px + 0.5), qy = r - (py + 0.5);
        double len = Math.sqrt(qx * qx + qy * qy);
        double covOut = Math.max(0.0, Math.min(1.0, 0.5 - (len - r)));
        double covIn = 0.0;
        if (t > 0) {
            double rin = r - t;
            double sd = rin > 0.01 ? len - rin : Math.max(qx, qy) - rin;
            covIn = Math.max(0.0, Math.min(1.0, 0.5 - sd));
        }
        int a = (int) Math.round(Math.max(0.0, covOut - covIn) * 255.0);
        if (a >= 252) a = 255;
        if (a <= 3) a = 0;
        return a;
    }

    private static int[][] corner(int r, int t) {
        int key = r * 1000 + t;
        int[][] rows = CORNERS.get(key);
        if (rows != null) return rows;

        rows = new int[r][];
        int[] tmp = new int[r * 3 + 6];

        for (int py = 0; py < r; py++) {
            int n = 0, curA = 0, curS = 0;

            for (int px = 0; px <= r; px++) {
                int a = px == r ? -1 : cornerAlpha(px, py, r, t);

                if (a != curA) {
                    if (curA > 0) {
                        tmp[n++] = curS;
                        tmp[n++] = px;
                        tmp[n++] = curA;
                    }
                    curA = a;
                    curS = px;
                }
            }

            rows[py] = Arrays.copyOf(tmp, n);
        }

        CORNERS.put(key, rows);
        return rows;
    }

    private static int withA(int argb, int a255) {
        int ca = ((argb >>> 24) * a255 + 127) / 255;
        return (ca << 24) | (argb & 0xFFFFFF);
    }

    /** Wypelniony (t = 0) lub obwodka (t > 0) zaokraglony prostokat, w pikselach framebuffera. */
    private static void shape(DrawContext c, int x, int y, int w, int h, int r, int t, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;

        r = Math.min(r, Math.min(w, h) / 2);

        if (r <= 0) {
            if (t <= 0) {
                c.fill(x, y, x + w, y + h, argb);
            } else {
                t = Math.min(t, Math.min(w, h) / 2);
                if (t <= 0) t = 1;
                c.fill(x, y, x + w, y + t, argb);
                c.fill(x, y + h - t, x + w, y + h, argb);
                if (h - 2 * t > 0) {
                    c.fill(x, y + t, x + t, y + h - t, argb);
                    c.fill(x + w - t, y + t, x + w, y + h - t, argb);
                }
            }
            return;
        }

        if (t > r) t = r;

        if (h - 2 * r > 0) {
            if (t <= 0) {
                c.fill(x, y + r, x + w, y + h - r, argb);
            } else {
                c.fill(x, y + r, x + t, y + h - r, argb);
                c.fill(x + w - t, y + r, x + w, y + h - r, argb);
            }
        }

        int[][] rows = corner(r, t);

        for (int py = 0; py < r; py++) {
            int[] runs = rows[py];
            int ty = y + py, by = y + h - 1 - py;

            for (int k = 0; k < runs.length; k += 3) {
                int x0 = runs[k], x1 = runs[k + 1], a = runs[k + 2];
                int cc = withA(argb, a);

                if ((cc >>> 24) == 0) continue;

                if (x1 == r && a == 255) {
                    c.fill(x + x0, ty, x + w - x0, ty + 1, cc);
                    c.fill(x + x0, by, x + w - x0, by + 1, cc);
                } else {
                    c.fill(x + x0, ty, x + x1, ty + 1, cc);
                    c.fill(x + w - x1, ty, x + w - x0, ty + 1, cc);
                    c.fill(x + x0, by, x + x1, by + 1, cc);
                    c.fill(x + w - x1, by, x + w - x0, by + 1, cc);
                }
            }
        }
    }

    private int R(float u) { return Math.round(u * S); }
    private int thick() { return Math.max(1, Math.round(S * 0.55f)); }

    private void box(DrawContext c, float x, float y, float w, float h, float r, int argb, float f) {
        int cc = col(argb, f);
        if ((cc >>> 24) == 0) return;
        int x0 = R(x), y0 = R(y), x1 = R(x + w), y1 = R(y + h);
        shape(c, x0, y0, x1 - x0, y1 - y0, R(r), 0, cc);
    }

    private void outline(DrawContext c, float x, float y, float w, float h, float r, int argb, float f) {
        int cc = col(argb, f);
        if ((cc >>> 24) == 0) return;
        int x0 = R(x), y0 = R(y), x1 = R(x + w), y1 = R(y + h);
        shape(c, x0, y0, x1 - x0, y1 - y0, R(r), thick(), cc);
    }

    private void line(DrawContext c, float x, float y, float w, int argb, float f) {
        int cc = col(argb, f);
        if ((cc >>> 24) == 0) return;
        int py = R(y);
        c.fill(R(x), py, R(x + w), py + thick(), cc);
    }

    private void vline(DrawContext c, float x, float y, float h, int argb, float f) {
        int cc = col(argb, f);
        if ((cc >>> 24) == 0) return;
        int px = R(x);
        c.fill(px, R(y), px + thick(), R(y + h), cc);
    }

    private void shadow(DrawContext c, float x, float y, float w, float h, float r, float f) {
        for (int i = 4; i >= 1; i--) {
            box(c, x - i * 2f, y - i * 2f + 3f, w + i * 4f, h + i * 4f, r + i * 2f, 0x0C000000, f);
        }
    }

    // ----- tekst -----
    private final Map<String, Text> textCache = new HashMap<>();

    private boolean useFont() {
        if (customFont == null) {
            customFont = this.client.getResourceManager()
                    .getResource(Identifier.of("bapehack", "font/ui.json")).isPresent();
        }
        return customFont;
    }

    private Text mk(String s) {
        Text t = textCache.get(s);

        if (t == null) {
            if (textCache.size() > 600) textCache.clear();
            t = useFont()
                    ? Text.literal(s).setStyle(Style.EMPTY.withFont(FONT_ID))
                    : Text.literal(s);
            textCache.put(s, t);
        }

        return t;
    }

    private float tw(String s) { return this.textRenderer.getWidth(mk(s)); }

    private void txt(DrawContext c, String s, float x, float y, int rgb, float f, float sc) {
        int a = (int) (255 * f * ga);
        if (a < 8 || s.isEmpty()) return;

        mPush(c);
        mTranslate(c, R(x), R(y));
        mScale(c, S * sc);
        c.drawText(this.textRenderer, mk(s), 0, 0, (Math.min(a, 255) << 24) | (rgb & 0xFFFFFF), false);
        mPop(c);
    }

    private void txt(DrawContext c, String s, float x, float y, int rgb, float f) {
        txt(c, s, x, y, rgb, f, 1f);
    }

    // ===================== animacje =====================
    private void updateAnims(float dt, long now) {
        if (!closing) {
            ga = sm((now - animStart) / 250f);
        } else {
            ga = 1f - sm((now - animStart) / 150f);
        }

        openAnim = approach(openAnim, wantOpen ? 1f : 0f, dt * 6f);

        if (!wantOpen && openAnim <= 0f) {
            openMod = -1;
            openColor = -1;
        }

        colorAnim = approach(colorAnim, openColor >= 0 ? 1f : 0f, dt * 7f);

        for (List<Setting> l : settings) {
            for (Setting st : l) {
                if (st.type == 4) st.expand = approach(st.expand, st.open ? 1f : 0f, dt * 7f);
            }
        }

        boolean alt = InputUtil.isKeyPressed(this.client.getWindow().getHandle(), GLFW.GLFW_KEY_LEFT_ALT);

        for (int i = 0; i < N; i++) {
            boolean t = bindingId == i
                    || (flashId == i && now < flashUntil)
                    || (alt && BapeHackClient.binds[i] >= 0);
            slide[i] = approach(slide[i], t ? 1f : 0f, dt * 7f);
        }
    }

    // ===================== render =====================
    @Override
    public void render(DrawContext c, int mxI, int myI, float delta) {
        long now = Util.getMeasuringTimeMs();
        nowMs = now;
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        dtCur = dt;
        updateAnims(dt, now);

        super.render(c, mxI, myI, delta);
        hits.clear();

        if (closing && ga <= 0f) {
            super.close();
            return;
        }

        MinecraftClient mc = this.client;
        gs = mc.getWindow().getScaleFactor();

        float needW = TOTAL_W + 16f, needH = 260f;
        fit = Math.min(1f, Math.min(this.width / needW, this.height / needH));
        S = (float) (gs * fit);

        float uw = this.width / fit, uh = this.height / fit;

        // dokladna pozycja myszy w jednostkach layoutu
        float mx = (float) (mc.mouse.getX() * this.width / mc.getWindow().getWidth() / fit);
        float my = (float) (mc.mouse.getY() * this.height / mc.getWindow().getHeight() / fit);

        float x0 = (uw - TOTAL_W) / 2f;
        float y0 = Math.max(10f, uh / 2f - 100f) + (1f - ga) * 10f;

        mPush(c);
        mScale(c, (float) (1.0 / gs));

        for (int ci = 0; ci < 3; ci++) {
            float colX = x0 + ci * (CW + GAP);
            int[] mods = CATMODS[ci];
            boolean hasOpen = openMod >= 0 && contains(mods, openMod);
            float a = hasOpen ? sm(openAnim) : 0f;

            float baseH = HEAD + mods.length * STEP + 4;
            float h = baseH;

            if (hasOpen) {
                float openH = HEAD + STEP + 2 + settingsHeight(openMod) + 6;
                h = baseH + (openH - baseH) * a;
            }

            panel(c, colX, y0, h, CAT[ci]);

            for (int k = 0; k < mods.length; k++) {
                int id = mods[k];
                boolean sel = hasOpen && id == openMod;
                float f = hasOpen ? (sel ? 1f : 1f - a) : 1f;
                float cy = y0 + HEAD + k * STEP;

                if (sel) cy = cy + ((y0 + HEAD) - cy) * a;
                if (f > 0.02f) card(c, colX + 6, cy, CW - 12, id, f, mx, my);
            }

            if (hasOpen && a > 0.02f) {
                drawSettings(c, colX + 6, y0 + HEAD + STEP + 2, CW - 12, openMod, a, mx, my);
            }
        }

        mPop(c);
    }

    private void panel(DrawContext c, float x, float y, float h, String title) {
        int ac = acc();

        shadow(c, x, y, CW, h, 10f, 1f);
        box(c, x, y, CW, h, 10f, PANEL_BG, 1f);
        box(c, x + 1.5f, y + 1.5f, CW - 3f, HEAD - 6f, 8f, 0x12FFFFFF, 1f);
        outline(c, x, y, CW, h, 10f, 0x34FFFFFF, 1f);

        float sc = 1.2f;
        float w = tw(title) * sc;
        txt(c, title, x + (CW - w) / 2f, y + (HEAD - 9f * sc) / 2f - 2f, ac, 1f, sc);

        line(c, x + 14f, y + HEAD - 5f, CW - 28f, (0x70 << 24) | ac, 1f);
        line(c, x + 24f, y + HEAD - 4f, CW - 48f, (0x1C << 24) | ac, 1f);
    }

    private void card(DrawContext c, float x, float y, float w, int id, float f, float mx, float my) {
        boolean live = f > 0.6f;
        boolean on = id == 8 || BapeHackClient.isEnabled(id);
        boolean hovered = live && in(mx, my, x, y, w, CARD_H);
        int ac = acc();

        hov[id] = approach(hov[id], hovered ? 1f : 0f, dtCur * 10f);
        onA[id] = approach(onA[id], on ? 1f : 0f, dtCur * 8f);

        float ha = sm(hov[id]), oa = sm(onA[id]);

        float sx = 0f;
        long st = shake[id];

        if (st > 0 && nowMs - st < 350) {
            float t = (nowMs - st) / 350f;
            sx = (float) Math.sin(t * 40) * (1f - t) * 4f;
        }

        float cx = x + sx;

        if (oa > 0.02f) {
            box(c, cx - 1.5f, y - 1.5f, w + 3f, CARD_H + 3f, 7.5f, (((int) (0x1C * oa)) << 24) | ac, f);
            box(c, cx - 3f, y - 3f, w + 6f, CARD_H + 6f, 9f, (((int) (0x0C * oa)) << 24) | ac, f);
        }

        int fillOff = mix(0x1CFFFFFF, 0x34FFFFFF, ha);
        int fillOn = (((int) (0x52 + 0x22 * ha)) << 24) | ac;
        box(c, cx, y, w, CARD_H, 6f, mix(fillOff, fillOn, oa), f);

        int bOff = mix(0x30FFFFFF, (0x78 << 24) | ac, ha * 0.65f);
        int bOn = ((0xC8 + (int) (0x37 * ha)) << 24) | ac;
        outline(c, cx, y, w, CARD_H, 6f, mix(bOff, bOn, oa), f);

        String name = BapeHackClient.MODULE_NAMES[id];
        float tww = tw(name);
        float s = sm(slide[id]);
        float centerX = x + (w - tww) / 2f;
        float leftX = x + 9f;
        float tx = centerX + (leftX - centerX) * s + sx;
        int tc = mix(0xFFD6DAE0, 0xFFFFFFFF, oa);

        txt(c, name, tx, y + (CARD_H - 9f) / 2f, tc, f);

        if (s > 0.02f) {
            String right;

            if (bindingId == id) {
                String[] D = {"", ".", "..", "..."};
                right = D[(int) ((nowMs / 320) % 4)];
            } else if (BapeHackClient.binds[id] >= 0) {
                right = shortKey(BapeHackClient.binds[id]);
            } else {
                right = "";
            }

            if (!right.isEmpty()) {
                txt(c, right, x + w - 9f - tw(right), y + (CARD_H - 9f) / 2f,
                        on ? 0xFFFFFF : TEXT_DIM, f * s);
            }
        }

        if (live) hits.add(new Hit(x, y, w, CARD_H, 1, id, 0));
    }

    private void drawSettings(DrawContext c, float x, float y, float w, int mod, float a0, float mx, float my) {
        List<Setting> list = settings.get(mod);
        boolean live = a0 > 0.6f;
        float a = a0 * a0;
        int ac = acc();
        float cy = y;

        for (int i = 0; i < list.size(); i++) {
            Setting s = list.get(i);

            switch (s.type) {
                case 0 -> {
                    boolean on = s.gb.getAsBoolean();
                    boolean hv = live && in(mx, my, x, cy, w, 18);

                    s.anim = approach(s.anim, on ? 1f : 0f, dtCur * 9f);
                    s.hov = approach(s.hov, hv ? 1f : 0f, dtCur * 10f);

                    float t = sm(s.anim);

                    if (s.hov > 0.01f) box(c, x, cy, w, 18, 5f, 0x16FFFFFF, a * sm(s.hov));

                    txt(c, s.label, x + 5, cy + 4.5f, TEXT, a);

                    float sw = 22f, sh = 11f;
                    float bx = x + w - sw - 5f, by = cy + 3.5f;

                    box(c, bx, by, sw, sh, sh / 2f, mix(0x30FFFFFF, (0xDC << 24) | ac, t), a);
                    outline(c, bx, by, sw, sh, sh / 2f, mix(0x48FFFFFF, (0xFF << 24) | ac, t), a);
                    box(c, bx + 2f + (sw - sh) * t, by + 2f, sh - 4f, sh - 4f, (sh - 4f) / 2f, 0xFFFFFFFF, a);

                    if (live) hits.add(new Hit(x, cy, w, 18, 2, i, 0));
                }

                case 1 -> {
                    float v = s.gf.get();
                    txt(c, s.label, x + 5, cy + 2.5f, TEXT, a);

                    float bx = x + w - 40, by = cy;
                    boolean ed = editS == s && editKind == 1;

                    box(c, bx, by, 38, 12, 4f, ed ? ((0x50 << 24) | ac) : 0x22FFFFFF, a);
                    outline(c, bx, by, 38, 12, 4f, ed ? ((0xC0 << 24) | ac) : 0x34FFFFFF, a);

                    String vs = ed ? buf + cursor() : fmt(s, v);
                    txt(c, vs, bx + (38 - tw(vs)) / 2f, by + 1.5f, TEXT, a);

                    float tx = x + 4, ty = cy + 21, tww = w - 8;
                    float frac = (v - s.min) / (s.max - s.min);
                    frac = Math.max(0f, Math.min(1f, frac));
                    float fw = tww * frac;

                    box(c, tx, ty, tww, 3f, 1.5f, 0x30FFFFFF, a);
                    box(c, tx, ty, Math.max(3f, fw), 3f, 1.5f, 0xFF000000 | ac, a);
                    box(c, tx + fw - 5f, ty - 2.5f, 10f, 10f, 5f, (0x30 << 24) | ac, a);
                    box(c, tx + fw - 4f, ty - 2f, 8f, 8f, 4f, 0xFFFFFFFF, a);

                    if (live) {
                        hits.add(new Hit(bx, by, 38, 12, 4, i, 0));
                        hits.add(new Hit(tx - 2, ty - 6, tww + 4, 14, 3, i, 0));
                    }
                }

                case 2 -> {
                    int argb = s.gc.getAsInt();
                    txt(c, s.label, x + 5, cy + 4.5f, TEXT, a);

                    float sx = x + w - 33, sy = cy + 3;
                    int shown = s.alpha ? argb : (0xFF000000 | argb);

                    box(c, sx, sy, 28, 12, 4f, 0xFF20232A, a);
                    box(c, sx, sy, 28, 12, 4f, shown, a);
                    outline(c, sx, sy, 28, 12, 4f, 0x66FFFFFF, a);

                    if (live) hits.add(new Hit(x, cy, w, 18, 5, i, 0));

                    if (i == openColor && colorAnim > 0.02f) {
                        drawPicker(c, x, cy + 22, s, a * colorAnim, live && colorAnim > 0.9f);
                    }
                }

                case 4 -> {
                    boolean hv = live && in(mx, my, x, cy, w, 18);
                    s.hov = approach(s.hov, hv ? 1f : 0f, dtCur * 10f);

                    float ha = sm(s.hov), ex = sm(s.expand);
                    int sel = Math.max(0, Math.min(s.opts.length - 1, s.gi.getAsInt()));

                    box(c, x, cy, w, 18, 6f, mix(0x1CFFFFFF, 0x34FFFFFF, ha), a);
                    outline(c, x, cy, w, 18, 6f,
                            mix(0x30FFFFFF, (0x78 << 24) | ac, Math.max(ha * 0.65f, ex)), a);

                    txt(c, s.label, x + 8, cy + 4.5f, TEXT, a);

                    String cur = s.opts[sel];
                    txt(c, cur, x + w - 8 - tw(cur), cy + 4.5f, ac, a);

                    if (live) hits.add(new Hit(x, cy, w, 18, 11, i, 0));

                    if (ex > 0.02f) {
                        float ae = a * ex;
                        float by = cy + 21f;
                        float half = w / 2f;
                        boolean act = live && ex > 0.9f;
                        boolean hovL = act && in(mx, my, x, by, half, 16);
                        boolean hovR = act && in(mx, my, x + half, by, half, 16);

                        // jeden duzy przycisk
                        box(c, x, by, w, 16, 6f, 0x1CFFFFFF, ae);
                        outline(c, x, by, w, 16, 6f, 0x30FFFFFF, ae);

                        s.pos = approach(s.pos, sel, dtCur * 8f);
                        float slideT = sm(s.pos);

                        // najechana, niewybrana polowa
                        for (int k = 0; k < 2; k++) {
                            boolean hvk = k == 0 ? hovL : hovR;

                            if (k != sel && hvk) {
                                float hx = k == 0 ? x + 1.5f : x + half + 0.75f;
                                box(c, hx, by + 1.5f, half - 2.25f, 13f, 4.5f, 0x22FFFFFF, ae);
                            }
                        }

                        // wybrane podswietlenie przesuwa sie plynnie w bok
                        float ow = half - 2.25f;
                        float ox = (x + 1.5f) + ((x + half + 0.75f) - (x + 1.5f)) * slideT;
                        box(c, ox - 1.5f, by - 0.5f, ow + 3f, 17f, 7f, (0x1C << 24) | ac, ae);
                        box(c, ox, by + 1.5f, ow, 13f, 4.5f, (0x6A << 24) | ac, ae);
                        outline(c, ox, by + 1.5f, ow, 13f, 4.5f, (0xDC << 24) | ac, ae);

                        // linia po srodku
                        vline(c, x + half - 0.4f, by + 4f, 8f, 0x44FFFFFF, ae);

                        // teksty
                        for (int k = 0; k < 2; k++) {
                            String o = s.opts[k];
                            float cx0 = k == 0 ? x : x + half;
                            float near = Math.max(0f, 1f - Math.abs(slideT - k));
                            txt(c, o, cx0 + (half - tw(o)) / 2f, by + 3.5f,
                                    mix(0xFF000000 | TEXT, 0xFFFFFFFF, near), ae);
                        }

                        // klikalne obie polowy
                        if (act) {
                            hits.add(new Hit(x, by, half, 16, 12, i, 0));
                            hits.add(new Hit(x + half, by, half, 16, 12, i, 1));
                        }
                    }
                }

                default -> {
                    txt(c, s.label, x + 5, cy + 1.5f, TEXT_DIM, a);

                    boolean ed = editS == s && editKind == 2;

                    box(c, x, cy + 13, w, 15, 5f, ed ? ((0x44 << 24) | ac) : 0x22FFFFFF, a);
                    outline(c, x, cy + 13, w, 15, 5f, ed ? ((0xC8 << 24) | ac) : 0x34FFFFFF, a);

                    String t = ed ? buf.toString() + cursor() : s.gs.get();

                    while (tw(t) > w - 12 && t.length() > 1) t = t.substring(1);

                    txt(c, t, x + 6, cy + 16.5f, TEXT, a);

                    if (live) hits.add(new Hit(x, cy + 13, w, 15, 10, i, 0));
                }
            }

            cy += rowH(s.type);
            if (s.type == 4) cy += 22 * sm(s.expand);
            if (i == openColor) cy += (PICK_H + 4) * sm(colorAnim);
        }
    }

    private static String fmt(Setting s, float v) {
        return (s.dec == 0 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v)) + s.suf;
    }

    private static String editStr(Setting s) {
        float v = s.gf.get();
        return s.dec == 0 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    private void closeChoices(boolean instant) {
        for (List<Setting> l : settings) {
            for (Setting st : l) {
                if (st.type == 4) {
                    st.open = false;
                    if (instant) st.expand = 0f;
                }
            }
        }
    }

    private String cursor() { return (nowMs / 500) % 2 == 0 ? "|" : ""; }

    private void drawPicker(DrawContext c, float x, float y, Setting s, float f, boolean live) {
        if (pickSet != s) return;

        int rgb = MathHelper.hsvToRgb(pickH, pickS, pickV) & 0xFFFFFF;
        float svx = x + 58, svw = 70, svh = 52;

        box(c, x - 3, y - 3, 134, 74, 6f, 0x26000000, f);
        outline(c, x - 3, y - 3, 134, 74, 6f, 0x22FFFFFF, f);

        // kwadrat nasycenie / jasnosc (paski pionowe z gradientem)
        int px0 = R(svx), px1 = R(svx + svw), py0 = R(y), py1 = R(y + svh);
        int pw = px1 - px0;
        int n = Math.max(1, Math.min(pw, 72));

        for (int i = 0; i < n; i++) {
            int a0 = px0 + i * pw / n, a1 = px0 + (i + 1) * pw / n;
            int top = 0xFF000000 | (MathHelper.hsvToRgb(pickH, (i + 0.5f) / n, 1f) & 0xFFFFFF);
            c.fillGradient(a0, py0, a1, py1, col(top, f), col(0xFF000000, f));
        }

        outline(c, svx, y, svw, svh, 0f, 0x66FFFFFF, f);

        float kx = svx + pickS * svw, ky = y + (1f - pickV) * svh;
        kx = Math.max(svx + 3, Math.min(svx + svw - 3, kx));
        ky = Math.max(y + 3, Math.min(y + svh - 3, ky));

        box(c, kx - 4, ky - 4, 8, 8, 4f, 0xFFFFFFFF, f);
        box(c, kx - 2.5f, ky - 2.5f, 5, 5, 2.5f, 0xFF000000 | rgb, f);

        // pasek alfa (pionowy)
        if (s.alpha) {
            int ax0 = R(x + 48), ax1 = R(x + 54);
            c.fill(ax0, py0, ax1, py1, col(0xFF3A3D44, f));
            c.fillGradient(ax0, py0, ax1, py1, col(0xFF000000 | rgb, f), col(0x08000000 | rgb, f));
            outline(c, x + 48, y, 6, svh, 0f, 0x66FFFFFF, f);

            float ay = y + (1f - pickA / 255f) * (svh - 4);
            box(c, x + 45.5f, ay, 11, 4, 2f, 0xFFFFFFFF, f);
        }

        // pasek odcienia (poziomy)
        int hx0 = R(x), hx1 = R(x + 128), hy0 = R(y + 60), hy1 = R(y + 66);
        int hw = hx1 - hx0;
        int hn = Math.max(1, Math.min(hw, 96));

        for (int i = 0; i < hn; i++) {
            int a0 = hx0 + i * hw / hn, a1 = hx0 + (i + 1) * hw / hn;
            int hc = 0xFF000000 | (MathHelper.hsvToRgb((i + 0.5f) / hn, 1f, 1f) & 0xFFFFFF);
            c.fill(a0, hy0, a1, hy1, col(hc, f));
        }

        outline(c, x, y + 60, 128, 6, 0f, 0x66FFFFFF, f);

        float hk = x + pickH * 127f;
        box(c, hk - 2f, y + 58, 4, 10, 2f, 0xFFFFFFFF, f);

        // pola R G B A
        String[] names = {"R", "G", "B", "A"};
        int[] vals = {(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, pickA};

        for (int k = 0; k < 4; k++) {
            if (k == 3 && !s.alpha) break;

            float fy = y + k * 13;
            txt(c, names[k], x + 1, fy + 1.5f, TEXT_DIM, f);

            boolean ed = editS == s && editKind == 3 && editCh == k;

            box(c, x + 9, fy, 34, 11, 3.5f, ed ? ((0x50 << 24) | acc()) : 0x22FFFFFF, f);
            outline(c, x + 9, fy, 34, 11, 3.5f, ed ? ((0xC8 << 24) | acc()) : 0x34FFFFFF, f);

            String v = ed ? buf + cursor() : String.valueOf(vals[k]);
            txt(c, v, x + 9 + (34 - tw(v)) / 2f, fy + 1.5f, TEXT, f);

            if (live) hits.add(new Hit(x + 9, fy, 34, 11, 9, k, 0));
        }

        if (live) {
            if (s.alpha) hits.add(new Hit(x + 46, y, 10, svh, 8, 0, 0));
            hits.add(new Hit(svx, y, svw, svh, 6, 0, 0));
            hits.add(new Hit(x, y + 58, 128, 10, 7, 0, 0));
        }
    }

    // ===================== picker / edycja =====================
    private void applyPick() {
        if (pickSet == null) return;
        int a = pickSet.alpha ? pickA : 255;
        pickSet.sc.accept((a << 24) | (MathHelper.hsvToRgb(pickH, pickS, pickV) & 0xFFFFFF));
    }

    private void openPicker(Setting s) {
        int argb = s.gc.getAsInt();
        float[] h = toHsv(argb & 0xFFFFFF);
        pickSet = s;
        pickH = h[0]; pickS = h[1]; pickV = h[2];
        pickA = s.alpha ? (argb >>> 24) & 255 : 255;
    }

    private void startEdit(int kind, Setting s, int ch, String initial) {
        editS = s; editKind = kind; editCh = ch;
        buf.setLength(0);
        buf.append(initial);
    }

    private void commitEdit() {
        if (editS == null) return;

        Setting s = editS;
        int kind = editKind;
        editS = null;

        try {
            if (kind == 1) {
                float v = Float.parseFloat(buf.toString().replace(',', '.'));
                v = Math.max(s.min, Math.min(s.max, v));
                if (s.dec == 0) v = Math.round(v);
                s.sf.accept(v);
            } else if (kind == 3) {
                int v = Math.max(0, Math.min(255, Integer.parseInt(buf.toString())));
                int rgb = MathHelper.hsvToRgb(pickH, pickS, pickV) & 0xFFFFFF;
                int[] ch = {(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255};

                if (editCh == 3) {
                    pickA = Math.max(4, v);
                } else {
                    ch[editCh] = v;
                    float[] h = toHsv((ch[0] << 16) | (ch[1] << 8) | ch[2]);
                    pickH = h[0]; pickS = h[1]; pickV = h[2];
                }

                applyPick();
            }
        } catch (NumberFormatException ignored) {
        }
    }

    private void sliderTo(Setting s, Hit h, double mx) {
        float f = (float) clamp01((mx - h.x - 2) / (double) (h.w - 4));
        float v = s.min + f * (s.max - s.min);
        if (s.step > 0) v = Math.round(v / s.step) * s.step;
        v = Math.max(s.min, Math.min(s.max, v));
        s.sf.accept(v);
    }

    private void dragPicker(double mx, double my) {
        Hit h = dragHit;
        if (h == null || pickSet == null) return;

        switch (dragKind) {
            case 6 -> {
                pickS = (float) clamp01((mx - h.x) / h.w);
                pickV = (float) (1.0 - clamp01((my - h.y) / h.h));
            }
            case 7 -> pickH = (float) Math.min(0.999, clamp01((mx - h.x) / h.w));
            case 8 -> pickA = Math.max(4, (int) Math.round((1.0 - clamp01((my - h.y) / h.h)) * 255));
            default -> { return; }
        }

        applyPick();
    }

    // ===================== wejscie =====================
    @Override
    public boolean mouseClicked(double mxG, double myG, int button) {
        if (closing) return true;
        commitEdit();

        double mx = mxG / fit, my = myG / fit;

        Hit hit = null;

        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(mx, my, h.x, h.y, h.w, h.h)) { hit = h; break; }
        }

        if (bindingId >= 0 && !(hit != null && hit.kind == 1 && button == 2)) bindingId = -1;

        if (hit == null) {
            if (button == 1 && wantOpen) collapse();
            return true;
        }

        if (hit.kind == 1) {
            int id = hit.a;

            if (button == 0) {
                if (id == 8) this.close();
                else BapeHackClient.toggle(id);
            } else if (button == 1) {
                if (hasSettings(id)) {
                    if (openMod == id && wantOpen) {
                        collapse();
                    } else {
                        openMod = id;
                        wantOpen = true;
                        openAnim = 0f;
                        openColor = -1;
                        pickSet = null;
                        closeChoices(true);
                    }
                } else {
                    shake[id] = Util.getMeasuringTimeMs();
                }
            } else if (button == 2) {
                bindingId = id;
            }

            return true;
        }

        if (button != 0 || openMod < 0) return true;

        List<Setting> list = settings.get(openMod);

        switch (hit.kind) {
            case 2 -> {
                Setting s = list.get(hit.a);
                s.sb.accept(!s.gb.getAsBoolean());
            }
            case 3 -> {
                Setting s = list.get(hit.a);
                dragKind = 3; dragHit = hit; dragSet = s;
                sliderTo(s, hit, mx);
            }
            case 4 -> {
                Setting s = list.get(hit.a);
                startEdit(1, s, 0, editStr(s));
            }
            case 5 -> {
                Setting s = list.get(hit.a);

                if (openColor == hit.a) {
                    openColor = -1;
                } else {
                    openColor = hit.a;
                    openPicker(s);
                }
            }
            case 6, 7, 8 -> {
                dragKind = hit.kind; dragHit = hit;
                dragPicker(mx, my);
            }
            case 9 -> {
                int rgb = MathHelper.hsvToRgb(pickH, pickS, pickV) & 0xFFFFFF;
                int[] vals = {(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, pickA};
                startEdit(3, pickSet, hit.a, String.valueOf(vals[hit.a]));
            }
            case 10 -> {
                Setting s = list.get(hit.a);
                startEdit(2, s, 0, s.gs.get());
            }
            case 11 -> {
                Setting s = list.get(hit.a);
                s.open = !s.open;
            }
            case 12 -> {
                Setting s = list.get(hit.a);
                s.si.accept(hit.b);
            }
            default -> { }
        }

        return true;
    }

    private void collapse() {
        wantOpen = false;
        openColor = -1;
        editS = null;
        closeChoices(false);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && dragKind != 0) {
            double ux = mx / fit, uy = my / fit;

            if (dragKind == 3 && dragSet != null) sliderTo(dragSet, dragHit, ux);
            else dragPicker(ux, uy);

            return true;
        }

        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragKind = 0;
        dragHit = null;
        dragSet = null;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (editS == null) return super.charTyped(chr, modifiers);

        if (editKind == 1) {
            if ((Character.isDigit(chr) || chr == '.' || chr == ',') && buf.length() < 6) buf.append(chr);
        } else if (editKind == 3) {
            if (Character.isDigit(chr) && buf.length() < 3) buf.append(chr);
        } else if (chr >= 32 && buf.length() < editS.maxLen) {
            buf.append(chr);
            editS.ss.accept(buf.toString());
        }

        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (editS != null) {
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                commitEdit();
            } else if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                editS = null;
            } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && buf.length() > 0) {
                buf.setLength(buf.length() - 1);
                if (editKind == 2) editS.ss.accept(buf.toString());
            }

            return true;
        }

        if (bindingId >= 0) {
            if (keyCode != GLFW.GLFW_KEY_ESCAPE) {
                if (keyCode == GLFW.GLFW_KEY_DELETE || keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                    BapeHackClient.binds[bindingId] = bindingId == 8 ? GLFW.GLFW_KEY_RIGHT_CONTROL : -1;
                } else {
                    BapeHackClient.binds[bindingId] = keyCode;
                }

                flashId = bindingId;
                flashUntil = Util.getMeasuringTimeMs() + 1200;
            }

            bindingId = -1;
            return true;
        }

        if (keyCode == BapeHackClient.binds[8]) {
            this.close();
            return true;
        }

        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void close() {
        if (!closing) {
            closing = true;
            animStart = Util.getMeasuringTimeMs();
            editS = null;
        }
    }

    @Override
    public void removed() {
        BapeHackClient.saveConfig();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
