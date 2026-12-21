package dev.jexox;

import com.google.gson.*;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** Read-only helper: it shows information and never sends commands or clicks for you. */
public class JexoxClient implements ClientModInitializer {
    static class Config {
        Map<String, Long> board = new ConcurrentHashMap<>();
        boolean showBoard = false;
        boolean paymentAlerts = true, saleAlerts = true, auctionAlerts = true;
        String key = "";
        Map<String, Long> watches = new ConcurrentHashMap<>();
        // Edit these in config/jexox.json if the server's wording differs.
        String paymentRegex = "^(\\S+) paid you \\$([\\d.,]+[KMBT]?)";
        String saleRegex = "^(\\S+) bought your (.+) for \\$([\\d.,]+[KMBT]?)";
    }

    boolean keyWasDown;
    final Shows shows = new Shows();
    private final Path file = FabricLoader.getInstance().getConfigDir().resolve("jexox.json");
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ScheduledExecutorService pool = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "jexox");
        t.setDaemon(true);
        return t;
    });
    private final Set<String> seen = ConcurrentHashMap.newKeySet();
    final List<String> payments = new ArrayList<>();
    Config cfg = new Config();

    @Override
    public void onInitializeClient() {
        try {
            if (Files.exists(file)) cfg = gson.fromJson(Files.readString(file), Config.class);
            cfg.watches = new ConcurrentHashMap<>(cfg.watches);
        } catch (Exception e) { System.err.println("JexoxClient config: " + e); }
        save();

        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (overlay) return;
            String text = msg.getString().replaceAll("§.", "");
            Matcher p = Pattern.compile(cfg.paymentRegex).matcher(text);
            if (p.find()) {
                payments.add(p.group(1) + " $" + p.group(2));
                long amount = Shows.parse(p.group(2));
                cfg.board.merge(p.group(1), amount, Long::sum); save();
                shows.bid(p.group(1), amount);
                shows.celebrate(p.group(1), amount);
                if (cfg.paymentAlerts) alert("Payment received", p.group(1) + " paid you $" + p.group(2));
            }
            Matcher s = Pattern.compile(cfg.saleRegex).matcher(text);
            if (s.find() && cfg.saleAlerts) alert("Item sold", s.group(2) + " for $" + s.group(3));
        });

        ClientCommandRegistrationCallback.EVENT.register((d, access) -> d.register(literal("jx")
            .then(literal("key").then(argument("key", StringArgumentType.greedyString()).executes(c -> {
                cfg.key = StringArgumentType.getString(c, "key").trim(); save(); say("API key saved."); return 1; })))
            .then(literal("watch").then(argument("max", LongArgumentType.longArg(1))
                .then(argument("item", StringArgumentType.greedyString()).executes(c -> {
                    if (cfg.watches.size() >= 20) { say("Limit is 20 watches."); return 0; }
                    String item = StringArgumentType.getString(c, "item").toLowerCase(Locale.ROOT);
                    cfg.watches.put(item, LongArgumentType.getLong(c, "max")); save(); say("Watching " + item); return 1; }))))
            .then(literal("unwatch").then(argument("item", StringArgumentType.greedyString()).executes(c -> {
                cfg.watches.remove(StringArgumentType.getString(c, "item").toLowerCase(Locale.ROOT)); save(); say("Removed."); return 1; })))
            .then(literal("list").executes(c -> { say("Watches: " + cfg.watches); return 1; }))
            .then(literal("payments").executes(c -> {
                say(payments.isEmpty() ? "No payments this session." : String.join(", ", payments)); return 1; }))
            .then(literal("price").then(argument("item", StringArgumentType.greedyString()).executes(c -> {
                String item = StringArgumentType.getString(c, "item");
                pool.execute(() -> search(item, Long.MAX_VALUE, true)); return 1; })))
            .then(literal("test").then(argument("amount", StringArgumentType.word()).executes(c -> {
                shows.celebrate("TestPlayer", Shows.parse(StringArgumentType.getString(c, "amount"))); return 1; })))
            .then(literal("resetboard").executes(c -> { cfg.board.clear(); save(); say("Leaderboard cleared."); return 1; }))
            .then(literal("bal").executes(c -> { balance(); return 1; }))));

        HudRenderCallback.EVENT.register((g, tick) -> shows.render(g, cfg));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            boolean down = InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
            if (down && !keyWasDown && mc.screen == null && mc.player != null) mc.setScreen(new JexoxMenu(this));
            keyWasDown = down;
        });

        pool.scheduleWithFixedDelay(() -> {
            if (!cfg.key.isEmpty() && cfg.auctionAlerts) cfg.watches.forEach((item, max) -> search(item, max, false));
        }, 10, 30, TimeUnit.SECONDS);
    }

    void balance() {
        String name = Minecraft.getInstance().getUser().getName();
        pool.execute(() -> {
            try { say("Balance: $" + get("stats/" + name, null).getAsJsonObject("result").get("money").getAsString()); }
            catch (Exception e) { say("Lookup failed: " + e.getMessage()); }
        });
    }

    void price(String item) { pool.execute(() -> search(item, Long.MAX_VALUE, true)); }

    private void search(String item, long max, boolean manual) {
        try {
            JsonObject body = new JsonObject();
            body.addProperty("search", item);
            body.addProperty("sort", "lowest_price");
            int shown = 0;
            for (JsonElement el : get("auction/list/1", body.toString()).getAsJsonArray("result")) {
                if (el.isJsonNull()) continue;
                JsonObject a = el.getAsJsonObject(), it = a.getAsJsonObject("item");
                long price = a.get("price").getAsLong();
                if (price > max) continue;
                String seller = a.getAsJsonObject("seller").get("name").getAsString();
                String line = it.get("count").getAsInt() + "x " + it.get("id").getAsString().replace("minecraft:", "")
                        + " $" + String.format("%,d", price) + " from " + seller;
                if (manual) say(line);
                else if (seen.add(line)) alert("Auction match", line);
                if (++shown == 5) break;
            }
            if (manual && shown == 0) say("Nothing listed for " + item);
        } catch (Exception e) {
            if (manual) say("Lookup failed: " + e.getMessage());
            else System.err.println("JexoxClient: " + e);
        }
    }

    private JsonObject get(String path, String body) throws Exception {
        String url = "https://api.donutsmp.net/v1/" + path.replace(" ", URLEncoder.encode(" ", StandardCharsets.UTF_8));
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + cfg.key)
                .method("GET", body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode());
        return JsonParser.parseString(res.body()).getAsJsonObject();
    }

    void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) mc.player.displayClientMessage(Component.literal("[Jexox] " + text), false);
        });
    }

    private void alert(String title, String text) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            SystemToast.add(mc.getToastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    Component.literal(title), Component.literal(text));
            if (mc.player != null) mc.player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1f, 1f);
        });
        say(title + ": " + text);
    }

    void save() {
        try { Files.writeString(file, gson.toJson(cfg)); }
        catch (Exception e) { System.err.println("JexoxClient save: " + e); }
    }
}
