package com.ganhaoton.listentome.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.ganhaoton.listentome.Debug;
import com.ganhaoton.listentome.ListenToMe;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** 负责 config/chat、config/achievement、config/server 下所有 JSON 的读写。双端各持一个实例。 */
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

    public Path chatDir() {
        return FMLPaths.CONFIGDIR.get().resolve("chat");
    }

    public Path achievementDir() {
        return FMLPaths.CONFIGDIR.get().resolve("achievement");
    }

    public Path serverDir() {
        return FMLPaths.CONFIGDIR.get().resolve("server");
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
        Debug.log("DATA", "load 开始 chatDir={}", chatDir());
        chats.clear();
        achievements.clear();
        ensureDirs();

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

    private void write(Path path, JsonObject root) {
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

    /** 写入从服务端同步下来的 ID 列表。 */
    public void saveServerList(String serverKey, List<String> chatIds, List<String> achievementIds) {
        JsonObject root = new JsonObject();
        com.google.gson.JsonArray chatArray = new com.google.gson.JsonArray();
        chatIds.forEach(chatArray::add);
        com.google.gson.JsonArray achievementArray = new com.google.gson.JsonArray();
        achievementIds.forEach(achievementArray::add);
        root.add("chat", chatArray);
        root.add("achievement", achievementArray);
        write(serverDir().resolve(sha256(serverKey) + ".json"), root);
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

    /** 只删除本模组三个目录下的 JSON 文件，不碰目录本身，也不碰 Minecraft 文件。 */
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
