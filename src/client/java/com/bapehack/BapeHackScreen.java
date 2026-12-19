package com.bapehack;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

public class BapeHackScreen extends Screen {

    private static final String[] CAT = {"PvP", "Visual", "Utility"};
    private static final int[][] CATMODS = {{3, 4, 5}, {0, 6, 8}, {2, 7, 1}};

    private static final int CW = 140, GAP = 8, HEAD = 26, CARD_H = 20, STEP = 23;
    private static final int PICK_H = 72;
    private static final int TEXT = 0xE6E6E6, TEXT_DIM = 0x8A8F98;
    private static final int PANEL_BG = 0xD0101419, CARD = 0xC81A1D22, CARD_HOVER = 0xC826292F;

    // ---------- ustawienia ----------
    private static final class Setting {
        int type; // 0 check, 1 slider, 2 color, 3 text
        String label;
        BooleanSupplier gb; Consumer<Boolean> sb;
        Supplier<Float> gf; Consumer<Float> sf; float min, max, step;
        IntSupplier gc; IntConsumer sc; boolean alpha;
        Supplier<String> gs; Consumer<String> ss; int maxLen;

        static Setting check(String l, BooleanSupplier g, Consumer<Boolean> s) {
            Setting x = new Setting(); x.type = 0; x.label = l; x.gb = g; x.sb = s; return x;
        }
        static Setting slider(String l, float min, float max, float step, Supplier<Float> g, Consumer<Float> s) {
            Setting x = new Setting(); x.type = 1; x.label = l; x.min = min; x.max = max; x.step = step; x.gf = g; x.sf = s; return x;
        }
        static Setting color(String l, boolean alpha, IntSupplier g, IntConsumer s) {
            Setting x = new Setting(); x.type = 2; x.label = l; x.alpha = alpha; x.gc = g; x.sc = s; return x;
        }
        static Setting text(String l, int maxLen, Supplier<String> g, Consumer<String> s) {
            Setting x = new Setting(); x.type = 3; x.label = l; x.maxLen = maxLen; x.gs = g; x.ss = s; return x;
        }
    }

