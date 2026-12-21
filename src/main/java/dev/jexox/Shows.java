package dev.jexox;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.core.component.DataComponents;
import java.util.*;

/** Big payment effects, leaderboard and the item auction. */
class Shows {
    ItemStack prize;
    long minimum;
    final Map<String, Long> bids = new HashMap<>();
    private final Set<String> bigPayers = new HashSet<>();
    private long start, end;
    private String banner = "";
    private int level;
    private long value;

    static long parse(String s) {
        try {
            s = s.trim().toUpperCase(Locale.ROOT).replace(",", "").replace("$", "");
            int i = "KMBT".indexOf(s.charAt(s.length() - 1));
            double n = Double.parseDouble(i < 0 ? s : s.substring(0, s.length() - 1));
            return Math.round(n * Math.pow(1000, i + 1));
        } catch (Exception e) { return 0; }
    }

    static String money(long n) {
        if (n < 1000) return "$" + n;
        int i = Math.min((int) (Math.log10(n) / 3), 4);
        return "$" + String.format(Locale.ROOT, "%.2f", n / Math.pow(1000, i)).replaceAll("\\.?0+$", "") + "KMBT".charAt(i - 1);
    }

    void bid(String player, long paid) {
        if (prize != null) bids.merge(player, paid, Long::sum);
    }

    /** 100M+ only. Grows with each new big payer and with each extra digit. */
    void celebrate(String player, long paid) {
        if (paid < 100_000_000L) return;
        bigPayers.add(player);
        level = Math.min(8, bigPayers.size() + (int) Math.log10(paid / 100_000_000.0));
        show(player + " paid you " + money(paid) + "!", level);
        value = paid;
    }

