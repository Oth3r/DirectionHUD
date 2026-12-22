package one.oth3r.directionhud;

import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.category.CategoryManager;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import static one.oth3r.directionhud.Landmarks.msg;
import city.jiujiu.lib.api.JiuJiuLibApi;
import city.jiujiu.lib.services.CurrencyService;
import city.jiujiu.lib.gui.*;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ResolvableProfile;
import org.bukkit.event.player.PlayerJoinEvent;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.*;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.*;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import one.oth3r.directionhud.SharedPlaces.*;
import one.oth3r.directionhud.common.Destination;
import one.oth3r.directionhud.common.files.dimension.Dimension;
import one.oth3r.directionhud.common.utils.Dest;
import one.oth3r.directionhud.utils.DPlayer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;

final class PlaceBoard implements Listener, AutoCloseable {
    private static final int MINT=0xA2E4DD, GOLD=0xFFDE99, GRAY=0xB2A9C8, WHITE=0xDBE7F4;
    private static final Key FONT=Key.key("jj_coords_261218_c19936a:menu");
    // Only the board title changes. The settings page and pin-card offsets still use FONT.
    private static final Key BOARD_FONT=Key.key("jj_post_261223:board");
    private static final Key MOUSE=Key.key("jiujiu_mouse_20261118:icons");
    private static final Key MARKS=Key.key("jj_warp_marks_261218_6d91c2:stats");
    private static final Component PAW=mark("\ue001"), FLAME=mark("\ue002"), STAR=mark("\ue003");
    private static Component mark(String code){
        return text(code,0xffffff).font(MARKS).append(Component.space().font(Key.key("minecraft:default")));
    }
    private final DirectionHUD plugin;
    final CoordinateSettings settings;
    private final SharedPlaces store;
    private final GuiService gui;
    private final Map<UUID,Prompt> prompts=new ConcurrentHashMap<>();
    private final Set<UUID> saving=ConcurrentHashMap.newKeySet();
    private final Map<UUID,Long> cooldown=new ConcurrentHashMap<>();
    // Only immutable profile snapshots; never retain Player instances or fetch skins on a region thread.
    private final Map<UUID,ResolvableProfile> heads=Collections.synchronizedMap(
            new LinkedHashMap<>(128,0.75f,true){
                @Override protected boolean removeEldestEntry(Map.Entry<UUID,ResolvableProfile> eldest){
                    return size()>2048;
                }
            });
    private final int limit, waitMs, price;
    private final CurrencyService wallet;
    private final float volume;
    private final String soundPrefix;
    private final Set<String> excluded;
    private volatile boolean closed;
    private record View(Tab tab,int page,String search,String category,String order,boolean details) {
        View(Tab tab,int page,String search){this(tab,page,search,"","hot",false);}
        View page(int num){return new View(tab,num,search,category,order,details);}
        View(Tab tab){ this(tab,0,""); }
    }
    private enum Action { SEARCH, ADD, EDIT, DELETE, DETAIL, PIN, UP, DOWN }
    private record Prompt(String token, long expires, View view, Action action, Place place) {}

    PlaceBoard(DirectionHUD plugin) throws IOException {
        this.plugin=plugin;
        gui=JiuJiuLibApi.require(plugin).gui(plugin);

        var cfg=plugin.getConfig();
        price=cfg.isInt("publish-cost") && cfg.getInt("publish-cost")>=0?cfg.getInt("publish-cost"):500;
        wallet=CurrencyService.forPlugin(plugin);
        limit=Math.clamp(cfg.getInt("max-places",30),1,500);
        waitMs=Math.clamp(cfg.getInt("cooldown-ms",400),100,5000);
        volume=(float)Math.clamp(cfg.getDouble("volume",0.4),0,1);
        soundPrefix=cfg.getString("sound-prefix","jiujiu_mall_manage_20261124:ui.");
        excluded=Set.copyOf(cfg.getStringList("blocked-worlds"));
        store=new SharedPlaces(Path.of(DirectionHUD.getData().getDataDirectory(),"shared-places.json"),plugin.getLogger(),true);
        settings=new CoordinateSettings(this,gui,plugin);
        plugin.getServer().getPluginManager().registerEvents(this,plugin);
        for(Player online:Bukkit.getOnlinePlayers())captureLater(online);
    }
    @EventHandler public void joined(PlayerJoinEvent event){captureLater(event.getPlayer());}
    private void captureLater(Player player){
        Tasks.playerDelayed(player,20,()->{
            if(!closed && player.isOnline())capture(player);
        });
    }
    private void capture(Player player){
        var profile=player.getPlayerProfile();
        if(profile.hasTextures())heads.put(player.getUniqueId(),ResolvableProfile.resolvableProfile(profile));
    }

    static Component text(String s,int color){
        return Component.text(s,TextColor.color(color)).decoration(TextDecoration.ITALIC,false);
    }
    void sound(Player p,String cue){
        if(volume>0)p.playSound(p.getLocation(),soundPrefix+cue,volume,1f);
    }
    void error(Player p,String s){ sound(p,"error"); WarpMessages.error(p,s); }
    private boolean allowed(Player p){
        return !closed && plugin.isEnabled() && p.isOnline() && PlayerLoops.ready(p)
                && p.hasPermission("directionhud.destination") && p.hasPermission("jjcoor.board");
    }
    private boolean publishing(Player p){
        return Landmarks.on("publish") && Landmarks.inside(p) && p.hasPermission("jiujiuwarps.create") && p.hasPermission("jjcoor.publish") && !excluded.contains(p.getWorld().getName());
    }
    void later(Player p,Runnable action){
        if(!closed && plugin.isEnabled())Tasks.player(p,()->{
            if(allowed(p))action.run();
        });
    }
    void settings(Player p,String page){
        if(!allowed(p)){error(p,"暂时无法使用坐标设置。");return;}
        prompts.remove(p.getUniqueId());
        requests.remove(p.getUniqueId());
        settings.start(p,page,()->open(p));
    }
    void open(Player p){
        if(!allowed(p)){error(p,"暂时无法使用坐标分享。");return;}
        if(!p.hasResourcePack()){error(p,"请先加载服务器资源包。");return;}
        show(p,new View(Tab.ALL));
    }

