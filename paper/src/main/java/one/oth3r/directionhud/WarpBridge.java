package one.oth3r.directionhud;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.database.impl.Base;
import com.artillexstudios.jiujiuwarps.enums.Access;
import com.artillexstudios.jiujiuwarps.category.*;
import com.artillexstudios.jiujiuwarps.user.Users;
import com.artillexstudios.jiujiuwarps.warps.*;
import one.oth3r.directionhud.SharedPlaces.*;
import org.bukkit.entity.Player;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;

/** SQL is authoritative. Only the legacy import reads shared-places.json. */
public final class WarpBridge {
    public static volatile boolean ready;
    private static Base db(){ return (Base) JiuJiuWarps.getDatabase(); }
    private static UUID key(Warp w){return new UUID(0,w.getId());}
    static Place place(Warp w){
        var l=w.getLocation();
        return new Place(key(w),w.getOwner(),Objects.requireNonNullElse(w.getOwnerName(),"?"),w.getName(),
                Objects.requireNonNullElse(w.getRealDescription(),""),"PLAYER_HEAD",w.getWorldName(),
                l.getBlockX(),l.getBlockY(),l.getBlockZ(),w.getAccess()==Access.PUBLIC,w.getCreated(),l.getYaw(),l.getPitch());
    }
    static Warp resolve(Place p){
        Warp w=WarpManager.getWarp((int)p.id().getLeastSignificantBits());
        return w!=null && p.equals(place(w)) && p.visible()?w:null;
    }
    private record Snapshot(long revision,List<Place> places){}
    private static volatile Snapshot snapshot;
    private static final java.util.concurrent.atomic.AtomicLong revision=new java.util.concurrent.atomic.AtomicLong();
    public static void invalidate(){revision.incrementAndGet();snapshot=null;}
    private static List<Place> publicPlaces(){
        long stamp=revision.get();
        Snapshot current=snapshot;
        if(current!=null && current.revision()==stamp)return current.places();
        var result=new ArrayList<Place>();
        for(var w:WarpManager.getWarps())if(w.getAccess()==Access.PUBLIC)result.add(place(w));
        Collections.reverse(result);
        var list=List.copyOf(result);
        if(stamp==revision.get())snapshot=new Snapshot(stamp,list);
        return list;
    }
    static State single(Player p,Place target){
        if(resolve(target)==null)throw new IllegalArgumentException("坐标已变化，请刷新。");
        var session=Users.find(p);
        if(session==null)throw new IllegalArgumentException("玩家已离线。");
        Set<UUID> stars=new HashSet<>();
        for(var w:session.getFavorites())stars.add(key(w));
        return new State(List.of(target),Map.of(p.getUniqueId(),stars));
    }
    static State read(Player p){
        var user=Users.find(p);
        Set<UUID> stars=new HashSet<>();
        if(user!=null)for(var w:user.getFavorites())stars.add(key(w));
        return new State(publicPlaces(),Map.of(p.getUniqueId(),stars));
    }

