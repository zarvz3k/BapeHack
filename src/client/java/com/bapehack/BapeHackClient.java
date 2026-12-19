package com.bapehack;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DecoratedPotBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BapeHackClient implements ClientModInitializer {

    // moduly: 0 HideEntity, 1 AntySteal, 2 NameProtect, 3 SwingThrough, 4 AutoDripstone, 5 AntyKostka, 6 PearlTracker, 7 ArmorHover, 8 ClickGui, 9 AutoZmianka
    public static final String[] MODULE_NAMES = {
            "HideEntity", "AntySteal", "NameProtect", "SwingThrough",
            "AutoDripstone", "AntyKostka", "PearlTracker", "ArmorHover", "ClickGui", "AutoZmianka"
    };
    public static final int[] binds = {
            -1, -1, -1, -1, -1, -1, -1, -1, GLFW.GLFW_KEY_RIGHT_CONTROL, -1
    }; // kod klawisza GLFW, -1 = brak
    private static final boolean[] prevDown = new boolean[10];
    private static boolean prevMenuDown = false;

    // modul HideEntity
    public static boolean hideEntityEnabled = false;
    public static boolean hideMinecarts = false;
    public static boolean noMinecartHit = false;
    public static boolean hidePaintings = false;
    public static boolean hideBanners = false;

    // modul AntySteal (zachowana nazwa pola dla kompatybilnosci configu)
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
    private static BlockPos dripLast = null;
    private static BlockHitResult dripHit = null;

    // opoznienie miedzy krokami (ticki), osobne dla kazdego serwera
    public static int dripDelayDefault = 2;
    public static final Map<String, Integer> dripDelays = new HashMap<>();

    // modul AntyKostka
    public static boolean antyKostkaEnabled = false;
    private static ItemStack[] hotbarSnap = null;
    private static final int ANTY_KOSTKA_MIN = 3; // zawsze 3 zmiany slotow

    // modul PearlTracker
    public static boolean pearlTrackerEnabled = false;
    public static int pearlColor = 0xC8FF1A1A;   // ARGB
    public static float pearlThickness = 3;      // 1-9
    public static float pearlDuration = 15;      // sekundy

    // modul ClickGui
    public static int guiColor = 0xFF00EAFF;     // kolor akcentu menu

    // modul AutoZmianka
    public static boolean autoZmiankaEnabled = false;
    public static int zmiankaMode = 0;           // 0 = Opis, 1 = Chat
    public static int zmiankaPercent = 0;        // 0-60
    public static int zmiankaRate = 20;          // 1-20 klikniec na sekunde (20 = co tick)
    private static long zmLastClick = 0;

    private enum ZmState { IDLE, READY, WAIT, DONE }

    private static final long ZM_TIMEOUT_MS = 2500;

    // "Dodatkowe obrazenia 15%", "... -30%", "... +5,5%" (znak minus rowniez unicode)
    private static final Pattern ZM_BONUS = Pattern.compile(
            "dodatkowe\\s+obra[\\u017cz]enia\\s*:?\\s*([+\\-\\u2212\\u2013]?)\\s*(\\d+(?:[.,]\\d+)?)\\s*%");

    private static ZmState zmState = ZmState.IDLE;
    private static int zmSlotId = -1;
    private static long zmSince = 0;
    private static ItemStack zmClickedRef = null;
    private static int zmChatSerial = 0;
    private static int zmSentSerial = 0;
    private static double zmChatValue = Double.NaN;

    // cache parsowania: lore czytamy tylko raz na kazdy nowy obiekt ItemStack
    private static ItemStack zmParsedRef = null;
    private static boolean zmParsedTarget = false;
    private static double zmParsedValue = Double.NaN;


    private static final class Trail {
        final List<Vec3d> pts = new ArrayList<>();
        final long start = Util.getMeasuringTimeMs();
    }

    private static final Map<Integer, Trail> activeTrails = new HashMap<>();
    private static final List<Trail> allTrails = new ArrayList<>();

    // modul ArmorHover
    public static boolean armorHoverEnabled = false;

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

    @Override
    public void onInitializeClient() {
        loadConfig();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            long handle = client.getWindow().getHandle();

            // menu: klawisz z modulu ClickGui (wlasny bind, poza Keybinds)
            int menuKey = binds[8] >= 0 ? binds[8] : GLFW.GLFW_KEY_RIGHT_CONTROL;
            boolean menuDown = InputUtil.isKeyPressed(handle, menuKey);

            if (menuDown && !prevMenuDown && client.currentScreen == null && client.player != null) {
                client.setScreen(new BapeHackScreen());
            }

            prevMenuDown = menuDown;

            // wlasne bindy modulow
            for (int i = 0; i < binds.length; i++) {
                if (i == 8) continue;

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
            antyKostkaTick(client);
            pearlTick(client);
            autoZmiankaTick(client);
        });

        // AutoZmianka: dodatkowe wywolanie po kazdej klatce ekranu kontenera,
        // zeby reakcja na odpowiedz serwera nie czekala na kolejny tick
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof HandledScreen<?>) {
                ScreenEvents.afterRender(screen).register(
                        (s, ctx, mx, my, d) -> autoZmiankaTick(client)
                );
            }
        });

        // AutoZmianka: tryb Chat (tylko wiadomosci systemowe)
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay) autoZmiankaChat(msg);
        });

        HudRenderCallback.EVENT.register((ctx, tickCounter) -> renderNotice(ctx));
        WorldRenderEvents.LAST.register(BapeHackClient::renderTrails);

        // AntySteal: nie mozna wlozyc przedmiotu do pustej ramki
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!antyItemFrameEnabled || !world.isClient()) return ActionResult.PASS;

            if (entity instanceof ItemFrameEntity frame
                    && frame.getHeldItemStack().isEmpty()
                    && !player.getStackInHand(hand).isEmpty()) {
                return ActionResult.FAIL;
            }

            return ActionResult.PASS;
        });

        // AntySteal: nie mozna wkladac przedmiotow do dzbankow (decorated pot)
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!antyItemFrameEnabled || !world.isClient() || player.isSneaking()) {
                return ActionResult.PASS;
            }

            if (world.getBlockState(hit.getBlockPos()).getBlock() instanceof DecoratedPotBlock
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

    // ---------------- AutoZmianka ----------------

    /** Zwraca wartosc procentowa (ze znakiem) albo NaN, gdy w tekscie nie ma dodatkowych obrazen. */
    private static double zmParseBonus(String lower) {
        if (lower.indexOf('%') < 0) return Double.NaN;

        Matcher m = ZM_BONUS.matcher(lower);
        if (!m.find()) return Double.NaN;

        try {
            double v = Double.parseDouble(m.group(2).replace(',', '.'));
            return m.group(1).isEmpty() || m.group(1).equals("+") ? v : -v;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Wartosci ujemne nigdy nie spelniaja progu. */
    private static boolean zmSatisfied(double v, double req) {
        return !Double.isNaN(v) && v >= 0 && v >= req;
    }

    private static boolean zmInspect(ItemStack st) {
        if (st.isEmpty()) return false;
        if (st == zmParsedRef) return zmParsedTarget;

        zmParsedRef = st;
        zmParsedTarget = false;
        zmParsedValue = Double.NaN;

        boolean zmianka = st.getName().getString().toLowerCase(Locale.ROOT).contains("zaczaruj przedmiot");

        LoreComponent lore = st.get(DataComponentTypes.LORE);

        if (lore != null) {
            for (Text line : lore.lines()) {
                String l = line.getString().toLowerCase(Locale.ROOT);

                if (l.contains("kliknij aby zaczarowa")) zmianka = true;

                if (Double.isNaN(zmParsedValue)) zmParsedValue = zmParseBonus(l);
            }
        }

        // tylko "Zaczaruj przedmiot", i tylko gdy w lore jest linia o dodatkowych obrazeniach
        zmParsedTarget = zmianka && !Double.isNaN(zmParsedValue);
        return zmParsedTarget;
    }

    /** Wywolywane dla wiadomosci systemowych (ClientReceiveMessageEvents.GAME). */
    private static void autoZmiankaChat(Text msg) {
        if (zmState != ZmState.WAIT || zmiankaMode != 1) return;

        double v = zmParseBonus(msg.getString().toLowerCase(Locale.ROOT));
        if (Double.isNaN(v)) return;

        zmChatValue = v;
        zmChatSerial++;
    }

    private static Slot zmFocused(MinecraftClient mc, HandledScreen<?> hs) {
        int bgH = hs instanceof GenericContainerScreen g
                ? 114 + g.getScreenHandler().getRows() * 18
                : 166;

        int left = (hs.width - 176) / 2;
        int top = (hs.height - bgH) / 2;

        double mx = mc.mouse.getX() * hs.width / (double) mc.getWindow().getWidth();
        double my = mc.mouse.getY() * hs.height / (double) mc.getWindow().getHeight();

        for (Slot s : hs.getScreenHandler().slots) {
            if (!s.isEnabled()) continue;

            if (mx >= left + s.x - 1 && mx < left + s.x + 17
                    && my >= top + s.y - 1 && my < top + s.y + 17) {
                return s;
            }
        }

        return null;
    }

    private static void zmReset() {
        zmState = ZmState.IDLE;
        zmSlotId = -1;
        zmClickedRef = null;
        zmChatValue = Double.NaN;
    }

    private static String zmTrim(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    private static void zmFinish(ClientPlayerEntity p, double v) {
        zmState = ZmState.DONE;
        p.sendMessage(Text.literal("§b[AutoZmianka] §fOsiagnieto §a" + zmTrim(v) + "%"), true);
    }

    private static void zmTimeout(ClientPlayerEntity p) {
        zmState = ZmState.DONE;
        p.sendMessage(Text.literal("§b[AutoZmianka] §cBrak odpowiedzi serwera - zatrzymano"), true);
    }

    /**
     * Maszyna stanow bez sztucznych opoznien: kolejny klik idzie dopiero, gdy serwer odesle nowy stan
     * przedmiotu (tryb Opis) albo wiadomosc na czacie (tryb Chat). Po osiagnieciu progu nie wychodzi
     * juz zaden klik.
     */
    private static void autoZmiankaTick(MinecraftClient mc) {
        ClientPlayerEntity p = mc.player;

        if (!autoZmiankaEnabled || p == null || mc.interactionManager == null
                || !(mc.currentScreen instanceof HandledScreen<?> hs)) {
            if (zmState != ZmState.IDLE) zmReset();
            return;
        }

        ScreenHandler h = hs.getScreenHandler();

        if (h != p.currentScreenHandler) {
            zmReset();
            return;
        }

        Slot f = zmFocused(mc, hs);
        long now = Util.getMeasuringTimeMs();
        double req = zmiankaPercent;

        if (zmState == ZmState.IDLE) {
            // kursor na zmiance -> start automatyczny (bez dodatkowego klawisza)
            if (f == null || !zmInspect(f.getStack())) return;

            zmSlotId = f.id;

            // jezeli lore pokazuje juz wymagany wynik, nie klikamy ani razu
            if (zmSatisfied(zmParsedValue, req)) {
                zmFinish(p, zmParsedValue);
                return;
            }

            zmState = ZmState.READY;
            zmSince = now;
        } else if (f == null || f.id != zmSlotId) {
            // kursor zjechal z przedmiotu -> bezpieczne zakonczenie
            zmReset();
            return;
        }

        if (zmState == ZmState.DONE) return;

        if (zmState == ZmState.WAIT) {
            boolean got = false;

            if (zmiankaMode == 1) {
                if (zmChatSerial != zmSentSerial) {
                    if (zmSatisfied(zmChatValue, req)) {
                        zmFinish(p, zmChatValue);
                        return;
                    }

                    got = true;
                }
            } else {
                // serwer podmienia ItemStack w slocie -> nowy obiekt = nowy wynik
                ItemStack st = f.getStack();

                if (!st.isEmpty() && st != zmClickedRef) {
                    if (!zmInspect(st)) {
                        zmReset();
                        return;
                    }

                    if (zmSatisfied(zmParsedValue, req)) {
                        zmFinish(p, zmParsedValue);
                        return;
                    }

                    got = true;
                }
            }

            if (!got) {
                if (now - zmSince > ZM_TIMEOUT_MS) zmTimeout(p);
                return;
            }

            zmState = ZmState.READY;
            zmSince = now;
        }

        // READY: klik dopiero gdy slot jest przywrocony przez serwer, a kursor pusty
        ItemStack st = f.getStack();

        if (st.isEmpty() || !h.getCursorStack().isEmpty()) {
            if (now - zmSince > ZM_TIMEOUT_MS) zmTimeout(p);
            return;
        }

        if (!zmInspect(st)) {
            zmReset();
            return;
        }

        if (now - zmLastClick < 1000L / Math.max(1, zmiankaRate)) return;
        zmLastClick = now;

        zmClickedRef = st;
        zmSentSerial = zmChatSerial;
        zmChatValue = Double.NaN;

        mc.interactionManager.clickSlot(h.syncId, f.id, 0, SlotActionType.PICKUP, p);

        zmState = ZmState.WAIT;
        zmSince = now;
    }

    // ---------------- AntyKostka ----------------

    private static void antyKostkaTick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;

        if (p == null || client.interactionManager == null) {
            hotbarSnap = null;
            return;
        }

        ItemStack[] cur = new ItemStack[9];

        for (int i = 0; i < 9; i++) {
            cur[i] = p.getInventory().getStack(i).copy();
        }

        // AntyKostka dziala rowniez w ekwipunku i innych ekranach.
        // Wyjatkiem jest tylko ekran ClickGUI.
        boolean screenBlocks = client.currentScreen instanceof BapeHackScreen;

        ScreenHandler h = p.currentScreenHandler;

        if (!antyKostkaEnabled || screenBlocks || hotbarSnap == null
                || !h.getCursorStack().isEmpty()) {
            hotbarSnap = cur;
            return;
        }

        int changed = 0;

        for (int i = 0; i < 9; i++) {
            if (!ItemStack.areEqual(cur[i], hotbarSnap[i])) {
                changed++;
            }
        }

        if (changed == 0) return;

        if (changed < ANTY_KOSTKA_MIN) {
            hotbarSnap = cur;
            return;
        }

        // sprawdz, czy to permutacja i zaplanuj zamiany przywracajace stary uklad
        ItemStack[] w = cur.clone();
        int[][] swaps = new int[9][2];
        int n = 0;

        for (int i = 0; i < 9; i++) {
            if (ItemStack.areEqual(w[i], hotbarSnap[i])) continue;

            int j = -1;

            for (int k = i + 1; k < 9; k++) {
                if (ItemStack.areEqual(w[k], hotbarSnap[i])) {
                    j = k;
                    break;
                }
            }

            if (j < 0) {
                hotbarSnap = cur;
                return;
            }

            ItemStack tmp = w[i];
            w[i] = w[j];
            w[j] = tmp;

            swaps[n][0] = i;
            swaps[n][1] = j;
            n++;
        }

        // id slotow hotbara w aktualnie otwartym ekranie
        int[] slotId = new int[9];
        Arrays.fill(slotId, -1);

        for (int s = 0; s < h.slots.size(); s++) {
            Slot sl = h.slots.get(s);

            if (sl.inventory == p.getInventory() && sl.getIndex() >= 0 && sl.getIndex() < 9) {
                slotId[sl.getIndex()] = s;
            }
        }

        for (int i = 0; i < 9; i++) {
            if (slotId[i] < 0) {
                hotbarSnap = cur;
                return;
            }
        }

        for (int s = 0; s < n; s++) {
            client.interactionManager.clickSlot(
                    h.syncId,
                    slotId[swaps[s][0]],
                    swaps[s][1],
                    SlotActionType.SWAP,
                    p
            );
        }
    }

    // ---------------- AutoDripstone ----------------

    public static String serverKey() {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.getCurrentServerEntry() != null) {
            return mc.getCurrentServerEntry().address.toLowerCase();
        }

        return "singleplayer";
    }

    public static int getDripDelay() {
        return dripDelays.getOrDefault(serverKey(), dripDelayDefault);
    }

    public static void setDripDelay(int v) {
        dripDelays.put(serverKey(), Math.max(1, Math.min(20, v)));
    }

    private static void sendLook(ClientPlayerEntity p, float yaw, float pitch) {
        p.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
                yaw, pitch, p.isOnGround(), p.horizontalCollision
        ));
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
                trap = hitPos;

                placeHit = new BlockHitResult(
                        new Vec3d(trap.getX() + 0.5, trap.getY(), trap.getZ() + 0.5),
                        Direction.DOWN, trap, false
                );
            } else {
                BlockPos placed = hitState.isReplaceable() ? hitPos : hitPos.offset(hit.getSide());
                trap = placed.up();
                placeHit = hit;
            }

            BlockState ts = client.world.getBlockState(trap);

            boolean valid = ts.getBlock() instanceof TrapdoorBlock
                    && !ts.isOf(Blocks.IRON_TRAPDOOR)
                    && ts.get(TrapdoorBlock.HALF) == BlockHalf.BOTTOM;

            if (!valid) {
                dripLast = null;
                return;
            }

            if (trap.equals(dripLast)) return;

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

            if (player != null && dripStage >= 3) {
                sendLook(player, player.getYaw(), player.getPitch());
            }

            dripTrap = null;
            dripStage = 0;
            return;
        }

        if (--dripTimer > 0) return;

        BlockHitResult onTrap = new BlockHitResult(
                new Vec3d(dripTrap.getX() + 0.5, dripTrap.getY() + 0.5, dripTrap.getZ() + 0.5),
                Direction.UP, dripTrap, false
        );

        switch (dripStage) {
            case 0 -> {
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
                float pitch = (float) -Math.toDegrees(
                        Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))
                );

                sendLook(player, yaw, pitch);
                client.interactionManager.interactBlock(player, Hand.MAIN_HAND, onTrap);

                dripStage = 2;
                dripTimer = getDripDelay();
            }

            case 2 -> {
                client.interactionManager.interactBlock(player, Hand.MAIN_HAND, onTrap);
                dripStage = 3;
                dripTimer = getDripDelay();
            }

            default -> {
                sendLook(player, player.getYaw(), player.getPitch());
                dripTrap = null;
                dripStage = 0;
            }
        }
    }

    // ---------------- PearlTracker ----------------

    private static void pearlTick(MinecraftClient client) {
        if (!pearlTrackerEnabled || client.world == null) {
            activeTrails.clear();
            allTrails.clear();
            return;
        }

        long now = Util.getMeasuringTimeMs();

        allTrails.removeIf(t -> now - t.start > pearlDuration * 1000L);

        Set<Integer> seen = new HashSet<>();

        for (Entity e : client.world.getEntities()) {
            if (!(e instanceof EnderPearlEntity)) continue;

            seen.add(e.getId());

            Trail t = activeTrails.computeIfAbsent(e.getId(), k -> {
                Trail nt = new Trail();
                allTrails.add(nt);
                return nt;
            });

            t.pts.add(e.getPos());
        }

        activeTrails.keySet().retainAll(seen);
    }

    private static void renderTrails(WorldRenderContext ctx) {
        if (!pearlTrackerEnabled || allTrails.isEmpty()) return;

        MatrixStack ms = ctx.matrixStack();
        VertexConsumerProvider vcp = ctx.consumers();

        if (ms == null || vcp == null) return;

        Vec3d cam = ctx.camera().getPos();

        RenderLayer layer = RenderLayer.getDebugQuads();
        VertexConsumer vc = vcp.getBuffer(layer);
        Matrix4f m = ms.peek().getPositionMatrix();

        int r = (pearlColor >> 16) & 255;
        int g = (pearlColor >> 8) & 255;
        int b = pearlColor & 255;
        int a = Math.max(4, (pearlColor >>> 24) & 255);

        double hw = 0.012 * pearlThickness;

        for (Trail t : allTrails) {
            for (int i = 1; i < t.pts.size(); i++) {
                Vec3d p0 = t.pts.get(i - 1).subtract(cam);
                Vec3d p1 = t.pts.get(i).subtract(cam);

                Vec3d d = p1.subtract(p0);
                Vec3d mid = p0.add(p1).multiply(0.5);
                Vec3d side = d.crossProduct(mid);

                if (side.lengthSquared() < 1.0E-10) continue;

                side = side.normalize().multiply(hw);

                quadVertex(vc, m, p0.add(side), r, g, b, a);
                quadVertex(vc, m, p0.subtract(side), r, g, b, a);
                quadVertex(vc, m, p1.subtract(side), r, g, b, a);
                quadVertex(vc, m, p1.add(side), r, g, b, a);
            }
        }

        if (vcp instanceof VertexConsumerProvider.Immediate imm) {
            imm.draw(layer);
        }
    }

    private static void quadVertex(
            VertexConsumer vc, Matrix4f m, Vec3d v,
            int r, int g, int b, int a
    ) {
        vc.vertex(m, (float) v.x, (float) v.y, (float) v.z).color(r, g, b, a);
    }

    // ---------------- ArmorHover ----------------

    // zwraca true, jesli klik zostal obsluzony przez mod (wtedy vanilla go nie dostaje)
    public static boolean armorHoverClick(Slot slot) {
        if (!armorHoverEnabled || slot == null) return false;

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.player == null || mc.interactionManager == null) return false;
        if (!(mc.currentScreen instanceof InventoryScreen)) return false;
        if (!(mc.player.currentScreenHandler instanceof PlayerScreenHandler h)) return false;
        if (!h.getCursorStack().isEmpty()) return false;
        if (slot.inventory != mc.player.getInventory() || slot.getIndex() > 35) return false;

        ItemStack stack = slot.getStack();

        if (stack.isEmpty()) return false;

        EquipmentSlot es = mc.player.getPreferredEquipmentSlot(stack);

        int armorId = switch (es) {
            case HEAD -> 5;
            case CHEST -> 6;
            case LEGS -> 7;
            case FEET -> 8;
            default -> -1;
        };

        if (armorId < 0 || !h.getSlot(armorId).hasStack()) return false;

        mc.interactionManager.clickSlot(h.syncId, slot.id, 0, SlotActionType.PICKUP, mc.player);
        mc.interactionManager.clickSlot(h.syncId, armorId, 0, SlotActionType.PICKUP, mc.player);
        mc.interactionManager.clickSlot(h.syncId, slot.id, 0, SlotActionType.PICKUP, mc.player);

        return true;
    }

    // ---------------- moduly ----------------

    public static boolean isEnabled(int id) {
        return switch (id) {
            case 0 -> hideEntityEnabled;
            case 1 -> antyItemFrameEnabled;
            case 2 -> nameProtectEnabled;
            case 3 -> swingThroughEnabled;
            case 4 -> autoDripstoneEnabled;
            case 5 -> antyKostkaEnabled;
            case 6 -> pearlTrackerEnabled;
            case 7 -> armorHoverEnabled;
            case 9 -> autoZmiankaEnabled;
            default -> false;
        };
    }

    public static void toggle(int id) {
        boolean now = !isEnabled(id);

        switch (id) {
            case 0 -> hideEntityEnabled = now;
            case 1 -> antyItemFrameEnabled = now;
            case 2 -> nameProtectEnabled = now;
            case 3 -> swingThroughEnabled = now;
            case 4 -> autoDripstoneEnabled = now;
            case 5 -> antyKostkaEnabled = now;
            case 6 -> pearlTrackerEnabled = now;
            case 7 -> armorHoverEnabled = now;
            case 9 -> autoZmiankaEnabled = now;
            default -> {
                return;
            }
        }

        if (id >= 0 && id < MODULE_NAMES.length) {
            notices.add(new Notice(MODULE_NAMES[id], now, Util.getMeasuringTimeMs()));

            if (notices.size() > 8) {
                notices.remove(0);
            }
        }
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

        int baseY = ctx.getScaledWindowHeight() - 72;
        int count = notices.size();

        for (int i = 0; i < count; i++) {
            Notice n = notices.get(i);
            long age = now - n.start;

            int a = 255;

            if (age > NOTICE_HOLD_MS) {
                a = (int) (255 * (
                        1.0f - (age - NOTICE_HOLD_MS) / (float) NOTICE_FADE_MS
                ));
            }

            if (a < 12) continue;

            int white = (a << 24) | 0xFFFFFF;
            int state = (a << 24) | (n.on ? 0x55FF55 : 0xFF5555);

            String left = n.name + " - ";
            String right = n.on ? "ON" : "OFF";

            int total = mc.textRenderer.getWidth(left) + mc.textRenderer.getWidth(right);
            int x = (ctx.getScaledWindowWidth() - total) / 2;
            int y = baseY - (count - 1 - i) * 11;

            ctx.drawTextWithShadow(mc.textRenderer, left, x, y, white);
            ctx.drawTextWithShadow(
                    mc.textRenderer,
                    right,
                    x + mc.textRenderer.getWidth(left),
                    y,
                    state
            );
        }
    }

    // ---------------- SwingThrough ----------------

    private static boolean holdsWeapon() {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc.player != null
                && (mc.player.getMainHandStack().isIn(ItemTags.SWORDS)
                || mc.player.getMainHandStack().isIn(ItemTags.AXES));
    }

    public static void updateSwingScan() {
        swingScan = (swingThroughEnabled && holdsWeapon())
                || (hideEntityEnabled && hideBanners);
    }

    public static boolean isSwingBlock(BlockState s) {
        if (hideEntityEnabled && hideBanners
                && s.getBlock() instanceof net.minecraft.block.AbstractBannerBlock) {
            return true;
        }

        if (swingThroughEnabled && holdsWeapon()) {
            return s.isOf(Blocks.COBWEB)
                    || s.isOf(Blocks.SHORT_GRASS)
                    || s.isOf(Blocks.TALL_GRASS)
                    || s.isOf(Blocks.FERN)
                    || s.isOf(Blocks.LARGE_FERN);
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

        p.setProperty("antyKostkaEnabled", String.valueOf(antyKostkaEnabled));

        p.setProperty("pearlTrackerEnabled", String.valueOf(pearlTrackerEnabled));
        p.setProperty("pearlColor", String.format("%08X", pearlColor));
        p.setProperty("guiColor", String.format("%08X", guiColor));
        p.setProperty("pearlThickness", String.valueOf(pearlThickness));
        p.setProperty("pearlDuration", String.valueOf(pearlDuration));

        p.setProperty("armorHoverEnabled", String.valueOf(armorHoverEnabled));
        p.setProperty("dripDelayDefault", String.valueOf(dripDelayDefault));

        p.setProperty("autoZmiankaEnabled", String.valueOf(autoZmiankaEnabled));
        p.setProperty("zmiankaMode", String.valueOf(zmiankaMode));
        p.setProperty("zmiankaPercent", String.valueOf(zmiankaPercent));
        p.setProperty("zmiankaRate", String.valueOf(zmiankaRate));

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

        hideEntityEnabled = Boolean.parseBoolean(p.getProperty(
                "hideEntityEnabled",
                p.getProperty("hideCartEnabled", "false")
        ).trim());

        hideMinecarts = Boolean.parseBoolean(p.getProperty("hideMinecarts", "false").trim());
        noMinecartHit = Boolean.parseBoolean(p.getProperty("noMinecartHit", "false").trim());
        hidePaintings = Boolean.parseBoolean(p.getProperty("hidePaintings", "false").trim());
        hideBanners = Boolean.parseBoolean(p.getProperty("hideBanners", "false").trim());

        antyItemFrameEnabled = Boolean.parseBoolean(
                p.getProperty("antyItemFrameEnabled", "false").trim()
        );

        nameProtectEnabled = Boolean.parseBoolean(
                p.getProperty("nameProtectEnabled", "false").trim()
        );

        nameHide = p.getProperty("nameHide", "");
        nameReplace = p.getProperty("nameReplace", "");

        swingThroughEnabled = Boolean.parseBoolean(
                p.getProperty("swingThroughEnabled", "false").trim()
        );

        autoDripstoneEnabled = Boolean.parseBoolean(
                p.getProperty("autoDripstoneEnabled", "false").trim()
        );

        antyKostkaEnabled = Boolean.parseBoolean(
                p.getProperty("antyKostkaEnabled", "false").trim()
        );

        try {
            dripDelayDefault = Math.max(
                    1,
                    Math.min(20, Integer.parseInt(
                            p.getProperty("dripDelayDefault", "2").trim()
                    ))
            );
        } catch (NumberFormatException ignored) {
        }

        for (String key : p.stringPropertyNames()) {
            if (key.startsWith("dripDelay.")) {
                try {
                    dripDelays.put(
                            key.substring("dripDelay.".length()),
                            Math.max(1, Math.min(20, Integer.parseInt(p.getProperty(key).trim())))
                    );
                } catch (NumberFormatException ignored) {
                }
            }
        }

        pearlTrackerEnabled = Boolean.parseBoolean(
                p.getProperty("pearlTrackerEnabled", "false").trim()
        );

        try {
            pearlColor = (int) Long.parseLong(
                    p.getProperty("pearlColor", "C8FF1A1A").trim(), 16
            );

            guiColor = (int) Long.parseLong(
                    p.getProperty("guiColor", "FF00EAFF").trim(), 16
            );

            pearlThickness = Math.max(
                    1f,
                    Math.min(9f, Float.parseFloat(
                            p.getProperty("pearlThickness", "3").trim()
                    ))
            );

            pearlDuration = Math.max(
                    1f,
                    Math.min(120f, Float.parseFloat(
                            p.getProperty("pearlDuration", "15").trim()
                    ))
            );
        } catch (NumberFormatException ignored) {
        }

        armorHoverEnabled = Boolean.parseBoolean(
                p.getProperty("armorHoverEnabled", "false").trim()
        );

        autoZmiankaEnabled = Boolean.parseBoolean(
                p.getProperty("autoZmiankaEnabled", "false").trim()
        );

        try {
            zmiankaMode = Math.max(0, Math.min(1,
                    Integer.parseInt(p.getProperty("zmiankaMode", "0").trim())));

            zmiankaPercent = Math.max(0, Math.min(60,
                    Integer.parseInt(p.getProperty("zmiankaPercent", "0").trim())));
            zmiankaRate = Math.max(1, Math.min(20,
                    Integer.parseInt(p.getProperty("zmiankaRate", "20").trim())));
        } catch (NumberFormatException ignored) {
        }

        for (int i = 0; i < binds.length; i++) {
            try {
                binds[i] = Integer.parseInt(
                        p.getProperty("bind" + i, String.valueOf(binds[i])).trim()
                );
            } catch (NumberFormatException e) {
                binds[i] = i == 8 ? GLFW.GLFW_KEY_RIGHT_CONTROL : -1;
            }
        }
    }
}
