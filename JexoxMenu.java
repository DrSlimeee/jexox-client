package dev.jexox;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.function.Supplier;

public class JexoxMenu extends Screen {
    private static final int ACCENT = 0xFF8B5CF6, W = 320, H = 215;
    private final JexoxClient jx;
    private EditBox item;

    JexoxMenu(JexoxClient jx) {
        super(Component.literal("Jexox Client"));
        this.jx = jx;
    }

    @Override
    protected void init() {
        int x = (width - W) / 2, y = (height - H) / 2;
        tile(x + 10, y + 40, () -> "Payment alerts: " + on(jx.cfg.paymentAlerts), () -> jx.cfg.paymentAlerts ^= true);
        tile(x + 10, y + 66, () -> "Sale alerts: " + on(jx.cfg.saleAlerts), () -> jx.cfg.saleAlerts ^= true);
        tile(x + 10, y + 92, () -> "Auction alerts: " + on(jx.cfg.auctionAlerts), () -> jx.cfg.auctionAlerts ^= true);
        tile(x + 165, y + 40, () -> "My balance", jx::balance);
        tile(x + 165, y + 66, () -> "Session payments", () ->
                jx.say(jx.payments.isEmpty() ? "No payments this session." : String.join(", ", jx.payments)));
        tile(x + 165, y + 92, () -> "My watches", () -> jx.say("Watches: " + jx.cfg.watches));
        tile(x + 10, y + 180, () -> "Item auction", () -> minecraft.setScreen(new AuctionScreen(jx)));
        tile(x + 165, y + 180, () -> "Leaderboard: " + on(jx.cfg.showBoard), () -> jx.cfg.showBoard ^= true);
        item = new EditBox(font, x + 10, y + 140, 145, 20, Component.literal("Item"));
        item.setHint(Component.literal("Item name..."));
        addRenderableWidget(item);
        tile(x + 165, y + 140, () -> "Check price", () -> {
            if (!item.getValue().isBlank()) jx.price(item.getValue().trim());
        });
    }

    private static String on(boolean b) { return b ? "ON" : "OFF"; }

    private void tile(int x, int y, Supplier<String> label, Runnable action) {
        addRenderableWidget(new AbstractWidget(x, y, 145, 20, Component.literal(label.get())) {
            @Override
            protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
                g.fill(getX(), getY(), getX() + width, getY() + height, isHoveredOrFocused() ? 0xFF33294F : 0xFF1E1B2B);
                g.fill(getX(), getY(), getX() + 2, getY() + height, ACCENT);
                g.drawCenteredString(font, label.get(), getX() + width / 2, getY() + 6, 0xFFFFFFFF);
            }
            @Override
            public void onClick(MouseButtonEvent event, boolean doubled) {
                action.run();
                jx.save();
            }
            @Override
            protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        });
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(0, 0, width, height, 0x99000000);
        g.fill(x, y, x + W, y + H, 0xF0121019);
        g.fill(x, y, x + W, y + 2, ACCENT);
        g.drawCenteredString(font, "JEXOX CLIENT", width / 2, y + 14, ACCENT);
        g.drawString(font, "Price check (results appear in chat)", x + 10, y + 126, 0xFFAAAAAA);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
