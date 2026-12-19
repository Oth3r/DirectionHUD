package one.oth3r.directionhud;

import com.google.gson.Gson;
import com.artillexstudios.jiujiuwarps.utils.BoundedTaskQueue;
import city.jiujiu.lib.services.CurrencyService;
import one.oth3r.directionhud.common.files.JsonStorage;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.logging.Logger;

/** Snapshots are published only after atomic replacement. No Bukkit state on the writer. */
final class SharedPlaces implements AutoCloseable {
    record Place(UUID id, UUID owner, String author, String name, String note, String icon,
                 String world, int x, int y, int z, boolean visible, long version, float yaw, float pitch) {
        Place(UUID id,UUID owner,String author,String name,String note,String icon,String world,int x,int y,int z,boolean visible,long version){
            this(id,owner,author,name,note,icon,world,x,y,z,visible,version,0,0);
        }
        Place edit(String title, String description, String material, boolean publish) {
            return new Place(id,owner,author,title,description,material,world,x,y,z,publish,version+1,yaw,pitch);
        }
    }
    enum Tab { ALL, MINE, STARS, SEARCH }
    record State(List<Place> places, Map<UUID,Set<UUID>> stars) {
        State {
            places = List.copyOf(places);
            Map<UUID,Set<UUID>> safe = new HashMap<>();
            stars.forEach((k,v) -> {if (!v.isEmpty()) safe.put(k,Set.copyOf(v));});
            stars = Map.copyOf(safe);
        }
        boolean starred(UUID user, UUID id) { return stars.getOrDefault(user,Set.of()).contains(id); }
        List<Place> find(UUID user, Tab tab, String query) {
            if(tab==Tab.ALL && places.stream().allMatch(Place::visible))return places;
            String q = query.strip().toLowerCase(Locale.ROOT);
            return places.stream().filter(p -> switch(tab) {
                case MINE -> p.visible && p.owner.equals(user);
                case ALL -> p.visible;
                case STARS -> p.visible && starred(user,p.id);
                case SEARCH -> p.visible && (p.name.toLowerCase(Locale.ROOT).contains(q) ||
                        p.author.toLowerCase(Locale.ROOT).contains(q));
            }).toList();
        }
        State change(UUID user, Place old, Place next, boolean moderator, int limit) {
            if (old == null && next == null) throw new IllegalArgumentException();
            if (old != null && !places.contains(old)) throw new IllegalArgumentException("坐标已变化，请刷新。");
            if (old != null && !old.owner.equals(user) && !(moderator && next == null))
                throw new IllegalArgumentException("无权修改此坐标。");
            List<Place> copy = new ArrayList<>(places);
            if (next == null) {
                copy.remove(old);
                Map<UUID,Set<UUID>> remaining = new HashMap<>(stars);
                remaining.replaceAll((key,s) -> {
                    if (!s.contains(old.id)) return s;
                    Set<UUID> changed = new HashSet<>(s);
                    changed.remove(old.id);
                    return changed;
                });
                return new State(copy,remaining);
            }
            if (!next.visible || (old!=null && !old.visible) || !next.owner.equals(user) || next.name.isBlank() || next.name.length()>18 || next.note.length()>40
                    || (old!=null && (!old.id.equals(next.id) || next.version!=old.version+1)))
                throw new IllegalArgumentException("坐标信息无效。");
            if (places.stream().anyMatch(p -> !p.equals(old)
                    && (p.id.equals(next.id) || p.visible && p.name.equalsIgnoreCase(next.name))))
                throw new IllegalArgumentException("已有同名坐标。");
            if (old == null) {
                if ( places.stream().filter(p->p.visible && p.owner.equals(user)).count()>=limit)
                    throw new IllegalArgumentException("已达到坐标数量上限。");
                copy.addFirst(next);
            } else copy.set(copy.indexOf(old),next);
            return new State(copy,stars);
        }
        State star(UUID user, Place target, boolean add) {
            if (!target.visible || !places.contains(target)) throw new IllegalArgumentException("坐标已变化，请刷新。");
            Set<UUID> ids = new HashSet<>(stars.getOrDefault(user,Set.of()));
            if (add) ids.add(target.id); else ids.remove(target.id);
            if (ids.size()>256) throw new IllegalArgumentException("最多收藏 256 个坐标。");
            Map<UUID,Set<UUID>> copy = new HashMap<>(stars);
            copy.put(user,ids);
            return new State(places,copy);
        }
    }