    private static char glyph(int index){return (char)(0xe100+index);}
    static Component menuTitle(Tab tab,int page,int pages,boolean split){
        // Inventory titles default to dark gray, which tints the entire bitmap.
        return Component.text(title(tab,page,pages,split),TextColor.color(0xFFFFFF)).font(BOARD_FONT);
    }

    static String title(Tab tab,int page,int pages,boolean split){
        StringBuilder b=new StringBuilder().append(glyph(32));
        for(int row:new int[]{0,2+tab.ordinal()*2,tab==Tab.ALL && split?60:10,12}){
            b.append(glyph(row)).append(glyph(33)).append(glyph(row+1));
            b.append(glyph(row==12?35:34));
        }
        String n=String.format(Locale.ROOT,"%02d/%02d",page+1,pages);
        b.append(String.valueOf(glyph(36)).repeat(n.length()-5));
        for(char c:n.toCharArray())b.append(glyph(c=='/'?26:16+c-'0'));
        return b.toString();
    }
    void button(GuiWindow w,int first,int last,String cue,Runnable action){
        ItemStack item=new ItemStack(Material.PAPER);
        item.editMeta(m->{m.setItemModel(NamespacedKey.fromString("jiujiu_menu_journal_20261109:invisible"));m.setHideTooltip(true);});
        for(int i=first;i<=last;i++) w.item(i,item).click(i,c->{
            if(c.type()!=ClickType.LEFT || !allowed(c.player()))return;
            if(cue!=null)sound(c.player(),cue);
            action.run();
        });
    }

