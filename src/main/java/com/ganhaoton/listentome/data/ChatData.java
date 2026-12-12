package com.ganhaoton.listentome.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;

/** 一个对话：ID + 若干页 + 可选关联成就。 */
public final class ChatData {
    private final String id;
    private final List<Page> pages = new ArrayList<>();
    /** 读完这个对话后自动弹出的成就 ID；空表示不弹。 */
    private String achievement = "";

    public record Page(TextEntry title, TextEntry text) {
    }

    public ChatData(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String achievement() {
        return achievement;
    }

    public void achievement(String achievement) {
        this.achievement = achievement == null ? "" : achievement;
    }

    public List<Page> pages() {
        return pages;
    }

    public int pageCount() {
        return pages.size();
    }

    /** 保证至少有一页，返回指定页（越界时返回最后一页）。 */
    public Page page(int index) {
        if (pages.isEmpty()) {
            pages.add(new Page(new TextEntry("", TextEntry.DEFAULT_TITLE_COLOR),
                    new TextEntry("", TextEntry.DEFAULT_TEXT_COLOR)));
        }
        int i = Math.max(0, Math.min(index, pages.size() - 1));
        return pages.get(i);
    }

    public void setTitle(int index, String title) {
        Page old = page(index);
        pages.set(index, new Page(new TextEntry(title, old.title().color()), old.text()));
    }

    public void setText(int index, String text) {
        Page old = page(index);
        pages.set(index, new Page(old.title(), new TextEntry(text, old.text().color())));
    }

    /** 若页码超出当前页数，用空页补齐。 */
    public void ensurePage(int index) {
        if (pages.isEmpty()) pages.add(emptyPage());
        while (pages.size() <= index) pages.add(emptyPage());
    }

    private static Page emptyPage() {
        return new Page(new TextEntry("", TextEntry.DEFAULT_TITLE_COLOR),
                new TextEntry("", TextEntry.DEFAULT_TEXT_COLOR));
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("id", id);
        root.addProperty("page", pages.size());
        if (!achievement.isBlank()) {
            root.addProperty("achievement", achievement);
        }

        if (pages.size() == 1) {
            root.add("title", pages.get(0).title().toJson());
            root.add("text", pages.get(0).text().toJson());
        } else {
            JsonArray titles = new JsonArray();
            JsonArray texts = new JsonArray();
            for (Page p : pages) {
                titles.add(p.title().toJson());
                texts.add(p.text().toJson());
            }
            root.add("title", titles);
            root.add("text", texts);
        }
        return root;
    }

    /**
     * 兼容三种写法：
     * 1) 单页 ["文本","颜色"]
     * 2) 多页 [["文本","颜色"], ...]
     * 3) 纯字符串或字符串数组（颜色走默认值）
     * "page" 字段只作为页数提示，实际以 title/text 元素数量为准。
     */
    public static ChatData fromJson(String id, JsonObject root) {
        ChatData data = new ChatData(id);
        if (root.has("achievement") && root.get("achievement").isJsonPrimitive()) {
            data.achievement = root.get("achievement").getAsString();
        }

        JsonElement titleEl = root.get("title");
        JsonElement textEl = root.get("text");

        int titleCount = arrayCount(titleEl);
        int textCount = arrayCount(textEl);
        int pageHint = root.has("page") && root.get("page").isJsonPrimitive()
                ? Math.max(1, root.get("page").getAsInt()) : 1;
        int count = Math.max(1, Math.max(pageHint, Math.max(titleCount, textCount)));

        for (int i = 0; i < count; i++) {
            TextEntry title = TextEntry.fromJson(pick(titleEl, i), TextEntry.DEFAULT_TITLE_COLOR);
            TextEntry text = TextEntry.fromJson(pick(textEl, i), TextEntry.DEFAULT_TEXT_COLOR);
            data.pages.add(new Page(title, text));
        }
        return data;
    }

    /** 判断某元素代表几页：数组的数组取长度，普通数组/字符串算 1 页。 */
    private static int arrayCount(JsonElement el) {
        if (el == null || !el.isJsonArray()) return el == null ? 0 : 1;
        JsonArray a = el.getAsJsonArray();
        if (a.isEmpty()) return 1;
        return a.get(0).isJsonArray() ? a.size() : 1;
    }

    /** 取第 i 页对应的元素；多页时取 a[i]，单页时直接取 a。 */
    private static JsonElement pick(JsonElement el, int i) {
        if (el == null) return null;
        if (el.isJsonArray()) {
            JsonArray a = el.getAsJsonArray();
            if (a.isEmpty()) return null;
            if (a.get(0).isJsonArray()) {
                return i < a.size() ? a.get(i) : null;
            }
            return a; // 单页：整个数组就是 ["文本","颜色"]
        }
        return i == 0 ? new JsonPrimitive(el.getAsString()) : null;
    }
}
