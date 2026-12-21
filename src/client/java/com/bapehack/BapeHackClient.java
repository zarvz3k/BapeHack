package com.bapehack;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.AbstractSignBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.DecoratedPotBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.AbstractSignEditScreen;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.GenericContainerScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.block.entity.BannerBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.registry.tag.FluidTags;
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
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;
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
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BapeHackClient implements ClientModInitializer {

    public static final String[] MODULE_NAMES = {
            "HideEntity", "AntySteal", "NameProtect", "SwingThrough",
            "AutoDripstone", "AntyKostka", "PearlTracker", "ArmorHover", "ClickGui", "AutoZmianka",
            "BetterPainting", "PlaceThrough", "Spammer", "NoSignInteract"
    };
    public static final int[] binds = {
            -1, -1, -1, -1, -1, -1, -1, -1, GLFW.GLFW_KEY_RIGHT_CONTROL, -1, -1, -1, -1, -1
    };
    private static final boolean[] prevDown = new boolean[14];
    private static boolean prevMenuDown = false;

    public static boolean hideEntityEnabled = false;
    public static boolean hideMinecarts = false;
    public static boolean noMinecartHit = false;
    public static boolean hidePaintings = false;
    public static boolean hideBanners = false;
    public static boolean noBannerHit = false;
    public static boolean noPaintingHit = false;
    public static boolean hideSigns = false;
    public static boolean noSignHit = false;
    public static boolean hideSand = false;
    public static boolean noSandHit = false;

    public static boolean noSignInteractEnabled = false;

    public static boolean antyItemFrameEnabled = false;
    public static boolean antyFrame = true;
    public static boolean antyPot = true;

    public static boolean nameProtectEnabled = false;
    public static String nameHide = "";
    public static String nameReplace = "";
    private static volatile Pattern namePattern;
    private static volatile String patternFor = "";

    public static boolean swingThroughEnabled = false;
    public static boolean swingScan = false;

    public static boolean autoDripstoneEnabled = false;
    private static BlockPos dripTrap = null;
    private static int dripStage = 0;
    private static int dripTimer = 0;
    private static BlockPos dripLast = null;
    private static BlockHitResult dripHit = null;

    public static int dripDelayDefault = 2;
    public static final Map<String, Integer> dripDelays = new HashMap<>();

    public static boolean antyKostkaEnabled = false;
    private static ItemStack[] hotbarSnap = null;
    private static final int ANTY_KOSTKA_MIN = 3;

    public static boolean pearlTrackerEnabled = false;
    public static int pearlColor = 0xC8FF1A1A;
    public static float pearlThickness = 3;
    public static float pearlDuration = 15;
    public static boolean pearlMarkers = true;

    public static int guiColor = 0xFF00EAFF;

    public static boolean logoEnabled = true;
    public static boolean logoAnim = true;
    public static float logoScale = 1f;
    public static float logoX = 0f, logoY = 0f;

    public static boolean autoZmiankaEnabled = false;
    public static int zmiankaMode = 0;
    public static int zmiankaPercent = 0;
    public static int zmiankaRate = 20;
    private static long zmLastClick = 0;

    private enum ZmState { IDLE, READY, WAIT, DONE }

    private static final long ZM_TIMEOUT_MS = 2500;

    private static final Pattern ZM_BONUS = Pattern.compile(
            "dodatkowe\\s+obra[\\u017cz]enia\\s*:?\\s*([+\\-\\u2212\\u2013]?)\\s*(\\d+(?:[.,]\\d+)?)\\s*%");

    private static ZmState zmState = ZmState.IDLE;
    private static int zmSlotId = -1;
    private static long zmSince = 0;
    private static ItemStack zmClickedRef = null;
    private static int zmChatSerial = 0;
    private static int zmSentSerial = 0;
    private static double zmChatValue = Double.NaN;

    private static ItemStack zmParsedRef = null;
    private static boolean zmParsedTarget = false;
    private static double zmParsedValue = Double.NaN;

    private static final class Trail {
        final List<Vec3d> flown = new ArrayList<>();
        List<Vec3d> future = new ArrayList<>();
        Vec3d origin;
        Vec3d landing;
        Vec3d landNormal;
        boolean hitBlock;
        boolean dirty = true;
        int idx;
        long expire = Long.MAX_VALUE;
        Vec3d[] smooth;
        Vec3d[] tang;
    }

    private static final Map<Integer, Trail> activeTrails = new HashMap<>();
    private static final List<Trail> allTrails = new ArrayList<>();

    private static final Matrix4f pearlProj = new Matrix4f();
    private static final Quaternionf pearlCamInv = new Quaternionf();
    private static final Vector3f pearlV3 = new Vector3f();
    private static final Vector4f pearlV4 = new Vector4f();
    private static Vec3d pearlCam = null;
    private static float[] pearlBuf = new float[0];

    public static boolean armorHoverEnabled = false;

    public static boolean betterPaintingEnabled = false;
    public static boolean placeThroughEnabled = false;

    public static boolean spammerEnabled = false;
    public static int spammerInterval = 3;
    public static final List<String> spammerMessages = new ArrayList<>(List.of(""));
    private static int spammerTicks = 0;
    private static int spammerIdx = 0;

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

            int menuKey = binds[8] >= 0 ? binds[8] : GLFW.GLFW_KEY_RIGHT_CONTROL;
            boolean menuDown = InputUtil.isKeyPressed(handle, menuKey);

            if (menuDown && !prevMenuDown && client.currentScreen == null && client.player != null) {
                client.setScreen(new BapeHackScreen());
            }

            prevMenuDown = menuDown;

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
            spammerTick(client);
        });

        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof HandledScreen<?>) {
                ScreenEvents.afterRender(screen).register(
                        (s, ctx, mx, my, d) -> autoZmiankaTick(client)
                );
            }
        });

        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (noSignInteractEnabled && screen instanceof AbstractSignEditScreen) {
                client.send(() -> {
            if (client.currentScreen == screen) client.setScreen(null);
                });
            }
        });

        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay) autoZmiankaChat(msg);
        });

        HudRenderCallback.EVENT.register((ctx, tickCounter) -> {
            renderNotice(ctx);
            renderPearlMarkers(ctx);
        });
        WorldRenderEvents.LAST.register(BapeHackClient::renderTrails);

        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!antyItemFrameEnabled || !antyFrame || !world.isClient()) return ActionResult.PASS;

            if (entity instanceof ItemFrameEntity frame
                    && frame.getHeldItemStack().isEmpty()
                    && !player.getStackInHand(hand).isEmpty()) {
                return ActionResult.FAIL;
            }

            return ActionResult.PASS;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!antyItemFrameEnabled || !antyPot || !world.isClient() || player.isSneaking()) {
                return ActionResult.PASS;
            }

            if (world.getBlockState(hit.getBlockPos()).getBlock() instanceof DecoratedPotBlock
                    && !player.getStackInHand(hand).isEmpty()) {
                return ActionResult.FAIL;
            }

            return ActionResult.PASS;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!noSignInteractEnabled || !world.isClient()) return ActionResult.PASS;

            boolean holding = !player.getMainHandStack().isEmpty() || !player.getOffHandStack().isEmpty();

            if (player.isSneaking() && holding) return ActionResult.PASS;

            if (world.getBlockState(hit.getBlockPos()).getBlock() instanceof AbstractSignBlock) {
                return ActionResult.FAIL;
            }

            return ActionResult.PASS;
        });

    }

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

        zmParsedTarget = zmianka && !Double.isNaN(zmParsedValue);
        return zmParsedTarget;
    }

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
            if (f == null || !zmInspect(f.getStack())) return;

            zmSlotId = f.id;

            if (zmSatisfied(zmParsedValue, req)) {
                zmFinish(p, zmParsedValue);
                return;
            }

            zmState = ZmState.READY;
            zmSince = now;
        } else if (f == null || f.id != zmSlotId) {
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

    private static void pearlSim(Trail t, ClientWorld world, Entity e, Vec3d pos, Vec3d vel) {
        List<Vec3d> out = new ArrayList<>();
        Vec3d p = pos;
        Vec3d v = vel;

        t.hitBlock = false;
        t.landNormal = null;

        int minY = world.getBottomY() - 16;

        for (int i = 0; i < 1200; i++) {
            Vec3d next = p.add(v);

            if (!world.isChunkLoaded(MathHelper.floor(next.x) >> 4, MathHelper.floor(next.z) >> 4)) break;

            BlockHitResult hit = world.raycast(new RaycastContext(
                    p, next, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, e
            ));

            if (hit.getType() != HitResult.Type.MISS) {
                out.add(hit.getPos());
                t.hitBlock = true;
                t.landNormal = Vec3d.of(hit.getSide().getVector());
                break;
            }

            out.add(next);

            boolean water = world.getFluidState(BlockPos.ofFloored(next)).isIn(FluidTags.WATER);
            v = v.multiply(water ? 0.8 : 0.99).add(0.0, -0.03, 0.0);
            p = next;

            if (next.y < minY) break;
        }

        t.future = out;
        t.landing = out.isEmpty() ? pos : out.get(out.size() - 1);
    }

    private static double pearlCr(double a, double b, double c, double d, double u) {
        double u2 = u * u, u3 = u2 * u;
        return 0.5 * (2 * b + (c - a) * u + (2 * a - 5 * b + 4 * c - d) * u2 + (3 * b - a - 3 * c + d) * u3);
    }

    private static void pearlSmooth(Trail t) {
        t.dirty = false;

        List<Vec3d> path = new ArrayList<>(t.flown.size() + t.future.size());
        path.addAll(t.flown);

        for (int i = t.idx; i < t.future.size(); i++) {
            path.add(t.future.get(i));
        }

        int n = path.size();

        if (n < 2) {
            t.smooth = null;
            return;
        }

        int sub = 3;
        Vec3d[] out = new Vec3d[(n - 1) * sub + 1];
        int k = 0;

        for (int i = 0; i < n - 1; i++) {
            Vec3d p0 = path.get(Math.max(0, i - 1));
            Vec3d p1 = path.get(i);
            Vec3d p2 = path.get(i + 1);
            Vec3d p3 = path.get(Math.min(n - 1, i + 2));

            for (int s = 0; s < sub; s++) {
                double u = s / (double) sub;

                out[k++] = new Vec3d(
                        pearlCr(p0.x, p1.x, p2.x, p3.x, u),
                        pearlCr(p0.y, p1.y, p2.y, p3.y, u),
                        pearlCr(p0.z, p1.z, p2.z, p3.z, u)
                );
            }
        }

        out[k] = path.get(n - 1);

        Vec3d[] tg = new Vec3d[out.length];
        Vec3d last = new Vec3d(0.0, -1.0, 0.0);

        for (int i = 0; i < out.length; i++) {
            Vec3d d = out[Math.min(out.length - 1, i + 1)].subtract(out[Math.max(0, i - 1)]);

            if (d.lengthSquared() > 1.0E-12) last = d.normalize();

            tg[i] = last;
        }

        t.smooth = out;
        t.tang = tg;
    }

    private static void pearlTick(MinecraftClient client) {
        if (!pearlTrackerEnabled || client.world == null) {
            activeTrails.clear();
            allTrails.clear();
            return;
        }

        ClientWorld world = client.world;
        long now = Util.getMeasuringTimeMs();

        allTrails.removeIf(tr -> now > tr.expire);

        Set<Integer> seen = new HashSet<>();

        for (Entity e : world.getEntities()) {
            if (!(e instanceof EnderPearlEntity pearl) || pearl.getOwner() == client.player) continue;

            int id = e.getId();
            Vec3d pos = e.getPos();
            Trail t = activeTrails.get(id);

            seen.add(id);

            if (t == null) {
                t = new Trail();
                t.origin = pos;
                t.flown.add(pos);
                pearlSim(t, world, e, pos, e.getVelocity());
                activeTrails.put(id, t);
                allTrails.add(t);
                continue;
            }

            t.idx++;

            Vec3d expected = t.idx - 1 < t.future.size() ? t.future.get(t.idx - 1) : null;

            t.flown.add(pos);
            t.dirty = true;

            if (expected == null || expected.squaredDistanceTo(pos) > 2.25) {
                pearlSim(t, world, e, pos, e.getVelocity());
                t.idx = 0;
            }
        }

        Iterator> it = activeTrails.entrySet().iterator();

        while (it.hasNext()) {
            Map.Entry<Integer, Trail> en = it.next();

            if (seen.contains(en.getKey())) continue;

            Trail t = en.getValue();
            t.expire = now + Math.max(0, t.future.size() - t.idx) * 50L + (long) (pearlDuration * 1000L);
            it.remove();
        }
    }

    private static float pearlFade(Trail t, long now) {
        if (t.expire == Long.MAX_VALUE) return 1f;
        return Math.max(0f, Math.min(1f, (t.expire - now) / 1500f));
    }

    private static void renderTrails(WorldRenderContext ctx) {
        if (!pearlTrackerEnabled) return;

        Vec3d cam = ctx.camera().getPos();
        pearlProj.set(ctx.projectionMatrix());
        ctx.camera().getRotation().conjugate(pearlCamInv);
        pearlCam = cam;

        if (allTrails.isEmpty()) return;

        MatrixStack ms = ctx.matrixStack();
        VertexConsumerProvider vcp = ctx.consumers();

        if (ms == null || vcp == null) return;

        RenderLayer layer = RenderLayer.getDebugQuads();
        VertexConsumer vc = vcp.getBuffer(layer);
        Matrix4f m = ms.peek().getPositionMatrix();
        long now = Util.getMeasuringTimeMs();

        int r = (pearlColor >> 16) & 255;
        int g = (pearlColor >> 8) & 255;
        int b = pearlColor & 255;
        int baseA = Math.max(4, (pearlColor >>> 24) & 255);

        for (Trail t : allTrails) {
            if (t.dirty) pearlSmooth(t);

            int a = (int) (baseA * pearlFade(t, now));

            if (a < 2) continue;

            if (t.smooth != null) pearlRibbon(vc, m, t, cam, r, g, b, a);
            if (t.hitBlock && t.landing != null) pearlRing(vc, m, t, cam, r, g, b, a);
        }

        if (vcp instanceof VertexConsumerProvider.Immediate imm) {
            imm.draw(layer);
        }
    }

    private static void pearlVert(VertexConsumer vc, Matrix4f m, float[] f, int o, int r, int g, int b, int a) {
        vc.vertex(m, f[o], f[o + 1], f[o + 2]).color(r, g, b, a);
    }

    private static void pearlRibbon(VertexConsumer vc, Matrix4f m, Trail t, Vec3d cam, int r, int g, int b, int a) {
        Vec3d[] s = t.smooth;
        Vec3d[] tg = t.tang;
        int n = s.length;

        if (pearlBuf.length < n * 9) pearlBuf = new float[n * 9];

        float[] f = pearlBuf;
        double base = 0.012 * pearlThickness;
        double px = 0.0, py = 1.0, pz = 0.0;

        for (int i = 0; i < n; i++) {
            double rx = s[i].x - cam.x, ry = s[i].y - cam.y, rz = s[i].z - cam.z;
            double dist = Math.sqrt(rx * rx + ry * ry + rz * rz);

            double sx = tg[i].y * rz - tg[i].z * ry;
            double sy = tg[i].z * rx - tg[i].x * rz;
            double sz = tg[i].x * ry - tg[i].y * rx;
            double sl = Math.sqrt(sx * sx + sy * sy + sz * sz);

            if (sl > 1.0E-6) {
                px = sx / sl;
                py = sy / sl;
                pz = sz / sl;
            }

            double w = base * (1.0 + Math.min(dist, 40.0) * 0.05);
            double ox = px * w, oy = py * w, oz = pz * w;
            int o = i * 9;

            f[o] = (float) (rx - ox);
            f[o + 1] = (float) (ry - oy);
            f[o + 2] = (float) (rz - oz);
            f[o + 3] = (float) rx;
            f[o + 4] = (float) ry;
            f[o + 5] = (float) rz;
            f[o + 6] = (float) (rx + ox);
            f[o + 7] = (float) (ry + oy);
            f[o + 8] = (float) (rz + oz);
        }

        for (int i = 0; i < n - 1; i++) {
            int o = i * 9;
            int p = o + 9;

            pearlVert(vc, m, f, o, r, g, b, 0);
            pearlVert(vc, m, f, o + 3, r, g, b, a);
            pearlVert(vc, m, f, p + 3, r, g, b, a);
            pearlVert(vc, m, f, p, r, g, b, 0);

            pearlVert(vc, m, f, o + 3, r, g, b, a);
            pearlVert(vc, m, f, o + 6, r, g, b, 0);
            pearlVert(vc, m, f, p + 6, r, g, b, 0);
            pearlVert(vc, m, f, p + 3, r, g, b, a);
        }
    }

    private static void quadVertex(
            VertexConsumer vc, Matrix4f m, Vec3d v,
            int r, int g, int b, int a
    ) {
        vc.vertex(m, (float) v.x, (float) v.y, (float) v.z).color(r, g, b, a);
    }

    private static void pearlRing(VertexConsumer vc, Matrix4f m, Trail t, Vec3d cam, int r, int g, int b, int a) {
        Vec3d nrm = t.landNormal != null ? t.landNormal : new Vec3d(0.0, 1.0, 0.0);
        Vec3d ref = Math.abs(nrm.y) > 0.9 ? new Vec3d(1.0, 0.0, 0.0) : new Vec3d(0.0, 1.0, 0.0);
        Vec3d u = nrm.crossProduct(ref).normalize();
        Vec3d v = nrm.crossProduct(u);
        Vec3d c = t.landing.add(nrm.multiply(0.03)).subtract(cam);

        double wd = 0.09 * (1.0 + Math.min(c.length(), 30.0) * 0.04);
        double ro = 0.5 + wd * 0.5;
        double ri = Math.max(0.0, ro - wd);
        int seg = 32;

        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2.0 * i / seg;
            double a1 = Math.PI * 2.0 * (i + 1) / seg;
            double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);

            quadVertex(vc, m, c.add(u.multiply(c0 * ro)).add(v.multiply(s0 * ro)), r, g, b, a);
            quadVertex(vc, m, c.add(u.multiply(c1 * ro)).add(v.multiply(s1 * ro)), r, g, b, a);
            quadVertex(vc, m, c.add(u.multiply(c1 * ri)).add(v.multiply(s1 * ri)), r, g, b, a);
            quadVertex(vc, m, c.add(u.multiply(c0 * ri)).add(v.multiply(s0 * ri)), r, g, b, a);
        }
    }

    private static void pearlDiamond(DrawContext ctx, int cx, int cy, int rad, int color) {
        for (int dy = -rad; dy <= rad; dy++) {
            int hw = rad - Math.abs(dy);
            ctx.fill(cx - hw, cy + dy, cx + hw + 1, cy + dy + 1, color);
        }
    }

