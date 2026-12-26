package com.ganhaoton.listentome;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ganhaoton.listentome.client.ClientHandler;
import com.ganhaoton.listentome.command.IdArgument;
import com.ganhaoton.listentome.data.AchievementData;
import com.ganhaoton.listentome.data.ChatData;
import com.ganhaoton.listentome.data.DataManager;
import com.ganhaoton.listentome.network.ModPayloads;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;

@Mod(ListenToMe.MODID)
public final class ListenToMe {
    public static final String MODID = "listentome";
    public static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new Gson();

    public ListenToMe(IEventBus modEventBus) {
        // 自定义命令参数类型必须在 mod bus 注册，否则命令树同步到客户端时抛
        // "Unrecognized argument type"，进入单人世界失败（显示为"无效的玩家数据"）。
        IdArgument.register(modEventBus);
        Debug.log("INIT", "构造开始 dist={} debug={}",
                FMLLoader.getDist().isClient() ? "CLIENT" : "SERVER", Debug.ENABLED);
        try {
            DataManager.INSTANCE.load();
            Debug.log("INIT", "数据加载完成 chat={} achievement={}",
                    DataManager.INSTANCE.chats().size(), DataManager.INSTANCE.achievements().size());
        } catch (Throwable t) {
            Debug.error("INIT", "数据加载异常", t);
            throw t;
        }
        LOGGER.info("Listen to me / 听我说 已加载");
    }

    /* ---------------- 跨模组调用 API ---------------- */

    /** 其他模组调用 com.ganhaoton.listentome.ListenToMe.showchat(id) 触发对话。 */
    public static void showchat(String id) {
        if (id == null) return;
        ChatData data = DataManager.INSTANCE.chat(id);
        if (data == null) {
            LOGGER.warn("对话 '{}' 不存在，无法触发", id);
            return;
        }
        if (FMLLoader.getDist().isClient()) {
            ClientHandler.showLocalChat(data);
        } else {
            showChatTo(id, null);
        }
    }

    /** 其他模组调用 com.ganhaoton.listentome.ListenToMe.showachievement(id) 触发成就。 */
    public static void showachievement(String id) {
        if (id == null) return;
        AchievementData data = DataManager.INSTANCE.achievement(id);
        if (data == null) {
            LOGGER.warn("成就 '{}' 不存在，无法触发", id);
            return;
        }
        if (FMLLoader.getDist().isClient()) {
            ClientHandler.showLocalAchievement(data);
        } else {
            showAchievementTo(id, null);
        }
    }

    /* ---------------- 服务端触发 ---------------- */

    /** player 为 null 时广播给所有在线玩家。 */
    public static void showChatTo(String id, ServerPlayer player) {
        ChatData data = DataManager.INSTANCE.chat(id);
        if (data == null) return;
        ModPayloads.ShowChatPayload payload =
                new ModPayloads.ShowChatPayload(GSON.toJson(data.toJson()));
        if (player != null) PacketDistributor.sendToPlayer(player, payload);
        else PacketDistributor.sendToAllPlayers(payload);
        // 注意：debug 成就不在这里发。由客户端在对话读完最后一页后发 achievement 请求，
        // 服务端再推送成就，保证"对话结束后弹出"的时序。
    }

    /** 对话读完：按对话自身配置的 achievement 字段拉起关联成就。 */
    public static void onDialogueFinished(net.minecraft.world.entity.player.Player player, String chatId) {
        ChatData chat = DataManager.INSTANCE.chat(chatId);
        if (chat == null) return;
        String achievementId = chat.achievement();
        if (achievementId == null || achievementId.isBlank()) return;
        Debug.log("ACH", "对话读完，发放关联成就 player={} chat={} achievement={}",
                player == null ? "null" : player.getGameProfile().getName(), chatId, achievementId);
        if (player instanceof ServerPlayer sp) {
            showAchievementTo(achievementId, sp);
        } else {
            // 单人/客户端侧：本地直接弹
            AchievementData ach = DataManager.INSTANCE.achievement(achievementId);
            if (ach != null) ClientHandler.showLocalAchievement(ach);
        }
    }

