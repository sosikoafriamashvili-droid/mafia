package com.impostor;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public final class Items {
    private Items() {
    }

    /** Marks an item as a game item (value = item id). */
    public static NamespacedKey KEY;
    /** Stored on menu heads: the UUID this slot refers to. */
    public static NamespacedKey TARGET;
    /** Stored on arrows fired from a detective arrow stack. */
    public static NamespacedKey DET;

    public static void init(JavaPlugin plugin) {
        KEY = new NamespacedKey(plugin, "item");
        TARGET = new NamespacedKey(plugin, "target");
        DET = new NamespacedKey(plugin, "detarrow");
    }

    public static Component c(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static Component loreLine(String text) {
        return Component.text(text, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    public static ItemStack make(Material m, int amount, String id, Component name, String... lore) {
        ItemStack it = new ItemStack(m, amount);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(name);
        if (lore.length > 0) {
            List<Component> lines = new ArrayList<>();
            for (String s : lore) lines.add(loreLine(s));
            meta.lore(lines);
        }
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    private static ItemStack unbreakable(ItemStack it) {
        ItemMeta m = it.getItemMeta();
        m.setUnbreakable(true);
        it.setItemMeta(m);
        return it;
    }

    public static String id(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
    }

    public static boolean is(ItemStack it, String id) {
        return id.equals(id(it));
    }

    // ---- Items for everyone ----

    public static ItemStack meetingStar(int left) {
        return make(Material.NETHER_STAR, 1, "meeting", c("Emergency Meeting", NamedTextColor.RED),
                "Right-click to call an emergency meeting.", "Meetings left: " + left);
    }

    public static void refreshStar(Player p, int left) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (is(it, "meeting")) {
                if (left <= 0) {
                    inv.setItem(i, null);
                } else {
                    it.setItemMeta(meetingStar(left).getItemMeta());
                }
            }
        }
    }

    // ---- Impostor ----

    public static ItemStack mace() {
        ItemStack it = make(Material.MACE, 1, "mace", c("Impostor Mace", NamedTextColor.RED),
                "Smash down on someone from above.", "Recharges for 5 minutes after one hit.");
        it.addUnsafeEnchantment(Enchantment.DENSITY, 10);
        return unbreakable(it);
    }

    public static ItemStack axe() {
        ItemStack it = make(Material.NETHERITE_AXE, 1, "axe", c("Impostor Axe", NamedTextColor.RED),
                "Your weapon.", "Recharges for 5 minutes after one hit.");
        it.addUnsafeEnchantment(Enchantment.SHARPNESS, 10);
        return unbreakable(it);
    }

    public static ItemStack invisibility() {
        return make(Material.FEATHER, 1, "invis", c("Vanish", NamedTextColor.GRAY),
                "Right-click: turn invisible (armor still shows).");
    }

    public static ItemStack blind() {
        return make(Material.INK_SAC, 1, "blind", c("Blind", NamedTextColor.DARK_GRAY),
                "Right-click a nearby player to blind them.");
    }

    public static ItemStack speed() {
        return make(Material.SUGAR, 1, "speed", c("Sprint", NamedTextColor.WHITE),
                "Right-click: a burst of speed.");
    }

    public static ItemStack tracker() {
        return make(Material.COMPASS, 1, "tracker", c("Tracker", NamedTextColor.YELLOW),
                "Points at your target when there is one.");
    }

    // ---- Detective ----

    public static ItemStack detectiveBow() {
        return unbreakable(make(Material.BOW, 1, "det_bow", c("Detective Bow", NamedTextColor.AQUA),
                "Shoot a player to mark them."));
    }

    public static ItemStack detectiveArrows(int n) {
        return make(Material.ARROW, n, "det_arrow", c("Detective Arrow", NamedTextColor.AQUA),
                "Marks a player. Their role is shown later.");
    }

    // ---- Medic ----

    public static ItemStack reviveItem() {
        return make(Material.TOTEM_OF_UNDYING, 1, "revive", c("Revive", NamedTextColor.LIGHT_PURPLE),
                "Right-click: choose a fallen player to revive.");
    }

    // ---- Hero ----

    public static ItemStack heroSword() {
        ItemStack s = make(Material.NETHERITE_SWORD, 1, "hero_sword", c("Hero Sword", NamedTextColor.GOLD),
                "Can only hurt impostors.");
        s.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        s.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        s.addUnsafeEnchantment(Enchantment.MENDING, 1);
        s.addUnsafeEnchantment(Enchantment.FIRE_ASPECT, 2);
        return unbreakable(s);
    }

    private static ItemStack heroPiece(Material m, String name) {
        ItemStack it = make(m, 1, "hero_armor", c(name, NamedTextColor.GOLD), "Hero Armor");
        it.addUnsafeEnchantment(Enchantment.PROTECTION, 4);
        it.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        it.addUnsafeEnchantment(Enchantment.MENDING, 1);
        it.addUnsafeEnchantment(Enchantment.THORNS, 3);
        return it;
    }

    public static void equipHero(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack helmet = heroPiece(Material.DIAMOND_HELMET, "Hero Helmet");
        helmet.addUnsafeEnchantment(Enchantment.RESPIRATION, 3);
        helmet.addUnsafeEnchantment(Enchantment.AQUA_AFFINITY, 1);
        ItemStack chest = heroPiece(Material.DIAMOND_CHESTPLATE, "Hero Chestplate");
        ItemStack legs = heroPiece(Material.DIAMOND_LEGGINGS, "Hero Leggings");
        ItemStack boots = heroPiece(Material.DIAMOND_BOOTS, "Hero Boots");
        boots.addUnsafeEnchantment(Enchantment.FEATHER_FALLING, 4);
        boots.addUnsafeEnchantment(Enchantment.DEPTH_STRIDER, 3);
        inv.setHelmet(unbreakable(helmet));
        inv.setChestplate(unbreakable(chest));
        inv.setLeggings(unbreakable(legs));
        inv.setBoots(unbreakable(boots));
        inv.addItem(heroSword());
        inv.addItem(tracker());
    }

    // ---- Inventory helpers ----

    public static boolean has(Player p, String id) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (is(inv.getItem(i), id)) return true;
        }
        return false;
    }

    public static void removeById(Player p, String id) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (is(inv.getItem(i), id)) inv.setItem(i, null);
        }
    }

    /** Removes every item created by this plugin (including equipped hero armor). */
    public static void removeAllGameItems(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (id(inv.getItem(i)) != null) inv.setItem(i, null);
        }
    }
}
