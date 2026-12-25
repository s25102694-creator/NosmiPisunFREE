package ru.nosmiworld.pisunfree;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class NosmiPisunFREE extends JavaPlugin implements CommandExecutor, Listener {

    private final String FREE_TITLE = color("&6&lБесплатные награды (/free)");
    private final String ROULETTE_TITLE = color("&5&lРулетка строителя");

    private record Prize(String key, double chance, Material mat, String name, List<String> commands) {}

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("free")).setExecutor(this);

        // Каждую минуту (1200 тиков) прибавляем 1 минуту онлайна всем игрокам
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                String path = "players." + p.getUniqueId() + ".minutes";
                int current = getConfig().getInt(path, 0);
                getConfig().set(path, current + 1);
            }
            saveConfig();
        }, 1200L, 1200L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }
        openFreeMenu(p);
        return true;
    }

    private void openFreeMenu(Player p) {
        Inventory inv = Bukkit.createInventory(null, 36, FREE_TITLE);

        ItemStack filler = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta fm = filler.getItemMeta();
        if (fm != null) {
            fm.setDisplayName(" ");
            filler.setItemMeta(fm);
        }
        for (int i = 0; i < 36; i++) inv.setItem(i, filler);

        int played = getConfig().getInt("players." + p.getUniqueId() + ".minutes", 0);
        List<String> claimed = getConfig().getStringList("players." + p.getUniqueId() + ".claimed");

        ConfigurationSection sec = getConfig().getConfigurationSection("time-rewards");
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                int slot = sec.getInt(key + ".slot", 10);
                int reqMin = sec.getInt(key + ".minutes", 15);
                Material mat = Material.matchMaterial(sec.getString(key + ".material", "CHEST"));
                if (mat == null) mat = Material.CHEST;
                String name = sec.getString(key + ".name", "&eНаграда");
                List<String> baseLore = sec.getStringList(key + ".lore");

                boolean isClaimed = claimed.contains(key);
                boolean isReady = played >= reqMin;

                ItemStack item = new ItemStack(isClaimed ? Material.MINECART : mat);
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(color(name));
                    List<String> lore = new ArrayList<>();
                    for (String line : baseLore) lore.add(color(line));
                    lore.add("");
                    lore.add(color("&7Наиграно: &e" + played + " / " + reqMin + " мин."));
                    if (isClaimed) {
                        lore.add(color("&c✔ Уже получено!"));
                    } else if (isReady) {
                        lore.add(color("&a▶ Нажмите, чтобы забрать!"));
                    } else {
                        lore.add(color("&c✖ Осталось ещё " + (reqMin - played) + " мин."));
                    }
                    meta.setLore(lore);
                    item.setItemMeta(meta);
                }
                if (slot >= 0 && slot < 36) inv.setItem(slot, item);
            }
        }
        p.openInventory(inv);
    }
    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        String title = e.getView().getTitle();
        if (title.equals(ROULETTE_TITLE)) {
            e.setCancelled(true);
            return;
        }
        if (!title.equals(FREE_TITLE)) return;

        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;

        int clickedSlot = e.getRawSlot();
        ConfigurationSection sec = getConfig().getConfigurationSection("time-rewards");
        if (sec == null) return;

        int played = getConfig().getInt("players." + p.getUniqueId() + ".minutes", 0);
        List<String> claimed = new ArrayList<>(getConfig().getStringList("players." + p.getUniqueId() + ".claimed"));

        for (String key : sec.getKeys(false)) {
            if (sec.getInt(key + ".slot", -1) != clickedSlot) continue;

            if (claimed.contains(key)) {
                p.sendMessage(color("&c[FREE] Вы уже забрали эту награду!"));
                return;
            }
            int reqMin = sec.getInt(key + ".minutes", 15);
            if (played < reqMin) {
                p.sendMessage(color("&c[FREE] Вам нужно отыграть ещё &e" + (reqMin - played) + " мин."));
                return;
            }

            claimed.add(key);
            getConfig().set("players." + p.getUniqueId() + ".claimed", claimed);
            saveConfig();

            for (String cmd : sec.getStringList(key + ".commands")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
            }
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
            p.sendMessage(color("&a[FREE] Вы успешно забрали награду: " + sec.getString(key + ".name")));
            openFreeMenu(p);
            return;
        }
    }

    @EventHandler
    public void onBlockPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block placed = e.getBlockPlaced();
        if (!placed.getType().isSolid()) return;

        if (!checkInvertedT(placed)) return;

        long now = System.currentTimeMillis();
        long cdMillis = getConfig().getLong("build-cooldown-seconds", 3600L) * 1000L;
        long nextAllowed = getConfig().getLong("players." + p.getUniqueId() + ".nextBuildRoll", 0L);

        if (now < nextAllowed) {
            long leftMin = (nextAllowed - now) / 60000L + 1;
            p.sendMessage(color("&c[Рулетка] Построить секретную фигуру снова можно через &e" + leftMin + " мин."));
            return;
        }

        getConfig().set("players." + p.getUniqueId() + ".nextBuildRoll", now + cdMillis);
        saveConfig();

        p.sendMessage(color("&d&l[!] &fВы построили секретную фигуру! Запускаем рулетку призов..."));
        startRoulette(p);
    }

    // Проверка перевёрнутой буквы Т из 5 любых твёрдых блоков вокруг поставленного блока
    private boolean checkInvertedT(Block b) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -2; dy <= 0; dy++) {
                // Ось X: основание (dx=-1..1, dy=0) + ствол вверх (dx=0, dy=1..2)
                Block baseX = b.getRelative(dx, dy, 0);
                if (isShapeMatch(baseX, true)) return true;

                // Ось Z: основание (dz=-1..1, dy=0) + ствол вверх (dz=0, dy=1..2)
                Block baseZ = b.getRelative(0, dy, dx);
                if (isShapeMatch(baseZ, false)) return true;
            }
        }
        return false;
    }

    private boolean isShapeMatch(Block centerBase, boolean alongX) {
        if (!centerBase.getType().isSolid()) return false;
        Block side1 = alongX ? centerBase.getRelative(-1, 0, 0) : centerBase.getRelative(0, 0, -1);
        Block side2 = alongX ? centerBase.getRelative(1, 0, 0) : centerBase.getRelative(0, 0, 1);
        Block top1 = centerBase.getRelative(0, 1, 0);
        Block top2 = centerBase.getRelative(0, 2, 0);

        return side1.getType().isSolid()
                && side2.getType().isSolid()
                && top1.getType().isSolid()
                && top2.getType().isSolid();
    }

    private void startRoulette(Player p) {
        List<Prize> pool = loadPrizes();
        if (pool.isEmpty()) return;

        Inventory inv = Bukkit.createInventory(null, 27, ROULETTE_TITLE);
        ItemStack glass = new ItemStack(Material.PURPLE_STAINED_GLASS_PANE);
        ItemMeta gm = glass.getItemMeta();
        if (gm != null) {
            gm.setDisplayName(" ");
            glass.setItemMeta(gm);
        }
        for (int i = 0; i < 27; i++) inv.setItem(i, glass);

        // Указатели победителя сверху и снизу центрального слота (13)
        ItemStack pointer = new ItemStack(Material.HOPPER);
        ItemMeta pm = pointer.getItemMeta();
        if (pm != null) {
            pm.setDisplayName(color("&e&l▼ ВАШ ПРИЗ ▼"));
            pointer.setItemMeta(pm);
        }
        inv.setItem(4, pointer);
        inv.setItem(22, pointer);

        // Генерируем ленту из 35 призов, победитель будет на позиции 28 (остановится в 13 слоте)
        List<Prize> tape = new ArrayList<>();
        for (int i = 0; i < 35; i++) tape.add(rollWeighted(pool));
        Prize winner = tape.get(28);

        p.openInventory(inv);

        new BukkitRunnable() {
            int step = 0;
            int tickCounter = 0;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                tickCounter++;
                // Плавное замедление прокрутки под конец
                int delay = step < 15 ? 2 : (step < 22 ? 4 : 7);
                if (tickCounter % delay != 0) return;

                for (int slot = 9; slot <= 17; slot++) {
                    int idx = step + (slot - 9);
                    if (idx < tape.size()) {
                        Prize pr = tape.get(idx);
                        ItemStack icon = new ItemStack(pr.mat());
                        ItemMeta im = icon.getItemMeta();
                        if (im != null) {
                            im.setDisplayName(color(pr.name()));
                            icon.setItemMeta(im);
                        }
                        inv.setItem(slot, icon);
                    }
                }
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.7f, 1.4f);

                // Останавливаемся, когда 28-й элемент (winner) встаёт ровно в 13-й слот (step = 24)
                if (step >= 24) {
                    cancel();
                    p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
                    for (String cmd : winner.commands()) {
                        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
                    }
                    p.sendMessage(color("&6&l[Рулетка] &fВам выпало: " + winner.name()));
                    Bukkit.getScheduler().runTaskLater(NosmiPisunFREE.this, () -> {
                        if (p.getOpenInventory().getTitle().equals(ROULETTE_TITLE)) p.closeInventory();
                    }, 40L);
                    return;
                }
                step++;
            }
        }.runTaskTimer(this, 2L, 1L);
    }

    private List<Prize> loadPrizes() {
        List<Prize> list = new ArrayList<>();
        ConfigurationSection sec = getConfig().getConfigurationSection("roulette-prizes");
        if (sec == null) return list;
        for (String key : sec.getKeys(false)) {
            double chance = sec.getDouble(key + ".chance", 10.0);
            Material mat = Material.matchMaterial(sec.getString(key + ".material", "GOLD_INGOT"));
            if (mat == null) mat = Material.GOLD_INGOT;
            String name = sec.getString(key + ".name", "&eПриз");
            List<String> cmds = sec.getStringList(key + ".commands");
            list.add(new Prize(key, chance, mat, name, cmds));
        }
        return list;
    }

    private Prize rollWeighted(List<Prize> pool) {
        double total = 0;
        for (Prize p : pool) total += p.chance();
        double r = ThreadLocalRandom.current().nextDouble() * total;
        double acc = 0;
        for (Prize p : pool) {
            acc += p.chance();
            if (r <= acc) return p;
        }
        return pool.get(0);
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
