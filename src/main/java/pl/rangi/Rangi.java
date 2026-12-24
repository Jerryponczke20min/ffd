package pl.rangi;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class Rangi extends JavaPlugin implements Listener {

    /** nametag = plakietka widoczna nad głową i na TAB (tylko ekipa); na czacie mają ją wszyscy. */
    private record Ranga(String id, char znak, boolean nametag, NamedTextColor czat) {
        Component plakietka() { return Component.text(String.valueOf(znak), NamedTextColor.WHITE); }
    }

    // kolejność = hierarchia (tak też sortuje się TAB)
    private static final List<Ranga> RANGI = List.of(
            new Ranga("wlasciciel", '\uE020', true, NamedTextColor.DARK_RED),
            new Ranga("wspolwlasciciel", '\uE030', true, NamedTextColor.RED),
            new Ranga("glownyadmin", '\uE021', true, NamedTextColor.RED),
            new Ranga("admin", '\uE022', true, NamedTextColor.RED),
            new Ranga("mlodszyadmin", '\uE023', true, NamedTextColor.RED),
            new Ranga("technik", '\uE032', true, NamedTextColor.YELLOW),
            new Ranga("mod", '\uE024', true, NamedTextColor.GREEN),
            new Ranga("mlodszymod", '\uE025', true, NamedTextColor.GREEN),
            new Ranga("czatmod", '\uE031', true, NamedTextColor.AQUA),
            new Ranga("pomocnik", '\uE026', true, NamedTextColor.AQUA),
            new Ranga("tworca", '\uE027', false, NamedTextColor.LIGHT_PURPLE),
            new Ranga("mediaplus", '\uE028', false, NamedTextColor.LIGHT_PURPLE),
            new Ranga("media", '\uE029', false, NamedTextColor.LIGHT_PURPLE),
            new Ranga("lgvip", '\uE00A', false, NamedTextColor.GOLD),
            new Ranga("vsvip", '\uE009', false, NamedTextColor.GREEN),
            new Ranga("kvip", '\uE006', false, NamedTextColor.AQUA),
            new Ranga("svip", '\uE02A', false, NamedTextColor.GOLD),
            new Ranga("mvip", '\uE02B', false, NamedTextColor.AQUA),
            new Ranga("vip", '\uE02C', false, NamedTextColor.YELLOW),
            new Ranga("ziom", '\uE02D', false, NamedTextColor.RED),
            new Ranga("mikolaj", '\uE02E', false, NamedTextColor.RED),
            new Ranga("gracz", '\uE033', false, NamedTextColor.WHITE));

    /** Skróty, polskie znaki i dawne angielskie nazwy. */
    private static final Map<String, String> SKROTY = Map.ofEntries(
            Map.entry("owner", "wlasciciel"),
            Map.entry("coowner", "wspolwlasciciel"),
            Map.entry("headadmin", "glownyadmin"),
            Map.entry("jradmin", "mlodszyadmin"),
            Map.entry("jrmod", "mlodszymod"),
            Map.entry("chatmod", "czatmod"),
            Map.entry("helper", "pomocnik"),
            Map.entry("cowner", "wspolwlasciciel"),
            Map.entry("co-owner", "wspolwlasciciel"),
            Map.entry("hadmin", "glownyadmin"),
            Map.entry("cmod", "czatmod"),
            Map.entry("tech", "technik"),
            Map.entry("media+", "mediaplus"),
            Map.entry("właściciel", "wlasciciel"),
            Map.entry("współwłaściciel", "wspolwlasciciel"),
            Map.entry("twórca", "tworca"),
            Map.entry("mikołaj", "mikolaj"));

    // czat działa w osobnym wątku, stąd mapa współbieżna
    private final Map<UUID, String> ranks = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        var data = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file());
        for (String key : data.getKeys(false)) ranks.put(UUID.fromString(key), data.getString(key));
        getServer().getPluginManager().registerEvents(this, this);
        // co sekundę, bo inne pluginy (np. BosyBoard) dają graczom własne scoreboardy
        Bukkit.getScheduler().runTaskTimer(this, this::refresh, 1L, 20L);
    }

    private File file() { return new File(getDataFolder(), "data.yml"); }

    private Ranga rank(UUID id) {
        String zapisana = ranks.getOrDefault(id, "gracz");
        String name = SKROTY.getOrDefault(zapisana, zapisana); // rangi nadane przed tłumaczeniem
        return RANGI.stream().filter(r -> r.id().equals(name)).findFirst().orElse(RANGI.get(RANGI.size() - 1));
    }

    private void refresh() {
        for (Player target : Bukkit.getOnlinePlayers()) {
            Ranga r = rank(target.getUniqueId());
            int order = RANGI.indexOf(r);
            String team = "r" + (order < 10 ? "0" : "") + order + r.id();
            Component prefix = r.nametag() ? r.plakietka().append(Component.text(" ")) : Component.empty();
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                Scoreboard board = viewer.getScoreboard();
                Team t = board.getTeam(team);
                if (t == null) t = board.registerNewTeam(team);
                t.prefix(prefix);
                if (!t.hasEntry(target.getName())) t.addEntry(target.getName());
            }
        }
    }

    /** Plugin TAB sam rysuje nicki, więc plakietkę trzeba podać także jemu. */
    private void tab(String nick, Ranga r) {
        if (!Bukkit.getPluginManager().isPluginEnabled("TAB")) return;
        String prefix = r.nametag() ? " &f" + r.znak() + "&r" : ""; // pusta wartość usuwa prefix
        for (String pole : List.of("tagprefix", "tabprefix"))
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "tab:tab player " + nick + " " + pole + prefix);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Bukkit.getScheduler().runTaskLater(this, () -> {
            refresh();
            if (e.getPlayer().isOnline()) tab(e.getPlayer().getName(), rank(e.getPlayer().getUniqueId()));
        }, 20L);
    }

    /**
     * Wysyłamy czat jako zwykłą wiadomość serwera (bez podpisu),
     * żeby klient nie pokazywał "Chat validation error".
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Ranga r = rank(e.getPlayer().getUniqueId());
        Component linia = Component.text()
                .append(r.plakietka())
                .append(Component.text(" " + e.getPlayer().getName(), NamedTextColor.WHITE))
                .append(Component.text(": ", NamedTextColor.DARK_GRAY))
                .append(Component.text().color(r.czat()).append(e.message()))
                .build();
        e.setCancelled(true);
        e.viewers().forEach(v -> v.sendMessage(linia)); // konsola też jest wśród odbiorców
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        String ids = String.join(", ", RANGI.stream().map(Ranga::id).toList());
        if (args.length == 3 && args[0].equalsIgnoreCase("ustaw")) {
            Player online = Bukkit.getPlayerExact(args[1]);
            OfflinePlayer target = online != null ? online : Bukkit.getOfflinePlayerIfCached(args[1]);
            String raw = args[2].toLowerCase(Locale.ROOT);
            String id = SKROTY.getOrDefault(raw, raw);
            Ranga r = RANGI.stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
            if (target == null || r == null) {
                s.sendMessage(Component.text("Nie ma takiego gracza lub rangi. Rangi: " + ids, NamedTextColor.RED));
                return true;
            }
            ranks.put(target.getUniqueId(), id);
            var data = new org.bukkit.configuration.file.YamlConfiguration();
            ranks.forEach((uuid, rank) -> data.set(uuid.toString(), rank));
            try { data.save(file()); }
            catch (IOException ex) { getLogger().severe("Nie można zapisać data.yml: " + ex.getMessage()); }
            refresh();
            tab(target.getName(), r);
            // ta sama plakietka w linijce "Ranga" na scoreboardzie
            if (Bukkit.getPluginManager().isPluginEnabled("BosyBoard"))
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "bosyboard:ranga " + target.getName() + " &f" + r.znak());
            s.sendMessage(Component.text("Ustawiono rangę " + id + " dla " + target.getName(), NamedTextColor.GREEN));
        } else {
            s.sendMessage(Component.text("/rangi ustaw <gracz> <ranga>", NamedTextColor.YELLOW));
            s.sendMessage(Component.text("Rangi: " + ids, NamedTextColor.GRAY));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] args) {
        if (args.length == 1) return List.of("ustaw", "lista");
        if (args.length == 3) return RANGI.stream().map(Ranga::id).filter(x -> x.startsWith(args[2].toLowerCase(Locale.ROOT))).toList();
        return args.length == 2 ? null : List.of();
    }
}
