package com.artillexstudios.jiujiuwarps.database.impl;

import java.sql.*;

/** Executed only by the serial database worker. */
final class WarpRows {
    private WarpRows(){}
    interface Reader { void accept(ResultSet row) throws SQLException; }
    static void read(Connection c,String sql,Reader reader)throws SQLException{
        try(var q=c.createStatement();var rs=q.executeQuery(sql)){
            while(rs.next()) reader.accept(rs);
        }
    }
    static final String BOARD="""
        SELECT w.*, p.uuid AS owner_uuid,p.name AS author,d.world AS level_name,
               k.category AS kind,m.material AS icon_type,u.currency AS unit
        FROM jiujiuwarps_warps w
        JOIN jiujiuwarps_players p ON p.id=w.owner_id
        JOIN jiujiuwarps_worlds d ON d.id=w.world_id
        LEFT JOIN jiujiuwarps_categories k ON k.id=w.category_id
        LEFT JOIN jiujiuwarps_materials m ON m.id=w.icon_id
        LEFT JOIN jiujiuwarps_currencies u ON u.id=w.currency_id
        ORDER BY w.id
        """;
    // Keep aggregates separate: H2 may re-evaluate derived tables for every outer row.
    static final String FAVORITES="SELECT warp_id,COUNT(*) favs FROM jiujiuwarps_favorites GROUP BY warp_id";
    static final String RATINGS="SELECT warp_id,SUM(stars) total,COUNT(*) votes FROM jiujiuwarps_ratings GROUP BY warp_id";
    static final String VISITS="SELECT warp_id,SUM(visits) traffic,COUNT(*) visitors FROM jiujiuwarps_visit_totals GROUP BY warp_id";
    static String access(boolean white){
        return "SELECT a.warp_id,a.date,p.uuid,p.name FROM jiujiuwarps_"+(white?"whitelisted":"blacklisted")+
            " a JOIN jiujiuwarps_players p ON p.id=a.player_id";
    }
    interface Work<T>{ T run() throws SQLException; }
    static <T>T atomic(Connection c,Work<T> work)throws SQLException{
        if(!c.getAutoCommit())throw new SQLException("Nested warp transaction");
        c.setAutoCommit(false);
        try{
            T result=work.run();
            c.commit();
            return result;
        }catch(SQLException|RuntimeException|Error ex){
            c.rollback();
            throw ex;
        }finally{c.setAutoCommit(true);}
    }
    static void delete(Connection c,int id)throws SQLException{
        atomic(c,()->{
            for(String table:new String[]{"jiujiuwarps_visits","jiujiuwarps_visit_totals","jiujiuwarps_ratings",
                    "jiujiuwarps_favorites","jiujiuwarps_whitelisted","jiujiuwarps_blacklisted","jjwarp_heat"}){
                try(var q=c.prepareStatement("DELETE FROM "+table+" WHERE warp_id=?")){
                    q.setInt(1,id);q.executeUpdate();
                }
            }
            try(var q=c.prepareStatement("DELETE FROM jiujiuwarps_warps WHERE id=?")){
                q.setInt(1,id);
                if(q.executeUpdate()!=1)throw new SQLException("Missing warp");
            }
            return null;
        });
    }
    // A repeated "add" must never delete the previous row. All mutations share the writer.
    static int favorite(Connection c,int id,int player,boolean add)throws SQLException{
        return atomic(c,()->{
            if(!add){
                try(var q=c.prepareStatement("DELETE FROM jiujiuwarps_favorites WHERE player_id=? AND warp_id=?")){
                    q.setInt(1,player);q.setInt(2,id);return -q.executeUpdate();
                }
            }
            try(var q=c.prepareStatement("SELECT COUNT(*),COUNT(CASE WHEN warp_id=? THEN 1 END) FROM jiujiuwarps_favorites WHERE player_id=?")){
                q.setInt(1,id);q.setInt(2,player);
                try(var r=q.executeQuery()){
                    r.next();
                    if(r.getInt(2)>0)return 0;
                    if(r.getInt(1)>=256)throw new IllegalArgumentException("最多收藏 256 个坐标。");
                }
            }
            try(var q=c.prepareStatement("INSERT INTO jiujiuwarps_favorites(player_id,warp_id,date) SELECT ?,id,? FROM jiujiuwarps_warps WHERE id=?")){
                q.setInt(1,player);q.setLong(2,System.currentTimeMillis());q.setInt(3,id);
                if(q.executeUpdate()!=1)throw new SQLException("Missing warp");
            }
            return 1;
        });
    }
    record Stats(long sum,int count){}
    static Stats rate(Connection c,int id,int reviewer,int stars)throws SQLException{
        if(stars<0||stars>5)throw new IllegalArgumentException("stars");
        return atomic(c,()->{
            try(var q=c.prepareStatement("DELETE FROM jiujiuwarps_ratings WHERE reviewer_id=? AND warp_id=?")){
                q.setInt(1,reviewer);q.setInt(2,id);q.executeUpdate();
            }
            if(stars>0)try(var q=c.prepareStatement("INSERT INTO jiujiuwarps_ratings(reviewer_id,warp_id,stars,date) VALUES(?,?,?,?)")){
                q.setInt(1,reviewer);q.setInt(2,id);q.setInt(3,stars);q.setLong(4,System.currentTimeMillis());q.executeUpdate();
            }
            try(var q=c.prepareStatement("SELECT SUM(stars),COUNT(*) FROM jiujiuwarps_ratings WHERE warp_id=?")){
                q.setInt(1,id);
                try(var r=q.executeQuery()){r.next();return new Stats(r.getLong(1),r.getInt(2));}
            }
        });
    }
}