    private static final class Hit {
        final int x, y, w, h, kind, a, b;
        Hit(int x, int y, int w, int h, int kind, int a, int b) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.kind = kind; this.a = a; this.b = b;
        }
    }

    private final List<List<Setting>> settings = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();

    // ---------- stan ----------
    private float ga = 0f;
    private boolean closing = false;
    private long animStart = Util.getMeasuringTimeMs();
    private long lastFrame = animStart;
    private long nowMs = animStart;

    private int openMod = -1;
    private boolean wantOpen = false;
    private float openAnim = 0f;
    private int openColor = -1;
    private float colorAnim = 0f;

    private int bindingId = -1;
    private int flashId = -1;
    private long flashUntil = 0;
    private final float[] slide = new float[9];
    private final long[] shake = new long[9];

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
        for (int i = 0; i < 9; i++) settings.add(new ArrayList<>());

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
    }

    // ---------- pomocnicze ----------
    private int acc() { return BapeHackClient.guiColor & 0xFFFFFF; }
    private static float sm(float t) { t = Math.max(0f, Math.min(1f, t)); return t * t * (3 - 2 * t); }
    private static float approach(float v, float target, float step) {
        return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
    }
    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    private static double clamp01(double v) { return Math.max(0.0, Math.min(1.0, v)); }

    private int col(int argb, float f) {
        int a = (int) (((argb >>> 24) & 255) * f * ga);
        a = Math.max(0, Math.min(255, a));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    private void txt(DrawContext c, String s, int x, int y, int rgb, float f) {
        int a = (int) (255 * f * ga);
        if (a < 8) return;
        c.drawText(this.textRenderer, s, x, y, (Math.min(a, 255) << 24) | (rgb & 0xFFFFFF), false);
    }

    private static void rrect(DrawContext c, int x, int y, int w, int h, int r, int col) {
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, col);
            c.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, col);
        }
        if (h - 2 * r > 0) c.fill(x, y + r, x + w, y + h - r, col);
    }

    private void rr(DrawContext c, int x, int y, int w, int h, int r, int argb, float f) {
        rrect(c, x, y, w, h, r, col(argb, f));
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
        return switch (type) { case 0 -> 20; case 1 -> 32; case 2 -> 20; default -> 34; };
    }

    private int settingsHeight(int mod) {
        List<Setting> l = settings.get(mod);
        int sh = 0;
        for (int i = 0; i < l.size(); i++) {
            sh += rowH(l.get(i).type);
            if (i == openColor) sh += Math.round((PICK_H + 4) * sm(colorAnim));
        }
        return sh;
    }

    private boolean hasSettings(int id) { return !settings.get(id).isEmpty(); }
    private static boolean contains(int[] a, int v) { for (int x : a) if (x == v) return true; return false; }

    // ---------- animacje ----------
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

        boolean alt = InputUtil.isKeyPressed(this.client.getWindow().getHandle(), GLFW.GLFW_KEY_LEFT_ALT);
        for (int i = 0; i < 9; i++) {
            boolean t = bindingId == i
                    || (flashId == i && now < flashUntil)
                    || (alt && BapeHackClient.binds[i] >= 0);
            slide[i] = approach(slide[i], t ? 1f : 0f, dt * 7f);
        }
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        long now = Util.getMeasuringTimeMs();
        nowMs = now;
        float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
        lastFrame = now;
        updateAnims(dt, now);

        super.render(c, mx, my, delta);
        hits.clear();

        if (closing && ga <= 0f) {
            super.close();
            return;
        }

        int totalW = 3 * CW + 2 * GAP;
        int x0 = (this.width - totalW) / 2;
        int y0 = this.height / 2 - 75;

        for (int ci = 0; ci < 3; ci++) {
            int colX = x0 + ci * (CW + GAP);
            int[] mods = CATMODS[ci];
            boolean hasOpen = openMod >= 0 && contains(mods, openMod);
            float a = hasOpen ? sm(openAnim) : 0f;

            int baseH = HEAD + 3 * STEP + 3;
            int h = baseH;
            if (hasOpen) {
                int openH = HEAD + STEP + 2 + settingsHeight(openMod) + 4;
                h = Math.round(baseH + (openH - baseH) * a);
            }

            // panel
            int ac = acc();
            rr(c, colX, y0, CW, h, 8, (0x55 << 24) | ac, 1f);
            rr(c, colX + 1, y0 + 1, CW - 2, h - 2, 7, PANEL_BG, 1f);
            c.fillGradient(colX + 4, y0 + 3, colX + CW - 4, y0 + HEAD - 5, col((0x38 << 24) | ac, 1f), col(ac, 1f));

            int ha = (int) (255 * ga);
            if (ha >= 8) {
                int tw = this.textRenderer.getWidth(CAT[ci]);
                c.drawText(this.textRenderer, CAT[ci], colX + (CW - tw) / 2, y0 + 8, (ha << 24) | ac, true);
            }
            c.fill(colX + 8, y0 + HEAD - 5, colX + CW - 8, y0 + HEAD - 4, col((0x55 << 24) | ac, 1f));

            for (int k = 0; k < 3; k++) {
                int id = mods[k];
                boolean sel = hasOpen && id == openMod;
                float f = hasOpen ? (sel ? 1f : 1f - a) : 1f;
                int cy = y0 + HEAD + k * STEP;
                if (sel) cy = Math.round(cy + ((y0 + HEAD) - cy) * a);
                if (f > 0.02f) card(c, colX + 6, cy, CW - 12, id, f, mx, my);
            }
            if (hasOpen && a > 0.02f) {
                drawSettings(c, colX + 6, y0 + HEAD + STEP + 2, CW - 12, openMod, a, mx, my);
            }
        }
    }

    private void card(DrawContext c, int x, int y, int w, int id, float f, int mx, int my) {
        boolean live = f > 0.6f;
        boolean on = id == 8 || BapeHackClient.isEnabled(id);
        boolean hov = live && in(mx, my, x, y, w, CARD_H);
        int ac = acc();

        int sx = 0;
        long st = shake[id];
        if (st > 0 && nowMs - st < 350) {
            float t = (nowMs - st) / 350f;
            sx = Math.round((float) Math.sin(t * 40) * (1f - t) * 4f);
        }

        if (on) rr(c, x, y, w, CARD_H, 5, ((hov ? 0xE0 : 0xBE) << 24) | ac, f);
        else rr(c, x, y, w, CARD_H, 5, hov ? CARD_HOVER : CARD, f);

        String name = BapeHackClient.MODULE_NAMES[id];
        int tw = this.textRenderer.getWidth(name);
        float s = sm(slide[id]);
        int centerX = x + (w - tw) / 2;
        int leftX = x + 8;
        int tx = Math.round(centerX + (leftX - centerX) * s) + sx;
        txt(c, name, tx, y + 6, on ? 0xFFFFFF : TEXT, f);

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
                txt(c, right, x + w - 8 - this.textRenderer.getWidth(right), y + 6, on ? 0xFFFFFF : TEXT_DIM, f * s);
            }
        }
        if (live) hits.add(new Hit(x, y, w, CARD_H, 1, id, 0));
    }

    private void drawSettings(DrawContext c, int x, int y, int w, int mod, float a, int mx, int my) {
        List<Setting> list = settings.get(mod);
        boolean live = a > 0.6f;
        int ac = acc();
        int cy = y;

        for (int i = 0; i < list.size(); i++) {
            Setting s = list.get(i);
            switch (s.type) {
                case 0 -> {
                    boolean on = s.gb.getAsBoolean();
                    if (live && in(mx, my, x, cy, w, 18)) rr(c, x, cy, w, 18, 4, 0x28FFFFFF, a);
                    txt(c, s.label, x + 4, cy + 5, TEXT, a);
                    int bx = x + w - 18, by = cy + 3;
                    if (on) {
                        rr(c, bx, by, 12, 12, 3, 0xFF000000 | ac, a);
                        int wh = col(0xFFFFFFFF, a);
                        int[][] pts = {{2, 6}, {3, 7}, {4, 8}, {5, 7}, {6, 6}, {7, 5}, {8, 4}};
                        for (int[] p : pts) c.fill(bx + p[0], by + p[1], bx + p[0] + 2, by + p[1] + 1, wh);
                    } else {
                        rr(c, bx, by, 12, 12, 3, 0x70FFFFFF, a);
                        rr(c, bx + 1, by + 1, 10, 10, 2, 0xFF16181D, a);
                    }
                    if (live) hits.add(new Hit(x, cy, w, 18, 2, i, 0));
                }
                case 1 -> {
                    float v = s.gf.get();
                    txt(c, s.label + ":", x + 4, cy + 2, TEXT, a);
                    int bx = x + w - 40, by = cy;
                    boolean ed = editS == s && editKind == 1;
                    rr(c, bx, by, 38, 12, 4, ed ? ((0x60 << 24) | ac) : 0x38FFFFFF, a);
                    String vs = ed ? buf + cursor() : String.format(Locale.ROOT, "%.1f", v);
                    txt(c, vs, bx + (38 - this.textRenderer.getWidth(vs)) / 2, by + 2, TEXT, a);
                    int tx = x + 4, ty = cy + 21, tw = w - 8;
                    float frac = (v - s.min) / (s.max - s.min);
                    frac = Math.max(0f, Math.min(1f, frac));
                    int fw = Math.round(tw * frac);
                    rr(c, tx, ty, tw, 3, 1, 0x44FFFFFF, a);
                    rr(c, tx, ty, Math.max(2, fw), 3, 1, 0xFF000000 | ac, a);
                    rr(c, tx + fw - 3, ty - 2, 7, 7, 3, 0xFFFFFFFF, a);
                    if (live) {
                        hits.add(new Hit(bx, by, 38, 12, 4, i, 0));
                        hits.add(new Hit(tx - 2, ty - 6, tw + 4, 14, 3, i, 0));
                    }
                }
                case 2 -> {
                    int argb = s.gc.getAsInt();
                    txt(c, s.label + ":", x + 4, cy + 5, TEXT, a);
                    int sx = x + w - 32, sy = cy + 3;
                    rr(c, sx, sy, 28, 12, 3, 0x90FFFFFF, a);
                    int shown = s.alpha ? argb : (0xFF000000 | argb);
                    rr(c, sx + 1, sy + 1, 26, 10, 2, 0xFF2A2D33, a);
                    rr(c, sx + 1, sy + 1, 26, 10, 2, shown, a);
                    if (live) hits.add(new Hit(x, cy, w, 18, 5, i, 0));
                    if (i == openColor && colorAnim > 0.02f) {
                        drawPicker(c, x, cy + 22, s, a * colorAnim, live && colorAnim > 0.9f);
                    }
                }
                default -> {
                    txt(c, s.label, x + 4, cy + 2, TEXT_DIM, a);
                    boolean ed = editS == s && editKind == 2;
                    rr(c, x, cy + 13, w, 14, 4, ed ? ((0x50 << 24) | ac) : 0x30FFFFFF, a);
                    String t = ed ? buf.toString() + cursor() : s.gs.get();
                    while (this.textRenderer.getWidth(t) > w - 10 && t.length() > 1) t = t.substring(1);
                    txt(c, t, x + 5, cy + 16, TEXT, a);
                    if (live) hits.add(new Hit(x, cy + 13, w, 14, 10, i, 0));
                }
            }
            cy += rowH(s.type);
            if (i == openColor) cy += Math.round((PICK_H + 4) * sm(colorAnim));
        }
    }

    private String cursor() { return (nowMs / 500) % 2 == 0 ? "|" : ""; }

    private void drawPicker(DrawContext c, int x, int y, Setting s, float f, boolean live) {
        if (pickSet != s) return;
        int rgb = MathHelper.hsvToRgb(pickH, pickS, pickV) & 0xFFFFFF;
        int svx = x + 58, svw = 70, svh = 52;

        // kwadrat nasycenie / jasnosc
        for (int i = 0; i < svw; i++) {
            int top = 0xFF000000 | (MathHelper.hsvToRgb(pickH, i / (float) (svw - 1), 1f) & 0xFFFFFF);
            c.fillGradient(svx + i, y, svx + i + 1, y + svh, col(top, f), col(0xFF000000, f));
        }
        int mx = svx + Math.round(pickS * (svw - 1));
        int my = y + Math.round((1f - pickV) * (svh - 1));
        c.fill(mx - 3, my - 3, mx + 4, my + 4, col(0xFFFFFFFF, f));
        c.fill(mx - 2, my - 2, mx + 3, my + 3, col(0xFF000000 | rgb, f));

        // pasek alfa (pionowy)
        if (s.alpha) {
            c.fill(x + 48, y, x + 54, y + svh, col(0xFF404040, f));
            c.fillGradient(x + 48, y, x + 54, y + svh, col(0xFF000000 | rgb, f), col(0x08000000 | rgb, f));
            int ay = y + Math.round((1f - pickA / 255f) * (svh - 2));
            c.fill(x + 46, ay, x + 56, ay + 2, col(0xFFFFFFFF, f));
        }

        // pasek odcienia (poziomy)
        for (int i = 0; i < 128; i++) {
            c.fill(x + i, y + 60, x + i + 1, y + 66, col(0xFF000000 | (MathHelper.hsvToRgb(i / 128f, 1f, 1f) & 0xFFFFFF), f));
        }
        int hx = x + Math.round(pickH * 127);
        c.fill(hx - 1, y + 58, hx + 2, y + 68, col(0xFFFFFFFF, f));

        // pola R G B A
        String[] names = {"R", "G", "B", "A"};
        int[] vals = {(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, pickA};
        for (int k = 0; k < 4; k++) {
            if (k == 3 && !s.alpha) break;
            int fy = y + k * 13;
            txt(c, names[k], x, fy + 2, TEXT_DIM, f);
            boolean ed = editS == s && editKind == 3 && editCh == k;
            rr(c, x + 9, fy, 34, 11, 3, ed ? ((0x60 << 24) | acc()) : 0x38FFFFFF, f);
            String v = ed ? buf + cursor() : String.valueOf(vals[k]);
            txt(c, v, x + 9 + (34 - this.textRenderer.getWidth(v)) / 2, fy + 2, TEXT, f);
            if (live) hits.add(new Hit(x + 9, fy, 34, 11, 9, k, 0));
        }
        if (live) {
            if (s.alpha) hits.add(new Hit(x + 46, y, 10, svh, 8, 0, 0));
            hits.add(new Hit(svx, y, svw, svh, 6, 0, 0));
            hits.add(new Hit(x, y + 58, 128, 10, 7, 0, 0));
        }
    }

    // ---------- picker / edycja ----------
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
                pickS = (float) clamp01((mx - h.x) / (h.w - 1.0));
                pickV = (float) (1.0 - clamp01((my - h.y) / (h.h - 1.0)));
            }
            case 7 -> pickH = (float) Math.min(0.999, clamp01((mx - h.x) / (h.w - 1.0)));
            case 8 -> pickA = Math.max(4, (int) Math.round((1.0 - clamp01((my - h.y) / (h.h - 1.0))) * 255));
            default -> { return; }
        }
        applyPick();
    }

    // ---------- wejscie ----------
    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (closing) return true;
        commitEdit();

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
                startEdit(1, s, 0, String.format(Locale.ROOT, "%.1f", s.gf.get()));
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
            default -> { }
        }
        return true;
    }

    private void collapse() {
        wantOpen = false;
        openColor = -1;
        editS = null;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (button == 0 && dragKind != 0) {
            if (dragKind == 3 && dragSet != null) sliderTo(dragSet, dragHit, mx);
            else dragPicker(mx, my);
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
