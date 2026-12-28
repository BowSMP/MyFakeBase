package me.myfakebase;

import java.util.*;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.java.JavaPlugin;

public final class MyFakeBase extends JavaPlugin {
    private record Saved(Block block, BlockData data) {}
    private record Style(Material wall, Material floor, Material light, Material[] items) {}

    private final Map<UUID, Deque<List<Saved>>> history = new HashMap<>();
    private final Set<Block> used = new HashSet<>();
    private final Random random = new Random();

    private final Map<String, Style> styles = Map.of(
        "obsidian", new Style(Material.OBSIDIAN, Material.CRYING_OBSIDIAN, Material.SOUL_LANTERN,
            new Material[]{Material.CHEST, Material.ENDER_CHEST, Material.ENCHANTING_TABLE, Material.ANVIL}),
        "mining", new Style(Material.DEEPSLATE_BRICKS, Material.DEEPSLATE_TILES, Material.LANTERN,
            new Material[]{Material.CHEST, Material.BLAST_FURNACE, Material.BARREL, Material.SMITHING_TABLE}),
        "farm", new Style(Material.OAK_PLANKS, Material.COBBLESTONE, Material.LANTERN,
            new Material[]{Material.CHEST, Material.COMPOSTER, Material.HAY_BLOCK, Material.CRAFTING_TABLE}));

    @Override
    public void onEnable() {
        saveDefaultConfig();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        if (sub.equals("reload")) {
            reloadConfig();
            sender.sendMessage("Đã tải lại config.");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Lệnh này chỉ dùng trong game.");
            return true;
        }
        if (sub.equals("place")) place(player, args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : null);
        else if (sub.equals("undo")) undo(player);
        else return false;
        return true;
    }

    private void place(Player player, String name) {
        if (name == null) {
            List<String> names = new ArrayList<>(styles.keySet());
            name = getConfig().getBoolean("random-template")
                ? names.get(random.nextInt(names.size()))
                : getConfig().getString("default-template", "obsidian");
        }
        Style style = styles.get(name);
        if (style == null) {
            player.sendMessage("Mẫu có sẵn: " + String.join(", ", styles.keySet()));
            return;
        }
        BlockFace front = player.getFacing();
        BlockFace side = (front == BlockFace.NORTH || front == BlockFace.SOUTH) ? BlockFace.EAST : BlockFace.NORTH;
        int distance = Math.max(1, Math.min(getConfig().getInt("distance", 10), 50));
        Block center = player.getLocation().getBlock().getRelative(BlockFace.DOWN).getRelative(front, distance + 3);
        if (center.getY() < center.getWorld().getMinHeight()
                || center.getY() + 4 >= center.getWorld().getMaxHeight()) {
            player.sendMessage("Không đặt được ở độ cao này.");
            return;
        }

        List<Saved> saved = new ArrayList<>();
        for (int y = 0; y <= 4; y++)
            for (int f = -3; f <= 3; f++)
                for (int s = -3; s <= 3; s++) {
                    Block b = center.getRelative(front, f).getRelative(side, s).getRelative(BlockFace.UP, y);
                    // Không ghi đè rương, lò... hoặc base giả khác
                    if (b.getState() instanceof TileState || used.contains(b)) {
                        player.sendMessage("Chỗ này có đồ của người khác hoặc đã có base.");
                        return;
                    }
                    saved.add(new Saved(b, b.getBlockData()));
                }

        int i = 0;
        for (int y = 0; y <= 4; y++)
            for (int f = -3; f <= 3; f++)
                for (int s = -3; s <= 3; s++) {
                    Block b = saved.get(i++).block();
                    Material m = Material.AIR;
                    if (y == 0) m = style.floor();
                    else if (y == 4 || Math.abs(f) == 3 || Math.abs(s) == 3) m = style.wall();
                    if (f == -3 && s == 0 && (y == 1 || y == 2)) m = Material.AIR; // cửa
                    if (y == 1 && f == 2 && Math.abs(s) <= 2 && s != 0)
                        m = style.items()[s < 0 ? s + 2 : s + 1];
                    if (y == 1 && Math.abs(f) == 0 && Math.abs(s) == 2) m = style.light();
                    b.setType(m, false);
                    used.add(b);
                }
        history.computeIfAbsent(player.getUniqueId(), k -> new ArrayDeque<>()).push(saved);
        player.sendMessage("Đã đặt base giả: " + name);
    }

    private void undo(Player player) {
        Deque<List<Saved>> stack = history.get(player.getUniqueId());
        if (stack == null || stack.isEmpty()) {
            player.sendMessage("Không có base nào để xóa.");
            return;
        }
        for (Saved s : stack.pop()) {
            if (s.block().getState() instanceof InventoryHolder holder) holder.getInventory().clear();
            s.block().setBlockData(s.data(), false);
            used.remove(s.block());
        }
        player.sendMessage("Đã xóa base giả.");
    }
}
