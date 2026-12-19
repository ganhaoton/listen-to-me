package com.ganhaoton.listentome.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ganhaoton.listentome.Debug;
import com.ganhaoton.listentome.ListenToMe;
import com.ganhaoton.listentome.data.AchievementData;
import com.ganhaoton.listentome.data.ChatData;
import com.ganhaoton.listentome.data.DataManager;
import com.ganhaoton.listentome.network.ModPayloads;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** 客户端状态中心：接收网络数据、管理动画与输入、驱动渲染。 */
@EventBusSubscriber(modid = ListenToMe.MODID, value = Dist.CLIENT)
public final class ClientHandler {
    private static final Gson GSON = new Gson();
    private static final long ACHIEVEMENT_DURATION = 4500L;
    private static final long FADE_IN = 200L;

    private static ChatData chat;
    private static String chatId;
    private static int page;
    private static long chatStart;

    private static AchievementData achievement;
    private static long achievementStart;

    /** 对话期间替换成这个，原版 KeyboardInput.tick 无法把按键写回玩家。 */
    private static final net.minecraft.client.player.Input FROZEN_INPUT =
            new net.minecraft.client.player.Input();
    private static net.minecraft.client.player.Input savedInput;
    private static int lockCheckTimer;

    /** 对话期间把 options.hideGui 压成 true（等同 F1），连带隐藏其他模组尊重 hideGui 的 HUD。 */
    private static boolean savedHideGui;
    private static boolean hideGuiLocked;

    private ClientHandler() {
    }

    private static void hideHud(Minecraft mc) {
        if (!hideGuiLocked) {
            savedHideGui = mc.options.hideGui;
            hideGuiLocked = true;
        }
        mc.options.hideGui = true;
    }

    private static void restoreHud(Minecraft mc) {
        if (hideGuiLocked) {
            mc.options.hideGui = savedHideGui;
            hideGuiLocked = false;
        }
    }

    /* ---------- 触发入口 ---------- */

