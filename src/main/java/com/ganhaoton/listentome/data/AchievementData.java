package com.ganhaoton.listentome.data;

import com.google.gson.JsonObject;

/** 一个成就：ID + 大标题（已按要求移除 subtitle 支持）。 */
public final class AchievementData {
    private final String id;
    private TextEntry title;

    public AchievementData(String id) {
        this.id = id;
        this.title = new TextEntry("", TextEntry.DEFAULT_ACHIEVEMENT_TITLE_COLOR);
    }

    public String id() {
        return id;
    }

    public TextEntry title() {
        return title;
    }

    public void title(String title) {
        this.title.text(title);
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("id", id);
        root.add("title", title.toJson());
        return root;
    }

    public static AchievementData fromJson(String id, JsonObject root) {
        AchievementData data = new AchievementData(id);
        data.title = TextEntry.fromJson(root.get("title"), TextEntry.DEFAULT_ACHIEVEMENT_TITLE_COLOR);
        return data;
    }
}
