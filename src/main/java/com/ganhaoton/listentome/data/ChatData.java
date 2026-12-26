package com.ganhaoton.listentome.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;

/** 一个对话：ID + 若干页 + 可选关联成就。每页正文支持一行内多段不同颜色。 */
public final class ChatData {
    private final String id;
    private final List<Page> pages = new ArrayList<>();
    /** 读完这个对话后自动弹出的成就 ID；空表示不弹。 */
    private String achievement = "";

    /** title 为单段讲述者；text 为正文段落列表，同一行内可连续渲染多段不同颜色。 */
    public record Page(TextEntry title, List<TextEntry> text) {
        public Page(TextEntry title, TextEntry text) {
            this(title, List.of(text));
        }

        /** 拼接纯文本，供命令/日志使用。 */
        public String textString() {
            StringBuilder sb = new StringBuilder();
            for (TextEntry segment : text) {
                sb.append(segment.text());
            }
            return sb.toString();
        }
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
            pages.add(emptyPage());
        }
        int i = Math.max(0, Math.min(index, pages.size() - 1));
        return pages.get(i);
    }

    public void setTitle(int index, String title) {
        Page old = page(index);
        pages.set(index, new Page(new TextEntry(title, old.title().color()), old.text()));
    }

    /** 命令设置纯文本：保留第一段原有颜色，重置为单段。 */
    public void setText(int index, String text) {
        Page old = page(index);
        int color = old.text().isEmpty() ? TextEntry.DEFAULT_TEXT_COLOR : old.text().get(0).color();
        pages.set(index, new Page(old.title(), new TextEntry(text, color)));
    }

    public void setTextSegments(int index, List<TextEntry> segments) {
        Page old = page(index);
        pages.set(index, new Page(old.title(), List.copyOf(segments)));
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
            root.add("text", textJson(pages.get(0).text()));
        } else {
            JsonArray titles = new JsonArray();
            JsonArray texts = new JsonArray();
            for (Page p : pages) {
                titles.add(p.title().toJson());
                texts.add(textJson(p.text()));
            }
            root.add("title", titles);
            root.add("text", texts);
        }
        return root;
    }

    /** 单段继续写 ["文本","#颜色"]；多段写 [{"text":"...","color":"#..."}, ...]。 */
    private static JsonArray textJson(List<TextEntry> segments) {
        JsonArray array = new JsonArray();
        if (segments.size() == 1) {
            return segments.get(0).toJson();
        }
        for (TextEntry segment : segments) {
            array.add(segment.toSegmentJson());
        }
        return array;
    }

    /**
     * 兼容写法：
     * 1) 单页 ["文本","颜色"] 或单页多段 [{"text":"A","color":"#F00"},{"text":"B","color":"#0F0"}]
     * 2) 多页 [["文本","颜色"], ...] 或每页混合 [[{"text":"A","color":"#F00"},...], ["文本","颜色"]]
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
            List<TextEntry> text = parseSegments(pick(textEl, i));
            data.pages.add(new Page(title, text));
        }
        return data;
    }

    /** 判断某元素代表几页：外层数组首元素仍是数组时为多页，否则是单页（含对象段数组）。 */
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
            return a; // 单页：整个数组就是 ["文本","颜色"] 或对象段数组
        }
        return i == 0 ? new JsonPrimitive(el.getAsString()) : null;
    }

    /** 解析单页正文：对象段数组→多段；其余按旧 ["文本","颜色"] / 字符串处理。 */
    private static List<TextEntry> parseSegments(JsonElement el) {
        if (el != null && el.isJsonArray()) {
            JsonArray a = el.getAsJsonArray();
            if (!a.isEmpty() && a.get(0).isJsonObject()) {
                List<TextEntry> segments = new ArrayList<>(a.size());
                for (JsonElement item : a) {
                    segments.add(TextEntry.fromSegment(item, TextEntry.DEFAULT_TEXT_COLOR));
                }
                return segments;
            }
        }
        return List.of(TextEntry.fromJson(el, TextEntry.DEFAULT_TEXT_COLOR));
    }
}
