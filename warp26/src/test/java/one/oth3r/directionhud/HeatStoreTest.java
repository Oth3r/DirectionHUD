package one.oth3r.directionhud;

import org.junit.jupiter.api.Test;
import java.sql.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class HeatStoreTest {
    @Test void voteAndPinBoundaries(){
        long day=TimeUnit.DAYS.toMillis(1);
        var pinned=HeatStore.ZERO.change("up",1).change("pin",day);
        assertEquals(8*day,pinned.until());
        assertTrue(pinned.pinned(8*day-1));
        assertThrows(IllegalArgumentException.class,()->pinned.change("pin",8*day-1));
        assertFalse(pinned.pinned(8*day));
        assertEquals(15*day,pinned.change("pin",8*day).until());
        assertEquals(0,pinned.change("down",day).heat());
        assertThrows(IllegalArgumentException.class,()->pinned.change("bad",day));
    }
    @Test void resetRetainsPinsAndIsAtomic() throws SQLException{
        try(var c=DriverManager.getConnection("jdbc:h2:mem:heat;MODE=MySQL");var q=c.createStatement()){
            q.execute("CREATE TABLE jjwarp_cycle(id INT PRIMARY KEY,last_reset BIGINT)");
            q.execute("INSERT INTO jjwarp_cycle VALUES(1,0)");
            q.execute("CREATE TABLE jjwarp_heat(heat BIGINT,pin_until BIGINT)");
            q.execute("INSERT INTO jjwarp_heat VALUES(42,999)");
            q.execute("CREATE TABLE jiujiuwarps_visit_totals(n INT)");
            q.execute("INSERT INTO jiujiuwarps_visit_totals VALUES(1)");
            long day=TimeUnit.DAYS.toMillis(1);
            assertFalse(HeatStore.reset(c,day-1,1));
            assertFalse(HeatStore.reset(c,day,0));
            assertThrows(SQLException.class,()->HeatStore.reset(c,day,1));
            try(var rs=q.executeQuery("SELECT heat FROM jjwarp_heat")){assertTrue(rs.next());assertEquals(42,rs.getInt(1));}
            q.execute("CREATE TABLE jiujiuwarps_visits(n INT)");
            assertTrue(HeatStore.reset(c,day,1));
            assertFalse(HeatStore.reset(c,day+1,1));
            try(var rs=q.executeQuery("SELECT heat,pin_until FROM jjwarp_heat")){
                assertTrue(rs.next());assertEquals(0,rs.getLong(1));assertEquals(999,rs.getLong(2));
            }
            try(var rs=q.executeQuery("SELECT COUNT(*) FROM jiujiuwarps_visit_totals")){
                assertTrue(rs.next());assertEquals(0,rs.getInt(1));
            }
            assertTrue(c.getAutoCommit());
        }
    }
}
