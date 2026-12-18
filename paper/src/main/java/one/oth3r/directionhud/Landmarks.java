package one.oth3r.directionhud;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.warps.*;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/** Server configuration is published once and read only until shutdown. */
public final class Landmarks {
    private static YamlConfiguration cfg;
    private static final Map<UUID,Long> next = new ConcurrentHashMap<>();
    private static io.papermc.paper.threadedregions.scheduler.ScheduledTask maintenance;
    private static java.lang.reflect.Method dominion, lookup;
    static void init(DirectionHUD plugin) {
        var file=new File(plugin.getDataFolder(),"landmarks.yml");
        if(!file.exists())plugin.saveResource("landmarks.yml",false);
        cfg=YamlConfiguration.loadConfiguration(file);
        if(cfg.getBoolean("dominion-only")){
            var dep=Bukkit.getPluginManager().getPlugin("Dominion");
            if(dep!=null && dep.isEnabled())try{
                Class<?> api=dep.getClass().getClassLoader().loadClass("cn.lunadeer.dominion.api.DominionAPI");
                dominion=api.getMethod("getInstance");
                lookup=api.getMethod("getDominion",org.bukkit.Location.class);
            }catch(ReflectiveOperationException|LinkageError e){plugin.getLogger().warning("Dominion 接口不可用，已禁止新建地标。");}
        }
        maintenance=Bukkit.getAsyncScheduler().runAtFixedRate(plugin,task->{
            long now=System.currentTimeMillis();
            plugin.pruneBoard(now);
            next.entrySet().removeIf(e->e.getValue()<=now);
            if(WarpBridge.ready && resetDays()>0 && JiuJiuWarps.getThreadedQueue().hasCapacity())
                JiuJiuWarps.getThreadedQueue().submit(HeatStore::resetIfDue);
        },1,5,TimeUnit.MINUTES);
    }
    static void stop(){
        if(maintenance!=null)maintenance.cancel();
        maintenance=null;next.clear();dominion=null;lookup=null;
    }
    static boolean on(String key){return cfg.getBoolean("features."+key,true);}
    static int loreWidth(){return Math.clamp(cfg.getInt("lore-width",126),90,216);}
    static int price(String key){return Math.clamp(cfg.getInt(key),0,100000000);}
    static int voteSeconds(){return Math.clamp(cfg.getInt("vote-cooldown-seconds",30),0,3600);}
    static int resetDays(){return Math.clamp(cfg.getInt("reset-days"),0,3650);}
    private static String language(Player p){
        String lang=cfg.getString("language","zh");
        if("auto".equals(lang))lang=p.locale().getLanguage().equals("zh")?"zh":"en";
        return lang;
    }
    static String loreText(Player p,String key,String zh,String en){
        String lang=language(p);
        return cfg.getString("messages."+lang+"."+key,"en".equals(lang)?en:zh);
    }
    static String msg(Player p,String key){
        return cfg.getString("messages."+language(p)+"."+key,cfg.getString("messages.zh."+key,key));
    }
    static boolean inside(Player p){
        if(!cfg.getBoolean("dominion-only"))return true;
        if(lookup==null)return false;
        try{return lookup.invoke(dominion.invoke(null),p.getLocation())!=null;}
        catch(ReflectiveOperationException|RuntimeException e){return false;}
    }
    static void checkName(String name){
        int min=Math.clamp(cfg.getInt("min-name",1),1,18);
        int max=Math.clamp(cfg.getInt("max-name",18),min,18);
        if(name.length()<min || name.length()>max)throw new IllegalArgumentException("名称长度须为 "+min+"～"+max+"。");
        for(String s:cfg.getStringList("blocked-names"))
            if(!s.isBlank() && name.toLowerCase(Locale.ROOT).contains(s.toLowerCase(Locale.ROOT)))
                throw new IllegalArgumentException("请更换地标名称。");
    }
    static int limit(Player p,int fallback){
        if(p.hasPermission("jjwarp.limit.unlimited") || p.hasPermission("jiujiuwarps.warps.*") || p.isOp())return Integer.MAX_VALUE;
        int explicit=-1;
        for(var entry:p.getEffectivePermissions()){
            if(!entry.getValue())continue;
            String k=entry.getPermission();
            if(k.startsWith("jjwarp.limit.") || k.startsWith("jiujiuwarps.warps.")&&!k.equals("jiujiuwarps.warps.1"))
                try{explicit=Math.max(explicit,Integer.parseInt(k.substring(k.lastIndexOf('.')+1)));}catch(NumberFormatException ignored){}
        }
        return explicit<0?fallback:explicit;
    }
    private static int seconds(Player p,String key,int def){
        int result=Math.clamp(def,0,3600);
        var groups=cfg.getConfigurationSection("groups");
        if(groups!=null)for(String name:groups.getKeys(false)){
            String node=groups.getString(name+".permission","");
            if(!node.isBlank() && p.hasPermission(node))result=Math.min(result,Math.clamp(groups.getInt(name+"."+key,result),0,3600));
        }
        return result;
    }
    public static int delay(Player p){
        return p.hasPermission("jiujiuwarps.delay-bypass")?0:seconds(p,"delay",JiuJiuWarps.CONFIG.getInt("teleport-delay-seconds",0));
    }
    public static boolean canTravel(Player p){
        if(!on("teleport") || !p.hasPermission("jiujiuwarps.use")){
            WarpMessages.error(p,msg(p,"disabled"));return false;
        }
        long ms=next.getOrDefault(p.getUniqueId(),0L)-System.currentTimeMillis();
        if(ms>0 && seconds(p,"cooldown",cfg.getInt("cooldown-seconds"))>0){
            WarpMessages.chat(p,WarpMessages.cooldown(msg(p,"cooldown"),(ms+999)/1000));return false;
        }
        return true;
    }
    public static void arrived(Player p){
        int sec=seconds(p,"cooldown",cfg.getInt("cooldown-seconds"));
        if(sec>0)next.put(p.getUniqueId(),System.currentTimeMillis()+sec*1000L);
    }
    private static boolean commands(Player p,Warp w,String key){
        for(String raw:cfg.getStringList(key)){
            String command=raw.strip().replaceFirst("^/","").replace("%player%",p.getName()).replace("%id%",String.valueOf(w.getId()));
            if(!command.isBlank() && !p.performCommand(command))return false;
        }
        return true;
    }
    public static boolean before(Player p,Warp w){return !on("pre-commands") || commands(p,w,"before-commands");}
    public static void missing(Player p,Warp w){if(on("missing-commands"))commands(p,w,"warpErrorCommand");}
}
