package dev.jexox;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;

/** Giveaway entry card and the live games. The winner is picked at random before the animation. */
class Games extends Screen {
    static final String[] NAMES = {"Surprise me", "Horse Race", "Lava Floor", "Meteor Storm", "Rocket Climb",
            "Sumo Ring", "Spin Wheel", "TNT Tag", "Deep Dive", "Spotlight", "Black Hole"};
    private static final int[] SKY = {0xFF7FB069, 0xFF3B0A0A, 0xFF0B1030, 0xFF12203F, 0xFF4A3B2A,
            0xFF201530, 0xFF3A1414, 0xFF06324A, 0xFF08080C, 0xFF05000F};
    private static final Map<String, Long> JOINED = new HashMap<>();
    private final JexoxClient jx;
    private final List<String> players;
    private final String winner;
    private final int game;
    private final long start = System.currentTimeMillis();
    private boolean announced;

    Games(JexoxClient jx, int choice) {
        super(Component.literal("Live game"));
        this.jx = jx;
        game = choice == 0 ? new Random().nextInt(10) : choice - 1;
        var all = new ArrayList<>(jx.entrants);
        Collections.shuffle(all);
        winner = all.get(0);
        players = new ArrayList<>(all.subList(0, Math.min(48, all.size())));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float d) {
        float p = Math.min(1f, (System.currentTimeMillis() - start) / 15000f);
        int n = players.size(), cx = width / 2, cy = height / 2 + 10;
        g.fill(0, 0, width, height, SKY[game]);
        g.drawCenteredString(font, "§l" + NAMES[game + 1].toUpperCase(Locale.ROOT), cx, 8, 0xFFFFD700);
        int left = 1;
        for (int i = n - 1; i >= 0; i--) {
            // Index 0 wins. Everyone else drops out, last index first.
            float outAt = i == 0 ? 2f : 0.95f - 0.8f * i / n;
            boolean out = p >= outAt;
            if (i > 0 && !out) left++;
            float t = Math.min(p, outAt), fall = out ? (p - outAt) * 900 : 0;
            double a = i * 6.283 / n + t * 6, seed = i * 12.9898;
            int col = i % 8, row = i / 8;
            int gx = cx - 144 + col * 40, gy = 44 + row * 30;
            double x = gx, y = gy;
            switch (game) {
                case 0 -> { x = 20 + (width - 60) * t * (i == 0 ? 1 : 0.9 + 0.08 * Math.sin(seed)) + Math.sin(t * 30 + seed) * 6; y = 28 + i * (height - 60.0) / n; }
                case 1 -> { y = gy + fall; g.fill(gx - 4, gy + 16, gx + 20, gy + 20, out ? 0xFFFF6B1A : 0xFF777777); }
                case 2 -> { if (out && fall < 60) g.fill(gx + 4, (int) (gy - 60 + fall), gx + 12, (int) (gy - 50 + fall), 0xFFFF8C1A); if (out && fall >= 60) y = height + 50; }
                case 3 -> { x = 20 + i * (width - 40.0) / n; y = height - 30 - (height - 70) * t * (i == 0 ? 1 : 0.85) + Math.sin(seed + t * 20) * 8 + fall; }
                case 4 -> { double r = (90 - 50 * t) + (out ? fall : 0); x = cx + Math.cos(a) * r; y = cy + Math.sin(a) * r * 0.7; }
                case 5 -> { x = cx + Math.cos(a + (1 - (1 - t) * (1 - t)) * 20) * 90; y = cy + Math.sin(a + (1 - (1 - t) * (1 - t)) * 20) * 90 + fall; }
                case 6 -> { x = cx + Math.sin(seed + t * 25) * (width / 3.0); y = cy + Math.cos(seed * 2 + t * 19) * (height / 3.5); if (out) { if (fall < 50) g.drawString(font, "BOOM", (int) x, (int) y, 0xFFFF5533); y = height + 50; } }
                case 7 -> { x = gx + Math.sin(t * 20 + seed) * 8; y = gy + fall * 0.3; }
                case 8 -> { if (!out && (int) (t * 60) % n == i) g.fill(gx - 4, gy - 4, gx + 20, gy + 20, 0x88FFFF99); if (out) y = height + 50; }
                default -> { double r = out ? Math.max(0, 100 - fall) : 100 + Math.sin(seed) * 20; x = cx + Math.cos(a + fall / 40) * r; y = cy + Math.sin(a + fall / 40) * r * 0.6; if (r == 0) y = height + 50; }
            }
            g.renderItem(Shows.head(players.get(i)), (int) x, (int) y);
            if (n <= 16 && !out) g.drawCenteredString(font, players.get(i), (int) x + 8, (int) y + 17, 0xFFFFFFFF);
        }
        g.drawString(font, "Alive: " + left + "/" + n, 8, 8, 0xFFFFFFFF);
        if (p >= 1f) {
            g.fill(cx - 100, cy - 30, cx + 100, cy + 30, 0xEE141120);
            g.renderItem(Shows.head(winner), cx - 8, cy - 24);
            g.drawCenteredString(font, "§l" + winner + " WINS!", cx, cy + 4, 0xFFFFD700);
            if (!announced) { announced = true; jx.say("Giveaway winner: " + winner + " (" + jx.entrants.size() + " entries)"); }
        }
    }

    @Override
    public boolean isPauseScreen() { return false; }

    static void card(GuiGraphics g, JexoxClient jx) {
        if (!jx.showCard) return;
        var font = net.minecraft.client.Minecraft.getInstance().font;
        var names = new ArrayList<>(jx.entrants);
        int shown = Math.min(8, names.size()), x = g.guiWidth() - 158, y = 40;
        g.fill(x, y, x + 150, y + 62 + shown * 17, 0xD0141120);
        g.fill(x, y, x + 150, y + 2, 0xFFFFA83D);
        g.drawString(font, "JEXOX GIVEAWAY", x + 6, y + 7, 0xFFFFA83D);
        g.drawString(font, "" + names.size(), x + 144 - font.width("" + names.size()), y + 7, 0xFFFFFFFF);
        g.drawString(font, jx.giveaway ? "§lOPEN §rtype !join" : "§lCLOSED", x + 6, y + 21, jx.giveaway ? 0xFF7CFFB2 : 0xFFFF7777);
        g.drawString(font, "Prize " + jx.prize, x + 6, y + 34, 0xFFFFD700);
        long now = System.currentTimeMillis();
        for (int i = 0; i < shown; i++) {
            String name = names.get(names.size() - 1 - i);
            int ry = y + 48 + i * 17;
            g.renderItem(Shows.head(name), x + 5, ry);
            g.drawString(font, name, x + 24, ry + 4, 0xFFFFFFFF);
            long min = (now - JOINED.computeIfAbsent(name, k -> now)) / 60000;
            g.drawString(font, min + "m", x + 132, ry + 4, 0xFF888888);
        }
        if (names.size() > shown) g.drawString(font, "+" + (names.size() - shown) + " more", x + 6, y + 50 + shown * 17, 0xFFAAAAAA);
    }
}
