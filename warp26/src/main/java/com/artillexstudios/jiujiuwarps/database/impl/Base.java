package com.artillexstudios.jiujiuwarps.database.impl;

import com.artillexstudios.axapi.utils.Pair;
import com.artillexstudios.jiujiuwarps.category.Category;
import com.artillexstudios.jiujiuwarps.category.CategoryManager;
import com.artillexstudios.jiujiuwarps.database.Database;
import com.artillexstudios.jiujiuwarps.enums.Access;
import com.artillexstudios.jiujiuwarps.enums.AccessList;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.user.WarpUser;
import com.artillexstudios.jiujiuwarps.utils.ThreadUtils;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import com.google.common.collect.HashBiMap;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

public class Base implements Database {
    private final java.util.Map<UUID, String> userNameCache = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(128, 0.75f, true) {
                @Override protected boolean removeEldestEntry(java.util.Map.Entry<UUID, String> entry) { return size() > 8192; }
            });
    public Connection getConnection() {
        return null;
    }

    @Override
    public String getType() {
        return null;
    }

    @Override
    public void setup() {
        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_players (
                	id INT NOT NULL AUTO_INCREMENT,
                	uuid VARCHAR(36) NOT NULL,
                	name VARCHAR(128) NOT NULL,
                	PRIMARY KEY (id),
                	UNIQUE (uuid)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_currencies (
                	id INT NOT NULL AUTO_INCREMENT,
                	currency VARCHAR(512) NOT NULL,
                	PRIMARY KEY (id),
                	UNIQUE (currency)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_worlds (
                	id INT NOT NULL AUTO_INCREMENT,
                	world VARCHAR(512) NOT NULL,
                	PRIMARY KEY (id),
                	UNIQUE (world)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_warps (
                	id INT NOT NULL AUTO_INCREMENT,
                	owner_id INT NOT NULL,
                	world_id INT NOT NULL,
                	x FLOAT NOT NULL,
                	y FLOAT NOT NULL,
                	z FLOAT NOT NULL,
                	yaw FLOAT NOT NULL,
                	pitch FLOAT NOT NULL,
                	name VARCHAR(1024) NOT NULL,
                	description TEXT DEFAULT null,
                	category_id INT DEFAULT null,
                	icon_id INT DEFAULT null,
                	created BIGINT NOT NULL,
                    currency_id INT DEFAULT null,
                    price DOUBLE NOT NULL DEFAULT '0',
                    earned_money DOUBLE NOT NULL DEFAULT '0',
                    access TINYINT NOT NULL DEFAULT '0',
                	PRIMARY KEY (id)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_visits (
                	id INT NOT NULL AUTO_INCREMENT,
                	visitor_id INT NOT NULL,
                	warp_id INT,
                	date BIGINT,
                	PRIMARY KEY (id)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_ratings (
                	id INT NOT NULL AUTO_INCREMENT,
                	reviewer_id INT NOT NULL,
                	warp_id INT NOT NULL,
                	stars TINYINT NOT NULL,
                	date BIGINT,
                	PRIMARY KEY (id)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_categories (
                	id INT NOT NULL AUTO_INCREMENT,
                	category VARCHAR(512) NOT NULL,
                	PRIMARY KEY (id),
                	UNIQUE (category)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_materials (
                	id INT NOT NULL AUTO_INCREMENT,
                	material VARCHAR(512) NOT NULL,
                	PRIMARY KEY (id),
                	UNIQUE (material)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_favorites (
                	id INT NOT NULL AUTO_INCREMENT,
                	player_id INT NOT NULL,
                	warp_id INT NOT NULL,
                	date BIGINT,
                	PRIMARY KEY (id)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_whitelisted (
                	id INT NOT NULL AUTO_INCREMENT,
                	player_id INT NOT NULL,
                	warp_id INT NOT NULL,
                	date BIGINT,
                	PRIMARY KEY (id)
                );
        """);

        execute("""
                CREATE TABLE IF NOT EXISTS jiujiuwarps_blacklisted (
                	id INT NOT NULL AUTO_INCREMENT,
                	player_id INT NOT NULL,
                	warp_id INT NOT NULL,
                	date BIGINT,
                	PRIMARY KEY (id)
                );
        """);
        try (Connection conn = getConnection()) { VisitStore.setup(conn); }
        catch (SQLException error) { throw new IllegalStateException("Visit migration failed", error); }
    }

    @Override
    public void loadOrUpdate(Player player) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT name FROM jiujiuwarps_players WHERE uuid = ?",
                player.getUniqueId().toString())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    if (rs.getString("name").equals(player.getName())) return;
                    execute("UPDATE jiujiuwarps_players SET name = ? WHERE uuid = ?", player.getName(), player.getUniqueId().toString());
                } else {
                    insert("INSERT INTO jiujiuwarps_players (uuid, name) VALUES (?, ?)", player.getUniqueId().toString(), player.getName());
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
    }

    private int execute(String sql, Object... obj) {
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            int n = 1;
            for (Object o : obj) stmt.setObject(n++, o);
            return stmt.executeUpdate();
        } catch (SQLException ex) {
            throw new IllegalStateException("Database write failed", ex);
        }
    }

    private PreparedStatement createStatement(Connection conn, String sql, Object... obj) throws SQLException {
        PreparedStatement stmt = conn.prepareStatement(sql);
        int n = 1;
        for (Object o : obj) stmt.setObject(n++, o);
        return stmt;
    }

    private int insert(String sql, Object... obj) {
        try (Connection conn = getConnection(); PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            int n = 1;
            for (Object o : obj) stmt.setObject(n++, o);
            stmt.executeUpdate();
            try (ResultSet rs = stmt.getGeneratedKeys()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (Exception ex) {
            ex.printStackTrace();
        }
        return -1;
    }

    public int getPlayerId(OfflinePlayer offlinePlayer) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        return getPlayerId(offlinePlayer.getUniqueId());
    }

    public int getPlayerId(UUID uuid) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT id FROM jiujiuwarps_players WHERE uuid = ?",
                uuid.toString())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
                else {
                    OfflinePlayer pl = Bukkit.getOfflinePlayer(uuid);
                    return insert("INSERT INTO jiujiuwarps_players (uuid, name) VALUES (?, ?)", uuid.toString(), pl.getName());
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        throw new RuntimeException("Player not found!");
    }

    @Override
    public String getPlayerName(UUID uuid) {
        String cached = userNameCache.get(uuid);
        if (cached != null) return cached;
        OfflinePlayer pl = Bukkit.getOfflinePlayer(uuid);
        if (pl.getName() != null) return pl.getName();

        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT name FROM jiujiuwarps_players WHERE uuid = ?",
                uuid.toString())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    String name = rs.getString(1);
                    userNameCache.put(uuid, name);
                    return name;
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return "---";
    }

    @Nullable
    @Override
    public UUID getUUIDFromName(String name) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT uuid FROM jiujiuwarps_players WHERE UPPER(name) = UPPER(?)",
                name)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return UUID.fromString(rs.getString(1));
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return null;
    }

    @Nullable
    public UUID getUUIDFromId(int id) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT uuid FROM jiujiuwarps_players WHERE id = ?",
                id)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return UUID.fromString(rs.getString(1));
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return null;
    }

    @Override
    public Pair<UUID, String> getUUIDAndNameFromId(int id) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT uuid, name FROM jiujiuwarps_players WHERE id = ?",
                id)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return new Pair<>(UUID.fromString(rs.getString(1)), rs.getString(2));
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return null;
    }

    public int getWorldId(String world) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        return getWorldId(Bukkit.getWorld(world));
    }

    public int getWorldId(World world) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT id FROM jiujiuwarps_worlds WHERE world = ?",
                world.getName())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
                else {
                    return insert("INSERT INTO jiujiuwarps_worlds (world) VALUES (?)", world.getName());
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        throw new RuntimeException("World not found!");
    }

    @Nullable
    public String getWorldFromId(int id) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT world FROM jiujiuwarps_worlds WHERE id = ?",
                id)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getString(1);
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return null;
    }

    @Override
    public int getCategoryId(String category) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT id FROM jiujiuwarps_categories WHERE category = ?",
                category)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
                else {
                    return insert("INSERT INTO jiujiuwarps_categories (category) VALUES (?)", category);
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        throw new RuntimeException("Category not found!");
    }

    @Nullable
    public Category getCategoryFromId(int id) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT category FROM jiujiuwarps_categories WHERE id = ?",
                id)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return CategoryManager.getCategories().get(rs.getString(1));
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return null;
    }

    @Override
    public int getCurrencyId(String currency) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT id FROM jiujiuwarps_currencies WHERE currency = ?",
                currency)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt(1);
                } else {
                    return insert("INSERT INTO jiujiuwarps_currencies (currency) VALUES (?)", currency);
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        throw new RuntimeException("Currency not found!");
    }

    @Nullable
    public String getCurrencyFromId(int id) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT currency FROM jiujiuwarps_currencies WHERE id = ?",
                id)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getString(1);
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return null;
    }

    @Override
    public int getMaterialId(Material material) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        return getMaterialId(material.name());
    }

    @Override
    public int getMaterialId(String material) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT id FROM jiujiuwarps_materials WHERE material = ?",
                material)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
                else {
                    return insert("INSERT INTO jiujiuwarps_materials (material) VALUES (?)", material);
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        throw new RuntimeException("Currency not found!");
    }

    @Nullable
    public Material getMaterialFromId(int id) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT material FROM jiujiuwarps_materials WHERE id = ?",
                id)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return Material.valueOf(rs.getString(1));
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return null;
    }

    @Override
    public int createWarp(OfflinePlayer player, Location l, String warpName) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        return insert("""
                INSERT INTO jiujiuwarps_warps
                (owner_id, world_id, x, y, z, yaw, pitch, name, created)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?);
                """,
                getPlayerId(player),
                getWorldId(l.getWorld()),
                l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch(),
                warpName,
                System.currentTimeMillis());
    }

    @Override
    public void updateWarp(Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        execute("""
                UPDATE jiujiuwarps_warps SET
                owner_id = ?,
                world_id = ?,
                x = ?,
                y = ?,
                z = ?,
                yaw = ?,
                pitch = ?,
                name = ?,
                description = ?,
                category_id = ?,
                icon_id = ?,
                currency_id = ?,
                price = ?,
                earned_money = ?,
                access = ?
                WHERE id = ?
                """,
                getPlayerId(warp.getOwner()),
                getWorldId(warp.getLocation().getWorld()),
                warp.getLocation().getX(),
                warp.getLocation().getY(),
                warp.getLocation().getZ(),
                warp.getLocation().getYaw(),
                warp.getLocation().getPitch(),
                warp.getName(),
                warp.getDescription(),
                warp.getCategory() == null ? null : getCategoryId(warp.getCategory().raw()),
                warp.getIcon() == null ? null : getMaterialId(warp.getIcon()),
                warp.getCurrency() == null ? null : getCurrencyId(warp.getCurrencyIntegration().getName()),
                warp.getTeleportPrice(),
                warp.getEarnedMoney(),
                warp.getAccess().ordinal(),
                warp.getId()
        );
    }

    @Override
    public void deleteWarp(Warp warp) {
        for (WarpUser user : Users.getPlayers().values()) {
            user.getFavorites().removeIf(w -> w.equals(warp));
        }

        execute("DELETE FROM jiujiuwarps_warps WHERE id = ?;", warp.getId());
        execute("DELETE FROM jiujiuwarps_visits WHERE warp_id = ?;", warp.getId());
        execute("DELETE FROM jiujiuwarps_visit_totals WHERE warp_id = ?;", warp.getId());
        execute("DELETE FROM jiujiuwarps_ratings WHERE warp_id = ?;", warp.getId());
        execute("DELETE FROM jiujiuwarps_favorites WHERE warp_id = ?;", warp.getId());
        execute("DELETE FROM jiujiuwarps_whitelisted WHERE warp_id = ?;", warp.getId());
        execute("DELETE FROM jiujiuwarps_blacklisted WHERE warp_id = ?;", warp.getId());

        WarpManager.remove(warp);
        one.oth3r.directionhud.HeatStore.remove(warp.getId());
    }

    @Override
    public void setRating(Player player, Warp warp, int stars) {
        removeRating(player, warp);
        warp.getAllRatings().put(player.getUniqueId(), stars);
        ThreadUtils.checkNotMain("This method can only be called async!");
        execute("INSERT INTO jiujiuwarps_ratings (reviewer_id, warp_id, stars, date) VALUES (?, ?, ?, ?);",
                getPlayerId(player), warp.getId(), stars, System.currentTimeMillis());
    }

    @Override
    public void removeRating(Player player, Warp warp) {
        warp.getAllRatings().remove(player.getUniqueId());
        ThreadUtils.checkNotMain("This method can only be called async!");
        execute("DELETE FROM jiujiuwarps_ratings WHERE reviewer_id = ? AND warp_id = ?;",
                getPlayerId(player), warp.getId());
    }

    @Nullable
    @Override
    public Integer getRating(Player player, Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT stars FROM jiujiuwarps_ratings WHERE reviewer_id = ? AND warp_id = ?;",
                getPlayerId(player), warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return null;
    }

    @Override
    public Pair<Integer, Float> getRatings(Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT count(reviewer_id), avg(stars) FROM jiujiuwarps_ratings WHERE warp_id = ?;",
                warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return new Pair<>(rs.getInt(1), rs.getFloat(2));
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return new Pair<>(0, 0f);
    }

    @Override
    public HashMap<UUID, Integer> getAllRatings(Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        HashMap<UUID, Integer> ratings = new HashMap<>();
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT jiujiuwarps_players.uuid, jiujiuwarps_ratings.stars FROM jiujiuwarps_ratings INNER JOIN jiujiuwarps_players ON jiujiuwarps_ratings.reviewer_id = jiujiuwarps_players.id WHERE jiujiuwarps_ratings.warp_id = ?;",
                warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    ratings.put(UUID.fromString(rs.getString(1)), rs.getInt(2));
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return ratings;
    }

    @Override
    public void addToFavorites(Player player, Warp warp) {
        ThreadUtils.checkNotMain("Datastore thread required");
        removeFromFavorites(player,warp);
        execute("INSERT INTO jiujiuwarps_favorites (player_id,warp_id,date) VALUES (?,?,?);",getPlayerId(player),warp.getId(),System.currentTimeMillis());
        warp.setFavorites(warp.getFavorites()+1);
        WarpUser session=Users.find(player);
        if(session != null) session.getFavorites().add(warp);
    }

    @Override
    public void removeFromFavorites(Player player, Warp warp) {
        ThreadUtils.checkNotMain("Datastore thread required");
        int removed = execute("DELETE FROM jiujiuwarps_favorites WHERE player_id = ? AND warp_id = ?;",getPlayerId(player),warp.getId());
        if (removed > 0) warp.setFavorites(Math.max(0,warp.getFavorites()-removed));
        WarpUser session=Users.find(player);
        if(session != null) session.getFavorites().remove(warp);
    }

    @Override
    public void removeAllFavorites(Player player) {
        WarpUser session = Users.find(player);
        for (Warp warp : getFavoriteWarps(player)) {
            warp.setFavorites(warp.getFavorites() - 1);
        }
        if (session != null) session.getFavorites().clear();
        ThreadUtils.checkNotMain("This method can only be called async!");
        execute("DELETE FROM jiujiuwarps_favorites WHERE player_id = ?;",
                getPlayerId(player));
    }

    @Override
    public int getFavorites(Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT count(*) FROM jiujiuwarps_favorites WHERE warp_id = ?;",
                warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return 0;
    }

    @Override
    public int getFavorites(Player player) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT count(*) FROM jiujiuwarps_favorites WHERE player_id = ?;",
                getPlayerId(player))
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return 0;
    }

    @Override
    public List<Warp> getFavoriteWarps(Player player) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        List<Warp> warps = new ArrayList<>();
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT warp_id FROM jiujiuwarps_favorites WHERE player_id = ?;",
                getPlayerId(player))
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt(1);
                    Warp found = WarpManager.getWarp(id);
                    if (found != null) warps.add(found);
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return warps;
    }

    @Override
    public List<Warp> getRecentWarps(Player player) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        List<Warp> warps = new ArrayList<>();
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT warp_id FROM jiujiuwarps_visit_totals WHERE visitor_id = ? ORDER BY last_visit DESC;",
                getPlayerId(player))
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt(1);
                    Warp found = WarpManager.getWarp(id);
                    if (found != null) warps.add(found);
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return warps;
    }

    @Override
    public boolean isFavorite(Player player, Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT id FROM jiujiuwarps_favorites WHERE player_id = ? AND warp_id = ? LIMIT 1;",
                getPlayerId(player), warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return true;
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return false;
    }

    @Override
    public void addVisit(Player player, Warp warp) {
        ThreadUtils.checkNotMain("Datastore thread required");
        try (Connection conn = getConnection()) {
            boolean first = VisitStore.add(conn, getPlayerId(player), warp.getId(), System.currentTimeMillis());
            warp.setVisits(warp.getVisits()+1);
            if (first) warp.setUniqueVisits(warp.getUniqueVisits()+1);
        } catch (SQLException error) { throw new IllegalStateException("Visit write failed",error); }
    }

    @Override
    public int getVisits(Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT COALESCE(SUM(visits),0) FROM jiujiuwarps_visit_totals WHERE warp_id = ?;",
                warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return 0;
    }

    @Override
    public HashSet<UUID> getVisitors(Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        HashSet<UUID> visitors = new HashSet<>();
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT jiujiuwarps_players.uuid FROM jiujiuwarps_visit_totals INNER JOIN jiujiuwarps_players ON jiujiuwarps_visit_totals.visitor_id = jiujiuwarps_players.id WHERE warp_id = ?;",
                warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    visitors.add(UUID.fromString(rs.getString(1)));
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return visitors;
    }

    @Override
    public int getUniqueVisits(Warp warp) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT COUNT(*) FROM jiujiuwarps_visit_totals WHERE warp_id = ?;",
                warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return 0;
    }

    @Override
    public boolean warpExists(String name) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT id FROM jiujiuwarps_warps WHERE UPPER(name) = UPPER(?)",
                name)
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return true;
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return false;
    }

    @Override
    public void addToList(Warp warp, AccessList al, OfflinePlayer player) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        removeFromList(warp, AccessList.BLACKLIST, player);
        removeFromList(warp, AccessList.WHITELIST, player);

        long time = System.currentTimeMillis();
        AccessPlayer accessPlayer = new AccessPlayer(player.getUniqueId(), time, getPlayerName(player.getUniqueId()));
        switch (al) {
            case WHITELIST -> warp.getWhitelisted().add(accessPlayer);
            case BLACKLIST -> warp.getBlacklisted().add(accessPlayer);
        }
        execute("INSERT INTO " + al.getTable() + " (player_id, warp_id, date) VALUES (?, ?, ?);",
                getPlayerId(player), warp.getId(), time);
    }

    @Override
    public void removeFromList(Warp warp, AccessList al, OfflinePlayer player) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        switch (al) {
            case WHITELIST -> warp.getWhitelisted().removeIf(ap -> ap.uuid().equals(player.getUniqueId()));
            case BLACKLIST -> warp.getBlacklisted().removeIf(ap -> ap.uuid().equals(player.getUniqueId()));
        }
        execute("DELETE FROM " + al.getTable() + " WHERE player_id = ? AND warp_id = ?;",
                getPlayerId(player), warp.getId());
    }

    @Override
    public void clearList(Warp warp, AccessList al) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        switch (al) {
            case WHITELIST -> warp.getWhitelisted().clear();
            case BLACKLIST -> warp.getBlacklisted().clear();
        }
        execute("DELETE FROM " + al.getTable() + " WHERE warp_id = ?;",
                warp.getId());
    }

    @Override
    public boolean isOnList(Warp warp, AccessList al, OfflinePlayer player) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT id FROM " + al.getTable() + " WHERE warp_id = ? AND player_id = (SELECT id FROM jiujiuwarps_players WHERE uuid = ? LIMIT 1) LIMIT 1",
                warp.getId(), player.getUniqueId().toString())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) return true;
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return false;
    }

    @Override
    public List<AccessPlayer> getAccessList(Warp warp, AccessList al) {
        ThreadUtils.checkNotMain("This method can only be called async!");
        List<AccessPlayer> list = new ArrayList<>();
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT jiujiuwarps_players.uuid, jiujiuwarps_players.name, " + al.getTable() + ".date FROM jiujiuwarps_players INNER JOIN " + al.getTable() + " ON jiujiuwarps_players.id = " + al.getTable() + ".player_id WHERE " + al.getTable() + ".warp_id = ?",
                warp.getId())
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    AccessPlayer ap = new AccessPlayer(UUID.fromString(rs.getString(1)), rs.getLong(3), rs.getString(2));
                    list.add(ap);
                }
            }
        } catch (SQLException ex) {
            ex.printStackTrace();
        }
        return list;
    }

    public record AccessPlayer(UUID uuid, long added, String name) {}

    @Override
    public void loadWarps() {
        var loaded = new java.util.ArrayList<Warp>();
        ThreadUtils.checkNotMain("This method can only be called async!");
        try (Connection conn = getConnection(); PreparedStatement stmt = createStatement(conn,
                "SELECT * FROM jiujiuwarps_warps;")
        ) {
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    String world = getWorldFromId(rs.getInt("world_id"));
                    Location loc = new Location(
                            Bukkit.getWorld(world),
                            rs.getDouble("x"),
                            rs.getDouble("y"),
                            rs.getDouble("z"),
                            rs.getFloat("yaw"),
                            rs.getFloat("pitch")
                    );

                    Category category = null;
                    if (rs.getString("category_id") != null) {
                        category = getCategoryFromId(rs.getInt("category_id"));
                    }

                    String currency = null;
                    if (rs.getString("currency_id") != null) {
                        currency = getCurrencyFromId(rs.getInt("currency_id"));
                    }

                    Material material = null;
                    if (rs.getString("icon_id") != null) {
                        material = getMaterialFromId(rs.getInt("icon_id"));
                    }

                    Pair<UUID, String> player = getUUIDAndNameFromId(rs.getInt("owner_id"));
                    if (player == null) continue;

                    Warp warp = new Warp(
                            rs.getInt("id"),
                            rs.getLong("created"),
                            rs.getString("description"),
                            rs.getString("name"),
                            loc,
                            world,
                            category,
                            player.getKey(),
                            player.getValue(),
                            Access.values()[rs.getInt("access")],
                            currency,
                            rs.getDouble("price"),
                            rs.getDouble("earned_money"),
                            material
                    );

                    loaded.add(warp);
                }
            }
            WarpManager.addAll(loaded);
        } catch (SQLException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Override
    public void disable() {
    }
}
