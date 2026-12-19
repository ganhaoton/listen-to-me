package com.ganhaoton.listentome.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 对话界面（真正的 Screen，不是 HUD 叠加层）。
 * 打开期间 Minecraft.screen != null，鼠标归 Screen 管理，不会触发 MouseHandler 的自动抓取；
 * HUD 隐藏由 options.hideGui + 取消 RenderGuiEvent.Pre 双重保证。
 * 背景全透明，保留游戏画面；世界不暂停。
 */
public final class DialogueScreen extends Screen {
    private static final double LOOK_SENSITIVITY = 0.7D;
    /** 按下后移动超过这个距离才算拖动，否则松开时算点击翻页。 */
    private static final double DRAG_THRESHOLD = 3.0D;

    private double pressX;
    private double pressY;
    private boolean dragging;
    private boolean pressed;

    public DialogueScreen() {
        super(Component.empty());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // 不画变暗/模糊背景，保留原始游戏画面
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        ClientHandler.renderChat(g);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            // 按下只记录起点，不立刻翻页；是不是点击要等松开时才判定
            pressX = mouseX;
            pressY = mouseY;
            dragging = false;
            pressed = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && this.minecraft != null && this.minecraft.player != null) {
            if (Math.abs(mouseX - pressX) > DRAG_THRESHOLD || Math.abs(mouseY - pressY) > DRAG_THRESHOLD) {
                dragging = true;
            }
            this.minecraft.player.turn(dragX * LOOK_SENSITIVITY, -dragY * LOOK_SENSITIVITY);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && pressed) {
            pressed = false;
            boolean wasClick = !dragging;
            dragging = false;
            // 只有没拖动过才算点击，避免"拖视角同时翻页"
            if (wasClick) ClientHandler.advanceChat();
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_SPACE && ClientHandler.advanceChat()) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        // Esc 中途退出对话不算读完，不发放关联成就
        ClientHandler.abortChat();
        super.onClose();
    }
}
