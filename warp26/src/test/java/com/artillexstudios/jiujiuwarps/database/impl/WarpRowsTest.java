package com.artillexstudios.jiujiuwarps.database.impl;

import java.sql.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WarpRowsTest {
    @Test void rollbackEvenAfterPreviousDeletes()throws SQLException{
        try(var c=DriverManager.getConnection("jdbc:h2:mem:rollback;MODE=MySQL");var q=c.createStatement()){
            q.execute("CREATE TABLE jiujiuwarps_ratings(reviewer_id INT,warp_id INT,stars INT CHECK(stars<5),date BIGINT)");
            assertEquals(new WarpRows.Stats(4,1),WarpRows.rate(c,3,2,4));
            assertThrows(SQLException.class,()->WarpRows.rate(c,3,2,5));
            for(var table:new String[]{"visits","visit_totals","favorites","whitelisted","blacklisted"}){
                q.execute("CREATE TABLE jiujiuwarps_"+table+"(warp_id INT)");
            }
            q.execute("CREATE TABLE jiujiuwarps_warps(id INT PRIMARY KEY)");
            q.execute("INSERT INTO jiujiuwarps_warps VALUES(3)");
            q.execute("INSERT INTO jiujiuwarps_favorites VALUES(3)");
            assertThrows(SQLException.class,()->WarpRows.delete(c,3));
            assertTrue(c.getAutoCommit());
            try(var rows=q.executeQuery("SELECT stars FROM jiujiuwarps_ratings JOIN jiujiuwarps_favorites USING(warp_id)")){
                assertTrue(rows.next());assertEquals(4,rows.getInt(1));
            }
            q.execute("CREATE TABLE jjwarp_heat(warp_id INT)");
            WarpRows.delete(c,3);
            for(var table:new String[]{"ratings","favorites","warps"}){
                try(var rows=q.executeQuery("SELECT * FROM jiujiuwarps_"+table)){assertFalse(rows.next());}
            }
        }
    }
    @Test void repeatedFavoriteSurvivesFailedWriteAndRespectsLimit()throws SQLException{
        try(var c=DriverManager.getConnection("jdbc:h2:mem:favs;MODE=MySQL");var q=c.createStatement()){
            q.execute("CREATE TABLE jiujiuwarps_favorites(player_id INT,warp_id INT,date BIGINT)");
            q.execute("CREATE TABLE jiujiuwarps_warps(id INT PRIMARY KEY)");
            q.execute("INSERT INTO jiujiuwarps_warps VALUES(42),(43)");
            assertEquals(1,WarpRows.favorite(c,42,3,true));
            assertEquals(0,WarpRows.favorite(c,42,3,true));
            assertThrows(SQLException.class,()->WarpRows.favorite(c,99,3,true));
            q.execute("INSERT INTO jiujiuwarps_favorites SELECT 3,X,0 FROM SYSTEM_RANGE(100,354)");
            assertThrows(IllegalArgumentException.class,()->WarpRows.favorite(c,43,3,true));
            assertEquals(0,WarpRows.favorite(c,42,3,true));
            assertEquals(-1,WarpRows.favorite(c,42,3,false));
            assertEquals(0,WarpRows.favorite(c,42,3,false));
            assertEquals(1,WarpRows.favorite(c,43,3,true));
            assertTrue(c.getAutoCommit());
        }
    }
    @Test void bulkLoad()throws SQLException{
        try(var c=DriverManager.getConnection("jdbc:h2:mem:bulk;MODE=MySQL");var q=c.createStatement()){
            q.execute("CREATE TABLE jiujiuwarps_warps AS SELECT X id,1 owner_id,1 world_id,1 category_id,1 icon_id,1 currency_id FROM SYSTEM_RANGE(1,10000)");
            q.execute("CREATE TABLE jiujiuwarps_players AS SELECT 1 id,'A' name,'B' uuid");
            for(var key:new String[]{"category","material","currency","world"}){
                String table=switch(key){case "category"->"categories";case "currency"->"currencies";default->key+"s";};
                q.execute("CREATE TABLE jiujiuwarps_"+table+" AS SELECT 1 id,'a' "+key);
            }
            for(var table:new String[]{"whitelisted","blacklisted","favorites","visit_totals","ratings"}){
                int count=table.equals("ratings")?100000:10000;
                q.execute("CREATE TABLE jiujiuwarps_"+table+" AS SELECT MOD(X,10000)+1 warp_id,5 stars,1 player_id,1 date,2 visits FROM SYSTEM_RANGE(1,"+count+")");
            }
            int[] n={0,0,0,0,0,0};
            long start=System.nanoTime();
            WarpRows.read(c,WarpRows.BOARD,r->n[0]++);
            WarpRows.read(c,WarpRows.RATINGS,r->{
                assertEquals(50,r.getLong("total"));assertEquals(10,r.getInt("votes"));
                n[3]++;
            });
            WarpRows.read(c,WarpRows.FAVORITES,r->{assertEquals(1,r.getInt("favs"));n[4]++;});
            WarpRows.read(c,WarpRows.VISITS,r->{assertEquals(2,r.getInt("traffic"));n[5]++;});
            WarpRows.read(c,WarpRows.access(true),r->n[1]++);
            WarpRows.read(c,WarpRows.access(false),r->n[2]++);
            assertArrayEquals(new int[]{10000,10000,10000,10000,10000,10000},n);
            System.out.println("H2 bulk ms: "+(System.nanoTime()-start)/1_000_000);
        }
    }
}
