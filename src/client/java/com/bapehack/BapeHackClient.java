package com.bapehack;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BapeHackClient implements ClientModInitializer {

    // moduly: 0 HideEntity, 1 AntyItemFrame, 2 NameProtect, 3 SwingThrough, 4 AutoDripstone
    public static final String[] MODULE_NAMES = {"HideEntity", "AntyItemFrame", "NameProtect", "SwingThrough", "AutoDripstone"};
    public static final int[] binds = {-1, -1, -1, -1, -1};   // kod klawisza GLFW, -1 = brak
    private static final boolean[] prevDown = new boolean[5];

    // modul HideEntity
    public static boolean hideEntityEnabled = false;
    public static boolean hideMinecarts = false;
    public static boolean noMinecartHit = false;
    public static boolean hidePaintings = false;
    public static boolean hideBanners = false;

    // modul AntyItemFrame
    public static boolean antyItemFrameEnabled = false;

    // modul NameProtect
    public static boolean nameProtectEnabled = false;
    public static String nameHide = "";
    public static String nameReplace = "";
    private static volatile Pattern namePattern;
    private static volatile String patternFor = "";

    // modul SwingThrough
    public static boolean swingThroughEnabled = false;
    public static boolean swingScan = false;

    // modul AutoDripstone
    public static boolean autoDripstoneEnabled = false;
    private static BlockPos dripTrap = null;
    private static int dripStage = 0;
    private static int dripTimer = 0;
    // opoznienie miedzy krokami (ticki), osobne dla kazdego serwera
    public static int dripDelayDefault = 2;
    public static final Map<String, Integer> dripDelays = new HashMap<>();

    public static String serverKey() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.getCurrentServerEntry() != null) return mc.getCurrentServerEntry().address.toLowerCase();
        return "singleplayer";
    }

    public static int getDripDelay() {
        return dripDelays.getOrDefault(serverKey(), dripDelayDefault);
    }

    public static void setDripDelay(int v) {
        dripDelays.put(serverKey(), Math.max(1, Math.min(20, v)));
    }
    private static BlockPos dripLast = null;
    private static BlockHitResult dripHit = null;

    // powiadomienie nad sercami: 0.5 s pelne + 0.5 s fade out
    private static final long NOTICE_HOLD_MS = 500;
    private static final long NOTICE_FADE_MS = 500;
    private static final class Notice {
        final String name;
        final boolean on;
        final long start;
        Notice(String name, boolean on, long start) {
            this.name = name;
            this.on = on;
            this.start = start;
        }
    }
    private static final List<Notice> notices = new ArrayList<>();

    private static KeyBinding menuKey;

    @Override
    public void onInitializeClient() {
        loadConfig();

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.bapehack.menu",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_CONTROL,
                "BapeHack"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new BapeHackScreen());
                }
            }

            // wlasne bindy modulow
            long handle = client.getWindow().getHandle();
            for (int i = 0; i < binds.length; i++) {
                if (binds[i] < 0) {
                    prevDown[i] = false;
                    continue;
                }
                boolean down = InputUtil.isKeyPressed(handle, binds[i]);
                if (down && !prevDown[i] && client.currentScreen == null) {
                    toggle(i);
                }
                prevDown[i] = down;
            }

            autoDripstoneTick(client);
        });

        HudRenderCallback.EVENT.register((ctx, tickCounter) -> renderNotice(ctx));

        // AntyItemFrame: nie mozna wlozyc przedmiotu do pustej ramki
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!antyItemFrameEnabled || !world.isClient()) return ActionResult.PASS;
            if (entity instanceof ItemFrameEntity frame
                    && frame.getHeldItemStack().isEmpty()
                    && !player.getStackInHand(hand).isEmpty()) {
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });

        // HideEntity: nie mozna niszczyc obrazow (atak jest blokowany)
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (hideEntityEnabled && hidePaintings && world.isClient()
                    && entity instanceof PaintingEntity) {
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });
    }

    // ---------------- AutoDripstone ----------------

    private static void sendLook(ClientPlayerEntity p, float yaw, float pitch) {
        p.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                yaw, pitch, p.isOnGround(), p.horizontalCollision));
    }

    private static void autoDripstoneTick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;

        // --- wykrywanie: czy celujesz w miejsce pod dolnym trapdoorem ---
        if (dripTrap == null) {
            if (!autoDripstoneEnabled || player == null || client.world == null
                    || client.currentScreen != null || player.isSneaking()
                    || !player.getMainHandStack().isOf(Items.POINTED_DRIPSTONE)
                    || !(client.crosshairTarget instanceof BlockHitResult hit)
                    || hit.getType() != HitResult.Type.BLOCK) {
                dripLast = null;
                return;
            }

            BlockPos hitPos = hit.getBlockPos();
            BlockState hitState = client.world.getBlockState(hitPos);
            BlockPos trap;
            BlockHitResult placeHit;
            if (hitState.getBlock() instanceof TrapdoorBlock) {
                trap = hitPos; // celujesz bezposrednio w trapdoor: stawiamy od jego spodu
                placeHit = new BlockHitResult(
                        new Vec3d(trap.getX() + 0.5, trap.getY(), trap.getZ() + 0.5),
                        Direction.DOWN, trap, false);
            } else {
                BlockPos placed = hitState.isReplaceable() ? hitPos : hitPos.offset(hit.getSide());
                trap = placed.up(); // trapdoor nad miejscem dripstone'a
                placeHit = hit;     // klikamy dokladnie tam, gdzie celujesz
            }

            BlockState ts = client.world.getBlockState(trap);
            boolean valid = ts.getBlock() instanceof TrapdoorBlock
                    && !ts.isOf(Blocks.IRON_TRAPDOOR)
                    && ts.get(TrapdoorBlock.HALF) == BlockHalf.BOTTOM;
            if (!valid) {
                dripLast = null;
                return;
            }
            if (trap.equals(dripLast)) return; // juz odpalone dla tego miejsca

            dripTrap = trap;
            dripHit = placeHit;
            dripLast = trap;
            dripStage = 0;
            dripTimer = 1;
            return;
        }

        // --- wykonywanie sekwencji ---
        if (!autoDripstoneEnabled || player == null || client.world == null
                || client.interactionManager == null || client.currentScreen != null
                || player.isSneaking()) {
            if (player != null && dripStage >= 3) sendLook(player, player.getYaw(), player.getPitch());
            dripTrap = null;
            dripHit = null;
            dripStage = 0;
            return;
        }
        if (--dripTimer > 0) return;

        BlockHitResult onTrap = new BlockHitResult(
                new Vec3d(dripTrap.getX() + 0.5, dripTrap.getY() + 0.5, dripTrap.getZ() + 0.5),
                Direction.UP, dripTrap, false);

        switch (dripStage) {
            case 0 -> {
                // postaw dripstone pod trapdoorem
                client.interactionManager.interactBlock(player, Hand.MAIN_HAND, dripHit);
                player.swingHand(Hand.MAIN_HAND);
                dripStage = 1;
                dripTimer = getDripDelay();
            }
            case 1 -> {
                Vec3d eye = player.getEyePos();
                double dx = dripTrap.getX() + 0.5 - eye.x;
                double dy = dripTrap.getY() + 0.5 - eye.y;
                double dz = dripTrap.getZ() + 0.5 - eye.z;
                float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
                float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                sendLook(player, yaw, pitch);
                client.interactionManager.interactBlock(player, Hand.MAIN_HAND, onTrap); // otworz
                dripStage = 2;
                dripTimer = getDripDelay();
            }
            case 2 -> {
                client.interactionManager.interactBlock(player, Hand.MAIN_HAND, onTrap); // zamknij
                dripStage = 3;
                dripTimer = getDripDelay();
            }
            default -> {
                sendLook(player, player.getYaw(), player.getPitch()); // wroc glowa
                dripTrap = null;
                dripHit = null;
                dripStage = 0;
            }
        }
    }

    // ---------------- moduly ----------------

    public static boolean isEnabled(int id) {
        return switch (id) {
            case 0 -> hideEntityEnabled;
            case 1 -> antyItemFrameEnabled;
            case 2 -> nameProtectEnabled;
            case 3 -> swingThroughEnabled;
            default -> autoDripstoneEnabled;
        };
    }

    public static void toggle(int id) {
        boolean now = !isEnabled(id);
        switch (id) {
            case 0 -> hideEntityEnabled = now;
            case 1 -> antyItemFrameEnabled = now;
            case 2 -> nameProtectEnabled = now;
            case 3 -> swingThroughEnabled = now;
            default -> autoDripstoneEnabled = now;
        }
        notices.add(new Notice(MODULE_NAMES[id], now, Util.getMeasuringTimeMs()));
        if (notices.size() > 8) notices.remove(0);
    }

    public static String keyName(int code) {
        return InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
    }

    // ---------------- powiadomienie ----------------

    private static void renderNotice(DrawContext ctx) {
        if (notices.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;

        long now = Util.getMeasuringTimeMs();
        notices.removeIf(n -> now - n.start >= NOTICE_HOLD_MS + NOTICE_FADE_MS);

        int baseY = ctx.getScaledWindowHeight() - 72; // nad sercami
        int count = notices.size();
        for (int i = 0; i < count; i++) {
            Notice n = notices.get(i);
            long age = now - n.start;

            int a = 255;
            if (age > NOTICE_HOLD_MS) {
                a = (int) (255 * (1.0f - (age - NOTICE_HOLD_MS) / (float) NOTICE_FADE_MS));
            }
            if (a < 12) continue; // vanilla traktuje bardzo male alfa jako pelne krycie

            int white = (a << 24) | 0xFFFFFF;
            int state = (a << 24) | (n.on ? 0x55FF55 : 0xFF5555);

            String left = n.name + " - ";
            String right = n.on ? "ON" : "OFF";
            int total = mc.textRenderer.getWidth(left) + mc.textRenderer.getWidth(right);
            int x = (ctx.getScaledWindowWidth() - total) / 2;
            int y = baseY - (count - 1 - i) * 11; // najnowsze na dole, starsze wyzej

            ctx.drawTextWithShadow(mc.textRenderer, left, x, y, white);
            ctx.drawTextWithShadow(mc.textRenderer, right, x + mc.textRenderer.getWidth(left), y, state);
        }
    }

    // ---------------- SwingThrough ----------------

    private static boolean holdsWeapon() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null
                && (mc.player.getMainHandStack().isIn(ItemTags.SWORDS)
                || mc.player.getMainHandStack().isIn(ItemTags.AXES));
    }

    // flaga "pomijaj bloki w raycascie celowania"
    public static void updateSwingScan() {
        swingScan = (swingThroughEnabled && holdsWeapon())
                || (hideEntityEnabled && hideBanners);
    }

    public static boolean isSwingBlock(BlockState s) {
        // banery: tylko HideEntity + Ukryj Banery, niezaleznie od SwingThrough
        if (hideEntityEnabled && hideBanners
                && s.getBlock() instanceof net.minecraft.block.AbstractBannerBlock) {
            return true;
        }
        // web i trawa: tylko SwingThrough z mieczem/siekiera
        if (swingThroughEnabled && holdsWeapon()) {
            return s.isOf(Blocks.COBWEB) || s.isOf(Blocks.SHORT_GRASS) || s.isOf(Blocks.TALL_GRASS)
                    || s.isOf(Blocks.FERN) || s.isOf(Blocks.LARGE_FERN);
        }
        return false;
    }

    // ---------------- NameProtect ----------------

    public static String protectNames(String s) {
        if (!nameProtectEnabled || s == null) return s;
        String hide = nameHide;
        if (hide.isEmpty() || s.length() < hide.length()) return s;

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.currentScreen instanceof BapeHackScreen) return s;

        Pattern p = namePattern;
        if (p == null || !hide.equals(patternFor)) {
            p = Pattern.compile(Pattern.quote(hide), Pattern.CASE_INSENSITIVE);
            namePattern = p;
            patternFor = hide;
        }
        return p.matcher(s).replaceAll(Matcher.quoteReplacement(nameReplace));
    }

    // ---------------- config (plik) ----------------

    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("bapehack.properties");
    }

    public static void saveConfig() {
        Properties p = new Properties();
        p.setProperty("hideEntityEnabled", String.valueOf(hideEntityEnabled));
        p.setProperty("hideMinecarts", String.valueOf(hideMinecarts));
        p.setProperty("noMinecartHit", String.valueOf(noMinecartHit));
        p.setProperty("hidePaintings", String.valueOf(hidePaintings));
        p.setProperty("hideBanners", String.valueOf(hideBanners));
        p.setProperty("antyItemFrameEnabled", String.valueOf(antyItemFrameEnabled));
        p.setProperty("nameProtectEnabled", String.valueOf(nameProtectEnabled));
        p.setProperty("nameHide", nameHide);
        p.setProperty("nameReplace", nameReplace);
        p.setProperty("swingThroughEnabled", String.valueOf(swingThroughEnabled));
        p.setProperty("autoDripstoneEnabled", String.valueOf(autoDripstoneEnabled));
        p.setProperty("dripDelayDefault", String.valueOf(dripDelayDefault));
        for (Map.Entry<String, Integer> e : dripDelays.entrySet()) {
            p.setProperty("dripDelay." + e.getKey(), String.valueOf(e.getValue()));
        }
        for (int i = 0; i < binds.length; i++) {
            p.setProperty("bind" + i, String.valueOf(binds[i]));
        }
        try (OutputStream out = Files.newOutputStream(configPath())) {
            p.store(out, "BapeHack");
        } catch (IOException ignored) {
        }
    }

    private static void loadConfig() {
        Path path = configPath();
        if (!Files.exists(path)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            p.load(in);
        } catch (IOException e) {
            return;
        }
        hideEntityEnabled = Boolean.parseBoolean(p.getProperty("hideEntityEnabled",
                p.getProperty("hideCartEnabled", "false")).trim());
        hideMinecarts = Boolean.parseBoolean(p.getProperty("hideMinecarts", "false").trim());
        noMinecartHit = Boolean.parseBoolean(p.getProperty("noMinecartHit", "false").trim());
        hidePaintings = Boolean.parseBoolean(p.getProperty("hidePaintings", "false").trim());
        hideBanners = Boolean.parseBoolean(p.getProperty("hideBanners", "false").trim());
        antyItemFrameEnabled = Boolean.parseBoolean(p.getProperty("antyItemFrameEnabled", "false").trim());
        nameProtectEnabled = Boolean.parseBoolean(p.getProperty("nameProtectEnabled", "false").trim());
        nameHide = p.getProperty("nameHide", "");
        nameReplace = p.getProperty("nameReplace", "");
        swingThroughEnabled = Boolean.parseBoolean(p.getProperty("swingThroughEnabled", "false").trim());
        autoDripstoneEnabled = Boolean.parseBoolean(p.getProperty("autoDripstoneEnabled", "false").trim());
        try {
            dripDelayDefault = Math.max(1, Math.min(20, Integer.parseInt(p.getProperty("dripDelayDefault", "2").trim())));
        } catch (NumberFormatException ignored) {
        }
        for (String key : p.stringPropertyNames()) {
            if (key.startsWith("dripDelay.")) {
                try {
                    dripDelays.put(key.substring("dripDelay.".length()),
                            Math.max(1, Math.min(20, Integer.parseInt(p.getProperty(key).trim()))));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        for (int i = 0; i < binds.length; i++) {
            try {
                binds[i] = Integer.parseInt(p.getProperty("bind" + i, "-1").trim());
            } catch (NumberFormatException e) {
                binds[i] = -1;
            }
        }
    }
}