    private final Gson json = new Gson();
    private final Path file;
    private final Logger log;
    private volatile State state;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(64),r -> Thread.ofPlatform().daemon().name("JJCoordinates-share").unstarted(r));
    private final boolean connected;
    private final Object lifecycle = new Object();
    private volatile boolean stopping;
    private volatile boolean closed;
    private int outstanding;

    private void enqueue(Runnable action) {
        synchronized (lifecycle) {
            if (stopping || closed) throw new RejectedExecutionException("坐标写入正在停止。");
            outstanding++;
            try {
                worker.execute(() -> {
                    try {
                        if (!stopping) action.run();
                    } finally {
                        synchronized (lifecycle) {
                            outstanding--;
                        }
                    }
                });
            } catch (RuntimeException | Error failure) {
                outstanding--;
                throw failure;
            }
        }
    }

    boolean prepareUnload(BoundedTaskQueue database) {
        synchronized (lifecycle) {
            if (closed) return false;
            if (stopping) return false;
            if (outstanding != 0) return false;
            // reserve() takes the same short lock as freezeIfIdle(). Neither
            // worker can start a new transaction after this decision.
            if (database != null && !database.freezeIfIdle()) return false;
            stopping = true;
            return true;
        }
    }

    void resumeAfterVeto(BoundedTaskQueue database) {
        synchronized (lifecycle) {
            if (closed || !stopping) return;
            if (database != null) database.resumeIfFrozen();
            stopping = false;
        }
    }
    SharedPlaces(Path file, Logger log) throws IOException {
        this(file,log,false);
    }
    SharedPlaces(Path file, Logger log, boolean sqlOnly) throws IOException {
        this.file=file;
        this.log=log;
        connected=sqlOnly;
        state=sqlOnly?new State(List.of(),Map.of()):legacy(file);
        worker.allowCoreThreadTimeOut(true);
    }
    static State legacy(Path file) throws IOException {
        State state = Files.notExists(file) ? new State(List.of(),Map.of())
                : Objects.requireNonNull(new Gson().fromJson(Files.readString(file), State.class));
        Set<UUID> seen = new HashSet<>();
        for (Place p : state.places) {
            if (!seen.add(p.id) || p.id==null || p.owner==null || p.name==null || p.note==null ||
                    p.author==null || p.world==null || p.icon==null) throw new IOException("无效的坐标记录");
        }
        return state;
    }
    State read(org.bukkit.entity.Player p){return connected?WarpBridge.read(p):state;}
    State read() { return state; }
    @FunctionalInterface interface Commit { void run() throws IOException; }
    private void charge(UUID user,UUID target,String action,int price,String unit,CurrencyService wallet,Commit commit) throws IOException {
        if(price==0){commit.run();return;}
        if(!connected){settle(user,target,action,price,unit,wallet,commit);return;}
        if(!WarpBridge.ready)throw new IllegalArgumentException("地标尚未加载。");
        var queue=com.artillexstudios.jiujiuwarps.JiuJiuWarps.getThreadedQueue();
        admitted(queue,()->settle(user,target,action,price,unit,wallet,commit));
    }
    static void admitted(com.artillexstudios.jiujiuwarps.utils.BoundedTaskQueue queue,Commit work)throws IOException{
        try{
            if(!queue.withAdmission(()->{
                try{work.run();}
                catch(IOException failure){throw new java.io.UncheckedIOException(failure);}
            }))throw new IllegalArgumentException("保存繁忙，请稍后再试。");
        }catch(java.io.UncheckedIOException failure){throw failure.getCause();}
    }
    void settle(UUID user,UUID target,String action,int price,String unit,CurrencyService wallet,Commit commit)throws IOException{
        if (stopping) throw new IllegalArgumentException("插件正在停用，本次未扣费。");
        String label=unit.equals("u")?" U点":" J点";
        Path receipt=file.resolveSibling("pending-"+user+".json");
        if(Files.exists(receipt))throw new IllegalArgumentException("上一笔费用待核对，请联系管理员。");
        if(!wallet.available(unit))throw new IllegalArgumentException(label+"钱包暂不可用。");
        // Never retry an uncertain transfer. Keep the receipt across restarts for reconciliation.
        Files.createDirectories(file.getParent());
        Files.writeString(receipt,json.toJson(Map.of("owner",user,"place",target,"cost",price,"currency",unit,"action",action,
                "time",System.currentTimeMillis())),StandardOpenOption.CREATE_NEW);
        boolean settled=false;
        try {
            if (stopping) {
                // No withdrawal was attempted. Only remove the receipt we just created.
                settled=true;
                throw new IllegalArgumentException("插件正在停用，本次未扣费。");
            }
            var payment=wallet.withdrawAndGetBalance(user,unit,price);
            if(!payment.success()){
                if(!"Insufficient funds".equals(payment.failureReason()))
                    throw new IllegalStateException("钱包未确认扣款："+payment.failureReason());
                settled=true;
                throw new IllegalArgumentException(label+"不足，需要 "+price+label+"。");
            }
            if (stopping) throw new IllegalStateException("停用期间钱包返回扣款成功，已保留凭据待核对");
            try {
                commit.run();
                settled=true;
            } catch(IOException | RuntimeException failure){
                for(Throwable cause=failure;cause!=null;cause=cause.getCause()){
                    if(cause instanceof PaidWrite.Uncertain)throw new IllegalStateException("数据库提交结果未知",cause);
                }
                if (stopping) throw new IllegalStateException("停用期间保存失败，已保留凭据待核对",failure);
                log.severe("坐标保存失败 "+target+": "+failure);
                settled=wallet.depositAndGetBalance(user,unit,price).success();
                if(!settled)throw new IllegalStateException("退款未确认");
                throw new IllegalArgumentException("坐标保存失败，已退回 "+price+label+"。");
            }
        } catch(RuntimeException | LinkageError failure){
            if(settled && failure instanceof IllegalArgumentException rejected)throw rejected;
            log.severe("请核对交易流水 "+receipt+": "+failure);
            throw new IllegalArgumentException("交易结果待核对，请联系管理员。");
        } finally {
            if(settled)try{Files.deleteIfExists(receipt);}
            catch(IOException failure){log.severe("结算已完成，无法移除凭据 "+receipt+": "+failure);}
        }
    }

    void submit(UnaryOperator<State> edit, Consumer<String> done) {
        submit(edit,null,0,null,done);
    }
    void submit(UnaryOperator<State> edit,Place added,int price,CurrencyService wallet,Consumer<String> done) {
        submit(null,edit,added,price,wallet,"j",null,null,done);
    }
    void submit(org.bukkit.entity.Player player,UnaryOperator<State> edit,Place added,int price,CurrencyService wallet,String unit,String category,Place target,Consumer<String> done) {
        try {
            enqueue(() -> {
                String error = null;
                try {
                    State before=connected && target!=null?WarpBridge.single(player,target):read(player);
                    State changed = edit.apply(before);
                    if (stopping) return;
                    Commit persist=()->{
                        if(connected)WarpBridge.persist(player,before,changed,added,category);
                        else JsonStorage.replace(file,json.toJson(changed));
                    };
                    if(added==null)persist.run();
                    else charge(added.owner(),added.id(),"publish",price,unit,wallet,persist);
                    if(!connected)state = changed;
                } catch (IllegalArgumentException invalid) {
                    error = Objects.requireNonNullElse(invalid.getMessage(),"操作无效。");
                } catch (Exception | LinkageError failed) {
                    log.severe("坐标保存失败："+failed);
                    error = "保存失败，请稍后再试。";
                }
                if (!stopping) done.accept(error);
            });
        } catch (RejectedExecutionException busy) {
            if (!closed) done.accept("保存繁忙，请稍后再试。");
        }
    }
    private final Map<UUID,Long> votes=new ConcurrentHashMap<>();
    void prune(long now){votes.entrySet().removeIf(x->x.getValue()<=now);}
    static long secondsLeft(long until,long now){
        return until<=now ? 0 : Math.ceilDiv(until-now,1000L);
    }
    long voteRemaining(UUID user){
        return secondsLeft(votes.getOrDefault(user,0L),System.currentTimeMillis());
    }
    void startVoteCooldown(UUID user,int seconds){
        if(seconds>0)votes.put(user,System.currentTimeMillis()+seconds*1000L);
    }
    void promote(UUID user,Place target,String action,int amount,CurrencyService wallet,BiConsumer<String,Long> done){
        try {
            enqueue(()->{
                boolean vote="up".equals(action) || "down".equals(action);
                // The dialog may be stale. Recheck on the serial writer before any debit.
                long remaining=vote?voteRemaining(user):0;
                if(remaining>0){if(!stopping)done.accept(null,remaining);return;}
                String error=null;
                try {
                    if(amount<=0 || !WarpBridge.ready || WarpBridge.resolve(target)==null
                            || action.equals("pin")!=target.owner().equals(user))throw new IllegalArgumentException("不能操作此地标。");
                    HeatStore.get(target).change(action,System.currentTimeMillis());
                    charge(user,target.id(),action,amount,"j",wallet,()->
                        com.artillexstudios.jiujiuwarps.JiuJiuWarps.getThreadedQueue().submit(()->HeatStore.change(target,user,action)).join());
                    if(vote && !stopping)startVoteCooldown(user,Landmarks.voteSeconds());
                }catch(IllegalArgumentException failure){error=failure.getMessage();}
                catch(Exception | LinkageError failure){log.warning("地标交易失败："+failure);error="交易失败，请稍后再试。";}
                if (!stopping) done.accept(error,0L);
            });
        }catch(RejectedExecutionException failure){
            if (!closed) done.accept("保存繁忙，请稍后再试。",0L);
        }
    }
    @Override public void close() {
        synchronized (lifecycle) {
            if (closed) return;
            closed = true;
            stopping = true;
        }
        // A wallet may be waiting for this very Folia thread. Never join it
        // or interrupt a debit. Queued edits see stopping before touching data.
        worker.shutdown();
        votes.clear();
    }

    boolean awaitStopped(long timeout, TimeUnit unit) throws InterruptedException {
        return worker.awaitTermination(timeout, unit);
    }
}
