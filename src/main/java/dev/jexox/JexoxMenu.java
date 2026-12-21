package dev.jexox;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.*;

public class JexoxMenu extends Screen {
    private static final String[] TABS = {"Auction", "Giveaway", "Players", "Board"};
    private static int tab;
    private final JexoxClient jx;
    private final List<ItemStack> shown = new ArrayList<>();
    private ItemStack picked;
    private String query = "", min = "";
    private int x, y, scroll;

    JexoxMenu(JexoxClient jx) {
        super(Component.literal("Jexox Client"));
        this.jx = jx;
    }

    @Override
    protected void init() {
        x = width / 2 - 160;
        y = height / 2 - 105;
        for (int i = 0; i < 4; i++) {
            int n = i;
            pill(x + 8, y + 34 + i * 26, 68, TABS[i], () -> tab == n, () -> {
                if (n == 3) minecraft.setScreen(new LeaderboardScreen(jx));
                else { tab = n; rebuildWidgets(); }
            });
        }
        if (tab == 0) {
            box(y + 34, "Search items...", query, q -> { query = q; filter(); });
            filter();
            for (int i = 0; i < 40; i++) slot(i);
            box(y + 148, "Minimum, e.g. 10m", min, v -> min = v);
            pill(x + 90, y + 176, 105, "Start auction", () -> false, this::start);
            pill(x + 205, y + 176, 105, "Pick winner", () -> false, this::winner);
        } else if (tab == 1) {
            box(y + 34, "Prize, e.g. $1B", jx.prize, v -> jx.prize = v);
            pill(x + 90, y + 60, 105, "Open entries", () -> jx.giveaway, () -> { jx.giveaway = true; jx.showCard = true; });
            pill(x + 205, y + 60, 105, "Close entries", () -> false, () -> jx.giveaway = false);
            pill(x + 90, y + 88, 105, "Join myself", () -> false, () -> jx.entrants.add(minecraft.getUser().getName()));
            pill(x + 205, y + 88, 105, "New / clear", () -> false, () -> { jx.entrants.clear(); jx.giveaway = false; jx.showCard = false; });
            pill(x + 90, y + 116, 220, "Game (click to change)", () -> false, () -> jx.game = (jx.game + 1) % Games.NAMES.length);
            pill(x + 90, y + 176, 220, "Start live game", () -> true, () -> {
                if (jx.entrants.isEmpty()) { jx.say("Nobody has joined yet."); return; }
                jx.giveaway = false;
                jx.showCard = false;
                minecraft.setScreen(new Games(jx, jx.game));
            });
        }
    }

    private void box(int by, String hint, String value, java.util.function.Consumer<String> change) {
        EditBox b = new EditBox(font, x + 96, by + 6, 208, 12, Component.literal(hint));
        b.setBordered(false);
        b.setHint(Component.literal(hint));
        b.setValue(value);
        b.setResponder(change);
        addRenderableWidget(b);
    }

    private void filter() {
        shown.clear();
        for (var item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack s = item.getDefaultInstance();
            if (s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) shown.add(s);
            if (shown.size() == 40) break;
        }
    }

    private void start() {
        long amount = Shows.parse(min);
        if (jx.shows.prize != null) jx.say("Pick a winner for the current auction first.");
        else if (picked == null || amount <= 0) jx.say("Pick an item and enter a minimum price.");
        else {
            jx.shows.bids.clear();
            jx.shows.minimum = amount;
            jx.shows.prize = picked;
            onClose();
        }
    }

    private void winner() {
        if (jx.shows.prize == null) return;
        var top = jx.shows.leader();
        jx.shows.bids.forEach((n, v) -> {
            if (top == null || !n.equals(top.getKey())) jx.say("Refund " + n + " " + Shows.money(v));
        });
        jx.shows.prize = null;
        onClose();
        jx.shows.show(top == null ? "No winner" : top.getKey() + " WINS!", 7);
        if (top != null) jx.say("Winner: " + top.getKey() + " with " + Shows.money(top.getValue()));
    }

