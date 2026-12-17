package one.oth3r.directionhud;

import city.jiujiu.lib.api.JiuJiuLibApi;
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
    private static final Key MOUSE=Key.key("jiujiu_mouse_20261118:icons");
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
    private final int limit, waitMs;
    private final float volume;
    private final String soundPrefix;
    private final Set<String> excluded;
    private volatile boolean closed;
    private record View(Tab tab,int page,String search) {
        View(Tab tab){ this(tab,0,""); }
    }
    private enum Action { SEARCH, ADD, EDIT, DELETE }
    private record Prompt(String token, long expires, View view, Action action, Place place) {}

    PlaceBoard(DirectionHUD plugin) throws IOException {
        this.plugin=plugin;
        gui=JiuJiuLibApi.require(plugin).gui(plugin);

        var cfg=plugin.getConfig();
        limit=Math.clamp(cfg.getInt("max-places",30),1,500);
        waitMs=Math.clamp(cfg.getInt("cooldown-ms",400),100,5000);
        volume=(float)Math.clamp(cfg.getDouble("volume",0.4),0,1);
        soundPrefix=cfg.getString("sound-prefix","jiujiu_mall_manage_20261124:ui.");
        excluded=Set.copyOf(cfg.getStringList("blocked-worlds"));
        store=new SharedPlaces(Path.of(DirectionHUD.getData().getDataDirectory(),"shared-places.json"),plugin.getLogger());
        settings=new CoordinateSettings(this,gui,plugin);
        plugin.getServer().getPluginManager().registerEvents(this,plugin);
        for(Player online:Bukkit.getOnlinePlayers())captureLater(online);
    }
    @EventHandler public void joined(PlayerJoinEvent event){captureLater(event.getPlayer());}
    private void captureLater(Player player){
        player.getScheduler().runDelayed(plugin,task->{
            if(!closed && player.isOnline())capture(player);
        },null,20L);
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
    void error(Player p,String s){ sound(p,"error"); p.sendMessage(text(s,0xFFA4AB)); }
    private boolean allowed(Player p){
        return !closed && plugin.isEnabled() && p.isOnline() && PlayerLoops.ready(p)
                && p.hasPermission("directionhud.destination") && p.hasPermission("jjcoor.board");
    }
    private boolean publishing(Player p){
        return p.hasPermission("jjcoor.publish") && !excluded.contains(p.getWorld().getName());
    }
    void later(Player p,Runnable action){
        if(!closed && plugin.isEnabled())p.getScheduler().run(plugin,t->{
            if(allowed(p))action.run();
        },null);
    }
    void settings(Player p,String page){
        if(!allowed(p)){error(p,"暂时无法使用坐标设置。");return;}
        prompts.remove(p.getUniqueId());
        settings.start(p,page,()->open(p));
    }
    void open(Player p){
        if(!allowed(p)){error(p,"暂时无法使用坐标分享。");return;}
        if(!p.hasResourcePack()){settings.start(p,"settings",()->p.closeInventory());return;}
        show(p,new View(Tab.ALL));
    }

    private static char glyph(int index){return (char)(0xe100+index);}
    static Component menuTitle(Tab tab,int page,int pages){
        // Inventory titles default to dark gray, which tints the entire bitmap.
        return Component.text(title(tab,page,pages),TextColor.color(0xFFFFFF)).font(FONT);
    }

    static String title(Tab tab,int page,int pages){
        StringBuilder b=new StringBuilder().append(glyph(32));
        for(int row:new int[]{0,2+tab.ordinal()*2,10,12}){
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

    private void show(Player p,View request){
        UUID user=p.getUniqueId();
        settings.forget(user);
        prompts.remove(user);
        capture(p);
        State state=store.read();
        List<Place> entries=state.find(user,request.tab,request.search);
        int count=Math.max(1,(entries.size()+27)/28);
        int page=Math.clamp(request.page,0,count-1);
        View view=new View(request.tab,page,request.search);
        GuiWindow w=gui.create(menuTitle(view.tab,page,count),6)
                .cancelClicks(true).acceptedClicks(Set.of(ClickType.LEFT,ClickType.RIGHT,ClickType.SHIFT_RIGHT));
        button(w,0,2,"select",()->show(p,new View(Tab.ALL)));
        button(w,3,4,"select",()->show(p,new View(Tab.MINE)));
        button(w,5,6,"select",()->show(p,new View(Tab.STARS)));
        button(w,7,8,"click",()->ask(p,view,Action.SEARCH,null));
        button(w,45,46,"back",()->{p.closeInventory();p.performCommand("jjmenu");});
        if(page>0)button(w,47,47,"page",()->show(p,new View(view.tab,page-1,view.search)));
        if(page+1<count)button(w,51,51,"page",()->show(p,new View(view.tab,page+1,view.search)));
        button(w,52,53,"select",()->settings.start(p,"settings",()->show(p,view)));
        button(w,48,50,null,()->{
            if(!publishing(p) || !Dimension.checkValid(p.getWorld().getName())){error(p,"当前位置不能发布。");return;}
            var loc=p.getLocation();
            Place draft=new Place(UUID.randomUUID(),user,p.getName(),"","",
                    "PLAYER_HEAD",
                    p.getWorld().getName(),loc.getBlockX(),loc.getBlockY(),loc.getBlockZ(),true,1);
            sound(p,"click");
            ask(p,view,Action.ADD,draft);
        });
        for(int i=0;i<28 && page*28+i<entries.size();i++){
            Place entry=entries.get(page*28+i);
            int slot=10+(i/7)*9+i%7;
            boolean starred=state.starred(user,entry.id());
            w.item(slot,icon(p,entry,starred,view.tab)).click(slot,c->click(c,view,entry,starred));
        }
        w.open(p);
        if(entries.isEmpty() && view.tab==Tab.SEARCH)p.sendMessage(text("没有匹配的坐标。",GRAY));
    }

    private static String world(Place e){
        String name=Dimension.getName(e.world());
        return "unknown".equals(name)?e.world():name;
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
    static String bearing(double dx,double dy,double dz){
        if(dx==0 && dz==0)return dy==0?"当前位置":dy>0?"正上方":"正下方";
        return compass(Math.toDegrees(Math.atan2(dx,-dz)))+"方向";
    }
    private static Component mouse(boolean right,String what){
        return text(right?"\ue001":"\ue000",0xffffff).font(MOUSE).append(text(" "+what,WHITE).font(Key.key("minecraft:default")));
    }
    static Component placeName(Place e){
        return Component.empty().append(text(e.name(),0xffffff).decorate(TextDecoration.BOLD))
                .append(text("   "+(e.visible()?e.author():"仅自己"),GRAY).decoration(TextDecoration.BOLD,false));
    }
    static Component description(Place e){
        return text(e.note(),0xffffff).decoration(TextDecoration.BOLD,false);
    }
    enum Operation { NAVIGATE, FAVORITE, EDIT, CONFIRM_DELETE, NONE }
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
            case LEFT -> Operation.NAVIGATE;
            case RIGHT -> Operation.FAVORITE;
            case SHIFT_RIGHT -> !own && moderator ? Operation.CONFIRM_DELETE : Operation.NONE;
            default -> Operation.NONE;
        };
    }
    private ItemStack icon(Player p,Place e,boolean starred,Tab tab){
        ItemStack item=new ItemStack(Material.PLAYER_HEAD);
        var head=heads.get(e.owner());
        if(head==null)head=ResolvableProfile.resolvableProfile().uuid(e.owner()).build();
        item.setData(DataComponentTypes.PROFILE,head);
        var here=p.getLocation();
        String range="";
        if(here.getWorld().getName().equals(e.world())){
            double dx=e.x()-here.getBlockX(),dy=e.y()-here.getBlockY(),dz=e.z()-here.getBlockZ();
            range="   "+bearing(dx,dy,dz)+" · "+Math.round(Math.sqrt(dx*dx+dy*dy+dz*dz))+" 格";
        }
        List<Component> lines=new ArrayList<>();
        if(!e.note().isEmpty())lines.add(description(e));
        lines.add(text(world(e)+range,MINT));
        lines.add(text(coords(e),WHITE));
        if(tab==Tab.MINE){
            lines.add(mouse(false,"编辑").appendSpace().append(mouse(true,"删除")));
        }else{
            lines.add(mouse(false,"导航").appendSpace().append(mouse(true,starred?"取消收藏":"收藏")));
            if(!e.owner().equals(p.getUniqueId()) && p.hasPermission("jjcoor.moderate"))
                lines.add(text("Shift + 右键下架",GRAY));
        }
        item.editMeta(m->{
            m.displayName(placeName(e));
            m.lore(lines);
            m.addItemFlags(org.bukkit.inventory.ItemFlag.values());
        });
        return item;
    }
    private void click(GuiClick c,View view,Place place,boolean starred){
        Player p=c.player();
        if(!allowed(p))return;
        UUID user=p.getUniqueId();
        if(!store.read().places().contains(place)){
            error(p,"坐标已变化，请重新选择。");
            show(p,view);return;
        }
        boolean own=user.equals(place.owner());
        switch(operation(view.tab,c.type(),own,c.type()==ClickType.SHIFT_RIGHT && p.hasPermission("jjcoor.moderate"))){
            case NAVIGATE -> {
                if(!Dimension.checkValid(place.world())){error(p,"目标世界不可用。");return;}
                p.closeInventory();
                DPlayer player=new DPlayer(p);
                Dest target=new Dest(place.x(),place.y(),place.z(),place.world(),place.name(),"#A2E4DD");
                boolean success=Destination.dest.trySet(player,target,false);
                sound(p,success?"success":"error");
            }
            case FAVORITE -> {
                if(place.visible())write(p,view,s->s.star(user,place,!starred),starred?"已取消收藏":"已收藏");
            }
            case EDIT -> ask(p,view,Action.EDIT,place);
            case CONFIRM_DELETE -> ask(p,view,Action.DELETE,place);
            case NONE -> {}
        }
    }
    private void write(Player p,View view,UnaryOperator<State> change,String feedback){
        UUID id=p.getUniqueId();
        long now=System.nanoTime();
        if(now-cooldown.getOrDefault(id,now-6_000_000_000L)<waitMs*1_000_000L || !saving.add(id)){
            error(p,"操作太快，请稍后再试。");return;
        }
        cooldown.put(id,now);
        var before=p.getOpenInventory().getTopInventory();
        var session=new java.lang.ref.WeakReference<>(p);
        var screen=new java.lang.ref.WeakReference<>(before);
        store.submit(change,err->{
            saving.remove(id);
            Player viewer=session.get();
            if(viewer!=null)later(viewer,()->{
                if(err!=null){error(viewer,err);return;}
                sound(viewer,"success");
                viewer.sendActionBar(text(feedback,MINT));
                if(screen.get()==viewer.getOpenInventory().getTopInventory() && !prompts.containsKey(id))
                    show(viewer,view);
            });
        });
    }
    private static ActionButton option(String token,String key,String label,int color){
        return ActionButton.create(text(label,color),null,125,
                DialogAction.customClick(Key.key("jjcoor",token+"/"+key),null));
    }
    private void ask(Player p,View view,Action action,Place e){
        String token=UUID.randomUUID().toString();
        String title=switch(action){
            case SEARCH -> "搜索坐标";
            case ADD -> "发布坐标";
            case EDIT -> "编辑坐标";
            case DELETE -> e.owner().equals(p.getUniqueId())?"删除坐标":"下架坐标";
        };
        List<DialogInput> inputs=new ArrayList<>();
        List<DialogBody> body=new ArrayList<>();
        if(action==Action.SEARCH){
            inputs.add(DialogInput.text("query",text("地点或玩家名",WHITE)).initial(view.search).maxLength(32).build());
        }else{
            if(action==Action.ADD)body.add(DialogBody.plainMessage(text("将当前位置设为坐标",GOLD)));
            body.add(DialogBody.plainMessage(text("世界："+world(e),MINT)));
            body.add(DialogBody.plainMessage(text("坐标："+coords(e),WHITE)));
            if(action==Action.ADD)body.add(DialogBody.plainMessage(text("朝向："+facing(p.getLocation().getYaw()),MINT)));
            if(action==Action.DELETE){
                body.add(DialogBody.plainMessage(text("确认移除「"+e.name()+"」及相关收藏？",GOLD)));
            }else{
                inputs.add(DialogInput.text("name",text("名称",WHITE)).initial(e.name()).maxLength(18).build());
                inputs.add(DialogInput.text("note",text("简介（选填）",WHITE)).initial(e.note()).maxLength(40).build());
                body.add(DialogBody.plainMessage(text("名称和简介统一为白色，名称加粗，不支持颜色码。",GRAY)));
                inputs.add(DialogInput.bool("visible",text("公开给全服玩家",WHITE),e.visible(),"true","false"));
            }
        }
        var submit=option(token,"ok",action==Action.DELETE?title:action==Action.SEARCH?"搜索":action==Action.ADD?"确认发布":"保存",action==Action.DELETE?0xff9696:MINT);
        var cancel=option(token,"cancel","取消",GRAY);
        var dialog=Dialog.create(builder->builder.empty()
                .base(DialogBase.builder(text(title,GOLD)).canCloseWithEscape(true).pause(false)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE).body(body).inputs(inputs).build())
                .type(DialogType.confirmation(submit,cancel)));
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
        if(!id.namespace().equals("jjcoor") || !(event.getCommonConnection() instanceof PlayerGameConnection conn))return;
        Player p=conn.getPlayer();
        UUID user=p.getUniqueId();
        if(id.value().startsWith("settings/")){settings.response(p,event);return;}
        Prompt a=prompts.get(user);
        if(a==null)return;
        boolean cancel=id.value().equals(a.token+"/cancel");
        if(!cancel && !id.value().equals(a.token+"/ok"))return;
        if(!prompts.remove(user,a) || System.nanoTime()-a.expires>=0)return;
        var data=event.getDialogResponseView();
        later(p,()->{
            if(prompts.containsKey(user) || p.getOpenInventory().getType()!=org.bukkit.event.inventory.InventoryType.CRAFTING
                    && p.getOpenInventory().getType()!=org.bukkit.event.inventory.InventoryType.CREATIVE)return;
            if(cancel){sound(p,"back");show(p,a.view);return;}
            try {
                Place e=a.place;
                switch(a.action){
                    case SEARCH -> show(p,new View(Tab.SEARCH,0,clean(data==null?null:data.getText("query"),32)));
                    case DELETE -> {
                        boolean moderator=p.hasPermission("jjcoor.moderate");
                        write(p,a.view,s->s.change(user,e,null,moderator,limit),"已移除坐标");
                    }
                    case ADD,EDIT -> {
                        boolean adding=a.action==Action.ADD;
                        if(data==null || !user.equals(e.owner()) || (adding && (!publishing(p) ||
                                !p.getWorld().getName().equals(e.world()))))throw new IllegalArgumentException("请在原位置重新发布。");
                        String name=clean(data.getText("name"),18),note=clean(data.getText("note"),40);
                        Boolean visible=data.getBoolean("visible");
                        if (visible==null && Set.of("true","false").contains(Objects.toString(data.getText("visible"),"")))
                            visible=Boolean.valueOf(data.getText("visible"));
                        if(name.isBlank() || visible==null)
                            throw new IllegalArgumentException("请填写坐标名称。");
                        if(visible && (!p.hasPermission("jjcoor.publish") || excluded.contains(e.world())))
                            throw new IllegalArgumentException("该坐标不能公开。");
                        Place changed=e.edit(name,note,"PLAYER_HEAD",visible);
                        write(p,new View(Tab.MINE),s->s.change(user,adding?null:e,changed,false,limit),
                                visible?"已公开坐标":"已保存为私人坐标");
                    }
                }
            }catch(IllegalArgumentException bad){error(p,bad.getMessage());}
        });
    }
    @EventHandler public void quit(PlayerQuitEvent e){
        UUID id=e.getPlayer().getUniqueId();
        settings.forget(id);
        prompts.remove(id);cooldown.remove(id);
    }
    public void close(){
        closed=true;
        settings.close();
        heads.clear();
        prompts.clear();cooldown.clear();
        store.close();
        saving.clear();
    }
}

