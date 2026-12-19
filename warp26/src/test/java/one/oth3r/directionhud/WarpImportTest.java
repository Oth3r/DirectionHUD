package one.oth3r.directionhud;

import java.sql.*;
import java.util.*;
import one.oth3r.directionhud.SharedPlaces.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WarpImportTest {
    @Test void importIsIdempotentAndDoesNotRepublishPrivateOrDeletedPlaces() throws SQLException {
        try(var c=DriverManager.getConnection("jdbc:h2:mem:board;MODE=MySQL");var q=c.createStatement()){
            q.execute("CREATE TABLE jiujiuwarps_players(id INT AUTO_INCREMENT PRIMARY KEY,uuid VARCHAR UNIQUE,name VARCHAR)");
            q.execute("CREATE TABLE jiujiuwarps_worlds(id INT AUTO_INCREMENT PRIMARY KEY,world VARCHAR UNIQUE)");
            q.execute("CREATE TABLE jiujiuwarps_warps(id INT AUTO_INCREMENT PRIMARY KEY,owner_id INT,world_id INT,x FLOAT,y FLOAT,z FLOAT,yaw FLOAT,pitch FLOAT,name VARCHAR,description TEXT,created BIGINT,category_id INT)");
            q.execute("CREATE TABLE jiujiuwarps_favorites(player_id INT,warp_id INT,date BIGINT)");
            var a=UUID.randomUUID();
            var b=UUID.randomUUID();
            var p=new Place(UUID.randomUUID(),a,"A","楼","第一行","PLAYER_HEAD","world",1,80,-1,true,1,123.5f,-15f);
            var hidden=new Place(UUID.randomUUID(),a,"A","私人","","PLAYER_HEAD","world",2,80,-1,false,1);
            var state=new State(List.of(p,hidden),Map.of(b,Set.of(p.id(),hidden.id())));
            assertEquals(1,WarpBridge.migrate(c,state));
            assertEquals(0,WarpBridge.migrate(c,state));
            try(var rs=q.executeQuery("SELECT w.name,p.uuid,w.yaw,w.pitch FROM jiujiuwarps_warps w JOIN jiujiuwarps_favorites f ON w.id=f.warp_id JOIN jiujiuwarps_players p ON p.id=f.player_id")){
                assertTrue(rs.next());assertEquals("楼",rs.getString(1));assertEquals(b.toString(),rs.getString(2));assertEquals(123.5f,rs.getFloat(3));assertEquals(-15f,rs.getFloat(4));assertFalse(rs.next());
            }
            assertEquals(1,q.executeUpdate("DELETE FROM jiujiuwarps_warps"));
            assertEquals(0,WarpBridge.migrate(c,state));
            assertTrue(c.getAutoCommit());
        }
    }
}