    public static void showLocalChat(ChatData data) {
        chat = data;
        chatId = data.id();
        page = 0;
        chatStart = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (chat == null) return;
            hideHud(mc);
            // 展示对话前先关闭其他界面（背包/菜单等），避免"状态设了但界面没开"的死锁：
            // 关掉旧界面后输入冻结和 HUD 隐藏都留着，却没有任何对话显示，只能靠 show 命令救。
            if (!(mc.screen instanceof DialogueScreen)) {
                mc.setScreen(new DialogueScreen());
            }
        });
    }

    /** 供 DialogueScreen 绘制当前页。 */
    public static void renderChat(GuiGraphics g) {
        if (chat == null) return;
        float alpha = Math.min(1F, (System.currentTimeMillis() - chatStart) / (float) FADE_IN);
        OverlayRenderer.renderChat(g, chat, page, alpha);
    }

    /** 推进一页；返回是否仍在对话中（false 表示已结束）。 */
    public static boolean advanceChat() {
        if (chat == null) return false;
        if (page + 1 < chat.pageCount()) {
            page++;
            return true;
        }
        String finishedId = chatId;
        chat = null;
        chatId = null;
        Minecraft mc = Minecraft.getInstance();
        restoreHud(mc);
        mc.execute(() -> {
            if (mc.screen instanceof DialogueScreen) mc.setScreen(null);
        });
        if (finishedId != null) {
            if (mc.player != null && mc.player.connection != null) {
                PacketDistributor.sendToServer(new ModPayloads.DialogueFinishedPayload(finishedId));
            } else {
                ListenToMe.onDialogueFinished(null, finishedId);
            }
        }
        return false;
    }

    /** Esc 中途退出，不发放成就，仅清状态。 */
    public static void abortChat() {
        chat = null;
        chatId = null;
        restoreHud(Minecraft.getInstance());
    }

    public static void showLocalAchievement(AchievementData data) {
        achievement = data;
        achievementStart = System.currentTimeMillis();
    }

    public static void onChatPayload(String json) {
        Debug.log("CLIENT", "收到对话载荷 len={}", json.length());
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            String id = root.has("id") && root.get("id").isJsonPrimitive()
                    ? root.get("id").getAsString() : "unknown";
            showLocalChat(ChatData.fromJson(id, root));
            Debug.log("CLIENT", "对话已显示 id={}", id);
        } catch (Throwable t) {
            Debug.error("CLIENT", "解析对话载荷失败", t);
        }
    }

    public static void onAchievementPayload(String json) {
        Debug.log("CLIENT", "收到成就载荷 len={}", json.length());
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            String id = root.has("id") && root.get("id").isJsonPrimitive()
                    ? root.get("id").getAsString() : "unknown";
            showLocalAchievement(AchievementData.fromJson(id, root));
            Debug.log("CLIENT", "成就已显示 id={}", id);
        } catch (Throwable t) {
            Debug.error("CLIENT", "解析成就载荷失败", t);
        }
    }

    /** 按服务端指示崩溃本客户端。多人游戏里只影响自己，服务器和其他玩家不受影响。 */
    public static void onCrashPayload(String message) {
        Debug.log("CLIENT", "收到崩溃指令: {}", message);
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            var report = net.minecraft.CrashReport.forThrowable(
                    new RuntimeException(message), "[Listen to me] clean all");
            Minecraft.crash(mc, mc.gameDirectory, report);
        });
    }

    public static void onSyncListPayload(String json) {
        Debug.log("CLIENT", "收到列表同步载荷 len={}", json.length());
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            List<String> chatIds = strings(root.get("chat"));
            List<String> achievementIds = strings(root.get("achievement"));
            String key = serverKey();
            Debug.log("CLIENT", "写入服务器列表 key={} chat={} ach={}", key, chatIds, achievementIds);
            DataManager.INSTANCE.saveServerList(key, chatIds, achievementIds);
            Debug.log("CLIENT", "列表同步完成");
        } catch (Throwable t) {
            Debug.error("CLIENT", "处理列表同步失败（已吞掉）", t);
        }
    }

    private static List<String> strings(JsonElement element) {
        List<String> result = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            array.forEach(e -> result.add(e.getAsString()));
        }
        return result;
    }

    private static String serverKey() {
        Minecraft mc = Minecraft.getInstance();
        ServerData data = mc.getCurrentServer();
        return data != null && data.ip != null ? data.ip : "local";
    }

    /* ---------- 事件 ---------- */

    /** 对话激活时取消原版 HUD（热键栏/准星/血条等）。对话 UI 由 DialogueScreen 绘制。 */
    @SubscribeEvent
    public static void renderPre(RenderGuiEvent.Pre event) {
        if (chat == null) return;
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        GuiGraphics g = event.getGuiGraphics();
        long now = System.currentTimeMillis();

        if (achievement != null) {
            long t = now - achievementStart;
            if (t >= ACHIEVEMENT_DURATION) {
                achievement = null;
            } else {
                float progress = Math.min(1F, Math.max(0F, t / 300F));
                float fade = t < ACHIEVEMENT_DURATION - 800L
                        ? 1F
                        : (ACHIEVEMENT_DURATION - t) / 800F;
                OverlayRenderer.renderAchievement(g, achievement, progress, fade);
            }
        }
    }

    /**
     * 对话期间冻结玩家输入（双保险，DialogueScreen 已接管键盘）。
     * 对话结束后等推进键完全松开再恢复，避免空格带出一次跳跃。
     */
    @SubscribeEvent
    public static void tickPre(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            resetInputState(mc);
            return;
        }

        if (chat != null) {
            // 自愈：对话状态还在，但界面不是对话界面（背包等界面被关掉后就会出现）。
            // 这种情况输入/HUD 都被锁着却看不到对话，必须重新拉起，否则只能靠 show 命令救。
            if (!(mc.screen instanceof DialogueScreen)) {
                mc.execute(() -> {
                    if (chat != null && !(mc.screen instanceof DialogueScreen)) {
                        hideHud(mc);
                        mc.setScreen(new DialogueScreen());
                    }
                });
            }
            freezeInput(mc);
        } else if (!advanceKeyDown(mc)) {
            restoreInput(mc);
        }
    }

    /** 替换 input；每 20 tick（1 秒）才做一次较重的同步，引用比较本身极轻。 */
    private static void freezeInput(Minecraft mc) {
        if (mc.player.input != FROZEN_INPUT) {
            savedInput = mc.player.input;
            mc.player.input = FROZEN_INPUT;
            lockCheckTimer = 20;
        } else if (--lockCheckTimer > 0) {
            return;
        } else {
            lockCheckTimer = 20;
        }
        mc.player.setSprinting(false);
        mc.player.setShiftKeyDown(false);
        var motion = mc.player.getDeltaMovement();
        mc.player.setDeltaMovement(0D, motion.y, 0D);
    }

    private static void restoreInput(Minecraft mc) {
        if (mc.player.input != FROZEN_INPUT) {
            savedInput = null;
            return;
        }
        mc.player.input = (savedInput != null && savedInput != FROZEN_INPUT)
                ? savedInput
                : new net.minecraft.client.player.KeyboardInput(mc.options);
        savedInput = null;
        lockCheckTimer = 0;
        if (mc.screen == null && !mc.mouseHandler.isMouseGrabbed()) {
            mc.mouseHandler.grabMouse();
        }
    }

    private static boolean advanceKeyDown(Minecraft mc) {
        return mc.mouseHandler.isLeftPressed() || isSpaceDown(mc);
    }

    private static boolean isSpaceDown(Minecraft mc) {
        var window = mc.getWindow();
        return window != null && InputConstants.isKeyDown(window.getWindow(), InputConstants.KEY_SPACE);
    }

    private static void resetInputState(Minecraft mc) {
        savedInput = null;
        lockCheckTimer = 0;
        restoreHud(mc);
    }
}
