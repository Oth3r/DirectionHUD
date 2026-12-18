package com.artillexstudios.jiujiuwarps.database.impl;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** One durable aggregate per visitor/warp instead of one row per teleport. */
final class VisitStore {
    private VisitStore() {}
    static void setup(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS jiujiuwarps_visit_totals (visitor_id INT NOT NULL, warp_id INT NOT NULL, visits BIGINT NOT NULL, last_visit BIGINT NOT NULL, PRIMARY KEY (visitor_id, warp_id))");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS jiujiuwarps_migrations (name VARCHAR(80) PRIMARY KEY)");
        }
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            boolean migrated;
            try (var statement = connection.prepareStatement("SELECT name FROM jiujiuwarps_migrations WHERE name='visit-totals-v1'"); var rows = statement.executeQuery()) { migrated = rows.next(); }
            if (!migrated) {
                try (var statement = connection.createStatement()) {
                    statement.executeUpdate("INSERT INTO jiujiuwarps_visit_totals(visitor_id, warp_id, visits, last_visit) SELECT visitor_id, warp_id, COUNT(*), MAX(date) FROM jiujiuwarps_visits WHERE warp_id IS NOT NULL GROUP BY visitor_id, warp_id");
                    statement.executeUpdate("INSERT INTO jiujiuwarps_migrations(name) VALUES ('visit-totals-v1')");
                }
            }
            connection.commit();
        } catch (SQLException error) { connection.rollback(); throw error; }
        finally { connection.setAutoCommit(autoCommit); }
        index(connection, "jiujiuwarps_visit_totals", "jjw_visits_warp", "warp_id");
        index(connection, "jiujiuwarps_favorites", "jjw_favorites_player_warp", "player_id,warp_id");
        index(connection, "jiujiuwarps_favorites", "jjw_favorites_warp", "warp_id");
        index(connection,"jiujiuwarps_ratings","jjw_votes_user","reviewer_id,warp_id");
        index(connection, "jiujiuwarps_ratings", "jjw_ratings_warp_reviewer", "warp_id,reviewer_id");
        index(connection, "jiujiuwarps_whitelisted", "jjw_whitelist_warp_player", "warp_id,player_id");
        index(connection, "jiujiuwarps_blacklisted", "jjw_blacklist_warp_player", "warp_id,player_id");
        index(connection, "jiujiuwarps_warps", "jjw_warps_owner", "owner_id");
    }
    private static void index(Connection connection, String table, String name, String columns) throws SQLException {
        String metadataTable = connection.getMetaData().storesUpperCaseIdentifiers() ? table.toUpperCase(java.util.Locale.ROOT) : table;
        try (ResultSet rows = connection.getMetaData().getIndexInfo(connection.getCatalog(), null, metadataTable, false, false)) {
            while (rows.next()) if (name.equalsIgnoreCase(rows.getString("INDEX_NAME"))) return;
        }
        try (var statement = connection.createStatement()) { statement.executeUpdate("CREATE INDEX " + name + " ON " + table + " (" + columns + ")"); }
    }
    static boolean add(Connection connection, int visitor, int warp, long now) throws SQLException {
        try (PreparedStatement update = connection.prepareStatement("UPDATE jiujiuwarps_visit_totals SET visits=visits+1,last_visit=? WHERE visitor_id=? AND warp_id=?")) {
            update.setLong(1, now); update.setInt(2, visitor); update.setInt(3, warp);
            if (update.executeUpdate() != 0) return false;
        }
        try (PreparedStatement insert = connection.prepareStatement("INSERT INTO jiujiuwarps_visit_totals(visitor_id,warp_id,visits,last_visit) VALUES (?,?,1,?)")) {
            insert.setInt(1,visitor); insert.setInt(2,warp); insert.setLong(3,now); insert.executeUpdate();
        }
        return true;
    }
}
