package one.oth3r.directionhud;

import city.jiujiu.lib.gui.*;
import io.papermc.paper.dialog.*;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.*;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import one.oth3r.directionhud.common.*;
import one.oth3r.directionhud.common.Destination.saved.DestEntry;
import one.oth3r.directionhud.common.files.FileData;
import one.oth3r.directionhud.common.files.dimension.Dimension;
import one.oth3r.directionhud.common.hud.Hud;
import one.oth3r.directionhud.common.hud.module.*;
import one.oth3r.directionhud.common.hud.module.Module;
import one.oth3r.directionhud.common.utils.*;
import one.oth3r.directionhud.utils.DPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.*;
import static one.oth3r.directionhud.PlaceBoard.text;

final class CoordinateSettings {
    private static final int GOLD=0xffde99,MINT=0xa2e4dd,WHITE=0xe2f0ff,RED=0xffabab;
    private final PlaceBoard board;
    private final GuiService gui;
    private record Pending(String token,long expires,List<Consumer<DialogResponseView>> actions){}
    private final Map<UUID,Pending> pending=new ConcurrentHashMap<>();
    private final io.papermc.paper.threadedregions.scheduler.ScheduledTask cleanup;
    CoordinateSettings(PlaceBoard b,GuiService g,DirectionHUD plugin){
        board=b;gui=g;
        cleanup=org.bukkit.Bukkit.getAsyncScheduler().runAtFixedRate(plugin,task->{
            long now=System.nanoTime();
            pending.values().removeIf(menu->now-menu.expires>=0);
        },30,30,java.util.concurrent.TimeUnit.SECONDS);
    }
    void forget(UUID id){pending.remove(id);}
    void close(){cleanup.cancel();pending.clear();}
    void response(Player p,PlayerCustomClickEvent event){
        UUID id=p.getUniqueId();
        Pending menu=pending.get(id);
        String[] path=event.getIdentifier().value().split("/");
        if(menu==null || path.length!=3 || !menu.token.equals(path[1]) || !path[2].matches("[0-9]{1,3}"))return;
        int i=Integer.parseInt(path[2]);
        if(i>=menu.actions.size() || !pending.remove(id,menu))return;
        var data=event.getDialogResponseView();
        board.later(p,()->{
            InventoryType type=p.getOpenInventory().getType();
            if(pending.containsKey(id) || type!=InventoryType.CRAFTING && type!=InventoryType.CREATIVE)return;
            if(System.nanoTime()-menu.expires>=0){board.error(p,"设置已过期，请重新打开。");return;}
            try{menu.actions.get(i).accept(data);}
            catch(IllegalArgumentException ex){board.error(p,Objects.requireNonNullElse(ex.getMessage(),"输入无效。"));}
        });
    }
    void start(Player p,String page,Runnable back){
        forget(p.getUniqueId());
        Session s=new Session(p,back);
        try {
            switch(page){
            case "hud" -> s.hud();
            case "modules" -> s.modules(0);
            case "color" -> s.colors();
            case "dest" -> s.dest();
            case "saved" -> s.saved(false,0);
            case "global" -> s.saved(true,0);
            case "lastdeath" -> s.deaths(0);
            case "navigation" -> s.navigation();
            case "inbox" -> s.inbox(0);
            case "preset" -> s.presets(0);
            default -> s.home();
            }
        }catch(IllegalArgumentException ex){board.error(p,ex.getMessage());}
    }
    static Component title(int page,List<Module> modules,boolean admin){
        StringBuilder b=new StringBuilder("\ue120");
        for(int n:new int[]{0xe140+page*4,0xe142+page*4,0xe10c})
            b.append((char)n).append('\ue121').append((char)(n+1)).append('\ue122');
        if(page==0 && admin)b.append("\ue151\ue156");
        if(page==3){
            for(int i=0;i<modules.size();i++){
                if(i%3==0)b.append('\ue150');
                b.append((char)(0xe160+i/3*10+modules.get(i).ordinal())).append('\ue152');
                if(i%3==2)b.append('\ue153');
            }
        }
        return Component.text(b.toString(),TextColor.color(0xffffff)).font(Key.key("jj_coords_261218_c19936a:menu"));
    }
    private record Choice(String title,Runnable run){}
    private record Field(String label,String value,int length){}
    private static Choice opt(String label,Runnable action){return new Choice(label,action);}
    private static String toggle(boolean b){return b?"开启":"关闭";}
    private static void require(boolean ok){if(!ok)throw new IllegalArgumentException("此功能不可用或权限已变化。");}
    private static int number(String s,int min,int max){
        try{int i=Integer.parseInt(s);if(i>=min && i<=max)return i;}catch(NumberFormatException ignored){}
        throw new IllegalArgumentException("请输入 "+min+" 至 "+max+" 的整数。");
    }
    private static String hex(String color){
        if(!color.matches("#?[0-9A-Fa-f]{6}"))throw new IllegalArgumentException("请输入六位色值，例如 #88DDCC。");
        return color.startsWith("#")?color:"#"+color;
    }
    private final class Session {
        final Player p;
        final DPlayer d;
        final Runnable exit;
        Session(Player p,Runnable exit){this.p=p;this.d=new DPlayer(p);this.exit=exit;}
        private final class Panel {
            final String token=UUID.randomUUID().toString();
            final List<Consumer<DialogResponseView>> actions=new ArrayList<>();
            ActionButton button(String name,int color,Consumer<DialogResponseView> fn){
                int index=actions.size();
                actions.add(fn);
                return ActionButton.create(text(name,color),null,145,
                        DialogAction.customClick(Key.key("jjcoor","settings/"+token+"/"+index),null));
            }
            void show(String title,String detail,List<DialogInput> inputs,List<ActionButton> buttons,Runnable back){
                var cancel=button(inputs.isEmpty()?"返回":"取消",WHITE,v->{board.sound(p,"back");back.run();});
                var dialog=Dialog.create(builder->builder.empty().base(DialogBase.builder(text(title,GOLD))
                        .canCloseWithEscape(true).pause(false).afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(detail.isEmpty()?List.of():List.of(DialogBody.plainMessage(text(detail,WHITE))))
                        .inputs(inputs).build()).type(DialogType.multiAction(buttons,cancel,buttons.size()==1?1:2)));
                p.closeInventory();
                UUID user=p.getUniqueId();
                pending.put(user,new Pending(token,System.nanoTime()+180_000_000_000L,List.copyOf(actions)));
                p.showDialog(dialog);
            }
        }
        void menu(String title,String info,Runnable back,Choice... choices){
            Panel panel=new Panel();
            List<ActionButton> actions=new ArrayList<>();
            for(Choice c:choices)actions.add(panel.button(c.title,c.title.startsWith("删除")?RED:MINT,v->{
                board.sound(p,"click");c.run.run();
            }));
            if(actions.isEmpty()){
                var ok=panel.button("知道了",MINT,v->back.run());
                panel.show(title,info,List.of(),List.of(ok),back);return;
            }
            panel.show(title,info,List.of(),actions,back);
        }
        void page(String title,List<Choice> entries,int page,IntConsumer open,Runnable back,Choice... extra){
            int last=Math.max(0,(entries.size()-1)/8);
            int n=Math.clamp(page,0,last);
            var shown=new ArrayList<>(entries.subList(n*8,Math.min(n*8+8,entries.size())));
            Collections.addAll(shown,extra);
            if(n>0)shown.add(opt("上一页",()->open.accept(n-1)));
            if(n<last)shown.add(opt("下一页",()->open.accept(n+1)));
            menu(title,entries.isEmpty()?"暂无记录":(n+1)+" / "+(last+1),back,shown.toArray(Choice[]::new));
        }
        void form(String title,Runnable back,Consumer<String[]> save,Field... fields){
            Panel panel=new Panel();
            List<DialogInput> inputs=new ArrayList<>();
            for(int i=0;i<fields.length;i++){
                Field f=fields[i];
                inputs.add(DialogInput.text("v"+i,text(f.label,WHITE)).initial(f.value).maxLength(f.length).build());
            }
            var ok=panel.button("确认",MINT,data->{
                require(data!=null);
                String[] values=new String[fields.length];
                for(int i=0;i<fields.length;i++){
                    String value=Objects.toString(data.getText("v"+i),"").strip();
                    if(value.isBlank() || value.length()>fields[i].length || value.matches("(?s).*[\\p{C}§\\p{Zl}\\p{Zp}].*"))
                        throw new IllegalArgumentException("请正确填写"+fields[i].label+"。");
                    values[i]=value;
                }
                save.accept(values);
            });
            panel.show(title,"",inputs,List.of(ok),back);
        }
        void input(String label,String value,Runnable back,Consumer<String> save){
            int max=label.endsWith("名称")?Helper.MAX_NAME:32;
            form(label,back,v->save.accept(v[0]),new Field(label,value,max));
        }
        void confirm(String question,Runnable back,Runnable action){
            menu("请确认",question,back,opt("确认",action));
        }
        GuiWindow frame(int page,List<Module> mods,Runnable back){
            forget(p.getUniqueId());
            var w=gui.create(title(page,mods,Helper.checkEnabled(d).reload()),6)
                    .cancelClicks(true).acceptedClicks(Set.of(ClickType.LEFT));
            board.button(w,48,50,"back",back);
            return w;
        }
        void bind(GuiWindow w,int start,int width,Runnable run){
            board.button(w,start,start+width-1,"click",()->{
                try{run.run();}catch(IllegalArgumentException e){board.error(p,e.getMessage());}
            });
        }
        void home(){
            List<Choice> entries=new ArrayList<>(List.of(opt("信息栏",this::hud),opt("目的地",this::dest),
                    opt("收件箱",()->inbox(0)),opt("颜色预设",()->presets(0))));
            if(Helper.checkEnabled(d).reload())entries.add(opt("重载配置",()->confirm("重新加载坐标插件配置？",this::home,()->{
                require(Helper.checkEnabled(d).reload());DHud.reload(d);home();
            })));
            if(!p.hasResourcePack()){menu("坐标设置","",()->p.closeInventory(),entries.toArray(Choice[]::new));return;}
            var w=frame(0,List.of(),exit);
            for(int i=0;i<entries.size();i++)bind(w,new int[]{9,14,27,32,39}[i],i==4?3:4,entries.get(i).run);
            w.open(p);
        }
        void hud(){
            require(Helper.checkEnabled(d).hud());
            var cfg=d.getPData().getHud().getSetting();
            List<Choice> options=List.of(
                opt("信息栏："+toggle(cfg.getState()),()->hudChange(Hud.Setting.state,cfg.getState()?"off":"on",this::hud)),
                opt("显示位置",()->menu("显示位置",cfg.getType().equals("bossbar")?"当前：顶部":"当前：快捷栏上方",this::hud,
                        opt("顶部",()->hudChange(Hud.Setting.type,"bossbar",this::hud)),
                        opt("快捷栏上方",()->hudChange(Hud.Setting.type,"actionbar",this::hud)))),
                opt("样式",this::style),opt("模块管理",()->modules(0)),opt("颜色设置",this::colors),
                opt("恢复默认",()->confirm("恢复信息栏显示设置？",this::hud,()->{
                    require(Helper.checkEnabled(d).hud());Hud.settings.reset(d,Hud.Setting.none,false);hud();
                })));
            if(!p.hasResourcePack()){menu("信息栏","",this::home,options.toArray(Choice[]::new));return;}
            var w=frame(1,List.of(),this::home);
            for(int i=0;i<6;i++)bind(w,new int[]{9,12,15,27,32,37}[i],i<3?3:i==5?7:4,options.get(i).run);
            w.open(p);
        }
        void hudChange(Hud.Setting key,String value,Runnable next){
            require(Helper.checkEnabled(d).hud());Hud.settings.change(d,key,value,false);next.run();
        }
        void style(){
            var bar=d.getPData().getHud().getSetting().getBossbar();
            List<Choice> all=new ArrayList<>();
            String[] labels={"粉色","蓝色","红色","绿色","黄色","紫色","白色"};
            for(var c:Hud.Setting.BarColor.values())all.add(opt((bar.getColor().equals(c.name())?"✓ ":"")+labels[c.ordinal()],
                    ()->hudChange(Hud.Setting.bossbar__color,c.name(),this::style)));
            all.add(opt("距离进度："+toggle(bar.getDistance()),()->hudChange(Hud.Setting.bossbar__distance,bar.getDistance()?"off":"on",this::style)));
            all.add(opt("距离上限："+bar.getDistanceMax(),()->input("距离上限",bar.getDistanceMax().toString(),this::style,
                    v->hudChange(Hud.Setting.bossbar__distance_max,""+number(v,0,30000000),this::style))));
            menu("顶部信息栏样式","仅在顶部显示时生效",this::hud,all.toArray(Choice[]::new));
        }
        void colors(){
            require(Helper.checkEnabled(d).hud());
            menu("信息栏颜色","",this::hud,opt("主色",()->color(true)),opt("辅助色",()->color(false)),
                    opt("恢复默认",()->confirm("重置信息栏颜色？",this::colors,()->{
                        require(Helper.checkEnabled(d).hud());Hud.color.reset(d,null,"all",false);colors();
                    })));
        }
        void palette(Runnable back,Consumer<String> apply){
            List<Choice> choices=new ArrayList<>();
            String[] names={"白色","薄荷","青色","蓝色","紫色","粉色","红色","金色","绿色","灰色"};
            String[] values={"#FFFFFF","#A2E4DD","#55FFFF","#5599FF","#BB88FF","#FF99CC","#FF6666","#FFCC66","#55FF55","#AAAAAA"};
            for(int i=0;i<names.length;i++){
                String value=values[i];choices.add(opt(names[i],()->apply.accept(value)));
            }
            choices.add(opt("自定义色值",()->input("颜色 #RRGGBB","#",back,v->apply.accept(hex(v)))));
            if(Helper.checkEnabled(d).customPresets())choices.add(opt("我的预设",()->choosePreset(0,back,apply)));
            menu("选择颜色","",back,choices.toArray(Choice[]::new));
        }
        void choosePreset(int n,Runnable back,Consumer<String> apply){
            page("我的预设",d.getPData().getColorPresets().stream().map(c->opt(c.name(),()->apply.accept(c.color()))).toList(),
                    n,i->choosePreset(i,back,apply),back);
        }
        void color(boolean primary){
            String key=primary?"primary":"secondary";
            var c=Hud.color.getEntry(d,primary?1:2);
            Runnable again=()->color(primary);
            List<Choice> opts=new ArrayList<>();
            opts.add(opt("更换颜色",()->palette(again,v->{require(Helper.checkEnabled(d).hud());Hud.color.setColor(d,null,key,v,false);again.run();})));
            for(var t:List.of(Hud.color.ColorToggle.bold,Hud.color.ColorToggle.italics,Hud.color.ColorToggle.rainbow)){
                boolean on=t==Hud.color.ColorToggle.bold?c.getBold():t==Hud.color.ColorToggle.italics?c.getItalics():c.getRainbow();
                opts.add(opt(new String[]{"粗体","斜体","彩虹"}[t.ordinal()]+"："+toggle(on),()->{
                    require(Helper.checkEnabled(d).hud());Hud.color.setToggle(d,null,key,t,!on,false);again.run();
                }));
            }
            menu(primary?"主色":"辅助色",c.getColor(),this::colors,opts.toArray(Choice[]::new));
        }
        void presets(int n){
            require(Helper.checkEnabled(d).customPresets());
            Runnable again=()->presets(n);
            List<Choice> list=new ArrayList<>();
            for(var entry:d.getPData().getColorPresets()){
                String name=entry.name();
                list.add(opt(name,()->menu(name,entry.color(),again,
                    opt("改名",()->input("预设名称",name,again,v->{DHud.preset.custom.rename(d,name,v,false);again.run();})),
                    opt("更换颜色",()->palette(again,v->{DHud.preset.custom.setColor(d,null,name,v,false);again.run();})),
                    opt("删除预设",()->confirm("删除「"+name+"」？",again,()->{
                        require(d.getPData().getColorPresets().contains(entry));DHud.preset.custom.delete(d,name,false);again.run();
                    })))));
            }
            page("颜色预设",list,n,this::presets,this::home,opt("新增预设",()->input("预设名称","",again,name->
                    palette(again,v->{DHud.preset.custom.save(d,name,v,false);again.run();}))));
        }
        void modules(int page){
            require(Helper.checkEnabled(d).hud());
            List<Module> all=ModuleManager.State.getEnabled(d).stream().map(BaseModule::getModuleType).filter(m->m!=Module.UNKNOWN).toList();
            Runnable disabled=()->{
                List<Choice> choices=new ArrayList<>();
                for(var mod:ModuleManager.State.getDisabled(d)){
                    var m=mod.getModuleType();
                    choices.add(opt("启用 "+m.displayName(),()->moduleResult(()->ModuleManager.State.enable(d,m,null))));
                }
                menu("已停用模块",choices.isEmpty()?"全部模块已启用":"",()->modules(0),choices.toArray(Choice[]::new));
            };
            Runnable reset=()->confirm("恢复所有模块的顺序和设置？",()->modules(0),()->moduleResult(()->ModuleManager.Reset.resetEverything(d)));
            int start=page==1 && all.size()>6?6:0;
            var visible=all.subList(start,Math.min(all.size(),start+6));
            if(!p.hasResourcePack()){
                page("模块管理",all.stream().map(m->opt(m.displayName(),()->module(m))).toList(),page,this::modules,this::hud,
                        opt("已停用模块",disabled),opt("恢复默认",reset));return;
            }
            var w=frame(3,visible,this::hud);
            for(int i=0;i<visible.size();i++){
                Module m=visible.get(i);bind(w,9+i*3,3,()->module(m));
            }
            if(all.size()>6){
                int slot=start==0?25:19;
                var arrow=new org.bukkit.inventory.ItemStack(org.bukkit.Material.ARROW);
                arrow.editMeta(meta->meta.displayName(text(start==0?"下一页":"上一页",MINT)));
                w.item(slot,arrow).click(slot,c->{board.sound(p,"page");modules(start==0?1:0);});
            }
            bind(w,36,4,disabled);bind(w,41,4,reset);
            w.open(p);
        }
        void moduleResult(Supplier<ActionResult> change){
            require(Helper.checkEnabled(d).hud());
            ActionResult r=change.get();
            if(!r.success())d.sendMessage(r.getChatMessage());
            else d.updateHUD();
            modules(0);
        }
        void module(Module m){
            require(Helper.checkEnabled(d).hud());
            BaseModule b=d.getPData().getHud().getModule(m);
            require(b!=null && b.isEnabled());
            Runnable back=()->modules(b.getOrder()>6?1:0);
            List<Choice> list=new ArrayList<>();
            list.add(opt("向前移动",()->moduleResult(()->ModuleManager.Order.move(d,m,b.getOrder()-1))));
            list.add(opt("向后移动",()->moduleResult(()->ModuleManager.Order.move(d,m,b.getOrder()+1))));
            list.add(opt("指定顺序",()->input("显示顺序",""+b.getOrder(),back,v->moduleResult(()->ModuleManager.Order.move(d,m,number(v,1,10))))));
            list.add(opt("停用",()->moduleResult(()->ModuleManager.State.disable(d,m))));
            for(var setting:b.getOrderedSettings()){
                String id=setting.getId();
                Object value=setting.getValue();
                Consumer<String> update=v->moduleResult(()->ModuleManager.Setting.setSetting(d,m,id,v));
                String name=switch(id){
                    case "tracking_hybrid" -> "混合追踪";
                    case "tracking_target","light_target" -> "目标";
                    case "tracking_show-elevation" -> "高度差";
                    case "time_24hr" -> "24 小时制";
                    case "speed_2d-calculation" -> "水平速度";
                    case "speed_display-pattern" -> "数字格式";
                    case "destination_show-name" -> "显示名称";
                    case "coordinates_xyz-display" -> "显示高度";
                    default -> "显示方式";
                };
                if(value instanceof Boolean flag)list.add(opt(name+"："+toggle(flag),()->update.accept(flag?"off":"on")));
                else if(value instanceof Enum<?> en){
                    var values=en.getDeclaringClass().getEnumConstants();
                    list.add(opt(name+"："+enumLabel(en.name()),()->update.accept(values[(en.ordinal()+1)%values.length].name())));
                }else list.add(opt(name,()->input("数字格式，例如 0.00",""+value,back,v->{
                    require(v.matches("[#0]{1,8}([.][#0]{1,6})?"));update.accept(v);
                })));
            }
            list.add(opt("恢复默认",()->confirm("重置此模块？",back,()->moduleResult(()->ModuleManager.Reset.resetModule(d,m)))));
            menu(m.displayName(),"显示顺序："+b.getOrder(),back,list.toArray(Choice[]::new));
        }
        String enumLabel(String key){
            return switch(key){
                case "yaw" -> "水平";case "pitch" -> "俯仰";case "both" -> "全部";
                case "player" -> "玩家";case "dest" -> "目的地";case "simple" -> "简洁";case "compact" -> "紧凑";
                case "eye" -> "视线";case "below" -> "脚下";case "sky" -> "天空";case "block" -> "方块";
                default -> "默认";
            };
        }
        void dest(){
            require(Helper.checkEnabled(d).destination());
            var options=List.of(
                opt("设置目标",()->location("设置目标",d.getLoc(),this::dest,v->navigate(new Dest(v,null,null),false))),
                opt("停止导航",()->{Destination.dest.clear(d,1);dest();}),
                opt("已存地点",()->saved(!Helper.checkEnabled(d).saving(),0)),
                opt("新增地点",()->add(d.getLoc(),this::dest)),
                opt("死亡记录",()->deaths(0)),opt("导航设置",this::navigation),
                opt("发送坐标",()->send(new Dest(d,null,null),this::dest)),opt("追踪玩家",this::track));
            if(!p.hasResourcePack()){menu("目的地","",this::home,options.toArray(Choice[]::new));return;}
            var w=frame(2,List.of(),this::home);
            for(int i=0;i<8;i++)bind(w,i/2*9+i%2*5,4,options.get(i).run);
            w.open(p);
        }
        void location(String title,Loc initial,Runnable back,Consumer<Loc> accept){
            String current=initial.getDimension();
            List<String> worlds=new ArrayList<>(Dimension.getAllIDs());
            if(worlds.remove(current))worlds.addFirst(current);
            List<Choice> choices=new ArrayList<>();
            for(String world:worlds)choices.add(opt(Dimension.getName(world),()->form(title+" · "+Dimension.getName(world),back,v->{
                require(Dimension.checkValid(world));
                accept.accept(new Loc(number(v[0],-30000000,30000000),number(v[1],-2048,2048),number(v[2],-30000000,30000000),world));
            },new Field("X",""+initial.getX(),10),new Field("Y",""+(initial.hasY()?initial.getY():p.getLocation().getBlockY()),6),
                    new Field("Z",""+initial.getZ(),10))));
            chooseWorld(choices,0,back);
        }
        void chooseWorld(List<Choice> list,int n,Runnable back){
            page("选择世界",list,n,i->chooseWorld(list,i,back),back);
        }
        void navigate(Dest target,boolean convert){
            require(Helper.checkEnabled(d).destination() && Dimension.checkValid(target.getDimension()));
            boolean ok=Destination.dest.trySet(d,new Dest(target),convert);
            board.sound(p,ok?"success":"error");
        }
        void add(Loc loc,Runnable back){
            require(Helper.checkEnabled(d).saving());
            menu("新增地点",Dimension.getName(loc.getDimension())+"  "+loc.getXYZ(),back,
                opt("保存这个位置",()->input("地点名称","",back,name->{
                    require(Helper.checkEnabled(d).saving());
                    Destination.saved.add(d,new DestEntry(d,new Dest(loc,name,"#A2E4DD"),false));saved(false,0);
                })),
                opt("修改位置",()->location("修改位置",loc,back,v->add(v,back))));
        }
        void saved(boolean global,int n){
            var enabled=Helper.checkEnabled(d);
            require(enabled.destination() && (global?enabled.global():enabled.saving()));
            List<Dest> values=global?FileData.getGlobal().getDestinations():Destination.saved.getList(d);
            List<Choice> entries=new ArrayList<>(),extras=new ArrayList<>();
            for(Dest item:values){
                Dest snapshot=new Dest(item);
                entries.add(opt(item.getName(),()->detail(snapshot,!global,()->saved(global,n))));
            }
            if(!global)extras.add(opt("新增地点",()->add(d.getLoc(),()->saved(false,n))));
            if(global?enabled.saving():enabled.global())extras.add(opt(global?"个人地点":"公共地点",()->saved(!global,0)));
            page(global?"公共地点":"已存地点",entries,n,i->saved(global,i),this::dest,extras.toArray(Choice[]::new));
        }
        DestEntry current(Dest snapshot){
            require(Helper.checkEnabled(d).saving());
            DestEntry result=new DestEntry(d,snapshot.getName(),false);
            if(!snapshot.equals(result.getThis()))throw new IllegalArgumentException("地点已变化，请重新打开。");
            return result;
        }
        void detail(Dest item,boolean editable,Runnable back){
            List<Choice> opts=new ArrayList<>();
            opts.add(opt("开始导航",()->navigate(item,false)));
            if(Dimension.canConvert(d.getDimension(),item.getDimension()))opts.add(opt("换算后导航",()->navigate(item,true)));
            if(Helper.checkEnabled(d).send())opts.add(opt("发送坐标",()->send(item,back)));
            if(editable){
                opts.add(opt("改名",()->input("地点名称",item.getName(),back,v->{Destination.saved.editName(false,d,current(item),v);back.run();})));
                opts.add(opt("修改位置",()->location("修改位置",item,back,v->{Destination.saved.editLocation(false,d,current(item),v);back.run();})));
                opts.add(opt("修改颜色",()->palette(back,v->{Destination.saved.setColor(d,current(item),null,v,false);back.run();})));
                opts.add(opt("调整顺序",()->input("显示顺序",""+current(item).getOrder(),back,v->{
                    Destination.saved.editOrder(false,d,current(item),""+number(v,1,Destination.saved.getList(d).size()));back.run();
                })));
                opts.add(opt("删除地点",()->confirm("删除「"+item.getName()+"」？",back,()->{Destination.saved.delete(false,d,current(item));back.run();})));
            }else if(Helper.checkEnabled(d).saving())opts.add(opt("保存到个人地点",()->add(item,back)));
            menu(Objects.requireNonNullElse(item.getName(),"坐标详情"),Dimension.getName(item.getDimension())+"  "+item.getXYZ(),back,opts.toArray(Choice[]::new));
        }
        void deaths(int n){
            require(Helper.checkEnabled(d).lastdeath());
            List<Choice> choices=new ArrayList<>();
            for(Loc loc:d.getPData().getDEST().getLastdeath())
                choices.add(opt(Dimension.getName(loc.getDimension())+" "+loc.getXYZ(),()->detail(new Dest(loc,"死亡位置",null),false,()->deaths(n))));
            page("死亡记录",choices,n,this::deaths,this::dest);
        }
        void navigation(){
            require(Helper.checkEnabled(d).destination());
            List<Choice> list=new ArrayList<>();
            for(var key:Destination.Setting.values()){
                if(key==Destination.Setting.none)continue;
                Object value=d.getPData().getDEST().getSetting(key);
                String label=switch(key){
                    case autoclear -> "抵达后清除";
                    case autoclear_rad -> "抵达半径";
                    case autoconvert -> "跨世界换算";
                    case ylevel -> "使用当前高度";
                    case particles__dest -> "目标粒子";
                    case particles__line -> "路线粒子";
                    case particles__tracking -> "追踪粒子";
                    case particles__dest_color -> "目标颜色";
                    case particles__line_color -> "路线颜色";
                    case particles__tracking_color -> "追踪颜色";
                    case features__send -> "坐标分享";
                    case features__track -> "玩家追踪";
                    case features__lastdeath -> "死亡记录";
                    case features__track_request_mode -> "追踪方式";
                    default -> throw new IllegalStateException();
                };
                Consumer<String> change=v->{
                    require(Helper.checkEnabled(d).destination());
                    Destination.settings.change(d,key,v,false);navigation();
                };
                if(value instanceof Boolean flag)list.add(opt(label+"："+toggle(flag),()->change.accept(flag?"off":"on")));
                else if(Destination.Setting.colors().contains(key))list.add(opt(label+" "+value,()->palette(this::navigation,change)));
                else if(key==Destination.Setting.autoclear_rad)
                    list.add(opt(label+"："+value,()->input("抵达半径（1～15 格）",""+value,this::navigation,v->change.accept(""+number(v,1,15)))));
                else{
                    boolean instant="instant".equals(value);
                    list.add(opt(label+"："+(instant?"直接":"申请"),()->{
                        if(instant)change.accept("request");else confirm("允许其他玩家无需申请直接追踪你？",this::navigation,()->change.accept("instant"));
                    }));
                }
            }
            list.add(opt("恢复默认",()->confirm("重置全部导航设置？",this::navigation,()->{
                Destination.settings.reset(d,Destination.Setting.none,false);navigation();
            })));
            menu("导航设置","",this::dest,list.toArray(Choice[]::new));
        }
        void send(Dest target,Runnable back){
            require(Helper.checkEnabled(d).send());
            input("接收玩家","",back,name->confirm("向 "+name+" 发送 "+Dimension.getName(target.getDimension())+" "+target.getXYZ()+"？",back,()->{
                require(Helper.checkEnabled(d).send());Destination.social.send.logic(d,name,new Dest(target));
            }));
        }
        void track(){
            require(Helper.checkEnabled(d).track());
            menu("追踪玩家","",this::dest,
                opt("发起追踪",()->input("玩家名","",this::track,v->{require(Helper.checkEnabled(d).track());Destination.social.track.initialize(d,v);})),
                opt("停止追踪",()->Destination.social.track.clear(d,1)),opt("追踪请求",()->inbox(0)));
        }
        void inbox(int n){
            require(FileData.socialEnabled() && Helper.checkEnabled(d).destination());
            List<Choice> list=new ArrayList<>();
            for(var entry:d.getPCache().getInbox()){
                String name=entry.get("player_name"),id=entry.get("id"),type=entry.get("type");
                boolean received="track_request".equals(type),location="destination".equals(type);
                String label=(location?"坐标 · ":received?"追踪申请 · ":"等待回复 · ")+name;
                Runnable back=()->inbox(n);
                Runnable validate=()->{
                    if(!FileData.socialEnabled() || d.getPCache().getInbox().stream().noneMatch(x->Objects.equals(x.get("id"),id) && x==entry))
                        throw new IllegalArgumentException("消息已失效，请重新打开收件箱。");
                };
                list.add(opt(label,()->{
                    validate.run();
                    if(location){
                        Dest dest=new Dest(entry.get("dest"));
                        menu(label,Dimension.getName(dest.getDimension())+" "+dest.getXYZ(),back,
                                opt("查看坐标",()->detail(dest,false,back)),
                                opt("删除消息",()->confirm("删除这条坐标消息？",back,()->{validate.run();DHud.inbox.delete(d,id,false);back.run();})));
                    }else{
                        Consumer<String> process=v->{
                            validate.run();require(Helper.checkEnabled(d).track());
                            Destination.social.track.process(d,entry.get("player_uuid"),Destination.social.track.ProcessType.valueOf(v),false);back.run();
                        };
                        if(received)menu(label,"允许此玩家追踪你？",back,opt("接受",()->process.accept("accept")),opt("拒绝",()->process.accept("deny")));
                        else menu(label,"等待对方回复",back,opt("取消申请",()->process.accept("cancel")));
                    }
                }));
            }
            page("收件箱",list,n,this::inbox,this::home);
        }
    }
}
