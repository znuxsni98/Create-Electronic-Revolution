package com.minecart.create_electronic_revolution.client.render;

import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 工业音响顶部广播横幅 HUD：当计算机音响节点勾选“顶部显示”时，在屏幕正上方显示醒目的设施广播横幅。
 */
@Mod.EventBusSubscriber(modid = CreateElectronicRevolution.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SpeakerBroadcastHud {

    private static String topMessage = "";
    private static long expireMillis = 0L;

    private SpeakerBroadcastHud() {
    }

    public static void showTopBanner(String message, long durationMs) {
        if (message == null || message.isBlank()) return;
        topMessage = message.trim();
        expireMillis = System.currentTimeMillis() + Math.max(1500L, durationMs);
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        long now = System.currentTimeMillis();
        if (topMessage.isEmpty() || now >= expireMillis) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        GuiGraphics g = event.getGuiGraphics();
        int sw = mc.getWindow().getGuiScaledWidth();
        int textW = mc.font.width(topMessage);
        int boxW = Math.max(140, textW + 28);
        int x = (sw - boxW) / 2;
        int y = 10;

        long remain = expireMillis - now;
        float alpha = remain < 500L ? (remain / 500.0F) : 1.0F;
        int aBg = (int) (0xCC * alpha) << 24;
        int aBorder = (int) (0xFF * alpha) << 24;

        g.fill(x, y, x + boxW, y + 20, aBg | 0x1A1D24);
        g.renderOutline(x, y, boxW, 20, aBorder | 0xE5A93C);
        g.drawCenteredString(mc.font, topMessage, sw / 2, y + 6, aBorder | 0xFFF5D0);
    }
}
