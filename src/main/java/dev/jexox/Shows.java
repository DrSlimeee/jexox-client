package dev.jexox;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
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
    }

    void show(String text, int size) {
        banner = text;
        level = size;
        start = System.currentTimeMillis();
        end = start + 3000 + level * 500L;
        var mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 1f, 1f);
    }

    Map.Entry<String, Long> leader() {
        return bids.entrySet().stream().filter(e -> e.getValue() >= minimum)
                .max(Map.Entry.comparingByValue()).orElse(null);
    }

    void render(GuiGraphics g, JexoxClient.Config cfg) {
        var font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight(), y = 8;
        if (prize != null) {
            g.renderItem(prize, 8, y);
            g.drawString(font, prize.getHoverName().getString() + " - min " + money(minimum), 28, y + 4, 0xFFFFD700);
            var top = leader();
            g.drawString(font, top == null ? "No bids yet" : "Top: " + top.getKey() + " " + money(top.getValue()), 8, y + 22, 0xFFFFFFFF);
            y += 38;
        }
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
        for (int i = 0; i < 40 * level; i++) {
            double angle = i * 2.399;
            double dist = ((t * (60 + i % 7 * 20)) + i * 3) % (w / 2.0);
            int px = (int) (w / 2 + Math.cos(angle) * dist), py = (int) (h / 2 + Math.sin(angle) * dist);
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
}
