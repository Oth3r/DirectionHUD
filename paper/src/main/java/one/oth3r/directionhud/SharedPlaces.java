package one.oth3r.directionhud;

import com.google.gson.Gson;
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
                 String world, int x, int y, int z, boolean visible, long version) {
        Place edit(String title, String description, String material, boolean publish) {
            return new Place(id,owner,author,title,description,material,world,x,y,z,publish,version+1);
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
            String q = query.strip().toLowerCase(Locale.ROOT);
            return places.stream().filter(p -> switch(tab) {
                case MINE -> p.owner.equals(user);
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
            if (!next.owner.equals(user) || next.name.isBlank() || next.name.length()>18 || next.note.length()>40
                    || (old!=null && (!old.id.equals(next.id) || next.version!=old.version+1)))
                throw new IllegalArgumentException("坐标信息无效。");
            if (places.stream().anyMatch(p -> p.owner.equals(user) && !p.equals(old)
                    && (p.id.equals(next.id) || p.name.equalsIgnoreCase(next.name))))
                throw new IllegalArgumentException("你已有同名坐标。");
            if (old == null) {
                if (places.size()>=10000 || places.stream().filter(p->p.owner.equals(user)).count()>=limit)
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
    SharedPlaces(Path file, Logger log) throws IOException {
        this.file=file;
        this.log=log;
        state = Files.notExists(file) ? new State(List.of(),Map.of())
                : Objects.requireNonNull(json.fromJson(Files.readString(file), State.class));
        Set<UUID> seen = new HashSet<>();
        for (Place p : state.places) {
            if (!seen.add(p.id) || p.id==null || p.owner==null || p.name==null || p.note==null ||
                    p.author==null || p.world==null || p.icon==null) throw new IOException("无效的坐标记录");
        }
        worker.allowCoreThreadTimeOut(true);
    }
    State read() { return state; }
    void submit(UnaryOperator<State> edit, Consumer<String> done) {
        try {
            worker.execute(() -> {
                String error = null;
                try {
                    State changed = edit.apply(state);
                    JsonStorage.replace(file,json.toJson(changed));
                    state = changed;
                } catch (IllegalArgumentException invalid) {
                    error = Objects.requireNonNullElse(invalid.getMessage(),"操作无效。");
                } catch (Exception failed) {
                    log.severe("坐标保存失败："+failed);
                    error = "保存失败，请稍后再试。";
                }
                done.accept(error);
            });
        } catch (RejectedExecutionException busy) { done.accept("保存繁忙，请稍后再试。"); }
    }
    @Override public void close() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(10,TimeUnit.SECONDS)) log.severe("坐标写入超时，请检查磁盘。");
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