    /** player 为 null 时广播给所有在线玩家。 */
    public static void showAchievementTo(String id, ServerPlayer player) {
        AchievementData data = DataManager.INSTANCE.achievement(id);
        if (data == null) return;
        ModPayloads.ShowAchievementPayload payload =
                new ModPayloads.ShowAchievementPayload(GSON.toJson(data.toJson()));
        if (player != null) PacketDistributor.sendToPlayer(player, payload);
        else PacketDistributor.sendToAllPlayers(payload);
    }

    public static void syncListsToAll() {
        PacketDistributor.sendToAllPlayers(new ModPayloads.SyncListPayload(listJson()));
    }

    /** chatlist 清单：每个对话/成就 ID 对应持久化文件的 sha256。 */
    private static String listJson() {
        JsonObject root = new JsonObject();
        JsonObject chats = new JsonObject();
        DataManager.INSTANCE.chatIds().forEach(id ->
                chats.addProperty(id, DataManager.sha256(DataManager.INSTANCE.syncChatContent(id))));
        JsonObject achievements = new JsonObject();
        DataManager.INSTANCE.achievementIds().forEach(id ->
                achievements.addProperty(id, DataManager.sha256(DataManager.INSTANCE.syncAchievementContent(id))));
        root.add("chat", chats);
        root.add("achievement", achievements);
        return GSON.toJson(root);
    }

    /** 客户端按 sha256 比对后请求差异文件，服务端只回传请求的内容；按 800KB 分片避免超出载荷上限。 */
    public static void onSyncRequest(net.minecraft.world.entity.player.Player player, String json) {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            Batch batch = new Batch();
            addRequested(root.get("chat"), true, batch, serverPlayer);
            addRequested(root.get("achievement"), false, batch, serverPlayer);
            batch.flush(serverPlayer);
        } catch (Throwable t) {
            LOGGER.error("处理同步请求失败", t);
        }
    }

    private static void addRequested(JsonElement idsEl, boolean isChat, Batch batch, ServerPlayer player) {
        if (idsEl == null || !idsEl.isJsonArray()) return;
        for (JsonElement idEl : idsEl.getAsJsonArray()) {
            String id = idEl.getAsString();
            String content = isChat
                    ? DataManager.INSTANCE.syncChatContent(id)
                    : DataManager.INSTANCE.syncAchievementContent(id);
            if (content.isEmpty()) continue;
            if (batch.chars + content.length() > Batch.MAX_CHARS) batch.flush(player);
            batch.add(isChat, id, content);
        }
    }

    private static final class Batch {
        private static final int MAX_CHARS = 800_000;
        private JsonObject chats = new JsonObject();
        private JsonObject achievements = new JsonObject();
        private int chars;
        private int count;

        private void add(boolean isChat, String id, String content) {
            JsonObject item = new JsonObject();
            item.addProperty("sha256", DataManager.sha256(content));
            item.addProperty("json", content);
            (isChat ? chats : achievements).add(id, item);
            chars += content.length();
            count++;
        }

        private void flush(ServerPlayer player) {
            if (count == 0) return;
            JsonObject files = new JsonObject();
            files.add("chat", chats);
            files.add("achievement", achievements);
            Debug.log("NET", "响应同步请求 chat={} achievement={}", chats.size(), achievements.size());
            PacketDistributor.sendToPlayer(player,
                    new ModPayloads.SyncFilesPayload(GSON.toJson(files)));
            chats = new JsonObject();
            achievements = new JsonObject();
            chars = 0;
            count = 0;
        }
    }

    @EventBusSubscriber(modid = MODID)
    public static final class ServerEvents {
        private ServerEvents() {
        }

        @SubscribeEvent
        public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player)) return;
            Debug.log("LOGIN", "玩家登录 name={} uuid={}",
                    player.getGameProfile().getName(), player.getUUID());
            // 登录同步失败绝不能让连接断开（单人世界会报"无效的玩家数据"）。
            // 用 try/catch 兜底，宁可不同步列表，也不能踢掉玩家。
            try {
                String json = listJson();
                Debug.log("LOGIN", "准备发送列表同步 json={}", json);
                PacketDistributor.sendToPlayer(player, new ModPayloads.SyncListPayload(json));
                Debug.log("LOGIN", "列表同步已发送");
            } catch (Throwable t) {
                Debug.error("LOGIN", "发送列表同步失败（已吞掉，不影响登录）", t);
            }
        }
    }
}
