package com.ganhaoton.listentome.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ganhaoton.listentome.Debug;
import com.ganhaoton.listentome.ListenToMe;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** 负责 config/listentome/{chat,achievement,server} 下所有 JSON 的读写与 sha256 校验。双端各持一个实例。 */
public final class DataManager {
    public static final String DEBUG_ID = "listentome:debug";

    public static final DataManager INSTANCE = new DataManager();

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private final Map<String, ChatData> chats = new LinkedHashMap<>();
    private final Map<String, AchievementData> achievements = new LinkedHashMap<>();

    private DataManager() {
    }

    /** 本模组配置根目录：config/listentome。 */
    public Path configDir() {
        return FMLPaths.CONFIGDIR.get().resolve(ListenToMe.MODID);
    }

    public Path chatDir() {
        return configDir().resolve("chat");
    }

    public Path achievementDir() {
        return configDir().resolve("achievement");
    }

    public Path serverDir() {
        return configDir().resolve("server");
    }

    /** 旧版目录（升级时一次性复制进新目录，不删原文件）。 */
    private Path legacyDir(String name) {
        return FMLPaths.CONFIGDIR.get().resolve(name);
    }

    public Map<String, ChatData> chats() {
        return chats;
    }

    public Map<String, AchievementData> achievements() {
        return achievements;
    }

    public ChatData chat(String id) {
        return chats.get(id);
    }

    public AchievementData achievement(String id) {
        return achievements.get(id);
    }

    /** Windows 文件名不允许 ':' 与 '/'，用双下划线与双 dollar 转义，并在 JSON 内写 id 字段保真。 */
    public static String fileName(String id) {
        return id.replace(":", "__").replace("/", "$$") + ".json";
    }

    /** 从文件名反推 ID；JSON 里带 id 字段时优先用字段值。 */
    private static String idFromFileName(String fileName) {
        String base = fileName.endsWith(".json")
                ? fileName.substring(0, fileName.length() - 5) : fileName;
        return base.replace("$$", "/").replace("__", ":");
    }

    /** 扫描目录并重建内存数据；缺失的 debug 内容会自动写入。 */
    public void load() {
        Debug.log("DATA", "load 开始 configDir={}", configDir());
        chats.clear();
        achievements.clear();
        ensureDirs();
        migrateLegacy();

        loadChatFiles();
        loadAchievementFiles();
        Debug.log("DATA", "扫描完成 chat={} achievement={}", chats.keySet(), achievements.keySet());

        if (!chats.containsKey(DEBUG_ID)) {
            Debug.log("DATA", "创建默认 debug 对话");
            ChatData debug = defaultDebugChat();
            chats.put(DEBUG_ID, debug);
            saveChat(debug);
        }
        if (!achievements.containsKey(DEBUG_ID)) {
            Debug.log("DATA", "创建默认 debug 成就");
            AchievementData debug = defaultDebugAchievement();
            achievements.put(DEBUG_ID, debug);
            saveAchievement(debug);
        }
    }

    private void ensureDirs() {
        try {
            Files.createDirectories(chatDir());
            Files.createDirectories(achievementDir());
            Files.createDirectories(serverDir());
        } catch (IOException e) {
            ListenToMe.LOGGER.error("无法创建 Listen to me 配置目录", e);
        }
    }

    /** 把旧版 config/chat、config/achievement、config/server 的 JSON 复制到新目录（不覆盖、不删除旧文件）。 */
    private void migrateLegacy() {
        int copied = 0;
        for (String name : List.of("chat", "achievement", "server")) {
            Path oldDir = legacyDir(name);
            Path newDir = configDir().resolve(name);
            if (!Files.isDirectory(oldDir)) continue;
            try (Stream<Path> stream = Files.list(oldDir)) {
                for (Path old : stream.filter(p -> p.toString().endsWith(".json")).toList()) {
                    Path target = newDir.resolve(old.getFileName());
                    if (Files.exists(target)) continue;
                    try {
                        Files.copy(old, target, StandardCopyOption.COPY_ATTRIBUTES);
                        copied++;
                    } catch (IOException e) {
                        ListenToMe.LOGGER.error("迁移旧配置失败: {}", old, e);
                    }
                }
            } catch (IOException e) {
                ListenToMe.LOGGER.error("扫描旧配置目录失败: {}", oldDir, e);
            }
        }
        if (copied > 0) {
            ListenToMe.LOGGER.info("已从旧 config 目录复制 {} 个 JSON 到 {}", copied, configDir());
        }
    }

