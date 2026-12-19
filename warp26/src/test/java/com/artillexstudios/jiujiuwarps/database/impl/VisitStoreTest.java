package com.artillexstudios.jiujiuwarps.database.impl;
import org.junit.jupiter.api.Test;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.*;
class VisitStoreTest {
    private Connection prepare() throws Exception {
        Connection c=DriverManager.getConnection("jdbc:h2:mem:"+java.util.UUID.randomUUID()+";MODE=MySQL");
        try(var s=c.createStatement()) {
            s.execute("CREATE TABLE jiujiuwarps_visits(id INT AUTO_INCREMENT PRIMARY KEY,visitor_id INT,warp_id INT,date BIGINT)");
            for(String t:new String[]{"favorites","whitelisted","blacklisted"}) s.execute("CREATE TABLE jiujiuwarps_"+t+"(player_id INT,warp_id INT)");
            s.execute("CREATE TABLE jiujiuwarps_ratings(reviewer_id INT,warp_id INT)");
            s.execute("CREATE TABLE jiujiuwarps_warps(owner_id INT)");
        }
        return c;
    }
    private long value(Connection c,String query) throws Exception {
        try(var s=c.createStatement();var r=s.executeQuery(query)) { assertTrue(r.next()); return r.getLong(1); }
    }
    @Test void migratesLegacyVisitsExactlyOnceAndPreservesOriginalRows() throws Exception {
        try(var c=prepare()) {
            try(var s=c.createStatement()) { s.execute("INSERT INTO jiujiuwarps_visits(visitor_id,warp_id,date) SELECT MOD(X,100),7,X FROM SYSTEM_RANGE(1,100000)"); }
            VisitStore.setup(c);
            assertEquals(100000,value(c,"SELECT SUM(visits) FROM jiujiuwarps_visit_totals"));
            assertEquals(100,value(c,"SELECT COUNT(*) FROM jiujiuwarps_visit_totals"));
            assertEquals(100000,value(c,"SELECT COUNT(*) FROM jiujiuwarps_visits"));
            VisitStore.setup(c);
            assertEquals(100000,value(c,"SELECT SUM(visits) FROM jiujiuwarps_visit_totals"));
            assertFalse(VisitStore.add(c,1,7,200000));
            assertEquals(100001,value(c,"SELECT SUM(visits) FROM jiujiuwarps_visit_totals"));
        }
    }
    @Test void repeatedVisitsDoNotCreateUnboundedRowsAndKeepLatestDate() throws Exception {
        try(var c=prepare()) {
            VisitStore.setup(c);
            assertTrue(VisitStore.add(c,1,7,1));
            for(int i=2;i<=10000;i++) assertFalse(VisitStore.add(c,1,7,i));
            assertEquals(1,value(c,"SELECT COUNT(*) FROM jiujiuwarps_visit_totals"));
            assertEquals(10000,value(c,"SELECT visits FROM jiujiuwarps_visit_totals"));
            assertEquals(10000,value(c,"SELECT last_visit FROM jiujiuwarps_visit_totals"));
            assertEquals(0,value(c,"SELECT COUNT(*) FROM jiujiuwarps_visits"));
        }
    }
    @Test void indexesAreIdempotentAndVisitsRemainSeparateAcrossWarpsAndPlayers() throws Exception {
        try(var c=prepare()) {
            VisitStore.setup(c); VisitStore.setup(c);
            assertTrue(VisitStore.add(c,1,7,1)); assertTrue(VisitStore.add(c,2,7,2)); assertTrue(VisitStore.add(c,1,8,3));
            assertEquals(2,value(c,"SELECT COUNT(*) FROM jiujiuwarps_visit_totals WHERE warp_id=7"));
            try(var s=c.createStatement();var r=s.executeQuery("EXPLAIN SELECT SUM(visits) FROM jiujiuwarps_visit_totals WHERE warp_id=7")) { assertTrue(r.next()); assertTrue(r.getString(1).toLowerCase().contains("jjw_visits_warp")); }
        }
    }
}
