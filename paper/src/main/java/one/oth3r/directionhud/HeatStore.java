package one.oth3r.directionhud;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.database.impl.Base;
import com.artillexstudios.jiujiuwarps.warps.*;
import one.oth3r.directionhud.SharedPlaces.Place;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public final class HeatStore {
    public record Score(long heat,long until) {
        boolean pinned(long now){return until>now;}
        Score change(String action,long now){
            return switch(action){
                case "up" -> new Score(Math.addExact(heat,1),until);
                case "down" -> new Score(Math.subtractExact(heat,1),until);
                case "pin" -> {
                    if(pinned(now))throw new IllegalArgumentException("置顶还未到期。");
                    yield new Score(heat,now+TimeUnit.DAYS.toMillis(7));
                }
                default -> throw new IllegalArgumentException("无效操作。");
            };
        }
    }
    static final Score ZERO=new Score(0,0);
    private static final Map<Integer,Score> scores=new ConcurrentHashMap<>();
    private static Connection connection(){return ((Base)JiuJiuWarps.getDatabase()).getConnection();}
    static Score get(Place place){return scores.getOrDefault((int)place.id().getLeastSignificantBits(),ZERO);}
    public static void start(){
        scores.clear();
        try(var c=connection();var q=c.createStatement()){
            q.executeUpdate("CREATE TABLE IF NOT EXISTS jjwarp_heat(warp_id INT PRIMARY KEY,heat BIGINT NOT NULL,pin_until BIGINT NOT NULL)");
            q.executeUpdate("CREATE TABLE IF NOT EXISTS jjwarp_cycle(id INT PRIMARY KEY,last_reset BIGINT NOT NULL)");
            q.executeUpdate("DELETE FROM jjwarp_heat WHERE warp_id NOT IN (SELECT id FROM jiujiuwarps_warps)");
            try(var rs=q.executeQuery("SELECT warp_id,heat,pin_until FROM jjwarp_heat")){
                while(rs.next())scores.put(rs.getInt(1),new Score(rs.getLong(2),rs.getLong(3)));
            }
            try(var result=q.executeQuery("SELECT id FROM jjwarp_cycle WHERE id=1")){
                if(!result.next())q.executeUpdate("INSERT INTO jjwarp_cycle VALUES(1,"+System.currentTimeMillis()+")");
            }
        }catch(SQLException e){throw new IllegalStateException(e);}
        resetIfDue();
    }
    static void resetIfDue(){
        int days=Landmarks.resetDays();
        if(days==0)return;
        try(var c=connection()){
            if(!reset(c,System.currentTimeMillis(),days))return;
            scores.replaceAll((id,s)->new Score(0,s.until));
            for(var w:WarpManager.getWarps()){w.setVisits(0);w.setUniqueVisits(0);}
            WarpBridge.invalidate();
        }catch(SQLException e){throw new IllegalStateException(e);}
    }
    static boolean reset(Connection c,long now,int days)throws SQLException{
        if(days<=0)return false;
        c.setAutoCommit(false);
        try(var q=c.createStatement()){
            if(q.executeUpdate("UPDATE jjwarp_cycle SET last_reset="+now+" WHERE id=1 AND last_reset<="+(now-TimeUnit.DAYS.toMillis(days)))==0){
                c.rollback();return false;
            }
            q.executeUpdate("UPDATE jjwarp_heat SET heat=0");
            q.executeUpdate("DELETE FROM jiujiuwarps_visit_totals");
            q.executeUpdate("DELETE FROM jiujiuwarps_visits");
            c.commit();return true;
        }catch(SQLException e){c.rollback();throw e;}finally{c.setAutoCommit(true);}
    }
    public static void remove(int id){
        scores.remove(id);
        try(var c=connection();var q=c.prepareStatement("DELETE FROM jjwarp_heat WHERE warp_id=?")){
            q.setInt(1,id);q.executeUpdate();
        }catch(SQLException e){throw new IllegalStateException(e);}
    }
    static void change(Place place,UUID user,String action){
        var w=WarpBridge.resolve(place);
        if(w==null || (action.equals("pin")!=user.equals(w.getOwner())))throw new IllegalArgumentException("不能操作此地标。");
        var updated=get(place).change(action,System.currentTimeMillis());
        try(var c=connection();var q=c.prepareStatement("UPDATE jjwarp_heat SET heat=?,pin_until=? WHERE warp_id=?")){
            q.setLong(1,updated.heat);q.setLong(2,updated.until);q.setInt(3,w.getId());
            if(q.executeUpdate()==0)try(var i=c.prepareStatement("INSERT INTO jjwarp_heat VALUES(?,?,?)")){
                i.setInt(1,w.getId());i.setLong(2,updated.heat);i.setLong(3,updated.until);i.executeUpdate();
            }
            scores.put(w.getId(),updated);
            WarpBridge.invalidate();
        }catch(SQLException e){throw new IllegalStateException(e);}
    }
}
