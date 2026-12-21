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

class AuctionScreen extends Screen {
    private final JexoxClient jx;
    private final List<ItemStack> shown = new ArrayList<>();
    private ItemStack picked;
    private EditBox search, price;

    AuctionScreen(JexoxClient jx) {
        super(Component.literal("Item auction"));
        this.jx = jx;
    }

    @Override
    protected void init() {
        int x = width / 2 - 100;
        search = new EditBox(font, x, 24, 200, 18, Component.literal("Search"));
        search.setHint(Component.literal("Search items..."));
        search.setResponder(this::filter);
        addRenderableWidget(search);
        for (int i = 0; i < 50; i++) {
            final int slot = i;
            addRenderableWidget(new AbstractWidget(x + i % 10 * 20, 48 + i / 10 * 20, 18, 18, Component.literal("Item")) {
                @Override
                protected void renderWidget(GuiGraphics g, int mx, int my, float d) {
                    if (slot >= shown.size()) return;
                    ItemStack s = shown.get(slot);
                    g.fill(getX(), getY(), getX() + 18, getY() + 18, isHovered() ? 0xFF8B5CF6 : 0xFF1E1B2B);
                    g.renderItem(s, getX() + 1, getY() + 1);
                }
                @Override
                public void onClick(MouseButtonEvent e, boolean dbl) {
                    if (slot < shown.size()) picked = shown.get(slot);
                }
                @Override
                protected void updateWidgetNarration(NarrationElementOutput out) { defaultButtonNarrationText(out); }
            });
        }
        price = new EditBox(font, x, 168, 200, 18, Component.literal("Minimum"));
        price.setHint(Component.literal("Minimum price, e.g. 10m"));
        addRenderableWidget(price);
        addRenderableWidget(Button.builder(Component.literal("Start auction"), b -> {
            long min = Shows.parse(price.getValue());
            if (jx.shows.prize != null) jx.say("Stop the current auction first.");
            else if (picked == null || min <= 0) jx.say("Pick an item and enter a minimum price.");
            else {
                jx.shows.bids.clear();
                jx.shows.minimum = min;
                jx.shows.prize = picked;
                onClose();
            }
        }).bounds(x, 192, 98, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Stop + winner"), b -> stop()).bounds(x + 102, 192, 98, 20).build());
        filter("");
    }

    private void filter(String q) {
        shown.clear();
        for (var item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            ItemStack s = item.getDefaultInstance();
            if (s.getHoverName().getString().toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT))) shown.add(s);
            if (shown.size() == 50) break;
        }
    }

    private void stop() {
        if (jx.shows.prize == null) return;
        var top = jx.shows.leader();
        jx.say(top == null ? "Auction ended with no winner."
                : "WINNER: " + top.getKey() + " with " + Shows.money(top.getValue()));
        jx.shows.bids.forEach((n, v) -> {
            if (top == null || !n.equals(top.getKey())) jx.say("Refund " + n + " " + Shows.money(v));
        });
        jx.shows.prize = null;
        onClose();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float d) {
        super.render(g, mx, my, d);
        g.drawCenteredString(font, picked == null ? "Pick an item" : "Selected: " + picked.getHoverName().getString(),
                width / 2, 154, 0xFFFFFFFF);
    }
}