    private void loadChatFiles() {
        try (Stream<Path> stream = Files.list(chatDir())) {
            stream.filter(p -> p.toString().endsWith(".json")).sorted().forEach(path -> {
                try {
                    JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))
                            .getAsJsonObject();
                    String id = root.has("id") && root.get("id").isJsonPrimitive()
                            ? root.get("id").getAsString()
                            : idFromFileName(path.getFileName().toString());
                    chats.put(id, ChatData.fromJson(id, root));
                } catch (Exception e) {
                    ListenToMe.LOGGER.error("读取对话文件失败: {}", path, e);
                }
            });
        } catch (IOException e) {
            ListenToMe.LOGGER.error("扫描对话目录失败", e);
        }
    }

    private void loadAchievementFiles() {
        try (Stream<Path> stream = Files.list(achievementDir())) {
            stream.filter(p -> p.toString().endsWith(".json")).sorted().forEach(path -> {
                try {
                    JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8))
                            .getAsJsonObject();
                    String id = root.has("id") && root.get("id").isJsonPrimitive()
                            ? root.get("id").getAsString()
                            : idFromFileName(path.getFileName().toString());
                    achievements.put(id, AchievementData.fromJson(id, root));
                } catch (Exception e) {
                    ListenToMe.LOGGER.error("读取成就文件失败: {}", path, e);
                }
            });
        } catch (IOException e) {
            ListenToMe.LOGGER.error("扫描成就目录失败", e);
        }
    }

    private static ChatData defaultDebugChat() {
        ChatData data = new ChatData(DEBUG_ID);
        data.pages().add(new ChatData.Page(
                new TextEntry("system", TextEntry.DEFAULT_TITLE_COLOR),
                new TextEntry("看起来，测试通过了", TextEntry.DEFAULT_TEXT_COLOR)));
        data.pages().add(new ChatData.Page(
                new TextEntry("$playername$", TextEntry.DEFAULT_TITLE_COLOR),
                new TextEntry("这啥玩意？", TextEntry.DEFAULT_TEXT_COLOR)));
        // 默认 debug 对话读完自动弹 debug 成就（等价于旧版硬编码行为，现在可配置）
        data.achievement(DEBUG_ID);
        return data;
    }

    private static AchievementData defaultDebugAchievement() {
        AchievementData data = new AchievementData(DEBUG_ID);
        data.title("hello world");
        return data;
    }

    public void write(Path path, JsonObject root) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(root) + System.lineSeparator(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            ListenToMe.LOGGER.error("写入配置失败: {}", path, e);
        }
    }

    public void saveChat(ChatData data) {
        write(chatDir().resolve(fileName(data.id())), data.toJson());
    }

    public void saveAchievement(AchievementData data) {
        write(achievementDir().resolve(fileName(data.id())), data.toJson());
    }

    /** 创建空对话；已存在时返回 false。 */
    public boolean createChat(String id) {
        if (id == null || id.isBlank() || chats.containsKey(id)) return false;
        ChatData data = new ChatData(id);
        data.ensurePage(0);
        chats.put(id, data);
        saveChat(data);
        return true;
    }

    /** 创建空成就；已存在时返回 false。 */
    public boolean createAchievement(String id) {
        if (id == null || id.isBlank() || achievements.containsKey(id)) return false;
        AchievementData data = new AchievementData(id);
        achievements.put(id, data);
        saveAchievement(data);
        return true;
    }

    public void setChatText(String id, int page, String text) {
        ChatData data = chats.computeIfAbsent(id, k -> {
            ChatData created = new ChatData(k);
            created.ensurePage(0);
            return created;
        });
        data.ensurePage(page);
        data.setText(page, text);
        saveChat(data);
    }

    public void setChatTitle(String id, int page, String title) {
        ChatData data = chats.computeIfAbsent(id, k -> {
            ChatData created = new ChatData(k);
            created.ensurePage(0);
            return created;
        });
        data.ensurePage(page);
        data.setTitle(page, title);
        saveChat(data);
    }

    /** 设置对话读完后自动弹出的成就 ID。 */
    public void setChatAchievement(String id, String achievementId, boolean clear) {
        ChatData data = chats.computeIfAbsent(id, k -> {
            ChatData created = new ChatData(k);
            created.ensurePage(0);
            return created;
        });
        data.achievement(clear ? "" : achievementId);
        saveChat(data);
    }

    public void setAchievementTitle(String id, String title) {
        AchievementData data = achievements.computeIfAbsent(id, AchievementData::new);
        data.title(title);
        saveAchievement(data);
    }

    /* ---------- 双端同步：chatlist 清单记录 sha256 ---------- */

    /** 写入从服务端同步下来的清单：{"chat":{"id":"sha256"},"achievement":{"id":"sha256"}}。 */
    public void saveServerList(String serverKey, Map<String, String> chatHashes,
                               Map<String, String> achievementHashes) {
        JsonObject root = new JsonObject();
        JsonObject chatObject = new JsonObject();
        chatHashes.forEach(chatObject::addProperty);
        JsonObject achievementObject = new JsonObject();
        achievementHashes.forEach(achievementObject::addProperty);
        root.add("chat", chatObject);
        root.add("achievement", achievementObject);
        write(serverDir().resolve(sha256(serverKey) + ".json"), root);
    }

    /** 本地持久化文件内容的 sha256；文件不存在返回 null。 */
    public String fileSha256(Path path) {
        try {
            if (!Files.isRegularFile(path)) return null;
            return sha256(Files.readString(path, StandardCharsets.UTF_8).trim());
        } catch (IOException e) {
            ListenToMe.LOGGER.error("计算文件 sha256 失败: {}", path, e);
            return null;
        }
    }

    public String chatFileSha256(String id) {
        return fileSha256(chatDir().resolve(fileName(id)));
    }

    public String achievementFileSha256(String id) {
        return fileSha256(achievementDir().resolve(fileName(id)));
    }

    /** 规范化 JSON 内容的 sha256（与 fileSha256 对写盘文件的结果一致，不受行尾影响）。 */
    public static String jsonSha256(JsonObject root) {
        return sha256(GSON.toJson(root));
    }

    /** 同步下发的对话内容：优先读磁盘原文，保证与清单 sha256 一致。 */
    public String syncChatContent(String id) {
        Path path = chatDir().resolve(fileName(id));
        try {
            if (Files.isRegularFile(path)) return Files.readString(path, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            ListenToMe.LOGGER.error("读取同步对话失败: {}", id, e);
        }
        ChatData data = chats.get(id);
        return data == null ? "" : GSON.toJson(data.toJson());
    }

    /** 同步下发的成就内容：优先读磁盘原文，保证与清单 sha256 一致。 */
    public String syncAchievementContent(String id) {
        Path path = achievementDir().resolve(fileName(id));
        try {
            if (Files.isRegularFile(path)) return Files.readString(path, StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            ListenToMe.LOGGER.error("读取同步成就失败: {}", id, e);
        }
        AchievementData data = achievements.get(id);
        return data == null ? "" : GSON.toJson(data.toJson());
    }

    /** 客户端按 sha256 校验后覆盖写盘并刷新内存。返回写入数量。 */
    public int applySyncedFiles(JsonObject chatFiles, JsonObject achievementFiles) {
        int applied = 0;
        if (chatFiles != null) {
            for (Map.Entry<String, JsonElement> entry : chatFiles.entrySet()) {
                String id = entry.getKey();
                if (!entry.getValue().isJsonObject()) continue;
                JsonObject item = entry.getValue().getAsJsonObject();
                String content = item.has("json") && item.get("json").isJsonPrimitive()
                        ? item.get("json").getAsString() : null;
                String expected = item.has("sha256") && item.get("sha256").isJsonPrimitive()
                        ? item.get("sha256").getAsString() : null;
                if (content == null || expected == null || !expected.equals(sha256(content.trim()))) {
                    ListenToMe.LOGGER.warn("同步对话 {} sha256 校验失败，已跳过", id);
                    continue;
                }
                try {
                    JsonObject root = JsonParser.parseString(content).getAsJsonObject();
                    ChatData data = ChatData.fromJson(id, root);
                    chats.put(id, data);
                    write(chatDir().resolve(fileName(id)), root);
                    applied++;
                } catch (Exception e) {
                    ListenToMe.LOGGER.error("应用同步对话失败: {}", id, e);
                }
            }
        }
        if (achievementFiles != null) {
            for (Map.Entry<String, JsonElement> entry : achievementFiles.entrySet()) {
                String id = entry.getKey();
                if (!entry.getValue().isJsonObject()) continue;
                JsonObject item = entry.getValue().getAsJsonObject();
                String content = item.has("json") && item.get("json").isJsonPrimitive()
                        ? item.get("json").getAsString() : null;
                String expected = item.has("sha256") && item.get("sha256").isJsonPrimitive()
                        ? item.get("sha256").getAsString() : null;
                if (content == null || expected == null || !expected.equals(sha256(content.trim()))) {
                    ListenToMe.LOGGER.warn("同步成就 {} sha256 校验失败，已跳过", id);
                    continue;
                }
                try {
                    JsonObject root = JsonParser.parseString(content).getAsJsonObject();
                    achievements.put(id, AchievementData.fromJson(id, root));
                    write(achievementDir().resolve(fileName(id)), root);
                    applied++;
                } catch (Exception e) {
                    ListenToMe.LOGGER.error("应用同步成就失败: {}", id, e);
                }
            }
        }
        return applied;
    }

    public static String sha256(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) sb.append(String.format("%02x", b & 0xFF));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 不支持 SHA-256", e);
        }
    }

    /** 只删除本模组 chat、achievement、server 下的 JSON 文件，不碰目录本身，也不碰 Minecraft 文件。 */
    public void cleanAll() {
        int deleted = 0;
        for (Path dir : List.of(chatDir(), achievementDir(), serverDir())) {
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> stream = Files.list(dir)) {
                for (Path p : stream.filter(x -> x.toString().endsWith(".json")).toList()) {
                    try {
                        Files.deleteIfExists(p);
                        deleted++;
                    } catch (IOException e) {
                        ListenToMe.LOGGER.error("删除失败: {}", p, e);
                    }
                }
            } catch (IOException e) {
                ListenToMe.LOGGER.error("清理目录失败: {}", dir, e);
            }
        }
        chats.clear();
        achievements.clear();
        ListenToMe.LOGGER.warn("已删除 {} 个 Listen to me 数据文件。", deleted);
    }

    /** 删除单个对话（内存 + 文件）；不存在返回 false。 */
    public boolean deleteChat(String id) {
        ChatData removed = chats.remove(id);
        if (removed == null) return false;
        deleteFile(chatDir().resolve(fileName(id)));
        return true;
    }

    /** 删除单个成就（内存 + 文件）；不存在返回 false。 */
    public boolean deleteAchievement(String id) {
        AchievementData removed = achievements.remove(id);
        if (removed == null) return false;
        deleteFile(achievementDir().resolve(fileName(id)));
        return true;
    }

    private void deleteFile(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            ListenToMe.LOGGER.error("删除文件失败: {}", path, e);
        }
    }

    public List<String> chatIds() {
        return new ArrayList<>(chats.keySet());
    }

    public List<String> achievementIds() {
        return new ArrayList<>(achievements.keySet());
    }
}
