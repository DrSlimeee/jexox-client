package dev.jexox;

import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** Shows information only. It never sends commands or payments for you. */
public class JexoxClient implements ClientModInitializer {
    static class Config {
        Map<String, Long> board = new HashMap<>();
        boolean showBoard = false;
    }

    private static final Pattern PAID = Pattern.compile("^(?:\\[[^\\]]*\\]\\s*)?(\\.?\\w{3,16}) (?:has )?(?:paid|sent) you \\$\\s?([\\d.,]+[KMBTkmbt]?)");
    private static final Pattern RECEIVED = Pattern.compile("^You(?:'ve| have)? received \\$\\s?([\\d.,]+[KMBTkmbt]?) from (\\.?\\w{3,16})");

    private final Path file = FabricLoader.getInstance().getConfigDir().resolve("jexox.json");
    final Shows shows = new Shows();
    final Set<String> entrants = new LinkedHashSet<>();
    boolean giveaway, showCard;
    String prize = "", lastJoinLine = "none yet";
    int game;
    String lastMoneyLine = "none yet";
    Config cfg = new Config();
    private boolean keyWasDown, openMenu, unlocked;

    @Override
    public void onInitializeClient() {
        try {
            if (Files.exists(file)) cfg = new Gson().fromJson(Files.readString(file), Config.class);
        } catch (Exception e) { System.err.println("Jexox config: " + e); }

        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> read(msg.getString()));
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, time) -> {
            if (sender != null) join(msg.getString(), sender.name());
        });

        ClientCommandRegistrationCallback.EVENT.register((d, access) -> d.register(literal("jx")
            .executes(c -> { openMenu = true; return 1; })
            .then(literal("test").then(argument("amount", StringArgumentType.word()).executes(c -> {
                pay("TestPlayer", StringArgumentType.getString(c, "amount"), false); return 1; })))
            .then(literal("panel").executes(c -> { shows.hidePanel ^= true; return 1; }))
            .then(literal("debug").executes(c -> { say("Last money line: " + lastMoneyLine); say("Last join line: " + lastJoinLine); return 1; }))
            .then(literal("resetboard").executes(c -> { cfg.board.clear(); save(); say("Leaderboard cleared."); return 1; }))));

        HudRenderCallback.EVENT.register((g, tick) -> { shows.render(g, cfg); Games.card(g, this); });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            boolean down = InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
            boolean pressed = down && !keyWasDown && mc.screen == null;
            keyWasDown = down;
            if ((pressed || openMenu && mc.screen == null) && mc.player != null) {
                openMenu = false;
                mc.setScreen(unlocked ? new JexoxMenu(this) : new LockScreen(this));
            }
        });
    }

    private void read(String raw) {
        String text = raw.replaceAll("§.", "").replace('\u00a0', ' ').trim();
        join(text, null);
        if (!text.contains("$")) return;
        lastMoneyLine = text;
        Matcher m = PAID.matcher(text);
        if (m.find()) { pay(m.group(1), m.group(2), true); return; }
        m = RECEIVED.matcher(text);
        if (m.find()) pay(m.group(2), m.group(1), true);
    }

    /** Counts any chat line ending in !join, whatever the rank or name style. */
    private void join(String line, String sender) {
        String text = line.replaceAll("§.", "").trim();
        String lower = text.toLowerCase(Locale.ROOT);
        if (lower.contains("!join")) lastJoinLine = text;
        if (!giveaway || !lower.contains("!join") || lower.contains("type !join")) return;
        String head = text.substring(0, lower.indexOf("!join"));
        var connection = Minecraft.getInstance().getConnection();
        if (sender == null && connection != null) {
            for (var info : connection.getOnlinePlayers()) {
                String n = info.getProfile().name();
                if (!n.isEmpty() && Pattern.compile("(?<!\\w)" + Pattern.quote(n) + "(?!\\w)").matcher(head).find()) sender = n;
            }
        }
        if (sender == null) {
            Matcher m = Pattern.compile("\\.?\\w{3,16}").matcher(head);
            while (m.find()) sender = m.group();
        }
        if (sender != null) entrants.add(sender);
    }

    private void pay(String player, String text, boolean real) {
        long amount = Shows.parse(text);
        if (real) {
            cfg.board.merge(player, amount, Long::sum);
            save();
            shows.bid(player, amount);
        }
        shows.celebrate(player, amount);
        SystemToast.add(Minecraft.getInstance().getToastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                Component.literal(player + " paid you"), Component.literal(Shows.money(amount)));
    }

    void say(String text) {
        var mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("§d[Jexox]§r " + text), false);
    }

    void save() {
        try { Files.writeString(file, new Gson().toJson(cfg)); }
        catch (Exception e) { System.err.println("Jexox save: " + e); }
    }

    /** Asks for the code once each time the game is started. */
    private static class LockScreen extends net.minecraft.client.gui.screens.Screen {
        private final JexoxClient jx;

        LockScreen(JexoxClient jx) {
            super(Component.literal("Enter the Jexox code"));
            this.jx = jx;
        }

        @Override
        protected void init() {
            var box = new net.minecraft.client.gui.components.EditBox(font, width / 2 - 50, height / 2, 100, 20, title);
            box.setMaxLength(4);
            box.setResponder(value -> {
                if (value.equals("2468")) {
                    jx.unlocked = true;
                    jx.openMenu = true;
                    onClose();
                }
            });
            addRenderableWidget(box);
            setInitialFocus(box);
        }

        @Override
        public void render(net.minecraft.client.gui.GuiGraphics g, int mx, int my, float d) {
            super.render(g, mx, my, d);
            g.drawCenteredString(font, title, width / 2, height / 2 - 18, 0xFFB79CFF);
        }

        @Override
        public boolean isPauseScreen() { return false; }
    }
}
