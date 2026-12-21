package dev.jexox;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;

class LeaderboardScreen extends Screen {
    private final JexoxClient jx;
    private int scroll;

    LeaderboardScreen(JexoxClient jx) {
        super(Component.literal("Leaderboard"));
        this.jx = jx;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float d) {
        int x = width / 2 - 140, top = 12, bottom = height - 12;
        g.fill(0, 0, width, height, 0xAA05030A);
        g.fill(x, top, x + 280, bottom, 0xF5141120);
        g.fill(x, top, x + 280, top + 2, 0xFF8B5CF6);
        g.drawCenteredString(font, "§lTOP PAYERS", width / 2, top + 10, 0xFFFFD700);
        var list = jx.cfg.board.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).toList();
        if (list.isEmpty()) g.drawCenteredString(font, "No payments yet", width / 2, top + 40, 0xFFAAAAAA);
        int rows = Math.max(1, (bottom - top - 34) / 24);
        scroll = Math.max(0, Math.min(scroll, list.size() - rows));
        int[] medals = {0xFF5A4712, 0xFF454B57, 0xFF53321F};
        for (int i = scroll; i < Math.min(list.size(), scroll + rows); i++) {
            var e = list.get(i);
            int y = top + 28 + (i - scroll) * 24;
            boolean hover = mx >= x + 8 && mx < x + 272 && my >= y && my < y + 22;
            g.fill(x + 8, y, x + 272, y + 22, hover ? 0xFF3A2F5C : i < 3 ? medals[i] : 0xFF221E32);
            g.drawString(font, "#" + (i + 1), x + 14, y + 7, 0xFFFFFFFF);
            g.renderItem(Shows.head(e.getKey()), x + 42, y + 3);
            g.drawString(font, e.getKey(), x + 66, y + 7, 0xFFFFFFFF);
            String paid = Shows.money(e.getValue());
            g.drawString(font, paid, x + 264 - font.width(paid), y + 7, 0xFF7CFFB2);
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll -= (int) Math.signum(dy);
        return true;
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
