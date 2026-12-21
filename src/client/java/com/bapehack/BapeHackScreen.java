package com.bapehack;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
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

public class BapeHackScreen extends Screen {

    private static final String[] CAT = {"PvP", "Visual", "Utility"};
    private static final int[][] CATMODS = {{3, 4, 5, 11}, {0, 6, 8}, {2, 7, 1, 9, 10, 12, 13}};
    private static final int N = 14;
    private static final float MSG_HEAD = 20f, MSG_ROW = 24f, MSG_BOX = 20f;

    private static final float CW = 150f, GAP = 10f, HEAD = 30f, CARD_H = 22f, STEP = 26f;
    private static final float PICK_H = 72f;
    private static final float TOTAL_W = 3 * CW + 2 * GAP;

    private static final int TEXT = 0xE9ECF1, TEXT_DIM = 0x8C93A0;
    private static final int PANEL_BG = 0xB80B0E13;

    private static final Identifier FONT_ID = Identifier.of("bapehack", "ui");
    private static final Identifier LOGO = Identifier.of("bapehack", "textures/gui/logo.png");
    private static final float LOGO_SIZE = 100f, LOGO_MARGIN = 5f;
    private static final float LOGO_FX = 0.203f, LOGO_FY = 0.243f;
    private static final float LOGO_FW = 0.594f, LOGO_FH = 0.513f;
    private static final float SWING_W0 = 7.5f, SWING_ZETA = 0.16f, SWING_GAIN = 0.008f, SWING_LEAN = 0.012f;
    private static final float SWING_MAX = (float) Math.toRadians(20.0);
    private static Boolean customFont = null;

    private static final float[] OFF_X = new float[3];
    private static final float[] OFF_Y = new float[3];

    private static final class Setting {
        int type;
        String label;
        List<Setting> kids; boolean gexp; float gopen;
        Supplier<List<String>> gl; int maxItems;
        float[] ra = new float[8];
        int remIdx = -1;
        long plusShake, minusShake; int minusShakeRow = -1;
        BooleanSupplier gb; Consumer<Boolean> sb;
        Supplier<Float> gf; Consumer<Float> sf; float min, max, step;
        IntSupplier gc; IntConsumer sc; boolean alpha;
        Supplier<String> gs; Consumer<String> ss; int maxLen;
        float anim, hov, pos;
        BooleanSupplier vis; float shown = 1f;
        int dec = 1; String suf = "";
        String[] opts; IntSupplier gi; IntConsumer si; boolean open; float expand;
        Runnable act;
        Runnable act2;

        static Setting group(String l, Setting... kids) {
            Setting x = new Setting(); x.type = 6; x.label = l; x.kids = Arrays.asList(kids); return x;
        }
        static Setting check(String l, BooleanSupplier g, Consumer<Boolean> s) {
            Setting x = new Setting(); x.type = 0; x.label = l; x.gb = g; x.sb = s; x.anim = g.getAsBoolean() ? 1f : 0f; return x;
        }
        static Setting slider(String l, float min, float max, float step, Supplier<Float> g, Consumer<Float> s) {
            Setting x = new Setting(); x.type = 1; x.label = l; x.min = min; x.max = max; x.step = step; x.gf = g; x.sf = s; return x;
        }
        static Setting color(String l, boolean alpha, IntSupplier g, IntConsumer s) {
            Setting x = new Setting(); x.type = 2; x.label = l; x.alpha = alpha; x.gc = g; x.sc = s; return x;
        }
        Setting when(BooleanSupplier v) { vis = v; shown = v.getAsBoolean() ? 1f : 0f; return this; }
        static Setting percent(String l, float min, float max, Supplier<Float> g, Consumer<Float> s) {
            Setting x = slider(l, min, max, 1f, g, s); x.dec = 0; x.suf = "%"; return x;
        }
        static Setting choice(String l, String[] opts, IntSupplier g, IntConsumer s) {
            Setting x = new Setting(); x.type = 4; x.label = l; x.opts = opts; x.gi = g; x.si = s; x.pos = g.getAsInt(); return x;
        }
        static Setting pick(String l, IntSupplier state, Runnable act, Runnable clear) {
            Setting x = new Setting(); x.type = 7; x.label = l; x.gi = state; x.act = act; x.act2 = clear; return x;
        }
        static Setting text(String l, int maxLen, Supplier<String> g, Consumer<String> s) {
            Setting x = new Setting(); x.type = 3; x.label = l; x.maxLen = maxLen; x.gs = g; x.ss = s; return x;
        }
        static Setting messages(String l, int max, Supplier<List<String>> g) {
            Setting x = new Setting(); x.type = 5; x.label = l; x.maxItems = max; x.gl = g;
            Arrays.fill(x.ra, 1f);
            return x;
        }
    }