    private void draw() {
        if (jx.entrants.isEmpty()) { jx.say("Nobody has joined yet."); return; }
        var list = new ArrayList<>(jx.entrants);
        String won = list.get(new Random().nextInt(list.size()));
        jx.giveaway = false;
        onClose();
        jx.shows.show(won + " WINS!", 7);
        jx.say("Giveaway winner: " + won + " (" + list.size() + " entries)");
    }

    private static void round(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 3, y, x + w - 3, y + h, c);
        g.fill(x + 1, y + 1, x + 3, y + h - 1, c);
        g.fill(x + w - 3, y + 1, x + w - 1, y + h - 1, c);
        g.fill(x, y + 3, x + 1, y + h - 3, c);
        g.fill(x + w - 1, y + 3, x + w, y + h - 3, c);
    }

    private void pill(int px, int py, int w, String label, java.util.function.BooleanSupplier selected, Runnable action) {
        addRenderableWidget(new AbstractWidget(px, py, w, 22, Component.literal(label)) {
            private float glow;
            @Override
            protected void renderWidget(GuiGraphics g, int mx, int my, float d) {
                glow += ((isHovered() || selected.getAsBoolean() ? 1f : 0f) - glow) * 0.25f;
                boolean on = selected.getAsBoolean();
                g.fill(getX(), getY(), getX() + width, getY() + height, on ? 0xFFD9861F : glow > 0.5f ? 0xFF453A5A : 0xFF2A2438);
                g.fill(getX(), getY() + height - 2, getX() + (int) (width * glow), getY() + height, 0xFFFFA83D);
                g.drawCenteredString(font, label, getX() + width / 2, getY() + 7, 0xFFFFFFFF);
            }
            @Override
            public void onClick(MouseButtonEvent e, boolean dbl) { action.run(); }
            @Override
            protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        });
    }

    private void slot(int i) {
        addRenderableWidget(new AbstractWidget(x + 90 + i % 10 * 22, y + 58 + i / 10 * 22, 20, 20, Component.literal("Item")) {
            @Override
            protected void renderWidget(GuiGraphics g, int mx, int my, float d) {
                if (i >= shown.size()) return;
                ItemStack s = shown.get(i);
                boolean on = isHovered() || picked != null && picked.getItem() == s.getItem();
                round(g, getX(), getY(), 20, 20, on ? 0xFFD9861F : 0xFF221E32);
                g.renderItem(s, getX() + 2, getY() + (isHovered() ? 1 : 2));
            }
            @Override
            public void onClick(MouseButtonEvent e, boolean dbl) {
                if (i < shown.size()) picked = shown.get(i);
            }
            @Override
            protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
        });
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float d) {
        g.fill(0, 0, width, height, 0xAA05030A);
        round(g, x, y, 320, 210, 0xF5141120);
        round(g, x + 4, y + 28, 76, 178, 0xFF1B1729);
        g.drawString(font, "§lJEXOX§r CLIENT", x + 12, y + 11, 0xFFFFA83D);
        if (tab == 0) {
            round(g, x + 90, y + 34, 220, 20, 0xFF221E32);
            round(g, x + 90, y + 148, 220, 20, 0xFF221E32);
        } else if (tab == 1) {
            round(g, x + 90, y + 34, 220, 20, 0xFF221E32);
            g.drawCenteredString(font, "Game: " + Games.NAMES[jx.game], x + 200, y + 146, 0xFFFFA83D);
            g.drawCenteredString(font, jx.entrants.size() + " entries", x + 200, y + 161, 0xFFFFFFFF);
        } else {
            var names = new ArrayList<>(jx.entrants);
            g.drawString(font, names.size() + " players (scroll)", x + 90, y + 34, 0xFFFFA83D);
            scroll = Math.max(0, Math.min(scroll, (names.size() - 1) / 2 - 8));
            for (int i = scroll * 2; i < Math.min(names.size(), scroll * 2 + 18); i++) {
                int nx = x + 90 + i % 2 * 112, ny = y + 48 + (i / 2 - scroll) * 17;
                g.fill(nx, ny, nx + 108, ny + 16, 0xFF221E32);
                g.renderItem(Shows.head(names.get(i)), nx + 1, ny);
                g.drawString(font, names.get(i), nx + 19, ny + 4, 0xFFFFFFFF);
            }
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