private static final float MK_HD = 12f;              
private static final float MK_K = MK_HD / 261f;     
private static final float MK_HO = 199.4f, MK_R = 51f, MK_HI = 124.8f; 
private static final float CH_HW = 36.5f, CH_DX = 115f, CH_DY = 167f; 

private static float pcl(float v) { return v < 0f ? 0f : Math.min(1f, v); }

private static float segDist(float px, float py, float ax, float ay, float bx, float by) {
    float abx = bx - ax, aby = by - ay;
    float h = pcl(((px - ax) * abx + (py - ay) * aby) / (abx * abx + aby * aby));
    float qx = px - ax - abx * h, qy = py - ay - aby * h;
    return (float) Math.sqrt(qx * qx + qy * qy);
}

private static void pearlPx(DrawContext ctx, int px, int py, float cov, float t, float rim, int rgb, float fade) {
    int a = (int) (255 * fade * cov);
    if (a < 3) return;

    float r0 = (rgb >> 16) & 255, g0 = (rgb >> 8) & 255, b0 = rgb & 255;
    float k = 1f - 0.2f * t;           
    float rm = rim * 0.8f;                  
    float rr = r0 * k + (r0 - r0 * k) * rm;
    float gg = g0 * k + (g0 - g0 * k) * rm;
    float bb = b0 * k + (b0 - b0 * k) * rm;

    int col = (Math.min(a, 255) << 24) | ((int) rr << 16) | ((int) gg << 8) | (int) bb;
    ctx.fill(px, py, px + 1, py + 1, col);
}

