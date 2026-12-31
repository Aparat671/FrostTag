package ru.frosttag;

import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.NamespacedKey;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class FrostTagPlugin extends JavaPlugin implements Listener {

    private static final String ITEM_NAME = "Ледяная бирка";
    private static final double RADIUS = 10.0;      // радиус заморозки
    private static final int FREEZE_TICKS = 100;    // 5 секунд = 100 тиков
    private static final int DEBUFF_TICKS = 20 * 10; // 10 секунд для castера
    private static final int COOLDOWN_MS = 10000;   // 10 секунд между использованиями

    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private NamespacedKey key;

    @Override
    public void onEnable() {
        key = new NamespacedKey(this, "frost_tag");
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("frosttag")).setExecutor((sender, cmd, label, args) -> {
            if (sender instanceof Player p && p.hasPermission("frosttag.give")) {
                p.getInventory().addItem(createItem());
                p.sendMessage(ChatColor.AQUA + "Вы получили " + ITEM_NAME + "!");
                return true;
            }
            return false;
        });
        getLogger().info("FrostTag включён!");
    }

    private ItemStack createItem() {
        ItemStack item = new ItemStack(Material.NAME_TAG);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.AQUA + ITEM_NAME);
        meta.setEnchantmentGlintOverride(true); // зачарованный блеск
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    private boolean isOurItem(ItemStack item) {
        if (item == null || item.getType() != Material.NAME_TAG) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = e.getItem();
        if (!isOurItem(item)) return;

        e.setCancelled(true);
        Player p = e.getPlayer();

        long now = System.currentTimeMillis();
        if (now - cooldowns.getOrDefault(p.getUniqueId(), 0L) < COOLDOWN_MS) return;

        boolean hasTarget = false;
        for (Player o : p.getWorld().getPlayers()) {
            if (o.equals(p) || o.isDead() || o.getGameMode() == GameMode.SPECTATOR) continue;
            if (o.getLocation().distance(p.getLocation()) <= RADIUS) hasTarget = true;
        }
        if (!hasTarget) {
            p.sendMessage(ChatColor.GRAY + "Рядом нет противников — бирка не потрачена.");
            return;
        }

        cooldowns.put(p.getUniqueId(), now);
        item.setAmount(item.getAmount() - 1);
        p.getInventory().setItemInMainHand(item.getAmount() > 0 ? item : null);

        for (Player o : p.getWorld().getPlayers()) {
            if (o.equals(p) || o.isDead() || o.getGameMode() == GameMode.SPECTATOR) continue;
            if (o.getLocation().distance(p.getLocation()) > RADIUS) continue;

            // заморозка: игрок дрожит, как в снегу, и не может двигаться
            o.setFreezeTicks(FREEZE_TICKS);
            o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, FREEZE_TICKS, 6, false, false, true));
            o.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, FREEZE_TICKS, 200, false, false, true));
            o.sendActionBar(ChatColor.AQUA + "❄ Вы заморожены " + ITEM_NAME + " игрока " + p.getName() + " ❄");
        }

        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 0.5f);
        p.sendMessage(ChatColor.AQUA + "Бирка сработала! Расплата придёт через 5 секунд...");

        // расплата: через 5 секунд кастер получает дебаффы на 10 секунд
        new BukkitRunnable() {
            @Override public void run() {
                if (!p.isOnline() || p.isDead()) return;
                p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, DEBUFF_TICKS, 0));
                p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, DEBUFF_TICKS, 0));
                p.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, DEBUFF_TICKS, 0));
                p.sendActionBar(ChatColor.DARK_GRAY + "Холод пробрал тебя до костей...");
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT_FREEZE, 1f, 0.7f);
            }
        }.runTaskLater(this, FREEZE_TICKS);
    }
}
