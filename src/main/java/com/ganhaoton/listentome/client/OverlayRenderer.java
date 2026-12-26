package com.ganhaoton.listentome.client;

import com.ganhaoton.listentome.data.AchievementData;
import com.ganhaoton.listentome.data.ChatData;
import com.ganhaoton.listentome.data.TextEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;

/** 纯绘制逻辑：底部对话 HUD 与成就横幅。所有颜色均为 ARGB。 */
public final class OverlayRenderer {
    private static final int GOLD = 0xFFE6C875;
    private static final int GOLD_DIM = 0x66E6C875;
    private static final int WHITE_DIM = 0x99FFFFFF;

    private OverlayRenderer() {
    }

    /** 对话淡入用 alpha 乘子：0~1。 */
    public static void renderChat(GuiGraphics g, ChatData chat, int page, float alpha) {
        int width = g.guiWidth();
        int height = g.guiHeight();
        int overlayHeight = Math.max(96, (int) (height * 0.23));
        int top = height - overlayHeight;

        int a = (int) (255 * Math.max(0F, Math.min(1F, alpha)));

        // 1. 底部渐变：顶部全透明 → 底部 70% 黑
        g.fillGradient(0, top, width, height, 0,
                withAlpha(0x000000, 0), withAlpha(0x000000, (int) (179 * a / 255F)));

        // 2. 顶部分割线：两端渐隐 + 菱形装饰
        int lineY = top + 10;
        int segments = Math.max(16, width / 2);
        for (int i = 0; i < segments; i++) {
            int x = i * 2;
            float edge = Math.min(i / (float) segments, (segments - i) / (float) segments);
            float fade = Math.min(1F, edge * 4F);
            int lineAlpha = (int) (0x59 * fade * a / 255F);
            g.fill(x, lineY, x + 2, lineY + 1, withAlpha(0xE6C875, lineAlpha));
        }
        diamond(g, 14, lineY, withAlpha(0xE6C875, (int) (0x80 * a / 255F)));
        diamond(g, width - 14, lineY, withAlpha(0xE6C875, (int) (0x80 * a / 255F)));

        ChatData.Page current = chat.page(page);
        String speaker = resolvePlayer(current.title().text());

        Font font = Minecraft.getInstance().font;
        int centerX = width / 2;
        int textTop = lineY + 20;

        // 3. 讲述者名称：放大 1.15 倍 + 阴影
        int titleColor = withAlpha(current.title().color(), a);
        int labelWidth = font.width(speaker);
        float scale = 1.15F;
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1F);
        int scaledX = (int) ((centerX - labelWidth * scale / 2F) / scale);
        int scaledY = (int) (textTop / scale);
        g.drawString(font, speaker, scaledX, scaledY, titleColor, true);
        g.pose().popPose();

        // 4. 正文：按段着色（同一行内可多段不同颜色）+ 自动换行 + 阴影
        int bodyTop = textTop + (int) (font.lineHeight * 1.15F) + 8;
        int maxWidth = Math.min(width - 80, 720);
        MutableComponent body = Component.empty();
        for (TextEntry segment : current.text()) {
            String part = resolvePlayer(segment.text());
            if (part.isEmpty()) continue;
            body.append(Component.literal(part).withStyle(
                    Style.EMPTY.withColor(TextColor.fromRgb(readable(segment.color())))));
        }
        for (FormattedCharSequence line : font.split(body, maxWidth)) {
            g.drawString(font, line, centerX - font.width(line) / 2, bodyTop,
                    withAlpha(TextEntry.DEFAULT_TEXT_COLOR, a), true);
            bodyTop += font.lineHeight + 2;
        }