private static void pearlDrawDiamond(DrawContext ctx, float cx, float cy, float gs, float ms, float fade) {
    float sc = MK_K * gs * ms;
    int rgb = pearlColor & 0xFFFFFF;
    float rad = 261f * sc + 2f;
    int x0 = (int) Math.floor(cx - rad), x1 = (int) Math.ceil(cx + rad);
    int y0 = (int) Math.floor(cy - rad), y1 = (int) Math.ceil(cy + rad);
    float s2 = 0.70710678f;

    for (int y = y0; y <= y1; y++) {
        for (int x = x0; x <= x1; x++) {
            float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
            float u = Math.abs((dx + dy) * s2 / sc), v = Math.abs((dy - dx) * s2 / sc);

            float ax = u - (MK_HO - MK_R), ay = v - (MK_HO - MK_R);
            float sdO = (float) Math.sqrt(Math.max(ax, 0f) * Math.max(ax, 0f) + Math.max(ay, 0f) * Math.max(ay, 0f))
                    + Math.min(Math.max(ax, ay), 0f) - MK_R;

            float bx = u - MK_HI, by = v - MK_HI;
            float sdI = (float) Math.sqrt(Math.max(bx, 0f) * Math.max(bx, 0f) + Math.max(by, 0f) * Math.max(by, 0f))
                    + Math.min(Math.max(bx, by), 0f);

            float cov = pcl(0.5f - sdO * sc) * (1f - pcl(0.5f - sdI * sc));
            if (cov <= 0f) continue;

            float depth = Math.min(-sdO, sdI) * sc;
            float rim = pcl(1f - depth / 1.2f);
            float t = pcl(0.5f + 0.5f * (dx + dy) / (261f * sc));

            pearlPx(ctx, x, y, cov, t, rim, rgb, fade);
        }
    }
}