    void show(String text, int size) {
        banner = text;
        value = 0;
        level = size;
        start = System.currentTimeMillis();
        end = start + 3000 + level * 500L;
        var mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1f, 1f);
    }

    boolean hidePanel;
    private static final Map<String, ItemStack> HEADS = new HashMap<>();

    static ItemStack head(String player) {
        return HEADS.computeIfAbsent(player, n -> {
            ItemStack s = new ItemStack(Items.PLAYER_HEAD);
            s.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(n));
            return s;
        });
    }

    private void panel(GuiGraphics g, int w, int h) {
        var font = Minecraft.getInstance().font;
        var list = bids.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).toList();
        int rows = Math.max(1, Math.min(8, (h - 110) / 18));
        int shown = Math.min(rows, list.size());
        int height = 82 + Math.max(1, shown) * 18, x = w / 2 - 110, y = (h - height) / 2;
        g.fill(x, y, x + 220, y + height, 0xD0141120);
        g.fill(x, y, x + 220, y + 2, 0xFF8B5CF6);
        g.pose().pushMatrix();
        g.pose().translate(x + 10, y + 10);
        g.pose().scale(2f, 2f);
        g.renderItem(prize, 0, 0);
        g.pose().popMatrix();
        g.drawString(font, prize.getHoverName().getString(), x + 50, y + 12, 0xFFFFFFFF);
        g.drawString(font, "Minimum: " + money(minimum), x + 50, y + 26, 0xFFAAAAAA);
        var top = leader();
        g.drawCenteredString(font, top == null ? "No bids yet - /pay to bid"
                : "TOP BID: " + top.getKey() + " " + money(top.getValue()), w / 2, y + 50, 0xFFFFD700);
        for (int i = 0; i < shown; i++) {
            var e = list.get(i);
            int ry = y + 66 + i * 18;
            int color = e.getValue() < minimum ? 0xFF777777 : 0xFFFFFFFF;
            g.renderItem(head(e.getKey()), x + 10, ry);
            g.drawString(font, e.getKey(), x + 32, ry + 4, color);
            String bid = money(e.getValue());
            g.drawString(font, bid, x + 210 - font.width(bid), ry + 4, color);
        }
        if (list.size() > shown) g.drawCenteredString(font, "+" + (list.size() - shown) + " more", w / 2, y + height - 12, 0xFFAAAAAA);
    }

    Map.Entry<String, Long> leader() {
        return bids.entrySet().stream().filter(e -> e.getValue() >= minimum)
                .max(Map.Entry.comparingByValue()).orElse(null);
    }

    void render(GuiGraphics g, JexoxClient.Config cfg) {
        var font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight(), y = 8;
        if (prize != null && !hidePanel) panel(g, w, h);
        if (cfg.showBoard) {
            g.drawString(font, "TOP PAYERS", 8, y, 0xFF8B5CF6);
            int rank = 1;
            for (var e : cfg.board.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(5).toList()) {
                g.drawString(font, rank + ". " + e.getKey() + " " + money(e.getValue()), 8, y + 11 * rank, 0xFFFFFFFF);
                rank++;
            }
        }
        long now = System.currentTimeMillis();
        if (now >= end) return;
        float t = (now - start) / 1000f;
        int[] colors = {0xFFFFD700, 0xFF8B5CF6, 0xFF22D3EE, 0xFFF472B6};
        int cx = w / 2, cy = h / 2;
        if (value >= 10_000_000_000L) blackHole(g, cx, cy, t);
        else if (value >= 1_000_000_000L) rocket(g, cx, h - (int) (t * h / 3.5f), t);
        else if (value >= 500_000_000L) token(g, cx, cy + 20, t);
        else for (int i = 0; i < 40 * level; i++) {
            double angle = i * 2.399;
            double dist = ((t * (60 + i % 7 * 20)) + i * 3) % (w / 2.0);
            int px = (int) (cx + Math.cos(angle) * dist), py = (int) (cy + Math.sin(angle) * dist);
            int size = 2 + level / 3;
            g.fill(px, py, px + size, py + size, colors[i % Math.min(4, 1 + level)]);
        }
        float scale = 1.5f + level * 0.25f + (float) Math.sin(t * 8) * 0.1f;
        g.pose().pushMatrix();
        g.pose().translate(w / 2f, h / 3f);
        g.pose().scale(scale, scale);
        g.drawCenteredString(font, banner, 0, 0, colors[(int) (t * level) % 4]);
        g.pose().popMatrix();
    }

    private static void disc(GuiGraphics g, int cx, int cy, int r, float squash, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) (Math.sqrt(r * r - dy * dy) * squash);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    /** Spinning pirate coin with a skull. */
    private static void token(GuiGraphics g, int cx, int cy, float t) {
        float s = Math.max(0.08f, (float) Math.abs(Math.cos(t * 3)));
        disc(g, cx, cy, 48, s, 0xFFB8860B);
        disc(g, cx, cy, 42, s, 0xFFFFD700);
        disc(g, cx, cy - 8, 20, s, 0xFF2B1D0E);
        g.fill(cx - (int) (11 * s), cy + 8, cx + (int) (11 * s), cy + 22, 0xFF2B1D0E);
        disc(g, cx - (int) (8 * s), cy - 9, 5, s, 0xFFFFD700);
        disc(g, cx + (int) (8 * s), cy - 9, 5, s, 0xFFFFD700);
    }

    private static void rocket(GuiGraphics g, int cx, int y, float t) {
        for (int i = 0; i < 60; i++) {
            int fy = y + 40 + (int) ((t * 200 + i * 7) % 90);
            int fx = cx + (int) (Math.sin(i * 7.3 + t * 9) * (fy - y - 30) / 4);
            g.fill(fx - 3, fy, fx + 3, fy + 5, i % 3 == 0 ? 0xFFFFE066 : 0xFFFF6B1A);
        }
        for (int i = 0; i < 20; i++) g.fill(cx - i, y - 50 + i, cx + i, y - 49 + i, 0xFFE11D48);
        g.fill(cx - 20, y - 30, cx + 20, y + 35, 0xFFE5E7EB);
        disc(g, cx, y - 8, 11, 1f, 0xFF475569);
        disc(g, cx, y - 8, 8, 1f, 0xFF38BDF8);
        g.fill(cx - 34, y + 15, cx - 20, y + 40, 0xFFE11D48);
        g.fill(cx + 20, y + 15, cx + 34, y + 40, 0xFFE11D48);
    }

    private static void blackHole(GuiGraphics g, int cx, int cy, float t) {
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x99000010);
        for (int i = 0; i < 500; i++) {
            double r = 40 + ((i * 37 - t * 90) % 220 + 220) % 220;
            double a = i * 0.7 + t * 180 / r;
            int px = cx + (int) (Math.cos(a) * r), py = cy + (int) (Math.sin(a) * r * 0.45);
            g.fill(px, py, px + 3, py + 2, i % 3 == 0 ? 0xFFFFB347 : i % 3 == 1 ? 0xFF8B5CF6 : 0xFFFFFFFF);
        }
        disc(g, cx, cy, 44, 1f, 0xFFFF8C1A);
        disc(g, cx, cy, 40, 1f, 0xFF000000);
    }
}
