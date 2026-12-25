package ru.nosmiworld.pisunfree;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class NosmiPisunFREE extends JavaPlugin implements CommandExecutor, TabCompleter, Listener {

    private final String FREE_TITLE = color("&6&lБесплатные награды (/free)");
    private final String ROULETTE_TITLE = color("&5&lРулетка строителя");

    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();

    private String zoneWorld;
    private int minX, minY, minZ, maxX, maxY, maxZ;
    private boolean hasZone = false;

    private record Prize(String key, double chance, Material mat, String name, List<String> commands) {}

    @Override
    public void onEnable() {
        saveDefaultConfig();
        loadZone();
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("free")).setExecutor(this);
        Objects.requireNonNull(getCommand("pisun")).setExecutor(this);
        Objects.requireNonNull(getCommand("pisun")).setTabCompleter(this);

        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                String path = "players." + p.getUniqueId() + ".minutes";
                int current = getConfig().getInt(path, 0);
                getConfig().set(path, current + 1);
            }
            saveConfig();
        }, 1200L, 1200L);
    }

    private void loadZone() {
        if (!getConfig().contains("build-zone.world")) {
            hasZone = false;
            return;
        }
        zoneWorld = getConfig().getString("build-zone.world");
        minX = getConfig().getInt("build-zone.minX");
        minY = getConfig().getInt("build-zone.minY");
        minZ = getConfig().getInt("build-zone.minZ");
        maxX = getConfig().getInt("build-zone.maxX");
        maxY = getConfig().getInt("build-zone.maxY");
        maxZ = getConfig().getInt("build-zone.maxZ");
        hasZone = true;
    }

    private boolean isInsideZone(Location loc) {
        if (!hasZone || zoneWorld == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().getName().equals(zoneWorld)) return false;
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    private ItemStack getWand() {
        ItemStack wand = new ItemStack(Material.STICK);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(color("&d&lВыделялка зоны постройки"));
            meta.setLore(List.of(
                    color("&7ЛКМ по блоку — Точка 1"),
                    color("&7ПКМ по блоку — Точка 2"),
                    color("&eДалее введи: /pisun set")
            ));
            wand.setItemMeta(meta);
        }
        return wand;
    }

    @EventHandler
    public void onWandClick(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (!p.hasPermission("nosmi.pisun.admin")) return;
        ItemStack item = e.getItem();
        if (item == null || item.getType() != Material.STICK || !item.hasItemMeta()) return;
        if (!color("&d&lВыделялка зоны постройки").equals(item.getItemMeta().getDisplayName())) return;
        if (e.getClickedBlock() == null) return;

        e.setCancelled(true);
        Location loc = e.getClickedBlock().getLocation();
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            pos1.put(p.getUniqueId(), loc);
            p.sendMessage(color("&d[Зона] &fТочка 1 установлена: &e" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()));
        } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            pos2.put(p.getUniqueId(), loc);
            p.sendMessage(color("&d[Зона] &fТочка 2 установлена: &e" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("Только для игроков.");
            return true;
        }

        if (command.getName().equalsIgnoreCase("pisun")) {
            if (args.length == 0) {
                p.sendMessage(color("&d/pisun wand &7- получить выделялку зоны"));
                p.sendMessage(color("&d/pisun set &7- сохранить зону для постройки"));
                return true;
            }
            if (args[0].equalsIgnoreCase("wand")) {
                p.getInventory().addItem(getWand());
                p.sendMessage(color("&d[Зона] &fВыделите 2 угла зоны ЛКМ и ПКМ, затем введите &e/pisun set"));
                return true;
            }
            if (args[0].equalsIgnoreCase("set")) {
                Location l1 = pos1.get(p.getUniqueId());
                Location l2 = pos2.get(p.getUniqueId());
                if (l1 == null || l2 == null || !Objects.equals(l1.getWorld(), l2.getWorld())) {
                    p.sendMessage(color("&c[Зона] Сначала выделите обе точки в одном мире!"));
                    return true;
                }
                getConfig().set("build-zone.world", l1.getWorld().getName());
                getConfig().set("build-zone.minX", Math.min(l1.getBlockX(), l2.getBlockX()));
                getConfig().set("build-zone.minY", Math.min(l1.getBlockY(), l2.getBlockY()));
                getConfig().set("build-zone.minZ", Math.min(l1.getBlockZ(), l2.getBlockZ()));
                getConfig().set("build-zone.maxX", Math.max(l1.getBlockX(), l2.getBlockX()));
                getConfig().set("build-zone.maxY", Math.max(l1.getBlockY(), l2.getBlockY()));
                getConfig().set("build-zone.maxZ", Math.max(l1.getBlockZ(), l2.getBlockZ()));
                saveConfig();
                loadZone();
                p.sendMessage(color("&a[Зона] Зона для постройки успешно сохранена!"));
                return true;
            }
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

        // Проверяем строго внутри выделенной зоны!
        if (!isInsideZone(placed.getLocation())) return;

        List<Block> shapeBlocks = findInvertedT(placed);
        if (shapeBlocks == null) return;

        long now = System.currentTimeMillis();
        long cdMillis = getConfig().getLong("build-cooldown-seconds", 3600L) * 1000L;
        long nextAllowed = getConfig().getLong("players." + p.getUniqueId() + ".nextBuildRoll", 0L);

        if (now < nextAllowed) {
            long leftMin = (nextAllowed - now) / 60000L + 1;
            p.sendMessage(color("&c[Рулетка] Построить секретную фигуру снова можно через &e" + leftMin + " мин."));
            return;
        }

        // Очищаем построенные 5 блоков, чтобы зону можно было использовать снова
        for (Block b : shapeBlocks) {
            b.setType(Material.AIR);
        }

        getConfig().set("players." + p.getUniqueId() + ".nextBuildRoll", now + cdMillis);
        saveConfig();

        p.sendMessage(color("&d&l[!] &fВы построили секретную фигуру! Запускаем рулетку призов..."));
        startRoulette(p);
    }

    // Ищем строго изолированную перевёрнутую букву Т (5 блоков + воздух по бокам ствола)
    private List<Block> findInvertedT(Block b) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -2; dy <= 0; dy++) {
                Block baseX = b.getRelative(dx, dy, 0);
                List<Block> resX = checkShape(baseX, true);
                if (resX != null) return resX;

                Block baseZ = b.getRelative(0, dy, dx);
                List<Block> resZ = checkShape(baseZ, false);
                if (resZ != null) return resZ;
            }
        }
        return null;
    }

    private List<Block> checkShape(Block centerBase, boolean alongX) {
        if (!centerBase.getType().isSolid()) return null;
        Block side1 = alongX ? centerBase.getRelative(-1, 0, 0) : centerBase.getRelative(0, 0, -1);
        Block side2 = alongX ? centerBase.getRelative(1, 0, 0) : centerBase.getRelative(0, 0, 1);
        Block top1 = centerBase.getRelative(0, 1, 0);
        Block top2 = centerBase.getRelative(0, 2, 0);

        // Проверяем, что все 5 блоков твёрдые и находятся внутри зоны
        List<Block> shape = List.of(centerBase, side1, side2, top1, top2);
        for (Block sb : shape) {
            if (!sb.getType().isSolid() || !isInsideZone(sb.getLocation())) return null;
        }

        // Проверяем, что по бокам от верхних двух блоков и над верхушкой пусто (воздух), чтобы не срабатывало на сплошную стену
        Block airLeft1 = alongX ? top1.getRelative(-1, 0, 0) : top1.getRelative(0, 0, -1);
        Block airRight1 = alongX ? top1.getRelative(1, 0, 0) : top1.getRelative(0, 0, 1);
        Block airLeft2 = alongX ? top2.getRelative(-1, 0, 0) : top2.getRelative(0, 0, -1);
        Block airRight2 = alongX ? top2.getRelative(1, 0, 0) : top2.getRelative(0, 0, 1);
        Block airTop = top2.getRelative(0, 1, 0);

        if (!airLeft1.getType().isAir() || !airRight1.getType().isAir()
                || !airLeft2.getType().isAir() || !airRight2.getType().isAir()
                || !airTop.getType().isAir()) {
            return null;
        }

        return shape;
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

        ItemStack pointer = new ItemStack(Material.HOPPER);
        ItemMeta pm = pointer.getItemMeta();
        if (pm != null) {
            pm.setDisplayName(color("&e&l▼ ВАШ ПРИЗ ▼"));
            pointer.setItemMeta(pm);
        }
        inv.setItem(4, pointer);
        inv.setItem(22, pointer);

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

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("pisun") && args.length == 1) {
            return List.of("wand", "set");
        }
        return Collections.emptyList();
    }

    private String color(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }
}