    void prune(long now){
        store.prune(now);
        long nanos=System.nanoTime();
        prompts.entrySet().removeIf(entry->nanos-entry.getValue().expires>=0);
    }
    void mine(Player p){show(p,new View(Tab.MINE));}
    void publish(Player p){publish(p,new View(Tab.MINE));}
    private void publish(Player p,View view){
        if(!allowed(p))return;
        if(!WarpBridge.ready || !publishing(p) || !Dimension.checkValid(p.getWorld().getName())){error(p,msg(p,"invalid"));return;}
        var loc=p.getLocation();
        Place draft=new Place(UUID.randomUUID(),p.getUniqueId(),p.getName(),"","",
                "PLAYER_HEAD",
                p.getWorld().getName(),loc.getBlockX(),loc.getBlockY(),loc.getBlockZ(),true,1,loc.getYaw(),loc.getPitch());
        sound(p,"click");
        ask(p,view,Action.ADD,draft);
    }
    private final java.util.concurrent.ThreadPoolExecutor reader=new java.util.concurrent.ThreadPoolExecutor(
            1,1,20,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(64),
            r->Thread.ofPlatform().daemon().name("JJWarp-board").unstarted(r));
    private final Map<UUID,Object> requests=new ConcurrentHashMap<>();
    private Object track(UUID id){
        Object ticket=new Object();
        requests.put(id,ticket);
        return ticket;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void opened(org.bukkit.event.inventory.InventoryOpenEvent event){
        requests.remove(event.getPlayer().getUniqueId());
    }
    private void show(Player p,View request){
        if(!allowed(p))return;
        if(request.tab==Tab.STARS && !Landmarks.on("favorites")){error(p,msg(p,"disabled"));return;}
        if(!p.hasResourcePack()){error(p,"请先加载服务器资源包。");return;}
        UUID user=p.getUniqueId();
        settings.forget(user);
        prompts.remove(user);
        capture(p);
        if(!WarpBridge.ready){error(p,"传送点正在加载，请稍后再试。");return;}
        var previous=p.getOpenInventory().getTopInventory();
        var ticket=track(user);
        try{
            reader.execute(()->{
                if(requests.get(user)!=ticket)return;
                try{
                    State state=store.read(p);
                    Ranking ranking=pageResults(state,user,request);
                    if(closed || requests.get(user)!=ticket)return;
                    Tasks.player(p,()->{
                        if(requests.remove(user,ticket) && allowed(p) && !prompts.containsKey(user)
                                && previous==p.getOpenInventory().getTopInventory())render(p,request,state,ranking);
                    }).whenComplete((ignored,error)->{
                        if(error!=null)requests.remove(user,ticket);
                    });
                }catch(RuntimeException ex){
                    requests.remove(user,ticket);
                    if(!closed)plugin.getLogger().warning("地标列表加载失败："+ex);
                }
            });
        }catch(java.util.concurrent.RejectedExecutionException full){
            requests.remove(user,ticket);error(p,msg(p,"busy"));
        }
    }
    // One sorted snapshot, no copies per page. Ranks [0,pinned) are ordered before ordinary entries.
    record BoardPage(int page,int count,int pinStart,int pinCount,int normalStart,int total){
        boolean split(){return pinCount>0;}
        int index(int cell){
            if(cell<0 || cell>=28)return -1;
            if(split() && cell<7)return cell<pinCount?pinStart+cell:-1;
            int i=normalStart+cell-(split()?7:0);
            return i<total?i:-1;
        }
        static int slot(int cell){return 10+(cell/7)*9+cell%7;}
    }
    static BoardPage layout(int total,int pinned,int requested,boolean sections){
        if(total<0 || pinned<0 || pinned>total)throw new IllegalArgumentException("Invalid pin count");
        if(!sections)pinned=0;
        int pinPages=(pinned+6)/7;
        int normal=total-pinned;
        int normalAfterPinPages=normal-pinPages*21;
        int normalPages=Math.max(0,(normalAfterPinPages+27)/28);
        int count=pinPages==0?Math.max(1,(total+27)/28):pinPages+normalPages;
        int page=Math.clamp(requested,0,count-1);
        if(pinPages>0 && page<pinPages){
            int pinStart=page*7;
            int remaining=pinned-pinStart;
            int normalStart=pinned+page*21;
            return new BoardPage(page,count,pinStart,Math.min(7,remaining),normalStart,total);
        }
        int normalPage=page-pinPages;
        int normalStart=pinned+pinPages*21+normalPage*28;
        return new BoardPage(page,count,pinned,0,normalStart,total);
    }

    private void render(Player p,View request,State state,Ranking ranking){
        if(ranking.expires<=System.currentTimeMillis()){show(p,request);return;}
        UUID user=p.getUniqueId();
        var entries=ranking.result;
        var grid=layout(entries.size(),ranking.pinned,request.page,request.tab==Tab.ALL && Landmarks.on("pin-section"));
        int page=grid.page(), count=grid.count();
        View view=request.page(page);
        GuiWindow w=gui.create(menuTitle(view.tab,page,count,grid.split()),6)
                .cancelClicks(true).acceptedClicks(Set.of(ClickType.LEFT,ClickType.RIGHT,ClickType.SHIFT_LEFT,ClickType.SHIFT_RIGHT));
        button(w,0,2,"select",()->show(p,new View(Tab.ALL)));
        button(w,3,4,"select",()->show(p,new View(Tab.MINE)));
        button(w,5,6,"select",()->show(p,new View(Tab.STARS)));
        button(w,7,8,"click",()->ask(p,view,Action.SEARCH,null));
        button(w,45,46,"back",()->{p.closeInventory();p.performCommand("jjmenu");});
        if(page>0)button(w,47,47,"page",()->show(p,view.page(page-1)));
        if(page+1<count)button(w,51,51,"page",()->show(p,view.page(page+1)));
        button(w,48,50,null,()->publish(p,view));
        for(int i=0;i<28;i++){
            int index=grid.index(i);
            if(index<0)continue;
            Place entry=entries.get(index);
            int slot=BoardPage.slot(i);
            boolean starred=state.starred(user,entry.id());
            w.item(slot,icon(p,entry,starred,view.tab,view.details)).click(slot,c->click(c,view,entry,starred));
        }
        w.open(p);
        if(entries.isEmpty() && view.tab==Tab.SEARCH)WarpMessages.chat(p,text(msg(p,"noresults"),GRAY));
    }

    static String coords(Place e){return "X "+e.x()+"   Y "+e.y()+"   Z "+e.z();}
    static String compass(double angle){
        String[] names={"北","东北","东","东南","南","西南","西","西北"};
        return names[Math.floorMod((int)Math.floor((angle%360+22.5)/45),8)];
    }
    static String facing(float yaw){
        int degrees=Math.floorMod(Math.round(yaw+180),360);
        return compass(degrees)+"（"+degrees+"°）";
    }
    static Component mouse(boolean right,String what,int color){
        return Component.empty().font(Key.key("minecraft:default"))
                .append(text(right?"\ue001":"\ue000",0xffffff).font(MOUSE)).append(text(" "+what,color));
    }
    private static int advance(int cp){
        if(cp>127)return 9;
        if(cp==' ')return 4;
        if("i.,!:'|".indexOf(cp)>=0)return 2;
        if("l`".indexOf(cp)>=0)return 3;
        if("[](){}ftI".indexOf(cp)>=0)return 4;
        return cp=='@'?7:6;
    }
    private static int width(String s,boolean bold){
        int total=0;
        for(int i=0;i<s.length();){
            int cp=s.codePointAt(i);
            total+=advance(cp)+(bold?1:0);
            i+=Character.charCount(cp);
        }
        return total;
    }
    // All offsets are existing space providers in the menu font. No new bitmap.
    private static final Component PIN_CARD = pinCard();
    private static Component pinCard(){
        Key frame=Key.key("nameplates:default");
        Component seam=text("",0xffffff).font(FONT); // -1 px between slices
        Component middle=text("뀖",0xffd9cb).font(frame);
        var card=Component.text().decoration(TextDecoration.BOLD,false)
                .decoration(TextDecoration.ITALIC,false).shadowColor(ShadowColor.none())
                .append(text("뀕",0xffd9cb).font(frame));
        // 3 + 9*5 + 3 visible pixels, with one final advance pixel.
        for(int i=0;i<9;i++)card.append(seam).append(middle);
        return card.append(seam).append(text("뀘",0xffd9cb).font(frame))
                .append(text("",0xffffff).font(FONT)) // 52 - 36 - 12 - 1 = 3
                .append(text("",0xffffff).font(Key.key("jiujiu_island_arrival_20261117:icons")))
                .append(text("",0xffffff).font(FONT)) // 3 + 14 + 1 = 18
                .append(text("置顶卡",0x693854).font(Key.key("minecraft:default")))
                .build();
    }

    static Component placeName(Place e,String badge,int limit,boolean useCard){
        Component title=text(e.name(),0xffffff).decorate(TextDecoration.BOLD);
        if(badge.isBlank())return title;
        if(badge.equals("置顶"))badge="置顶卡";
        if(useCard && badge.equals("置顶卡")){
            // Match the stats row on normal tooltips. Long names always have at least two spaces.
            int gap=Math.max(8,Math.max(157,limit)-51-width(e.name(),true));
            Component padding=text(" ".repeat(gap/4),0xffffff).decoration(TextDecoration.BOLD,false);
            if(gap%4!=0)padding=padding.append(text("".repeat(gap%4),0xffffff).font(FONT));
            return title.append(padding).append(PIN_CARD);
        }
        String tag="["+badge+"]";
        int gap=Math.max(2,(limit-width(e.name(),true)-width(tag,false))/4);
        return title.append(text(" ".repeat(gap)+tag,GOLD).decoration(TextDecoration.BOLD,false));
    }
    static List<Component> loreBody(Place e,List<Component> labels,int limit,Component statistics){
        var lines=new ArrayList<Component>(13);
        lines.addAll(labels);
        lines.add(Component.empty());
        if(!e.note().isBlank()){
            description(lines,e.note().strip(),limit);
            lines.add(Component.empty());
        }
        if(statistics!=null){
            // A single continuous rule in the default font; no bitmap or custom glyph required.
            lines.add(text(" ".repeat(limit/4),0x645775).decorate(TextDecoration.STRIKETHROUGH));
            lines.add(statistics);
            lines.add(Component.empty());
        }
        return lines;
    }
    static List<Component> labels(String category,String author,String typeLabel,String authorLabel){
        Component owner=text(authorLabel,GRAY).append(text(author,WHITE));
        if(category.isBlank())return List.of(owner);
        return List.of(text(typeLabel,GRAY).append(text(category,MINT)),owner);
    }
    private static List<Component> labels(Player p,Warp warp,String author){
        var category=warp!=null && Landmarks.on("categories")?warp.getCategory():null;
        return labels(category==null?"":category.formatted(),author,
                Landmarks.loreText(p,"type-label","坐标类型：","Type: "),
                Landmarks.loreText(p,"author-label","发布玩家：","Published by: "));
    }
    private static Component stats(Player p,Warp warp,HeatStore.Score score){
        return stats(Landmarks.on("stat-icons") && p.hasResourcePack(),msg(p,"visits"),warp.getVisits(),
                Landmarks.on("voting")?msg(p,"heat"):null,score.heat(),
                Landmarks.on("rating")?Landmarks.loreText(p,"unrated","暂无评分","Not rated"):null,warp.getRating());
    }
    // Only a disabled feature has a null label. Zero is a valid heat value.
    static Component stats(boolean icons,String visits,int count,String heat,long score,String unrated,float stars){
        Component row=Component.empty();
        if(icons)row=row.append(PAW);
        row=row.append(text(visits+" ",GRAY)).append(text(Integer.toString(count),WHITE));
        if(heat!=null){
            row=row.append(text(icons?"  ":"   ",WHITE));
            if(icons)row=row.append(FLAME);
            row=row.append(text(heat+" ",GRAY)).append(text(Long.toString(score),score<0?0xffa4ab:score>0?MINT:WHITE));
        }
        if(unrated!=null){
            row=row.append(icons?text("  ",WHITE).append(STAR):text("   ★ ",GOLD));
            row=row.append(text(stars>0?String.valueOf(Math.round(stars*10)/10.0):unrated,GOLD));
        }
        return row;
    }
    static String cleanNote(String value){
        if(value==null)return "";
        String note=value.replace("\r\n","\n").replace('\r','\n');
        clean(note.replace('\n',' '),40);
        if(note.lines().count()>5)throw new IllegalArgumentException("简介最多 5 行。");
        return note.strip();
    }

    static void description(List<Component> lines,String note,int limit){
        // Lore has no automatic wrapping. Estimate default font advances in GUI pixels.
        for(String paragraph:note.lines().toList()){
            int start=0,width=0;
            for(int i=0;i<paragraph.length();){
                int cp=paragraph.codePointAt(i);
                int advance=advance(cp);
                if(width+advance>limit){
                    lines.add(text(paragraph.substring(start,i),0xffffff).decoration(TextDecoration.BOLD,false));
                    start=i;
                    width=0;
                }
                width+=advance;
                i+=Character.charCount(cp);
            }
            lines.add(text(paragraph.substring(start),0xffffff).decoration(TextDecoration.BOLD,false));
        }
    }
    enum Operation { TELEPORT, FAVORITE, EDIT, CONFIRM_DELETE, NONE }
    static Operation operation(Tab tab,ClickType click,boolean own,boolean moderator){
        if(tab==Tab.MINE){
            if(!own)return Operation.NONE;
            return switch(click){
                case LEFT -> Operation.EDIT;
                case RIGHT -> Operation.CONFIRM_DELETE;
                default -> Operation.NONE;
            };
        }
        return switch(click){
            case LEFT -> Operation.TELEPORT;
            case RIGHT -> Operation.FAVORITE;
            case SHIFT_RIGHT -> !own && moderator ? Operation.CONFIRM_DELETE : Operation.NONE;
            default -> Operation.NONE;
        };
    }
    private ItemStack icon(Player p,Place e,boolean starred,Tab tab,boolean details){
        ItemStack item=new ItemStack(Material.PLAYER_HEAD);
        var head=heads.get(e.owner());
        if(head==null)head=ResolvableProfile.resolvableProfile().uuid(e.owner()).build();
        item.setData(DataComponentTypes.PROFILE,head);
        var warp=WarpBridge.resolve(e);
        var score=HeatStore.get(e);
        int limit=Landmarks.loreWidth();
        String badge=Landmarks.on("pin") && score.pinned(System.currentTimeMillis())?Landmarks.loreText(p,"lore-badge","置顶卡","Pinned"):"";
        boolean useCard=!badge.isBlank() && Landmarks.on("pin-card") && p.hasResourcePack();
        Component statistics=warp==null?null:stats(p,warp,score);
        List<Component> lines=loreBody(e,labels(p,warp,e.author()),limit,statistics);
        if(tab==Tab.MINE){
            lines.add(mouse(false,msg(p,"edit"),MINT).append(text("   ",WHITE)).append(mouse(true,msg(p,"delete"),0xffa4ab)));
        }else{
            Component primary=mouse(false,msg(p,details?"detail":"travel"),MINT);
            if(Landmarks.on("favorites"))primary=primary.append(text("   ",WHITE)).append(mouse(true,msg(p,starred?"unfav":"fav"),GOLD));
            lines.add(primary);
            if(!details)lines.add(text("Shift + "+msg(p,"left")+" "+Landmarks.loreText(p,"lore-detail","查看详情","View details"),0xA597B3));
            if(!e.owner().equals(p.getUniqueId()) && p.hasPermission("jjcoor.moderate"))
                lines.add(text("Shift + "+msg(p,"right"),0xA597B3));
        }
        item.editMeta(m->{
            m.displayName(placeName(e,badge,limit,useCard));
            m.lore(lines);
            m.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        });
        return item;
    }
    private void click(GuiClick c,View view,Place place,boolean starred){
        Player p=c.player();
        if(!allowed(p))return;
        UUID user=p.getUniqueId();
        if(WarpBridge.resolve(place)==null){
            error(p,"坐标已变化，请重新选择。");
            show(p,view);return;
        }
        boolean own=user.equals(place.owner());
        if(view.tab!=Tab.MINE && (c.type()==ClickType.SHIFT_LEFT || view.details && c.type()==ClickType.LEFT)){ask(p,view,Action.DETAIL,place);return;}
        switch(operation(view.tab,c.type(),own,c.type()==ClickType.SHIFT_RIGHT && p.hasPermission("jjcoor.moderate"))){
            case TELEPORT -> visit(p,place);
            case FAVORITE -> {
                if(Landmarks.on("favorites") && place.visible())write(p,view,s->s.star(user,place,!starred),WarpMessages.named(msg(p,starred?"removed":"added"),place.name()),null,"j",null,place);
            }
            case EDIT -> ask(p,view,Action.EDIT,place);
            case CONFIRM_DELETE -> ask(p,view,Action.DELETE,place);
            case NONE -> {}
        }
    }

    private void write(Player p,View view,UnaryOperator<State> change,Component feedback,Place added,String unit,String category,Place target){
        UUID id=p.getUniqueId();
        long now=System.nanoTime();
        if(now-cooldown.getOrDefault(id,now-6_000_000_000L)<waitMs*1_000_000L || !saving.add(id)){
            error(p,"操作太快，请稍后再试。");return;
        }
        cooldown.put(id,now);
        var before=p.getOpenInventory().getTopInventory();
        var session=new java.lang.ref.WeakReference<>(p);
        var screen=new java.lang.ref.WeakReference<>(before);
        var refresh=track(id);
        store.submit(p,change,added,unit.equals("u")?Landmarks.price("publish-u"):price,wallet,unit,category,target,err->{
            saving.remove(id);
            if(added!=null && err==null && !closed && Landmarks.on("announce-publish")){
                try{
                    Publication notice=Publication.committed(added,err);
                    if(notice!=null)announce(notice);
                }catch(RuntimeException failure){
                    if(!closed)plugin.getLogger().warning("地标已保存，公告发送失败："+failure);
                }
            }
            Player viewer=session.get();
            if(viewer!=null)later(viewer,()->{
                boolean current=requests.remove(id,refresh);
                if(err!=null){error(viewer,err);return;}
                sound(viewer,"success");
                WarpMessages.bar(viewer,feedback);
                if(current && screen.get()==viewer.getOpenInventory().getTopInventory() && !prompts.containsKey(id))
                    show(viewer,view);
            });
        });
    }
    private void announce(Publication notice){
        if(closed || !plugin.isEnabled())return;
        Tasks.global(()->{
            if(closed || !plugin.isEnabled())return;
            for(Player recipient:Bukkit.getOnlinePlayers()){
                Tasks.player(recipient,()->{
                    if(!closed && plugin.isEnabled() && recipient.isOnline())
                        recipient.sendMessage(notice.message(recipient));
                });
            }
        });
    }
    private static SingleOptionDialogInput.OptionEntry pick(String key,String name,boolean current){
        return SingleOptionDialogInput.OptionEntry.create(key,text(name,WHITE),current);
    }
    private static String type(Place e){
        var warp=WarpManager.getWarp((int)e.id().getLeastSignificantBits());
        var category=warp==null?null:warp.getCategory();
        return category==null?"":category.raw();
    }
    private record Ranking(List<Place> source, List<Place> result, long expires, int pinned) {}
    private volatile Ranking cache;
    private record Query(String search,String category,String order){}
    private final Map<Query,Ranking> searches=new LinkedHashMap<>(8,0.75f,true){
        protected boolean removeEldestEntry(Map.Entry<Query,Ranking> entry){return size()>8;}
    };
    private Ranking pageResults(State state,UUID user,View v){
        if(v.tab==Tab.ALL)return sorted(state.places(),v,null);
        if(v.tab!=Tab.SEARCH)return sorted(state.find(user,v.tab,v.search),v,null);
        var key=new Query(v.search,v.category,v.order);
        var hit=searches.get(key);
        if(hit!=null && hit.source==state.places() && hit.expires>System.currentTimeMillis())return hit;
        searches.values().removeIf(row->row.source!=state.places());
        return sorted(state.find(user,v.tab,v.search),v,new AbstractMap.SimpleImmutableEntry<>(key,state.places()));
    }
    private Ranking sorted(List<Place> found,View v,Map.Entry<Query,List<Place>> search){
        long now=System.currentTimeMillis();
        var existing=cache;
        if(v.tab==Tab.ALL && existing!=null && existing.source==found && existing.expires>now)return existing;
        long expires=Long.MAX_VALUE;
        int pinned=0;
        boolean heat=Landmarks.on("voting"),pin=Landmarks.on("pin");
        record Row(Place e,boolean pinned,long rank) {}
        List<Row> ranked=new ArrayList<>(found.size());
        for(var e:found){
            if(!v.category.isEmpty() && !type(e).equals(v.category))continue;
            var s=HeatStore.get(e);
            boolean active=pin && s.pinned(now);
            if(active){pinned++;expires=Math.min(expires,s.until());}
            long rank=switch(v.order){
                case "oldest" -> -e.version();
                case "newest" -> e.version();
                default -> heat?s.heat():e.version();
            };
            ranked.add(new Row(e,active,rank));
        }
        ranked.sort(Comparator.comparing(Row::pinned).thenComparingLong(Row::rank).reversed());
        var result=ranked.stream().map(Row::e).toList();
        var ranking=new Ranking(search==null?found:search.getValue(),result,expires,pinned);
        if(v.tab==Tab.ALL)cache=ranking;
        if(search!=null && result.size()<=20000)searches.put(search.getKey(),ranking);
        return ranking;
    }
    private void categoryInput(Player p,List<DialogInput> inputs,String selected,boolean search){
        var types=CategoryManager.getCategories();
        if(!Landmarks.on("categories") || types.isEmpty())return;
        var options=new ArrayList<SingleOptionDialogInput.OptionEntry>();
        if(!types.containsKey(selected))selected="";
        if(search)options.add(pick("any",msg(p,"all"),selected.isEmpty()));
        String initial=selected.isEmpty() && !search?types.keySet().iterator().next():selected;
        types.forEach((id,t)->options.add(pick(id,t.formatted(),id.equals(initial))));
        inputs.add(DialogInput.singleOption("type",200,options,text(msg(p,"type"),WHITE),true));
    }
    private static Component summary(Player p,Place e){
        var w=WarpBridge.resolve(e);
        if(w==null)return Component.empty();
        var score=HeatStore.get(e);
        Component body=Component.empty();
        if(Landmarks.on("pin") && score.pinned(System.currentTimeMillis()))
            body=body.append(text(msg(p,"pinned"),GOLD)).appendNewline();
        for(Component label:labels(p,w,e.author()))body=body.append(label).appendNewline();
        return body.append(stats(p,w,score));
    }
    private void voteWait(Player p,long remaining){
        sound(p,"error");
        WarpMessages.chat(p,WarpMessages.cooldown(Landmarks.loreText(p,"vote-remaining",
                "顶踩冷却还剩 %s 秒","Vote cooldown: %s s remaining"),remaining));
    }
    private void promote(Player p,View view,Place e,String action){
        int cost=Landmarks.price(action+"-j");
        UUID id=p.getUniqueId();
        if(cost==0 || !Landmarks.on(action.equals("pin")?"pin":"voting") || !saving.add(id)){
            error(p,msg(p,"busy"));return;
        }
        var weak=new java.lang.ref.WeakReference<>(p);
        var refresh=track(id);
        store.promote(id,e,action,cost,wallet,(err,remaining)->{
            saving.remove(id);
            var player=weak.get();
            if(player!=null)later(player,()->{
                boolean current=requests.remove(id,refresh);
                if(remaining>0){voteWait(player,remaining);return;}
                if(err!=null){error(player,err);return;}
                sound(player,"success");
                WarpMessages.bar(player,text(msg(player,"done"),MINT).append(text(" · −"+cost+" J",GOLD)));
                if(current && !prompts.containsKey(id) && player.getOpenInventory().getType()==org.bukkit.event.inventory.InventoryType.CRAFTING)
                    show(player,view);
            });
        });
    }
    private void rate(Player p,Place e,int stars,View view){
        var w=WarpBridge.resolve(e);
        if(!Landmarks.on("rating") || w==null || stars<1 || stars>5 || e.owner().equals(p.getUniqueId()))return;
        var id=p.getUniqueId();
        var refresh=track(id);
        try {
            JiuJiuWarps.getThreadedQueue().submit(()->{
                if(WarpBridge.resolve(e)!=w)throw new IllegalArgumentException("坐标已变化");
                JiuJiuWarps.getDatabase().setRating(p,w,stars);
            }).whenComplete((v,err)->later(p,()->{
                boolean current=requests.remove(id,refresh);
                if(err!=null){error(p,"评分失败。");return;}
                sound(p,"success");
                WarpMessages.bar(p,text("★".repeat(stars),GOLD));
                if(current && !prompts.containsKey(id) && p.getOpenInventory().getType()==org.bukkit.event.inventory.InventoryType.CRAFTING)
                    show(p,view);
            }));
        }catch(java.util.concurrent.RejectedExecutionException busy){requests.remove(id,refresh);error(p,msg(p,"busy"));}
    }
    private void visit(Player p,Place e){
        requests.remove(p.getUniqueId());
        var warp=WarpBridge.resolve(e);
        if(warp==null || !p.hasPermission("jiujiuwarps.use")){error(p,"该传送点已失效或无权使用。");return;}
        p.closeInventory();
        warp.teleportPlayer(p);
    }
    void command(Player p,String action,String name){
        if(!allowed(p)||!WarpBridge.ready)return;
        if(action.equals("list") || action.equals("open")){open(p);return;}
        if(name.isBlank()){show(p,new View(Tab.MINE));return;}
        var w=WarpManager.getWarp(name);
        if(w==null || w.getAccess()!=com.artillexstudios.jiujiuwarps.enums.Access.PUBLIC){error(p,"未找到地标。");return;}
        Place e=WarpBridge.place(w);
        switch(action){
            case "go","warp" -> {if(Landmarks.on("command-teleport"))visit(p,e);else error(p,msg(p,"disabled"));}
            case "info" -> ask(p,new View(Tab.ALL),Action.DETAIL,e);
            default -> {
                if(!e.owner().equals(p.getUniqueId())){error(p,"只能修改自己的地标。");return;}
                ask(p,new View(Tab.MINE),action.equals("delete")?Action.DELETE:Action.EDIT,e);
            }
        }
    }
    private static ActionButton option(String token,String key,String label,int color){
        return ActionButton.create(text(label,color),null,125,
                DialogAction.customClick(Key.key("jjwarp",token+"/"+key),null));
    }
    private void ask(Player p,View view,Action action,Place e){
        requests.remove(p.getUniqueId());
        String feature=switch(action){
            case ADD -> "publish";
            case SEARCH -> "search";
            case DELETE -> "delete";
            case EDIT -> "edit";
            case PIN -> "pin";
            case UP,DOWN -> "voting";
            default -> null;
        };
        if(feature!=null && !Landmarks.on(feature)){error(p,msg(p,"disabled"));return;}
        if(action==Action.UP || action==Action.DOWN){
            long remaining=store.voteRemaining(p.getUniqueId());
            if(remaining>0){voteWait(p,remaining);return;}
        }
        String token=UUID.randomUUID().toString();
        String key=action.name().toLowerCase(Locale.ROOT);
        String title=switch(action){
            case SEARCH -> msg(p,"search");
            case ADD -> msg(p,"publish");
            case EDIT -> msg(p,"manage");
            case DELETE -> e.owner().equals(p.getUniqueId())?msg(p,"remove"):msg(p,"moderate");
            case DETAIL -> e.name();
            default -> msg(p,key)+" · "+e.name();
        };
        List<DialogInput> inputs=new ArrayList<>();
        List<DialogBody> body=new ArrayList<>();
        List<ActionButton> buttons=new ArrayList<>();
        if(action==Action.SEARCH){
            inputs.add(DialogInput.text("query",text(msg(p,"query"),WHITE)).initial(view.search).maxLength(32).build());
            categoryInput(p,inputs,view.category,true);
            if(Landmarks.on("sorting")){
                var opts=new ArrayList<SingleOptionDialogInput.OptionEntry>();
                for(String order:List.of("hot","newest","oldest"))
                    opts.add(pick(order,msg(p,order),view.order.equals(order)));
                inputs.add(DialogInput.singleOption("sort",200,opts,text(msg(p,"order"),WHITE),true));
            }
            inputs.add(DialogInput.bool("details",text(msg(p,"details"),WHITE),view.details,"true","false"));
            buttons.add(option(token,"ok",msg(p,"find"),MINT));
        }else if(action==Action.DETAIL){
            body.add(DialogBody.plainMessage(summary(p,e)));
            boolean own=e.owner().equals(p.getUniqueId());
            if(!own && Landmarks.on("rating")){
                var opts=new ArrayList<SingleOptionDialogInput.OptionEntry>();
                for(int i=5;i>=1;i--)opts.add(pick(""+i,"★".repeat(i),i==5));
                inputs.add(DialogInput.singleOption("stars",160,opts,text(msg(p,"stars"),GOLD),true));
                buttons.add(option(token,"rate",msg(p,"stars"),GOLD));
            }
            if(Landmarks.on("teleport"))buttons.add(option(token,"visit",msg(p,"travel"),MINT));
            if(!own && Landmarks.on("voting"))for(String k:List.of("up","down")){
                int amount=Landmarks.price(k+"-j");
                if(amount>0)buttons.add(option(token,k,msg(p,k)+" · "+amount+" J",k.equals("up")?MINT:0xffa4ab));
            }
        }else if(action==Action.PIN || action==Action.UP || action==Action.DOWN){
            int cost=Landmarks.price(key+"-j");
            body.add(DialogBody.plainMessage(text(action==Action.PIN?msg(p,"pininfo"):action==Action.UP?msg(p,"gain"):msg(p,"loss"),WHITE)));
            int seconds=Landmarks.voteSeconds();
            if(action!=Action.PIN && seconds>0)
                body.add(DialogBody.plainMessage(WarpMessages.cooldown(Landmarks.loreText(p,"vote-shared",
                        "顶踩共用 %s 秒冷却","Both votes share a %s s cooldown"),seconds)));
            buttons.add(option(token,"ok",msg(p,"confirm")+" "+cost+" J",GOLD));
        }else if(action==Action.DELETE){
            body.add(DialogBody.plainMessage(text(msg(p,"deltext").replace("%s",e.name()),GOLD)));
            buttons.add(option(token,"ok",title,0xff9696));
        }else{
            boolean add=action==Action.ADD;
            if(add)body.add(DialogBody.plainMessage(text(msg(p,"location"),GOLD)));
            body.add(DialogBody.plainMessage(text(coords(e)+(add?" · "+facing(e.yaw()):""),WHITE)));
            inputs.add(DialogInput.text("name",text(msg(p,"name"),WHITE)).initial(e.name()).maxLength(18).build());
            inputs.add(DialogInput.text("note",text(msg(p,"note"),WHITE)).initial(e.note()).width(180).maxLength(40)
                    .multiline(TextDialogInput.MultilineOptions.create(5,44)).build());
            categoryInput(p,inputs,add?"":type(e),false);
            body.add(DialogBody.plainMessage(text(msg(p,"rule"),GOLD).append(text("\n"+msg(p,"style"),GRAY))));
            if(add){
                buttons.add(option(token,"ok",msg(p,"post")+" · "+price+" J",MINT));
                int points=Landmarks.price("publish-u");
                if(points>0)buttons.add(option(token,"points",msg(p,"post")+" · "+points+" U",GOLD));
            }else{
                buttons.add(option(token,"ok",msg(p,"save"),MINT));
                if(Landmarks.on("pin") && Landmarks.price("pin-j")>0){
                    if(HeatStore.get(e).pinned(System.currentTimeMillis())){
                        var expiry=java.time.Instant.ofEpochMilli(HeatStore.get(e).until()).atZone(java.time.ZoneId.of("Asia/Shanghai"));
                        body.add(DialogBody.plainMessage(text(msg(p,"until")+" "+expiry.format(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")),MINT)));
                    }else buttons.add(option(token,"pin",msg(p,"pin")+" · "+Landmarks.price("pin-j")+" J",GOLD));
                }
            }
        }
        var cancel=option(token,"cancel",msg(p,"back"),GRAY);
        var dialog=Dialog.create(builder->builder.empty()
                .base(DialogBase.builder(text(title,GOLD)).canCloseWithEscape(true).pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE).body(body).inputs(inputs).build())
                .type(buttons.isEmpty()?DialogType.notice(cancel):DialogType.multiAction(buttons,cancel,Math.min(2,buttons.size()))));
        p.closeInventory();
        prompts.put(p.getUniqueId(),new Prompt(token,System.nanoTime()+180_000_000_000L,view,action,e));
        p.showDialog(dialog);
    }
    private static String clean(String value,int max){
        if(value==null || value.length()>max || value.matches("(?s).*[\\p{C}§\\p{Zl}\\p{Zp}].*"))
            throw new IllegalArgumentException("含有无效字符或内容过长。");
        return value.strip();
    }
    @EventHandler public void response(PlayerCustomClickEvent event){
        Key id=event.getIdentifier();
        if(!id.namespace().equals("jjwarp") || !(event.getCommonConnection() instanceof PlayerGameConnection conn))return;
        Player p=conn.getPlayer();
        UUID user=p.getUniqueId();
        if(id.value().startsWith(Publication.PREFIX)){
            later(p,()->{
                if(!WarpBridge.ready || !Landmarks.on("announce-publish"))return;
                Warp target=Publication.resolve(id.value());
                if(target==null){error(p,"该地标已下架或不存在。");return;}
                ask(p,new View(Tab.ALL),Action.DETAIL,WarpBridge.place(target));
            });
            return;
        }
        if(id.value().startsWith("settings/")){settings.response(p,event);return;}
        Prompt a=prompts.get(user);
        if(a==null)return;
        boolean cancel=id.value().equals(a.token+"/cancel");
        if(!id.value().startsWith(a.token+"/"))return;
        String choice=id.value().substring(a.token.length()+1);
        if(!cancel && !choice.equals("ok") && !(a.action==Action.ADD && choice.equals("points"))
                && !(a.action==Action.EDIT && choice.equals("pin"))
                && !(a.action==Action.DETAIL && Set.of("rate","visit","up","down").contains(choice)))return;
        if(!prompts.remove(user,a) || System.nanoTime()-a.expires>=0)return;
        var data=event.getDialogResponseView();
        later(p,()->{
            if(prompts.containsKey(user) || p.getOpenInventory().getType()!=org.bukkit.event.inventory.InventoryType.CRAFTING
                    && p.getOpenInventory().getType()!=org.bukkit.event.inventory.InventoryType.CREATIVE)return;
            if(cancel){sound(p,"back");show(p,a.view);return;}
            try {
                Place e=a.place;
                if(a.action!=Action.ADD && e!=null && WarpBridge.resolve(e)==null)
                    throw new IllegalArgumentException("地标已变化，请重新打开。");
                switch(a.action){
                    case SEARCH -> {
                        if(data==null)return;
                        String category=Objects.requireNonNullElse(data.getText("type"),"any");
                        String order=Objects.requireNonNullElse(data.getText("sort"),"hot");
                        show(p,new View(Tab.SEARCH,0,clean(data.getText("query"),32),
                                Landmarks.on("categories") && CategoryManager.getCategories().containsKey(category)?category:"",
                                Landmarks.on("sorting")?order:"hot",Boolean.TRUE.equals(data.getBoolean("details"))));
                    }
                    case DETAIL -> {
                        switch(choice){
                            case "visit" -> visit(p,e);
                            case "rate" -> {if(data!=null && Set.of("1","2","3","4","5").contains(Objects.toString(data.getText("stars"),"")))rate(p,e,Integer.parseInt(data.getText("stars")),a.view);}
                            case "up","down" -> {if(!user.equals(e.owner()))ask(p,a.view,choice.equals("up")?Action.UP:Action.DOWN,e);}
                        }
                    }
                    case PIN,UP,DOWN -> {
                        if(choice.equals("ok"))promote(p,a.view,e,a.action.name().toLowerCase(Locale.ROOT));
                    }
                    case DELETE -> {
                        boolean moderator=p.hasPermission("jjcoor.moderate");
                        if(!Landmarks.on("delete") || !moderator && !p.hasPermission("jiujiuwarps.delete"))return;
                        write(p,a.view,s->s.change(user,e,null,moderator,limit),text(msg(p,"deleted"),MINT),null,"j",null,e);
                    }
                    case ADD,EDIT -> {
                        boolean adding=a.action==Action.ADD;
                        if(!user.equals(e.owner()))return;
                        if(!adding && !p.hasPermission("jiujiuwarps.edit"))return;
                        if(!adding && choice.equals("pin")){ask(p,a.view,Action.PIN,e);return;}
                        if(data==null || adding && (!publishing(p) || !p.getWorld().getName().equals(e.world())
                                || p.getLocation().getBlockX()!=e.x() || p.getLocation().getBlockY()!=e.y() || p.getLocation().getBlockZ()!=e.z()))
                            throw new IllegalArgumentException("请在原位置重新发布。");
                        String name=clean(data.getText("name"),18),note=cleanNote(data.getText("note"));
                        if(name.isBlank())throw new IllegalArgumentException(msg(p,"required"));
                        Landmarks.checkName(name);
                        if(!e.visible() || !p.hasPermission("jjcoor.publish") || excluded.contains(e.world()))
                            throw new IllegalArgumentException("该坐标不能公开。");
                        boolean u=adding && choice.equals("points");
                        int amount=u?Landmarks.price("publish-u"):price;
                        if(u && amount<=0)return;
                        String type=Landmarks.on("categories")?data.getText("type"):null;
                        if(Landmarks.on("categories") && (type==null || !CategoryManager.getCategories().containsKey(type)))
                            throw new IllegalArgumentException("请选择有效类型。");
                        int max=Landmarks.limit(p,limit);
                        Place changed=e.edit(name,note,"PLAYER_HEAD",true);
                        write(p,new View(Tab.MINE),s->s.change(user,adding?null:e,changed,false,max),
                                adding?text(msg(p,"published"),MINT).append(text(" "+amount+(u?" U":" J"),GOLD)):text(msg(p,"success"),MINT),
                                adding?changed:null,u?"u":"j",type,adding?null:e);
                    }
                }
            }catch(IllegalArgumentException bad){error(p,bad.getMessage());}
        });
    }
    @EventHandler public void quit(PlayerQuitEvent e){
        UUID id=e.getPlayer().getUniqueId();
        requests.remove(id);
        settings.forget(id);
        prompts.remove(id);cooldown.remove(id);
    }
    boolean prepareUnload(){
        return !closed && store.prepareUnload(JiuJiuWarps.getThreadedQueue());
    }
    void resumeAfterVeto(){
        if(!closed)store.resumeAfterVeto(JiuJiuWarps.getThreadedQueue());
    }
    public void close(){
        closed=true;
        requests.clear();reader.shutdownNow();
        settings.close();
        cache=null;
        heads.clear();
        prompts.clear();cooldown.clear();
        store.close();
        saving.clear();
    }
}