private static void pearlDrawChevron(DrawContext ctx, float cx, float cy, float ux, float uy, float gs, float ms, float fade) {
    float sc = MK_K * gs * ms;
    int rgb = pearlColor & 0xFFFFFF;
    float rad = 255f * sc + 2f;
    int x0 = (int) Math.floor(cx - rad), x1 = (int) Math.ceil(cx + rad);
    int y0 = (int) Math.floor(cy - rad), y1 = (int) Math.ceil(cy + rad);

    for (int y = y0; y <= y1; y++) {
        for (int x = x0; x <= x1; x++) {
            float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
            float lx = -(dx * ux + dy * uy) / sc;
            float ly = Math.abs((-dx * uy + dy * ux) / sc);

            float sd = segDist(lx, ly, -CH_DX, 0f, CH_DX, CH_DY) - CH_HW;
            float cov = pcl(0.5f - sd * sc);
            if (cov <= 0f) continue;

            float rim = pcl(1f - (-sd * sc) / 1.2f);
            float t = pcl((lx + 151.5f) / 303f);

            pearlPx(ctx, x, y, cov, t, rim, rgb, fade);
        }
    }
}

private static float markerScale(double dist) {
    float t = (float) Math.max(0.0, Math.min(1.0, (dist - 12.0) / 58.0));
    return 1f - 0.5f * t;
}