        // 5. 继续指示器：闪烁向下三角
        long blink = (System.currentTimeMillis() / 450L) % 2L;
        int indicatorAlpha = (int) ((blink == 0 ? 0xB0 : 0x50) * a / 255F);
        g.drawCenteredString(font, "▼", centerX, height - 18, withAlpha(0xE6C875, indicatorAlpha));
    }

    /**
     * 成就横幅：从中心向两侧展开，停留后淡出。
     * progress 0→1 展开；fade 0→1 透明度。
     */
    /**
     * 成就提示横幅（星穹铁道"获得物"风格）。固定骨架：
     * 上下金色细边 + 中间半透明深色填充；左侧双层金环徽章 + 发光点；
     * 一条金线贯穿到右端的空心双圆环 + 四角星芒；标题白字黑影居中。
     * 已移除 subtitle 支持，徽章内部图案不做。
     */
    public static void renderAchievement(GuiGraphics g, AchievementData ach, float progress, float fade) {
        int width = g.guiWidth();
        int height = g.guiHeight();
        // 尺寸再缩到原来的 75%（用户要求缩小 25%）
        int bannerW = (int) (Math.min(400, (int) (width * 0.4)) * 0.75);
        int bannerH = 30;
        int badgeR = 18; // 徽章比横幅略高，向上下突出
        int bannerX = (width - bannerW) / 2;
        // 相对默认位置净下移 10% 屏高（先前下移 25%，本轮再上移 15%），并夹紧不出屏
        int baseY = Math.max(24, height - bannerH - (int) (height * 0.23) - 40);
        int bannerY = Math.max(8, Math.min(height - bannerH - 8, baseY + (int) (height * 0.10)));
        int centerX = width / 2;
        int cy = bannerY + bannerH / 2;

        int a = (int) (255 * Math.max(0F, Math.min(1F, fade)));
        float sx = Math.max(0.01F, Math.min(1F, progress));

        g.pose().pushPose();
        g.pose().translate(centerX, cy, 0F);
        g.pose().scale(sx, 1F, 1F);
        g.pose().translate(-centerX, -cy, 0F);

        int edge = withAlpha(0xE6C875, a);
        int fill = withAlpha(0x141008, (int) (150 * a / 255F));

        // 上下金色细边 + 半透明深色填充（横幅从徽章中心稍右开始，让徽章压在左端）
        int stripLeft = bannerX + badgeR / 2;
        int stripRight = bannerX + bannerW;
        g.fill(stripLeft, bannerY, stripRight, bannerY + bannerH, fill);
        g.fill(stripLeft, bannerY, stripRight, bannerY + 1, edge);
        g.fill(stripLeft, bannerY + bannerH - 1, stripRight, bannerY + bannerH, edge);
        // 内部极淡的竖向暗纹
        for (int x = stripLeft + 18; x < stripRight - 12; x += 26) {
            g.fill(x, bannerY + 5, x + 1, bannerY + bannerH - 5, withAlpha(0xE6C875, a / 12));
        }

        // 贯穿金线（从徽章右缘到右端装饰）
        int lineStart = bannerX + badgeR + 6;
        int lineEnd = stripRight - 34;
        g.fill(lineStart, cy, lineEnd, cy + 1, withAlpha(0xE6C875, (int) (0xD0 * a / 255F)));

        // 左侧徽章：外圈发光点 + 双层金环 + 深色内芯（图案留空）
        int badgeX = bannerX + badgeR + 2;
        ringDots(g, badgeX, cy, badgeR, a);
        ring(g, badgeX, cy, badgeR - 2, edge);
        ring(g, badgeX, cy, badgeR - 5, withAlpha(0xC9A85C, a));
        disc(g, badgeX, cy, badgeR - 8, withAlpha(0x1A1408, a));

        // 右端装饰：空心双圆环 + 四角星芒
        star(g, lineEnd + 9, cy, a);
        ringOutline(g, lineEnd + 3, cy, 6, withAlpha(0xE6C875, a));
        ringOutline(g, lineEnd + 3, cy, 3, withAlpha(0xC9A85C, a));

        // 标题：横幅正中，白字黑影（深色底上黑色默认值自动改正）
        Font font = Minecraft.getInstance().font;
        String title = resolvePlayer(ach.title().text());
        int titleColor = withAlpha(readable(ach.title().color()), a);
        int textCenter = stripLeft + (stripRight - stripLeft) / 2;
        int titleY = cy - font.lineHeight / 2;
        g.drawString(font, title, textCenter - font.width(title) / 2, titleY, titleColor, true);

        g.pose().popPose();
    }

    /** 徽章外圈的一圈发光点。 */
    private static void ringDots(GuiGraphics g, int cx, int cy, int r, int a) {
        int dots = 24;
        for (int i = 0; i < dots; i++) {
            double ang = i * 2 * Math.PI / dots;
            int x = cx + (int) Math.round(r * Math.cos(ang));
            int y = cy + (int) Math.round(r * Math.sin(ang));
            g.fill(x, y, x + 1, y + 1, withAlpha(0xFFD98A, (int) (200 * a / 255F)));
        }
    }

    /** 空心圆环：只画轮廓，内部透明。 */
    private static void ringOutline(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
            g.fill(cx - dx, cy + dy, cx - dx + 1, cy + dy + 1, color);
            g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    /** 四角星芒。 */
    private static void star(GuiGraphics g, int cx, int cy, int a) {
        int bright = withAlpha(0xFFF2C0, a);
        int soft = withAlpha(0xE6C875, (int) (160 * a / 255F));
        g.fill(cx, cy - 8, cx + 1, cy + 9, bright);
        g.fill(cx - 8, cy, cx + 9, cy + 1, bright);
        for (int i = 2; i <= 5; i++) {
            g.fill(cx - i, cy - 6 + i, cx - i + 1, cy - 5 + i, soft);
            g.fill(cx + i, cy - 6 + i, cx + i + 1, cy - 5 + i, soft);
            g.fill(cx - i, cy + 6 - i, cx - i + 1, cy + 7 - i, soft);
            g.fill(cx + i, cy + 6 - i, cx + i + 1, cy + 7 - i, soft);
        }
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
            g.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    private static void ring(GuiGraphics g, int cx, int cy, int r, int color) {
        disc(g, cx, cy, r, color);
        disc(g, cx, cy, r - 2, withAlpha(0x1A1A1A, color >>> 24));
    }

    private static void diamond(GuiGraphics g, int cx, int cy, int color) {
        g.fill(cx, cy - 2, cx + 1, cy - 1, color);
        g.fill(cx - 1, cy - 1, cx + 2, cy, color);
        g.fill(cx - 2, cy, cx + 3, cy + 1, color);
        g.fill(cx - 1, cy + 1, cx + 2, cy + 2, color);
        g.fill(cx, cy + 2, cx + 1, cy + 3, color);
    }

    private static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }

    /** 深色横幅上的黑色文字改为白色，否则完全看不见。 */
    private static int readable(int argb) {
        return (argb & 0xFFFFFF) == 0 ? 0xFFFFFF : argb;
    }

    private static String resolvePlayer(String text) {
        if (text == null || !text.contains("$playername$")) return text == null ? "" : text;
        var player = Minecraft.getInstance().player;
        String name = player == null ? "Player" : player.getGameProfile().getName();
        return text.replace("$playername$", name);
    }
}