    private static final class Hit {
        final float x, y, w, h;
        final int kind, a, b;
        int mod = -1;
        Hit(float x, float y, float w, float h, int kind, int a, int b) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.kind = kind; this.a = a; this.b = b;
        }
    }

    private final List<List<Setting>> settings = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();

    private float ga = 0f;
    private boolean closing = false;
    private long animStart = Util.getMeasuringTimeMs();
    private long lastFrame = animStart;
    private long nowMs = animStart;
    private float dtCur = 0f;

    private double gs = 2.0;
    private float fit = 1f;
    private float S = 2f;

    private static final boolean ONE_AT_A_TIME = true; // false = ustawienia w różnych kategoriach mogą być otwarte jednocześnie

    private final int[] openMod = {-1, -1, -1};
    private final boolean[] wantOpen = new boolean[3];
    private final float[] openAnim = new float[3];
    private final int[] openColor = {-1, -1, -1};
    private final float[] colorAnim = new float[3];

    private int bindingId = -1;
    private int flashId = -1;
    private long flashUntil = 0;
    private final float[] slide = new float[N];
    private final float[] hov = new float[N];
    private final float[] onA = new float[N];
    private final long[] shake = new long[N];

    private Setting editS = null;
    private int editKind = 0;
    private int editCh = 0;
    private final StringBuilder buf = new StringBuilder();
    private boolean selAll = false;

    private Setting pickSet = null;
    private float pickH, pickS, pickV;
    private int pickA = 255;

    private int dragKind = 0;
    private Hit dragHit = null;
    private Setting dragSet = null;

    private final float[] curX = {OFF_X[0], OFF_X[1], OFF_X[2]};
    private final float[] curY = {OFF_Y[0], OFF_Y[1], OFF_Y[2]};
    private int dragCat = -1;
    private float dragGrabX, dragGrabY;
    private float baseX0, baseY0;
    private float logoCurX, logoCurY, logoPrevVx, logoAng, logoVel, logoGrabX, logoGrabY;
    private boolean logoInit, dragLogo;

    public BapeHackScreen() {
        super(Text.literal("BapeHack"));

        for (int i = 0; i < N; i++) {
            settings.add(new ArrayList<>());
            onA[i] = (i == 8 || BapeHackClient.isEnabled(i)) ? 1f : 0f;
        }

        List<Setting> he = settings.get(0);
        he.add(Setting.group("Wagony",
                Setting.check("Ukryj", () -> BapeHackClient.hideMinecarts, v -> BapeHackClient.hideMinecarts = v),
                Setting.check("Bez kolizji", () -> BapeHackClient.noMinecartHit, v -> BapeHackClient.noMinecartHit = v)));
        he.add(Setting.group("Banery",
                Setting.check("Ukryj", () -> BapeHackClient.hideBanners, v -> BapeHackClient.hideBanners = v),
                Setting.check("Bez kolizji", () -> BapeHackClient.noBannerHit, v -> BapeHackClient.noBannerHit = v)));
        he.add(Setting.group("Obrazy",
                Setting.check("Ukryj", () -> BapeHackClient.hidePaintings, v -> BapeHackClient.hidePaintings = v),
                Setting.check("Bez kolizji", () -> BapeHackClient.noPaintingHit, v -> BapeHackClient.noPaintingHit = v)));
        he.add(Setting.group("Tabliczki",
                Setting.check("Ukryj", () -> BapeHackClient.hideSigns, v -> BapeHackClient.hideSigns = v),
                Setting.check("Bez kolizji", () -> BapeHackClient.noSignHit, v -> BapeHackClient.noSignHit = v)));
        he.add(Setting.group("Piasek",
                Setting.check("Ukryj", () -> BapeHackClient.hideSand, v -> BapeHackClient.hideSand = v),
                Setting.check("Bez kolizji", () -> BapeHackClient.noSandHit, v -> BapeHackClient.noSandHit = v)));

        List<Setting> as = settings.get(1);
        as.add(Setting.check("ItemFrame", () -> BapeHackClient.antyFrame, v -> BapeHackClient.antyFrame = v));
        as.add(Setting.check("Decorated Pot", () -> BapeHackClient.antyPot, v -> BapeHackClient.antyPot = v));

        List<Setting> np = settings.get(2);
        np.add(Setting.text("Ukryj nick", 32, () -> BapeHackClient.nameHide, v -> BapeHackClient.nameHide = v));
        np.add(Setting.text("Zamień nick", 48, () -> BapeHackClient.nameReplace, v -> BapeHackClient.nameReplace = v));

        settings.get(4).add(Setting.slider("Opóźnienie", 1, 20, 1,
                () -> (float) BapeHackClient.getDripDelay(), v -> BapeHackClient.setDripDelay(Math.round(v))));

        List<Setting> pt = settings.get(6);
        pt.add(Setting.slider("Grubość", 1, 9, 0.1f, () -> BapeHackClient.pearlThickness, v -> BapeHackClient.pearlThickness = v));
        pt.add(Setting.slider("Czas", 1, 120, 1, () -> BapeHackClient.pearlDuration, v -> BapeHackClient.pearlDuration = v));
        pt.add(Setting.check("Znaczniki", () -> BapeHackClient.pearlMarkers, v -> BapeHackClient.pearlMarkers = v));
        pt.add(Setting.color("Kolor", true, () -> BapeHackClient.pearlColor, v -> BapeHackClient.pearlColor = v));

        List<Setting> cg = settings.get(8);
        cg.add(Setting.color("Kolor", false, () -> BapeHackClient.guiColor, v -> BapeHackClient.guiColor = v));
        cg.add(Setting.check("Logo BapeHack", () -> BapeHackClient.logoEnabled, v -> BapeHackClient.logoEnabled = v));
        cg.add(Setting.percent("Skala logo", 50, 200,
                () -> BapeHackClient.logoScale * 100f,
                v -> BapeHackClient.logoScale = Math.round(v) / 100f).when(() -> BapeHackClient.logoEnabled));
        cg.add(Setting.check("Animacja logo", () -> BapeHackClient.logoAnim, v -> BapeHackClient.logoAnim = v)
                .when(() -> BapeHackClient.logoEnabled));

        List<Setting> az = settings.get(9);
        az.add(Setting.pick("Wybierz Zmiankę", BapeHackClient::zmPickState, () -> {
            BapeHackClient.zmTogglePick();
            if (BapeHackClient.zmPicking) this.close();
        }, BapeHackClient::zmSelClear));
        az.add(Setting.percent("Wymagany bonus", 0, 60,
                () -> (float) BapeHackClient.zmiankaPercent,
                v -> BapeHackClient.zmiankaPercent = Math.max(0, Math.min(60, Math.round(v)))));
        Setting rate = Setting.slider("Zużycie/s", 1, 20, 1,
                () -> (float) BapeHackClient.zmiankaRate,
                v -> BapeHackClient.zmiankaRate = Math.max(1, Math.min(20, Math.round(v))));
        rate.dec = 0;
        az.add(rate);

        List<Setting> sp = settings.get(12);
        Setting spT = Setting.slider("Czas/s", 1, 10, 1,
                () -> (float) BapeHackClient.spammerInterval,
                v -> BapeHackClient.spammerInterval = Math.max(1, Math.min(10, Math.round(v))));
        spT.dec = 0;
        spT.suf = "s";
        sp.add(spT);
        sp.add(Setting.messages("Wiadomość:", 5, () -> BapeHackClient.spammerMessages));
    }

    private static void mPush(DrawContext c) { c.getMatrices().push(); }
    private static void mPop(DrawContext c) { c.getMatrices().pop(); }
    private static void mTranslate(DrawContext c, float x, float y) { c.getMatrices().translate(x, y, 0f); }
    private static void mScale(DrawContext c, float s) { c.getMatrices().scale(s, s, 1f); }
    private static void mRotate(DrawContext c, float deg) { c.getMatrices().multiply(RotationAxis.POSITIVE_Z.rotationDegrees(deg)); }

    private int acc() { return BapeHackClient.guiColor & 0xFFFFFF; }

    private static float sm(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3 - 2 * t);
    }

    private static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    private static boolean in(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static double clamp01(double v) { return Math.max(0.0, Math.min(1.0, v)); }

    private int col(int argb, float f) {
        int a = Math.max(0, Math.min(255, (int) (((argb >>> 24) & 255) * f * ga)));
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
        return switch (type) { case 0, 2, 4 -> 20; case 1 -> 32; default -> 34; };
    }

    private float rowHeight(Setting st) {
        if (st.type == 6) return 22f + (st.kids.size() * 18f + 2f) * sm(st.gopen);
        if (st.type == 5) return msgHeight(st);
        return rowH(st.type) + (st.type == 4 ? 22 * sm(st.expand) : 0f);
    }

    private float msgHeight(Setting st) {
        List<String> l = st.gl.get();
        float h = MSG_HEAD;
        for (int i = 0; i < l.size() && i < st.ra.length; i++) h += MSG_ROW * sm(st.ra[i]);
        return h;
    }

    private float shakeX(long t) {
        if (t <= 0 || nowMs - t >= 350) return 0f;
        float k = (nowMs - t) / 350f;
        return (float) Math.sin(k * 40) * (1f - k) * 4f;
    }

    private void sign(DrawContext c, float cx, float cy, boolean plus, float f) {
        if (f * ga <= 0.01f) return;

        float k = 9f * S / 456f;
        int rgb = acc();
        float dcx = cx * S, dcy = cy * S;
        float rad = 228f * k + 2f;
        int x0 = (int) Math.floor(dcx - rad), x1 = (int) Math.ceil(dcx + rad);
        int y0 = (int) Math.floor(dcy - rad), y1 = (int) Math.ceil(dcy + rad);

        float r0 = (rgb >> 16) & 255, g0 = (rgb >> 8) & 255, b0 = rgb & 255;

        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                float dx = x + 0.5f - dcx, dy = y + 0.5f - dcy;
                float lx = dx / k, ly = dy / k;

                float qx = Math.max(Math.abs(lx) - 192f, 0f);
                float sd = (float) Math.sqrt(qx * qx + ly * ly) - 36f;

                if (plus) {
                    float qy = Math.max(Math.abs(ly) - 192f, 0f);
                    sd = Math.min(sd, (float) Math.sqrt(lx * lx + qy * qy) - 36f);
                }

                float cov = Math.max(0f, Math.min(1f, 0.5f - sd * k));
                if (cov <= 0f) continue;

                float rim = Math.max(0f, Math.min(1f, 1f - (-sd * k) / 1.2f));
                float t = Math.max(0f, Math.min(1f, 0.5f + 0.5f * (dx + dy) / (228f * k)));
                float dim = 1f - 0.2f * t;
                float rm = rim * 0.8f;

                int rr = (int) (r0 * dim + (r0 - r0 * dim) * rm);
                int gg = (int) (g0 * dim + (g0 - g0 * dim) * rm);
                int bb = (int) (b0 * dim + (b0 - b0 * dim) * rm);
                int a8 = (int) (255 * cov);

                c.fill(x, y, x + 1, y + 1, col((a8 << 24) | (rr << 16) | (gg << 8) | bb, f));
            }
        }
    }

    private void msgSet() {
        if (editS == null || editS.gl == null) return;
        List<String> l = editS.gl.get();
        if (editCh >= 0 && editCh < l.size()) l.set(editCh, buf.toString());
    }

    private void animMessages(Setting st, float dt) {
        List<String> l = st.gl.get();
        for (int i = 0; i < l.size() && i < st.ra.length; i++) {
            st.ra[i] = approach(st.ra[i], i == st.remIdx ? 0f : 1f, dt * 6f);
        }
        if (st.remIdx >= 0 && (st.remIdx >= l.size() || st.ra[st.remIdx] <= 0f)) {
            int r = st.remIdx;
            st.remIdx = -1;
            if (r < l.size()) l.remove(r);
            for (int i = r; i < st.ra.length - 1; i++) st.ra[i] = st.ra[i + 1];
            st.ra[st.ra.length - 1] = 0f;
            if (editS == st && editKind == 4) {
                if (editCh == r) editS = null;
                else if (editCh > r) editCh--;
            }
        }
    }

    private static boolean contains(int[] a, int v) {
        for (int x : a) if (x == v) return true;
        return false;
    }

    private static int catOf(int id) {
        for (int c = 0; c < 3; c++) if (contains(CATMODS[c], id)) return c;
        return -1;
    }

    private void closeChoices(int mod, boolean instant) {
        for (Setting st : settings.get(mod)) {
            if (st.type == 4) {
                st.open = false;
                if (instant) st.expand = 0f;
            }
            if (st.type == 6) {
                st.gexp = false;
                if (instant) st.gopen = 0f;
            }
        }
    }

    private void collapse(int cat) {
        wantOpen[cat] = false;
        openColor[cat] = -1;

        int m = openMod[cat];
        if (m >= 0) {
            if (editS != null && settings.get(m).contains(editS)) editS = null;
            closeChoices(m, false);
        }
    }

    private void collapseAll() {
        for (int c = 0; c < 3; c++) if (wantOpen[c]) collapse(c);
    }

    private float settingsHeight(int mod) {
        List<Setting> l = settings.get(mod);
        int cat = catOf(mod);
        float sh = 0;

        for (int i = 0; i < l.size(); i++) {
            Setting st = l.get(i);
            sh += rowHeight(st) * sm(st.shown);
            if (cat >= 0 && i == openColor[cat]) sh += (PICK_H + 4) * sm(colorAnim[cat]);
        }

        return sh;
    }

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

    private static void shape(DrawContext c, int x, int y, int w, int h, int r, int t, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;

        r = Math.min(r, Math.min(w, h) / 2);

        if (r <= 0) {
            if (t <= 0) {
                c.fill(x, y, x + w, y + h, argb);
                return;
            }

            t = Math.max(1, Math.min(t, Math.min(w, h) / 2));
            c.fill(x, y, x + w, y + t, argb);
            c.fill(x, y + h - t, x + w, y + h, argb);

            if (h - 2 * t > 0) {
                c.fill(x, y + t, x + t, y + h - t, argb);
                c.fill(x + w - t, y + t, x + w, y + h - t, argb);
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
        int x0 = R(x), y0 = R(y);
        shape(c, x0, y0, R(x + w) - x0, R(y + h) - y0, R(r), 0, cc);
    }

    private void outline(DrawContext c, float x, float y, float w, float h, float r, int argb, float f) {
        int cc = col(argb, f);
        if ((cc >>> 24) == 0) return;
        int x0 = R(x), y0 = R(y);
        shape(c, x0, y0, R(x + w) - x0, R(y + h) - y0, R(r), thick(), cc);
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

    private void shadow(DrawContext c, float x, float y, float w, float h, float r) {
        for (int i = 4; i >= 1; i--) {
            box(c, x - i * 2f, y - i * 2f + 3f, w + i * 4f, h + i * 4f, r + i * 2f, 0x0C000000, 1f);
        }
    }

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
            t = useFont() ? Text.literal(s).setStyle(Style.EMPTY.withFont(FONT_ID)) : Text.literal(s);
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

    private void updateAnims(float dt, long now) {
        ga = closing ? 1f - sm((now - animStart) / 150f) : sm((now - animStart) / 250f);

        for (int ci = 0; ci < 3; ci++) {
            openAnim[ci] = approach(openAnim[ci], wantOpen[ci] ? 1f : 0f, dt * 6f);

            if (!wantOpen[ci] && openAnim[ci] <= 0f) {
                openMod[ci] = -1;
                openColor[ci] = -1;
            }

            colorAnim[ci] = approach(colorAnim[ci], openColor[ci] >= 0 ? 1f : 0f, dt * 7f);
        }

        for (List<Setting> l : settings) {
            for (Setting st : l) {
                if (st.type == 4) st.expand = approach(st.expand, st.open ? 1f : 0f, dt * 7f);
                if (st.type == 5) animMessages(st, dt);
                if (st.type == 6) st.gopen = approach(st.gopen, st.gexp ? 1f : 0f, dt * 7f);
                if (st.vis != null) st.shown = approach(st.shown, st.vis.getAsBoolean() ? 1f : 0f, dt * 7f);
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
        fit = Math.min(1f, Math.min(this.width / (TOTAL_W + 16f), this.height / 260f));
        S = (float) (gs * fit);

        float uw = this.width / fit, uh = this.height / fit;
        float mx = (float) (mc.mouse.getX() * this.width / mc.getWindow().getWidth() / fit);
        float my = (float) (mc.mouse.getY() * this.height / mc.getWindow().getHeight() / fit);

        float x0 = (uw - TOTAL_W) / 2f;
        baseX0 = x0;
        baseY0 = Math.max(10f, uh / 2f - 100f);
        float y0 = baseY0 + (1f - ga) * 10f;

        mPush(c);
        mScale(c, (float) (1.0 / gs));

        drawLogo(c);

        float smooth = 1f - (float) Math.exp(-dtCur * 18f);

        for (int ci = 0; ci < 3; ci++) {
            float slotX = x0 + ci * (CW + GAP);

            OFF_X[ci] = Math.max(4f - slotX, Math.min(uw - CW - 4f - slotX, OFF_X[ci]));
            OFF_Y[ci] = Math.max(4f - baseY0, Math.min(uh - HEAD - 4f - baseY0, OFF_Y[ci]));

            curX[ci] += (OFF_X[ci] - curX[ci]) * smooth;
            curY[ci] += (OFF_Y[ci] - curY[ci]) * smooth;

            float colX = slotX + curX[ci];
            float py = y0 + curY[ci];

            int[] mods = CATMODS[ci];
            int om = openMod[ci];
            boolean hasOpen = om >= 0;
            float a = hasOpen ? sm(openAnim[ci]) : 0f;

            float baseH = HEAD + mods.length * STEP + 4;
            float h = baseH;

            if (hasOpen) {
                float openH = HEAD + STEP + 2 + settingsHeight(om) + 6;
                h = baseH + (openH - baseH) * a;
            }

            panel(c, colX, py, h, CAT[ci], dragCat == ci);

            if (!closing) hits.add(new Hit(colX, py, CW, HEAD, 20, ci, 0));

            for (int k = 0; k < mods.length; k++) {
                int id = mods[k];
                boolean sel = hasOpen && id == om;
                float f = hasOpen ? (sel ? 1f : 1f - a) : 1f;
                float cy = py + HEAD + k * STEP;

                if (sel) cy = cy + ((py + HEAD) - cy) * a;
                if (f > 0.02f) card(c, colX + 6, cy, CW - 12, id, f, mx, my);
            }

            if (hasOpen && a > 0.02f) {
                int hs = hits.size();
                drawSettings(c, colX + 6, py + HEAD + STEP + 2, CW - 12, om, a, mx, my);
                for (int q = hs; q < hits.size(); q++) hits.get(q).mod = om;
            }
        }

        mPop(c);
    }

    private boolean inLogo(double mx, double my) {
        float gsz = LOGO_SIZE * BapeHackClient.logoScale * fit;
        float x = LOGO_MARGIN + logoCurX, y = LOGO_MARGIN + logoCurY;
        return mx >= x - 3 && mx < x + gsz * LOGO_FW + 3 && my >= y - 3 && my < y + gsz * LOGO_FH + 3;
    }

    private void swing(float dt, float vx) {
        if (!BapeHackClient.logoAnim || dt <= 0f) {
            logoAng = 0f;
            logoVel = 0f;
            logoPrevVx = 0f;
            return;
        }

        vx *= (float) gs * 0.5f;

        float ax = Math.max(-15000f, Math.min(15000f, (vx - logoPrevVx) / dt));
        logoPrevVx = vx;

        float drive = ax * SWING_GAIN + vx * SWING_LEAN;
        int steps = Math.max(1, (int) Math.ceil(dt / 0.008f));
        float h = dt / steps;

        for (int i = 0; i < steps; i++) {
            float acc = -SWING_W0 * SWING_W0 * logoAng - 2f * SWING_ZETA * SWING_W0 * logoVel + drive;
            logoVel += acc * h;
            logoAng += logoVel * h;

            if (Math.abs(logoAng) > SWING_MAX) {
                float sg = Math.signum(logoAng);
                logoAng = sg * SWING_MAX;
                if (logoVel * sg > 0f) logoVel = -logoVel * 0.35f;
            }
        }
    }

    private void drawLogo(DrawContext c) {
        if (!BapeHackClient.logoEnabled) return;

        float gsz = LOGO_SIZE * BapeHackClient.logoScale * fit;

if (!Float.isNaN(BapeHackClient.logoX)) {
    BapeHackClient.logoX = Math.max(-LOGO_MARGIN, Math.min(this.width - LOGO_MARGIN - gsz * LOGO_FW, BapeHackClient.logoX));
}

BapeHackClient.logoY = Math.max(-LOGO_MARGIN, Math.min(this.height - LOGO_MARGIN - gsz * LOGO_FH, BapeHackClient.logoY));

float tgtX = Float.isNaN(BapeHackClient.logoX)
        ? (this.width - gsz * LOGO_FW) / 2f - LOGO_MARGIN
        : BapeHackClient.logoX;

if (!logoInit) {
    logoCurX = tgtX;
    logoCurY = BapeHackClient.logoY;
    logoInit = true;
}

float prevX = logoCurX;
float k = 1f - (float) Math.exp(-dtCur * 22f);
logoCurX += (tgtX - logoCurX) * k;
logoCurY += (BapeHackClient.logoY - logoCurY) * k;
        swing(dtCur, dtCur > 0f ? (logoCurX - prevX) / dtCur : 0f);

        int la = Math.max(0, Math.min(255, (int) (255 * ga)));
        if (la <= 3) return;

        int lsz = Math.round(gsz * (float) gs);
        int lx = Math.round((LOGO_MARGIN + logoCurX) * (float) gs) - Math.round(lsz * LOGO_FX);
        int ly = Math.round((LOGO_MARGIN + logoCurY) * (float) gs) - Math.round(lsz * LOGO_FY);

        float pvx = lx + lsz * 0.5f, pvy = ly + lsz * LOGO_FY;

        mPush(c);
        mTranslate(c, pvx, pvy);
        mRotate(c, (float) Math.toDegrees(logoAng));
        mTranslate(c, -pvx, -pvy);
        c.drawTexture(RenderLayer::getGuiTextured, LOGO, lx, ly, 0f, 0f, lsz, lsz,
                1000, 1000, 1000, 1000, (la << 24) | 0xFFFFFF);
        mPop(c);
    }

    private void panel(DrawContext c, float x, float y, float h, String title, boolean drag) {
        int ac = acc();

        shadow(c, x, y, CW, h, 10f);
        box(c, x, y, CW, h, 10f, PANEL_BG, 1f);
        box(c, x + 1.5f, y + 1.5f, CW - 3f, HEAD - 6f, 8f, 0x12FFFFFF, 1f);
        outline(c, x, y, CW, h, 10f, drag ? ((0x90 << 24) | ac) : 0x34FFFFFF, 1f);

        float sc = 1.2f;
        txt(c, title, x + (CW - tw(title) * sc) / 2f, y + (HEAD - 9f * sc) / 2f - 2f, ac, 1f, sc);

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

        int fillOn = (((int) (0x52 + 0x22 * ha)) << 24) | ac;
        box(c, cx, y, w, CARD_H, 6f, mix(mix(0x1CFFFFFF, 0x34FFFFFF, ha), fillOn, oa), f);

        int bOff = mix(0x30FFFFFF, (0x78 << 24) | ac, ha * 0.65f);
        int bOn = ((0xC8 + (int) (0x37 * ha)) << 24) | ac;
        outline(c, cx, y, w, CARD_H, 6f, mix(bOff, bOn, oa), f);

        String name = BapeHackClient.MODULE_NAMES[id];
        float s = sm(slide[id]);
        float centerX = x + (w - tw(name)) / 2f;
        float tx = centerX + ((x + 9f) - centerX) * s + sx;

        txt(c, name, tx, y + (CARD_H - 9f) / 2f, mix(0xFFD6DAE0, 0xFFFFFFFF, oa), f);

        if (s > 0.02f) {
            String right = "";

            if (bindingId == id) {
                right = new String[]{"", ".", "..", "..."}[(int) ((nowMs / 320) % 4)];
            } else if (BapeHackClient.binds[id] >= 0) {
                right = shortKey(BapeHackClient.binds[id]);
            }

            if (!right.isEmpty()) {
                txt(c, right, x + w - 9f - tw(right), y + (CARD_H - 9f) / 2f,
                        on ? 0xFFFFFF : TEXT_DIM, f * s);
            }
        }

        if (live) hits.add(new Hit(x, y, w, CARD_H, 1, id, 0));
    }

    private void drawCheck(DrawContext c, float x, float cy, float w, Setting s, float a, boolean live, float mx, float my) {
        int ac = acc();
        boolean hv = live && in(mx, my, x, cy, w, 18);

        s.anim = approach(s.anim, s.gb.getAsBoolean() ? 1f : 0f, dtCur * 9f);
        s.hov = approach(s.hov, hv ? 1f : 0f, dtCur * 10f);

        float t = sm(s.anim);

        if (s.hov > 0.01f) box(c, x, cy, w, 18, 5f, 0x16FFFFFF, a * sm(s.hov));

        txt(c, s.label, x + 5, cy + 4.5f, TEXT, a);

        float sw = 22f, sh = 11f;
        float bx = x + w - sw - 5f, by = cy + 3.5f;

        box(c, bx, by, sw, sh, sh / 2f, mix(0x30FFFFFF, (0xDC << 24) | ac, t), a);
        outline(c, bx, by, sw, sh, sh / 2f, mix(0x48FFFFFF, (0xFF << 24) | ac, t), a);
        box(c, bx + 2f + (sw - sh) * t, by + 2f, sh - 4f, sh - 4f, (sh - 4f) / 2f, 0xFFFFFFFF, a);
    }

    private void drawSettings(DrawContext c, float x, float y, float w, int mod, float a0, float mx, float my) {
        List<Setting> list = settings.get(mod);
        int cat = catOf(mod);
        boolean liveAll = a0 > 0.6f;
        float aBase = a0 * a0;
        int ac = acc();
        float cy = y;

        for (int i = 0; i < list.size(); i++) {
            Setting s = list.get(i);
            float vk = sm(s.shown);

            if (vk < 0.01f) continue;

            boolean live = liveAll && vk > 0.9f;
            float a = aBase * vk * vk;

            switch (s.type) {
                case 0 -> {
                    drawCheck(c, x, cy, w, s, a, live, mx, my);

                    if (live) hits.add(new Hit(x, cy, w, 18, 2, i, 0));
                }

                case 1 -> {
                    float v = s.gf.get();
                    boolean ed = editS == s && editKind == 1;
                    float bx = x + w - 40;

                    txt(c, s.label, x + 5, cy + 2.5f, TEXT, a);
                    box(c, bx, cy, 38, 12, 4f, ed ? ((0x50 << 24) | ac) : 0x22FFFFFF, a);
                    outline(c, bx, cy, 38, 12, 4f, ed ? ((0xC0 << 24) | ac) : 0x34FFFFFF, a);

                    String vs = ed ? buf + cursor() : fmt(s, v);
                    txt(c, vs, bx + (38 - tw(vs)) / 2f, cy + 1.5f, TEXT, a);

                    float tx = x + 4, ty = cy + 21, tww = w - 8;
                    float fw = tww * Math.max(0f, Math.min(1f, (v - s.min) / (s.max - s.min)));

                    box(c, tx, ty, tww, 3f, 1.5f, 0x30FFFFFF, a);
                    box(c, tx, ty, Math.max(3f, fw), 3f, 1.5f, 0xFF000000 | ac, a);
                    box(c, tx + fw - 5f, ty - 2.5f, 10f, 10f, 5f, (0x30 << 24) | ac, a);
                    box(c, tx + fw - 4f, ty - 2f, 8f, 8f, 4f, 0xFFFFFFFF, a);

                    if (live) {
                        hits.add(new Hit(bx, cy, 38, 12, 4, i, 0));
                        hits.add(new Hit(tx - 2, ty - 6, tww + 4, 14, 3, i, 0));
                    }
                }

                case 2 -> {
                    int argb = s.gc.getAsInt();
                    float sx = x + w - 33, sy = cy + 3;

                    txt(c, s.label, x + 5, cy + 4.5f, TEXT, a);
                    box(c, sx, sy, 28, 12, 4f, 0xFF20232A, a);
                    box(c, sx, sy, 28, 12, 4f, s.alpha ? argb : (0xFF000000 | argb), a);
                    outline(c, sx, sy, 28, 12, 4f, 0x66FFFFFF, a);

                    if (live) hits.add(new Hit(x, cy, w, 18, 5, i, 0));

                    if (cat >= 0 && i == openColor[cat] && colorAnim[cat] > 0.02f) {
                        drawPicker(c, x, cy + 22, s, a * colorAnim[cat], live && colorAnim[cat] > 0.9f);
                    }
                }

                case 4 -> {
                    boolean hv = live && in(mx, my, x, cy, w, 18);
                    s.hov = approach(s.hov, hv ? 1f : 0f, dtCur * 10f);

                    float ha = sm(s.hov), ex = sm(s.expand);
                    int sel = Math.max(0, Math.min(s.opts.length - 1, s.gi.getAsInt()));
                    String cur = s.opts[sel];

                    box(c, x, cy, w, 18, 6f, mix(0x1CFFFFFF, 0x34FFFFFF, ha), a);
                    outline(c, x, cy, w, 18, 6f, mix(0x30FFFFFF, (0x78 << 24) | ac, Math.max(ha * 0.65f, ex)), a);
                    txt(c, s.label, x + 8, cy + 4.5f, TEXT, a);
                    txt(c, cur, x + w - 8 - tw(cur), cy + 4.5f, ac, a);

                    if (live) hits.add(new Hit(x, cy, w, 18, 11, i, 0));

                    if (ex > 0.02f) {
                        float ae = a * ex;
                        float by = cy + 21f;
                        float half = w / 2f;
                        boolean act = live && ex > 0.9f;

                        box(c, x, by, w, 16, 6f, 0x1CFFFFFF, ae);
                        outline(c, x, by, w, 16, 6f, 0x30FFFFFF, ae);

                        s.pos = approach(s.pos, sel, dtCur * 8f);
                        float slideT = sm(s.pos);

                        for (int k = 0; k < 2; k++) {
                            if (k != sel && act && in(mx, my, x + k * half, by, half, 16)) {
                                float hx = k == 0 ? x + 1.5f : x + half + 0.75f;
                                box(c, hx, by + 1.5f, half - 2.25f, 13f, 4.5f, 0x22FFFFFF, ae);
                            }
                        }

                        float ow = half - 2.25f;
                        float ox = (x + 1.5f) + (half - 0.75f) * slideT;

                        box(c, ox - 1.5f, by - 0.5f, ow + 3f, 17f, 7f, (0x1C << 24) | ac, ae);
                        box(c, ox, by + 1.5f, ow, 13f, 4.5f, (0x6A << 24) | ac, ae);
                        outline(c, ox, by + 1.5f, ow, 13f, 4.5f, (0xDC << 24) | ac, ae);

                        vline(c, x + half - 0.4f, by + 4f, 8f, 0x44FFFFFF, ae);

                        for (int k = 0; k < 2; k++) {
                            String o = s.opts[k];
                            float near = Math.max(0f, 1f - Math.abs(slideT - k));
                            txt(c, o, x + k * half + (half - tw(o)) / 2f, by + 3.5f,
                                    mix(0xFF000000 | TEXT, 0xFFFFFFFF, near), ae);
                        }

                        if (act) {
                            hits.add(new Hit(x, by, half, 16, 12, i, 0));
                            hits.add(new Hit(x + half, by, half, 16, 12, i, 1));
                        }
                    }
                }

                case 5 -> {
                    List<String> ml = s.gl.get();
                    float bw = w - 22f;
                    float btnX = x + bw + 4f;
                    int cnt = ml.size() - (s.remIdx >= 0 ? 1 : 0);

                    txt(c, s.label, x + 5, cy + 5.5f, TEXT, a);

                    boolean pv = live && in(mx, my, btnX - 2, cy + 1, 18, 18);
                    s.hov = approach(s.hov, pv ? 1f : 0f, dtCur * 10f);
                    float ph = sm(s.hov);
                    float psx = btnX + shakeX(s.plusShake);

                    box(c, psx, cy + 3f, 14f, 14f, 5f, mix(0x1CFFFFFF, 0x34FFFFFF, ph), a);
                    outline(c, psx, cy + 3f, 14f, 14f, 5f, mix(0x30FFFFFF, (0x78 << 24) | ac, ph * 0.65f), a);
                    sign(c, psx + 7f, cy + 10f, true, a);
                    if (live) hits.add(new Hit(btnX - 2, cy + 1, 18, 18, 13, i, 0));

                    float ry = cy + MSG_HEAD;
                    for (int r = 0; r < ml.size() && r < s.ra.length; r++) {
                        float k = sm(s.ra[r]);
                        float ar = a * k * k;
                        if (k >= 0.01f) {
                            boolean ed = editS == s && editKind == 4 && editCh == r;
                            boolean rl = live && r != s.remIdx && k > 0.9f;
                            boolean hv = rl && in(mx, my, x, ry, bw, MSG_BOX);
                            box(c, x, ry, bw, MSG_BOX, 6f, ed ? ((0x44 << 24) | ac) : (hv ? 0x2CFFFFFF : 0x22FFFFFF), ar);
                            outline(c, x, ry, bw, MSG_BOX, 6f, ed ? ((0xC8 << 24) | ac) : 0x34FFFFFF, ar);
                            String raw = ed ? buf.toString() : ml.get(r);
                            String t = raw;
                            int tc = TEXT;

                            if (raw.isEmpty()) {
                                t = new String[]{"", ".", "..", "..."}[(int) ((nowMs / 320) % 4)];
                                tc = TEXT_DIM;
                            }

                            while (tw(t) > bw - 12 && t.length() > 1) t = t.substring(1);

                            if (ed && selAll && !raw.isEmpty()) {
                                box(c, x + 5f, ry + 4f, tw(t) + 2f, 12f, 3f, (0x70 << 24) | ac, ar);
                            }

                            txt(c, t, x + 6, ry + 5.5f, tc, ar);
                            boolean mv = rl && in(mx, my, btnX - 2, ry + 1, 18, 18);
                            float msx = btnX + (r == s.minusShakeRow ? shakeX(s.minusShake) : 0f);
                            box(c, msx, ry + 3f, 14f, 14f, 5f, mv ? 0x34FFFFFF : 0x1CFFFFFF, ar);
                            outline(c, msx, ry + 3f, 14f, 14f, 5f, mv ? ((0x78 << 24) | ac) : 0x30FFFFFF, ar);
                            sign(c, msx + 7f, ry + 10f, false, ar);
                            if (rl) {
                                hits.add(new Hit(x, ry, bw, MSG_BOX, 15, i, r));
                                hits.add(new Hit(btnX - 2, ry + 1, 18, 18, 14, i, r));
                            }
                        }
                        ry += MSG_ROW * k;
                    }
                }

                case 6 -> {
                    boolean hv = live && in(mx, my, x, cy, w, 18);
                    s.hov = approach(s.hov, hv ? 1f : 0f, dtCur * 10f);

                    boolean anyOn = false;

                    for (Setting kid : s.kids) {
                        if (kid.gb.getAsBoolean()) anyOn = true;
                    }

                    s.anim = approach(s.anim, anyOn ? 1f : 0f, dtCur * 8f);

                    float ha = sm(s.hov), oa = sm(s.anim), ex = sm(s.gopen);

                    box(c, x, cy, w, 18, 6f, mix(mix(0x1CFFFFFF, 0x34FFFFFF, ha), (0x3C << 24) | ac, oa), a);
                    outline(c, x, cy, w, 18, 6f,
                            mix(mix(0x30FFFFFF, (0x78 << 24) | ac, ha * 0.65f), (0xC8 << 24) | ac, Math.max(oa * 0.6f, ex)), a);
                    txt(c, s.label, x + (w - tw(s.label)) / 2f, cy + 4.5f, mix(0xFFD6DAE0, 0xFFFFFFFF, oa), a);

                    if (live) hits.add(new Hit(x, cy, w, 18, 17, i, 0));

                    if (ex > 0.02f) {
                        float ke = a * ex * ex * ex;
                        float ky = cy + 20f;
                        boolean kl = live && ex > 0.9f;

                        for (int q = 0; q < s.kids.size(); q++) {
                            drawCheck(c, x + 4f, ky, w - 8f, s.kids.get(q), ke, kl, mx, my);

                            if (kl) hits.add(new Hit(x + 4f, ky, w - 8f, 18, 16, i, q));

                            ky += 18f;
                        }
                    }
                }

                case 7 -> {
                    boolean hv = live && in(mx, my, x, cy, w, 18);
                    s.hov = approach(s.hov, hv ? 1f : 0f, dtCur * 10f);

                    float ha = sm(s.hov);
                    int st = s.gi.getAsInt();

                    box(c, x, cy, w, 18, 6f, mix(0x1CFFFFFF, 0x34FFFFFF, ha), a);
                    outline(c, x, cy, w, 18, 6f, mix(0x30FFFFFF, (0x78 << 24) | ac, Math.max(ha * 0.65f, st == 2 ? 1f : 0f)), a);
                    txt(c, s.label, x + (w - tw(s.label)) / 2f, cy + 4.5f, TEXT, a);

                    if (live) hits.add(new Hit(x, cy, w, 18, 18, i, 0));

                    boolean sv = live && st == 1 && in(mx, my, x, cy + 20f, w, 13);
                    s.anim = approach(s.anim, sv ? 1f : 0f, dtCur * 10f);

                    String r = st == 1 ? "Ustawiono"
                            : st == 2 ? "Wybieranie" + new String[]{"", ".", "..", "..."}[(int) ((nowMs / 320) % 4)]
                            : "Nie ustawiono";

                    float rw = st == 2 ? tw("Wybieranie...") : tw(r);
                    int rc = st == 0 ? TEXT_DIM : st == 2 ? ac : mix(0xFF000000 | ac, 0xFFFFFFFF, sm(s.anim));

                    txt(c, r, x + (w - rw) / 2f, cy + 22f, rc, a);

                    if (live && st == 1) hits.add(new Hit(x, cy + 20f, w, 13, 19, i, 0));
                }

                default -> {
                    boolean ed = editS == s && editKind == 2;

                    txt(c, s.label, x + 5, cy + 1.5f, TEXT_DIM, a);
                    box(c, x, cy + 13, w, 15, 5f, ed ? ((0x44 << 24) | ac) : 0x22FFFFFF, a);
                    outline(c, x, cy + 13, w, 15, 5f, ed ? ((0xC8 << 24) | ac) : 0x34FFFFFF, a);

                    String t = ed ? buf.toString() + cursor() : s.gs.get();
                    while (tw(t) > w - 12 && t.length() > 1) t = t.substring(1);

                    txt(c, t, x + 6, cy + 16.5f, TEXT, a);

                    if (live) hits.add(new Hit(x, cy + 13, w, 15, 10, i, 0));
                }
            }

            cy += rowHeight(s) * vk;
            if (cat >= 0 && i == openColor[cat]) cy += (PICK_H + 4) * sm(colorAnim[cat]);
        }
    }

    private static String fmt(Setting s, float v) {
        return (s.dec == 0 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v)) + s.suf;
    }

    private static String editStr(Setting s) {
        float v = s.gf.get();
        return s.dec == 0 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%.1f", v);
    }

    private String cursor() { return (nowMs / 500) % 2 == 0 ? "|" : ""; }

    private void drawPicker(DrawContext c, float x, float y, Setting s, float f, boolean live) {
        if (pickSet != s) return;

        int rgb = MathHelper.hsvToRgb(pickH, pickS, pickV) & 0xFFFFFF;
        float svx = x + 58, svw = 70, svh = 52;

        box(c, x - 3, y - 3, 134, 74, 6f, 0x26000000, f);
        outline(c, x - 3, y - 3, 134, 74, 6f, 0x22FFFFFF, f);

        int px0 = R(svx), px1 = R(svx + svw), py0 = R(y), py1 = R(y + svh);
        int pw = px1 - px0;
        int n = Math.max(1, Math.min(pw, 72));

        for (int i = 0; i < n; i++) {
            int top = 0xFF000000 | (MathHelper.hsvToRgb(pickH, (i + 0.5f) / n, 1f) & 0xFFFFFF);
            c.fillGradient(px0 + i * pw / n, py0, px0 + (i + 1) * pw / n, py1, col(top, f), col(0xFF000000, f));
        }

        outline(c, svx, y, svw, svh, 0f, 0x66FFFFFF, f);

        float kx = Math.max(svx + 3, Math.min(svx + svw - 3, svx + pickS * svw));
        float ky = Math.max(y + 3, Math.min(y + svh - 3, y + (1f - pickV) * svh));

        box(c, kx - 4, ky - 4, 8, 8, 4f, 0xFFFFFFFF, f);
        box(c, kx - 2.5f, ky - 2.5f, 5, 5, 2.5f, 0xFF000000 | rgb, f);

        if (s.alpha) {
            int ax0 = R(x + 48), ax1 = R(x + 54);
            c.fill(ax0, py0, ax1, py1, col(0xFF3A3D44, f));
            c.fillGradient(ax0, py0, ax1, py1, col(0xFF000000 | rgb, f), col(0x08000000 | rgb, f));
            outline(c, x + 48, y, 6, svh, 0f, 0x66FFFFFF, f);
            box(c, x + 45.5f, y + (1f - pickA / 255f) * (svh - 4), 11, 4, 2f, 0xFFFFFFFF, f);
        }

        int hx0 = R(x), hw = R(x + 128) - hx0, hy0 = R(y + 60), hy1 = R(y + 66);
        int hn = Math.max(1, Math.min(hw, 96));

        for (int i = 0; i < hn; i++) {
            int hc = 0xFF000000 | (MathHelper.hsvToRgb((i + 0.5f) / hn, 1f, 1f) & 0xFFFFFF);
            c.fill(hx0 + i * hw / hn, hy0, hx0 + (i + 1) * hw / hn, hy1, col(hc, f));
        }

        outline(c, x, y + 60, 128, 6, 0f, 0x66FFFFFF, f);
        box(c, x + pickH * 127f - 2f, y + 58, 4, 10, 2f, 0xFFFFFFFF, f);

        String[] names = {"R", "G", "B", "A"};
        int[] vals = {(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, pickA};

        for (int k = 0; k < (s.alpha ? 4 : 3); k++) {
            float fy = y + k * 13;
            boolean ed = editS == s && editKind == 3 && editCh == k;

            txt(c, names[k], x + 1, fy + 1.5f, TEXT_DIM, f);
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
        selAll = false;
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
                float v = Math.max(s.min, Math.min(s.max, Float.parseFloat(buf.toString().replace(',', '.'))));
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
        s.sf.accept(Math.max(s.min, Math.min(s.max, v)));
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

    @Override
    public boolean mouseClicked(double mxG, double myG, int button) {
        if (closing) return true;
        commitEdit();

        double mx = mxG / fit, my = myG / fit;

        Hit hit = null;

        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);

            if (in(mx, my, h.x, h.y, h.w, h.h)) {
                hit = h;
                break;
            }
        }

        if (bindingId >= 0 && !(hit != null && hit.kind == 1 && button == 2)) bindingId = -1;

        if (hit == null) {
            if (button == 0 && BapeHackClient.logoEnabled && inLogo(mxG, myG)) {
                dragLogo = true;
                logoGrabX = (float) mxG - (LOGO_MARGIN + logoCurX);
                logoGrabY = (float) myG - (LOGO_MARGIN + logoCurY);
                return true;
            }

            if (button == 1) collapseAll();
            return true;
        }

        if (hit.kind == 20) {
            if (button == 0) {
                dragCat = hit.a;
                dragGrabX = (float) mx - (baseX0 + hit.a * (CW + GAP) + curX[hit.a]);
                dragGrabY = (float) my - (baseY0 + curY[hit.a]);
            }

            return true;
        }

        if (hit.kind == 1) {
            int id = hit.a;

            if (button == 0) {
                if (id == 8) this.close();
                else BapeHackClient.toggle(id);
            } else if (button == 1) {
                int cat = catOf(id);

                if (settings.get(id).isEmpty()) {
                    shake[id] = Util.getMeasuringTimeMs();
                } else if (openMod[cat] == id && wantOpen[cat]) {
                    collapse(cat);
                } else {
                    if (ONE_AT_A_TIME) {
                        for (int c2 = 0; c2 < 3; c2++) if (c2 != cat && wantOpen[c2]) collapse(c2);
                    }

                    if (openMod[cat] != id) openAnim[cat] = 0f;
                    openMod[cat] = id;
                    wantOpen[cat] = true;
                    openColor[cat] = -1;
                    closeChoices(id, true);
                }
            } else if (button == 2) {
                bindingId = id;
            }

            return true;
        }

        if (button != 0 || hit.mod < 0) return true;

        List<Setting> list = settings.get(hit.mod);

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
                int cat = catOf(hit.mod);

                if (openColor[cat] == hit.a) {
                    openColor[cat] = -1;
                } else {
                    openColor[cat] = hit.a;
                    openPicker(list.get(hit.a));

                    for (int c2 = 0; c2 < 3; c2++) if (c2 != cat) openColor[c2] = -1;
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
            case 12 -> list.get(hit.a).si.accept(hit.b);
            case 13 -> {
                Setting s = list.get(hit.a);
                List<String> ml = s.gl.get();
                int cnt = ml.size() - (s.remIdx >= 0 ? 1 : 0);
                if (cnt >= s.maxItems) {
                    s.plusShake = Util.getMeasuringTimeMs();
                } else {
                    ml.add("");
                    s.ra[ml.size() - 1] = 0f;
                    startEdit(4, s, ml.size() - 1, "");
                }
            }
            case 14 -> {
                Setting s = list.get(hit.a);
                List<String> ml = s.gl.get();
                int cnt = ml.size() - (s.remIdx >= 0 ? 1 : 0);
                if (cnt <= 1) {
                    s.minusShake = Util.getMeasuringTimeMs();
                    s.minusShakeRow = hit.b;
                } else if (s.remIdx < 0) {
                    s.remIdx = hit.b;
                }
            }
            case 15 -> {
                Setting s = list.get(hit.a);
                startEdit(4, s, hit.b, s.gl.get().get(hit.b));
            }
            case 16 -> {
                Setting g = list.get(hit.a);
                Setting kid = g.kids.get(hit.b);
                kid.sb.accept(!kid.gb.getAsBoolean());
            }
            case 18 -> list.get(hit.a).act.run();
            case 19 -> list.get(hit.a).act2.run();
            case 17 -> {
                Setting g = list.get(hit.a);
                boolean open = !g.gexp;

                for (Setting o : list) {
                    if (o.type == 6) o.gexp = false;
                }

                g.gexp = open;
            }
            default -> { }
        }

        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && dragLogo) {
            BapeHackClient.logoX = (float) mx - logoGrabX - LOGO_MARGIN;
            BapeHackClient.logoY = (float) my - logoGrabY - LOGO_MARGIN;
            return true;
        }

        if (button == 0 && dragCat >= 0) {
            OFF_X[dragCat] = (float) (mx / fit) - dragGrabX - (baseX0 + dragCat * (CW + GAP));
            OFF_Y[dragCat] = (float) (my / fit) - dragGrabY - baseY0;
            return true;
        }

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
        dragLogo = false;
        dragCat = -1;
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
        } else if (editKind == 4) {
            if (chr >= 32 && chr != 127 && chr != 167) {
                if (selAll) {
                    buf.setLength(0);
                    selAll = false;
                }

                if (buf.length() < 256) {
                    buf.append(chr);
                    msgSet();
                }
            }
        } else if (chr >= 32 && buf.length() < editS.maxLen) {
            buf.append(chr);
            editS.ss.accept(buf.toString());
        }

        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (editS != null) {
            boolean ctrl = Screen.hasControlDown();

            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                commitEdit();
            } else if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                editS = null;
            } else if (editKind == 4 && ctrl && keyCode == GLFW.GLFW_KEY_A) {
                selAll = buf.length() > 0;
            } else if (editKind == 4 && ctrl && keyCode == GLFW.GLFW_KEY_V) {
                if (selAll) {
                    buf.setLength(0);
                    selAll = false;
                }

                String clip = this.client.keyboard.getClipboard();

                for (int i = 0; i < clip.length() && buf.length() < 256; i++) {
                    char ch = clip.charAt(i);
                    if (ch >= 32 && ch != 127 && ch != 167) buf.append(ch);
                }

                msgSet();
            } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
                if (editKind == 4 && selAll) {
                    buf.setLength(0);
                    selAll = false;
                    msgSet();
                } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE && buf.length() > 0) {
                    buf.setLength(buf.length() - 1);
                    if (editKind == 2) editS.ss.accept(buf.toString());
                    else if (editKind == 4) msgSet();
                }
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