private static void pearlMarker(DrawContext ctx, MinecraftClient mc, Vec3d p, float fade, int sw, int sh) {
    double dx = p.x - pearlCam.x, dy = p.y - pearlCam.y, dz = p.z - pearlCam.z;
    double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);

    pearlV3.set((float) dx, (float) dy, (float) dz);
    pearlCamInv.transform(pearlV3);
    pearlV4.set(pearlV3.x, pearlV3.y, pearlV3.z, 1f);
    pearlProj.transform(pearlV4);

    boolean front = pearlV4.w > 0f;
    float aw = Math.max(Math.abs(pearlV4.w), 1.0E-6f);
    float x = (pearlV4.x / aw * 0.5f + 0.5f) * sw;
    float y = (0.5f - pearlV4.y / aw * 0.5f) * sh;

    int margin = 14;
    int a = Math.max(0, Math.min(255, (int) (255 * fade)));
    int white = (a << 24) | 0xFFFFFF;
    String label = (int) dist + "m";

    float ms = markerScale(dist);
    float gs = (float) mc.getWindow().getScaleFactor();
    MatrixStack ms2 = ctx.getMatrices();

    if (front && x >= margin && x <= sw - margin && y >= margin && y <= sh - margin) {
        ms2.push();
        ms2.scale(1f / gs, 1f / gs, 1f);
        pearlDrawDiamond(ctx, x * gs, y * gs, gs, ms, fade);
        ms2.pop();

        ctx.drawCenteredTextWithShadow(mc.textRenderer, label, Math.round(x), Math.round(y - MK_HD * ms - 11f), white);
        return;
    }

    float ddx = x - sw / 2f, ddy = y - sh / 2f;

    if (Math.abs(ddx) < 1.0E-3f && Math.abs(ddy) < 1.0E-3f) ddy = 1f;

    float tx = (sw / 2f - margin) / Math.max(Math.abs(ddx), 1.0E-3f);
    float ty = (sh / 2f - margin) / Math.max(Math.abs(ddy), 1.0E-3f);
    float k = Math.min(tx, ty);
    float ax = sw / 2f + ddx * k, ay = sh / 2f + ddy * k;
    float len = (float) Math.sqrt(ddx * ddx + ddy * ddy);
    float ux = ddx / len, uy = ddy / len;

    ms2.push();
    ms2.scale(1f / gs, 1f / gs, 1f);
    pearlDrawChevron(ctx, ax * gs, ay * gs, ux, uy, gs, ms, fade);
    ms2.pop();

    float lo = 14f + 10f * ms;
    float lv = 10f + 6f * ms;

    ctx.drawCenteredTextWithShadow(mc.textRenderer, label, Math.round(ax - ux * lo), Math.round(ay - uy * lv) - 4, white);
}