    private static PreparedStatement stmt(Connection c,String sql,Object... args)throws SQLException{
        var q=c.prepareStatement(sql);
        try {for(int i=0;i<args.length;i++)q.setObject(i+1,args[i]);return q;}
        catch(SQLException e){q.close();throw e;}
    }
    private static int find(Connection c,String sql,Object... args)throws SQLException{
        try(var q=stmt(c,sql,args);var rs=q.executeQuery()){return rs.next()?rs.getInt(1):-1;}
    }
    private static int insert(Connection c,String sql,Object... args)throws SQLException{
        try(var q=c.prepareStatement(sql,new String[]{"id"})){
            for(int i=0;i<args.length;i++)q.setObject(i+1,args[i]);
            q.executeUpdate();
            try(var rs=q.getGeneratedKeys()){if(rs.next())return rs.getInt(1);}
            throw new SQLException("Missing generated id");
        }
    }
    private static int player(Connection c,UUID id,String name)throws SQLException{
        int pid=find(c,"SELECT id FROM jiujiuwarps_players WHERE uuid=?",id.toString());
        return pid>=0?pid:insert(c,"INSERT INTO jiujiuwarps_players(uuid,name) VALUES (?,?)",id.toString(),name);
    }
    private static int create(Connection c,Place p,long now,Category category)throws SQLException{
        int world=find(c,"SELECT id FROM jiujiuwarps_worlds WHERE world=?",p.world());
        if(world<0)world=insert(c,"INSERT INTO jiujiuwarps_worlds(world) VALUES (?)",p.world());
        return insert(c,"INSERT INTO jiujiuwarps_warps(owner_id,world_id,x,y,z,yaw,pitch,name,description,created,category_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                player(c,p.owner(),p.author()),world,p.x(),p.y(),p.z(),p.yaw(),p.pitch(),p.name(),p.note(),now,category==null?null:category.id());
    }
    public static void migrate(){
        var file=JiuJiuWarps.getInstance().getDataFolder().toPath().resolve("shared-places.json");
        if(!Files.isRegularFile(file))return;
        try(var c=db().getConnection()){
            int count=migrate(c,SharedPlaces.legacy(file));
            JiuJiuWarps.getInstance().getLogger().info("导入公开坐标："+count);
        }catch(Exception e){throw new IllegalStateException("坐标迁移失败",e);}
    }
    static int migrate(Connection c,State state)throws SQLException{
            try(var q=c.createStatement()){q.executeUpdate("CREATE TABLE IF NOT EXISTS jjwarp_imports(legacy VARCHAR(36) PRIMARY KEY,warp_id INT NOT NULL)");}
            int count=0;
            c.setAutoCommit(false);
            try{
                for(var p:state.places().reversed()){
                    if(!p.visible()||find(c,"SELECT warp_id FROM jjwarp_imports WHERE legacy=?",p.id().toString())>=0)continue;
                    String base=p.name();
                    for(int i=2;find(c,"SELECT id FROM jiujiuwarps_warps WHERE UPPER(name)=UPPER(?)",p.name())>=0;i++)
                        p=p.edit(base+"-"+i,p.note(),p.icon(),true);
                    int id=create(c,p,System.currentTimeMillis(),null);
                    try(var q=stmt(c,"INSERT INTO jjwarp_imports(legacy,warp_id) VALUES(?,?)",p.id().toString(),id)){q.executeUpdate();}
                    for(var entry:state.stars().entrySet())if(entry.getValue().contains(p.id())){
                        try(var q=stmt(c,"INSERT INTO jiujiuwarps_favorites(player_id,warp_id,date) VALUES(?,?,?)",
                                player(c,entry.getKey(),"?"),id,System.currentTimeMillis())){q.executeUpdate();}
                    }
                    count++;
                }
                c.commit();
            }catch(Exception e){c.rollback();throw e;}
            finally{c.setAutoCommit(true);}
            return count;
    }

    // Called exclusively from the board writer; Folia threads never wait for SQL.
    static void persist(Player p,State before,State after,Place added,String type){
        if(!ready)throw new IllegalArgumentException("传送点尚未加载。");
        JiuJiuWarps.getThreadedQueue().submit(()->{
            try{apply(p,before,after,added,type);}
            catch(SQLException e){throw new IllegalStateException(e);}
        }).join();
    }
    private static void apply(Player p,State before,State after,Place added,String type)throws SQLException{
        Category category=type==null?null:CategoryManager.getCategories().get(type);
        if(type!=null && category==null)throw new IllegalArgumentException("地标分类已更新。");
        if(added!=null){
            if(WarpManager.getWarp(added.name())!=null)throw new IllegalArgumentException("传送点名称已占用。");
            var world=org.bukkit.Bukkit.getWorld(added.world());
            if(world==null)throw new IllegalArgumentException("世界不可用。");
            long now=System.currentTimeMillis();
            var w=new Warp(null,now,added.note(),added.name(),new org.bukkit.Location(world,added.x(),added.y(),added.z(),added.yaw(),added.pitch()),
                    added.world(),category,added.owner(),added.author(),Access.PUBLIC,null,0,0,null);
            PaidWrite.save(db().getConnection(),c->create(c,added,now,category),id->{
                w.setId(id);WarpManager.add(w);
            });
            return;
        }
        Map<UUID,Place> next=new HashMap<>();
        for(var t:after.places())next.put(t.id(),t);
        UUID user=p.getUniqueId();
        for(var old:before.places()){
            var t=next.get(old.id());
            boolean star=after.starred(user,old.id());
            if(old.equals(t)&&star==before.starred(user,old.id()))continue;
            var w=resolve(old);
            if(w==null)throw new IllegalArgumentException("传送点已变化。");
            if(t==null){db().deleteWarp(w);return;}
            if(!old.equals(t)){
                Warp same=WarpManager.getWarp(t.name());
                if(same!=null && same!=w)throw new IllegalArgumentException("传送点名称已占用。");
                var previousCategory=w.getCategory();
                try(var c=db().getConnection();var q=stmt(c,"UPDATE jiujiuwarps_warps SET name=?,description=?,category_id=? WHERE id=?",t.name(),t.note(),category==null?(previousCategory==null?null:Integer.valueOf(previousCategory.id())):Integer.valueOf(category.id()),w.getId())){
                    if(q.executeUpdate()!=1)throw new SQLException("Missing warp");
                }
                if(category!=null)w.setCategory(category);
                w.applyStoredText(t.name(),t.note());
            }else if(star)db().addToFavorites(p,w);
            else db().removeFromFavorites(p,w);
            return;
        }
    }
}
