package com.artillexstudios.jiujiuwarps.warps;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import org.bukkit.entity.Player;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.lang.ref.WeakReference;
import org.bukkit.Location;
import java.util.concurrent.ConcurrentHashMap;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;
public final class WarpQueue {
    static final class Countdown {
        final WeakReference<Player> owner;
        final Location origin;
        final TeleportData target;
        final Location accepted;
        volatile Runnable cancel=()->{};
        Countdown(Player player,Warp warp){
            owner=new WeakReference<>(player);
            origin=player.getLocation();
            target=new TeleportData(warp,System.nanoTime(),warp.getLocation(),warp.getCurrency(),warp.getTeleportPrice());
            accepted=confirmed(player,warp.getId(),target.location())?target.location():null;
        }
    }
    private static final Map<UUID,Countdown> queue=new ConcurrentHashMap<>();
    private static final Map<UUID,WeakReference<Player>> inFlight=new ConcurrentHashMap<>();
    private record Confirmation(int warp,Location landing,long until){}
    private static final Map<UUID,Confirmation> confirmations=new ConcurrentHashMap<>();
    static void confirm(Player p,int warp,Location landing,long ms){
        confirmations.put(p.getUniqueId(),new Confirmation(warp,landing.clone(),System.currentTimeMillis()+Math.clamp(ms,0,300000)));
    }
    static boolean confirmed(Player p,int warp,Location landing){
        UUID id=p.getUniqueId();
        var current=confirmations.get(id);
        return current!=null && current.warp==warp && confirmations.remove(id,current)
                && current.until>System.currentTimeMillis() && current.landing.equals(landing);
    }
    public static void clearConfirmation(Player p){confirmations.remove(p.getUniqueId());}
    public static void start() {}
    static Object begin(Player player){
        var token=new WeakReference<>(player);
        return inFlight.putIfAbsent(player.getUniqueId(),token)==null?token:null;
    }
    static boolean current(UUID id,Object token){return inFlight.get(id)==token;}
    static boolean finish(UUID id,Object token){return inFlight.remove(id,token);}
    public static void finish(Player player){
        UUID id=player.getUniqueId();
        var current=inFlight.get(id);
        if(current!=null && current.get()==player)inFlight.remove(id,current);
    }
    static void replace(UUID id,Countdown next){
        Countdown old=queue.put(id,next);
        if(old!=null)old.cancel.run();
    }
    static boolean retire(UUID id,Countdown request){
        return queue.remove(id,request);
    }
    public static void addToQueue(Player player,Warp warp) {
        UUID id=player.getUniqueId();
        if(inFlight.containsKey(id))return;
        var request=new Countdown(player,warp);
        replace(id,request);
        try{
            request.cancel=Tasks.repeat(player,()->tick(id,request),20,()->retire(id,request));
            if(queue.get(id)!=request)request.cancel.run();
        }catch(RuntimeException failure){retire(id,request);throw failure;}
    }
    private static void tick(UUID id,Countdown request){
        if(queue.get(id)!=request)return;
        Player player=request.owner.get();
        if(player==null || !player.isOnline()){
            if(retire(id,request))request.cancel.run();
            return;
        }
        try{
            if(moved(player,player.getLocation())){
                MESSAGEUTILS.sendLang(player,"errors.moved");return;
            }
            TeleportData data=request.target;
            Warp warp=data.warp();
            long spent=(System.nanoTime()-data.date())/1_000_000_000L;
            long delay=one.oth3r.directionhud.Landmarks.delay(player);
            if(spent<delay){
                MESSAGEUTILS.sendLang(player,"teleport.in",Map.of("%seconds%",String.valueOf(delay-spent)));
                return;
            }
            if(!retire(id,request))return;
            request.cancel.run();
            if(!warp.getLocation().equals(data.location()) || warp.getTeleportPrice()!=data.teleportPrice()
                    || !Objects.equals(warp.getCurrency(),data.currency()))MESSAGEUTILS.sendLang(player,"errors.warp-changed");
            else warp.completeTeleportPlayer(player,request.accepted,request.origin);
        }catch(RuntimeException failure){
            if(retire(id,request))request.cancel.run();
            throw failure;
        }
    }
    static boolean stationary(Location from,Location to){
        return from.getWorld()==to.getWorld() && from.distanceSquared(to)<0.005;
    }
    public static boolean moved(Player player,Location to){
        var id=player.getUniqueId();
        var pending=queue.get(id);
        if(pending==null || pending.owner.get()!=player)return false;
        if(stationary(pending.origin,to))return false;
        if(!retire(id,pending))return false;
        pending.cancel.run();
        return true;
    }
    public static void remove(Player player){
        UUID id=player.getUniqueId();
        Countdown current=queue.get(id);
        if(current!=null && current.owner.get()==player && retire(id,current))current.cancel.run();
    }
    public static void stop() {
        queue.values().forEach(item->item.cancel.run());
        queue.clear();inFlight.clear();confirmations.clear();
    }
}