private static void renderPearlMarkers(DrawContext ctx) {
    if (!pearlTrackerEnabled || !pearlMarkers || allTrails.isEmpty() || pearlCam == null) return;

    MinecraftClient mc = MinecraftClient.getInstance();

    if (mc.player == null || mc.options.hudHidden) return;

    int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
    long now = Util.getMeasuringTimeMs();

    for (Trail t : allTrails) {
        float fade = pearlFade(t, now);

        if (fade <= 0.02f) continue;

        if (t.landing != null) pearlMarker(ctx, mc, t.landing, fade, sw, sh);
    }
}
    public static boolean hideEntityRender(Entity e) {
        if (!hideEntityEnabled) return false;
        if (e instanceof AbstractMinecartEntity) return hideMinecarts;
        if (e instanceof PaintingEntity) return hidePaintings;
        if (e instanceof FallingBlockEntity) return hideSand;
        return false;
    }

    public static boolean hideBlockEntityRender(BlockEntity b) {
        if (!hideEntityEnabled) return false;
        if (b instanceof BannerBlockEntity) return hideBanners;
        if (b instanceof SignBlockEntity) return hideSigns;
        return false;
    }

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

    private static void spammerTick(MinecraftClient client) {
        ClientPlayerEntity p = client.player;

        if (!spammerEnabled || p == null || p.networkHandler == null) {
            spammerTicks = 0;
            return;
        }

        if (++spammerTicks < spammerInterval * 20) return;

        spammerTicks = 0;

        int n = spammerMessages.size();
        if (n == 0) return;

        for (int k = 0; k < n; k++) {
            int i = (spammerIdx + k) % n;
            String m = spammerMessages.get(i).trim();

            if (m.isEmpty()) continue;

            spammerIdx = (i + 1) % n;

            if (m.startsWith("/")) p.networkHandler.sendChatCommand(m.substring(1));
            else p.networkHandler.sendChatMessage(m);

            return;
        }
    }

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
            case 10 -> betterPaintingEnabled;
            case 11 -> placeThroughEnabled;
            case 12 -> spammerEnabled;
            case 13 -> noSignInteractEnabled;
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
            case 10 -> betterPaintingEnabled = now;
            case 11 -> placeThroughEnabled = now;
            case 12 -> { spammerEnabled = now; spammerTicks = 0; }
            case 13 -> noSignInteractEnabled = now;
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

    private static boolean holdsPainting() {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc.player != null
                && (mc.player.getMainHandStack().isOf(Items.PAINTING)
                || mc.player.getOffHandStack().isOf(Items.PAINTING));
    }

    private static boolean isPlaceThroughItem(ItemStack s) {
        return s.isOf(Items.COBWEB) || s.isOf(Items.WATER_BUCKET) || s.isOf(Items.LAVA_BUCKET);
    }

    public static boolean placeThroughActive() {
        if (!placeThroughEnabled) return false;

        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.player == null) return false;

        return isPlaceThroughItem(mc.player.getMainHandStack())
                || isPlaceThroughItem(mc.player.getOffHandStack());
    }

    private static boolean holdsWeapon() {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc.player != null
                && (mc.player.getMainHandStack().isIn(ItemTags.SWORDS)
                || mc.player.getMainHandStack().isIn(ItemTags.AXES));
    }

    public static void updateSwingScan() {
        swingScan = (swingThroughEnabled && holdsWeapon())
                || (hideEntityEnabled && (noBannerHit || noSignHit))
                || (betterPaintingEnabled && holdsPainting());
    }

    public static boolean isSwingBlock(BlockState s) {
        if (hideEntityEnabled && noBannerHit && s.getBlock() instanceof net.minecraft.block.AbstractBannerBlock) {
            return true;
        }

        if (hideEntityEnabled && noSignHit && s.getBlock() instanceof AbstractSignBlock) {
            return true;
        }

        if (betterPaintingEnabled && holdsPainting() && s.isOf(Blocks.COBWEB)) {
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
        p.setProperty("noBannerHit", String.valueOf(noBannerHit));
        p.setProperty("noPaintingHit", String.valueOf(noPaintingHit));
        p.setProperty("hideSigns", String.valueOf(hideSigns));
        p.setProperty("noSignHit", String.valueOf(noSignHit));
        p.setProperty("hideSand", String.valueOf(hideSand));
        p.setProperty("noSandHit", String.valueOf(noSandHit));
        p.setProperty("noSignInteractEnabled", String.valueOf(noSignInteractEnabled));
        p.setProperty("antyItemFrameEnabled", String.valueOf(antyItemFrameEnabled));
        p.setProperty("antyFrame", String.valueOf(antyFrame));
        p.setProperty("antyPot", String.valueOf(antyPot));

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
        p.setProperty("pearlMarkers", String.valueOf(pearlMarkers));

        p.setProperty("armorHoverEnabled", String.valueOf(armorHoverEnabled));
        p.setProperty("betterPaintingEnabled", String.valueOf(betterPaintingEnabled));
        p.setProperty("placeThroughEnabled", String.valueOf(placeThroughEnabled));
        p.setProperty("dripDelayDefault", String.valueOf(dripDelayDefault));

        p.setProperty("spammerEnabled", String.valueOf(spammerEnabled));
        p.setProperty("spammerInterval", String.valueOf(spammerInterval));
        p.setProperty("spammerCount", String.valueOf(spammerMessages.size()));

        for (int i = 0; i < spammerMessages.size(); i++) {
            p.setProperty("spammerMsg" + i, spammerMessages.get(i));
        }

        p.setProperty("autoZmiankaEnabled", String.valueOf(autoZmiankaEnabled));
        p.setProperty("zmiankaMode", String.valueOf(zmiankaMode));
        p.setProperty("zmiankaPercent", String.valueOf(zmiankaPercent));
        p.setProperty("zmiankaRate", String.valueOf(zmiankaRate));

        p.setProperty("logoEnabled", String.valueOf(logoEnabled));
        p.setProperty("logoAnim", String.valueOf(logoAnim));
        p.setProperty("logoScale", String.valueOf(logoScale));
        p.setProperty("logoX", String.valueOf(logoX));
        p.setProperty("logoY", String.valueOf(logoY));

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
        noBannerHit = Boolean.parseBoolean(p.getProperty("noBannerHit", "false").trim());
        noPaintingHit = Boolean.parseBoolean(p.getProperty("noPaintingHit", "false").trim());
        hideSigns = Boolean.parseBoolean(p.getProperty("hideSigns", "false").trim());
        noSignHit = Boolean.parseBoolean(p.getProperty("noSignHit", "false").trim());
        hideSand = Boolean.parseBoolean(p.getProperty("hideSand", "false").trim());
        noSandHit = Boolean.parseBoolean(p.getProperty("noSandHit", "false").trim());
        noSignInteractEnabled = Boolean.parseBoolean(p.getProperty("noSignInteractEnabled", "false").trim());

        antyItemFrameEnabled = Boolean.parseBoolean(
                p.getProperty("antyItemFrameEnabled", "false").trim()
        );

        antyFrame = Boolean.parseBoolean(p.getProperty("antyFrame", "true").trim());
        antyPot = Boolean.parseBoolean(p.getProperty("antyPot", "true").trim());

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

        pearlMarkers = Boolean.parseBoolean(p.getProperty("pearlMarkers", "true").trim());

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

        betterPaintingEnabled = Boolean.parseBoolean(p.getProperty("betterPaintingEnabled", "false").trim());
        placeThroughEnabled = Boolean.parseBoolean(p.getProperty("placeThroughEnabled", "false").trim());

        spammerEnabled = Boolean.parseBoolean(p.getProperty("spammerEnabled", "false").trim());

        try {
            spammerInterval = Math.max(1, Math.min(10, Integer.parseInt(p.getProperty("spammerInterval", "3").trim())));

            int cnt = Math.max(1, Math.min(5, Integer.parseInt(p.getProperty("spammerCount", "1").trim())));

            spammerMessages.clear();

            for (int i = 0; i < cnt; i++) {
                spammerMessages.add(p.getProperty("spammerMsg" + i, ""));
            }
        } catch (NumberFormatException ignored) {
            if (spammerMessages.isEmpty()) spammerMessages.add("");
        }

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

        logoEnabled = Boolean.parseBoolean(p.getProperty("logoEnabled", "true").trim());
        logoAnim = Boolean.parseBoolean(p.getProperty("logoAnim", "true").trim());

        try {
            logoScale = Math.max(0.5f, Math.min(2f, Float.parseFloat(p.getProperty("logoScale", "1").trim())));
            logoX = Float.parseFloat(p.getProperty("logoX", "0").trim());
            logoY = Float.parseFloat(p.getProperty("logoY", "0").trim());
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
