package com.ganhaoton.listentome.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

/** 一段文本及其 ARGB 颜色，对应 JSON 里的 ["文本", "颜色"]。 */
public final class TextEntry {
    public static final int DEFAULT_TITLE_COLOR = 0xFFE6C875; // 金黄
    public static final int DEFAULT_TEXT_COLOR = 0xFFFFFFFF;  // 白
    public static final int DEFAULT_ACHIEVEMENT_TITLE_COLOR = 0xFF000000;  // 文档要求：黑

    private String text;
    private int color;

    public TextEntry(String text, int color) {
        this.text = text == null ? "" : text;
        this.color = color;
    }

    public static TextEntry of(String text) {
        return new TextEntry(text, DEFAULT_TEXT_COLOR);
    }

    public String text() {
        return text;
    }

    public void text(String text) {
        this.text = text == null ? "" : text;
    }

    public int color() {
        return color;
    }

    public void color(int color) {
        this.color = color;
    }

    /** 把 "#RRGGBB" / "RRGGBB" / 十进制 ARGB 解析为颜色，失败返回默认值。 */
    public static int parseColor(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        String s = raw.trim();
        try {
            if (s.startsWith("#")) {
                return 0xFF000000 | (Integer.parseUnsignedInt(s.substring(1), 16) & 0xFFFFFF);
            }
            // 显式 8 位 ARGB
            if (s.length() == 8 && s.matches("[0-9a-fA-F]{8}")) {
                return (int) Long.parseLong(s, 16);
            }
            return 0xFF000000 | (Integer.parseUnsignedInt(s) & 0xFFFFFF);
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    public JsonArray toJson() {
        JsonArray array = new JsonArray();
        array.add(new JsonPrimitive(text));
        array.add(new JsonPrimitive(String.format("#%06X", color & 0xFFFFFF)));
        return array;
    }

    /** 多段富文本中的一段：{"text": "...", "color": "#RRGGBB"}。 */
    public JsonObject toSegmentJson() {
        JsonObject object = new JsonObject();
        object.addProperty("text", text);
        object.addProperty("color", String.format("#%06X", color & 0xFFFFFF));
        return object;
    }

    /** 兼容 ["文本"] 与 ["文本", "颜色"] 两种形式。 */
    public static TextEntry fromJson(JsonElement element, int fallbackColor) {
        if (element == null || element.isJsonNull()) return new TextEntry("", fallbackColor);
        if (element.isJsonPrimitive()) {
            return new TextEntry(element.getAsString(), fallbackColor);
        }
        if (element.isJsonArray()) {
            JsonArray a = element.getAsJsonArray();
            String text = a.size() > 0 && !a.get(0).isJsonNull() ? a.get(0).getAsString() : "";
            int color = a.size() > 1 ? parseColor(a.get(1).getAsString(), fallbackColor) : fallbackColor;
            return new TextEntry(text, color);
        }
        return new TextEntry("", fallbackColor);
    }

    /** 解析富文本段：对象段优先，兼容旧的字符串 / ["文本","颜色"] 写法。 */
    public static TextEntry fromSegment(JsonElement element, int fallbackColor) {
        if (element != null && element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            String text = object.has("text") && !object.get("text").isJsonNull()
                    ? object.get("text").getAsString() : "";
            int color = object.has("color") && object.get("color").isJsonPrimitive()
                    ? parseColor(object.get("color").getAsString(), fallbackColor) : fallbackColor;
            return new TextEntry(text, color);
        }
        return fromJson(element, fallbackColor);
    }
}
