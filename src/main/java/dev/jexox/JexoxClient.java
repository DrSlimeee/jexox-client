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
    private static final Pattern JOIN = Pattern.compile("(\\.?\\w{3,16})\\s*[:»>]\\s*!join\\b");

    private final Path file = FabricLoader.getInstance().getConfigDir().resolve("jexox.json");
    final Shows shows = new Shows();
    final Set<String> entrants = new LinkedHashSet<>();
    boolean giveaway;
    String lastMoneyLine = "none yet";
    Config cfg = new Config();
    private boolean keyWasDown, openMenu;

    @Override
    public void onInitializeClient() {
        try {
            if (Files.exists(file)) cfg = new Gson().fromJson(Files.readString(file), Config.class);
        } catch (Exception e) { System.err.println("Jexox config: " + e); }

        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> read(msg.getString()));
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, time) -> {
            if (giveaway && sender != null && msg.getString().toLowerCase(Locale.ROOT).contains("!join"))
                entrants.add(sender.name());
        });

        ClientCommandRegistrationCallback.EVENT.register((d, access) -> d.register(literal("jx")
            .executes(c -> { openMenu = true; return 1; })
            .then(literal("test").then(argument("amount", StringArgumentType.word()).executes(c -> {
                pay("TestPlayer", StringArgumentType.getString(c, "amount"), false); return 1; })))
            .then(literal("debug").executes(c -> { say("Last money line: " + lastMoneyLine); return 1; }))
            .then(literal("resetboard").executes(c -> { cfg.board.clear(); save(); say("Leaderboard cleared."); return 1; }))));

        HudRenderCallback.EVENT.register((g, tick) -> shows.render(g, cfg));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            boolean down = InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
            boolean pressed = down && !keyWasDown && mc.screen == null;
            keyWasDown = down;
            if ((pressed || openMenu && mc.screen == null) && mc.player != null) {
                openMenu = false;
                mc.setScreen(new JexoxMenu(this));
            }
        });
    }

    private void read(String raw) {
        String text = raw.replaceAll("§.", "").replace('\u00a0', ' ').trim();
        if (giveaway) {
            Matcher j = JOIN.matcher(text);
            if (j.find()) entrants.add(j.group(1));
        }
        if (!text.contains("$")) return;
        lastMoneyLine = text;
        Matcher m = PAID.matcher(text);
        if (m.find()) { pay(m.group(1), m.group(2), true); return; }
        m = RECEIVED.matcher(text);
        if (m.find()) pay(m.group(2), m.group(1), true);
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
}
