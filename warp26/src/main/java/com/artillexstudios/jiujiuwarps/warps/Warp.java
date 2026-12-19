package com.artillexstudios.jiujiuwarps.warps;

import com.artillexstudios.axapi.placeholders.PlaceholderHandler;
import com.artillexstudios.axapi.scheduler.Scheduler;
import com.artillexstudios.jiujiuwarps.utils.Tasks;
import com.artillexstudios.jiujiuwarps.utils.ExpiringIds;
import com.artillexstudios.axapi.utils.Cooldown;
import com.artillexstudios.axapi.utils.PaperUtils;
import com.artillexstudios.axintegrations.types.CurrencyIntegration;
import com.artillexstudios.jiujiuwarps.JiuJiuWarps;
import com.artillexstudios.jiujiuwarps.api.events.JiuJiuWarpsDeleteEvent;
import com.artillexstudios.jiujiuwarps.api.events.JiuJiuWarpsPreTeleportEvent;
import com.artillexstudios.jiujiuwarps.api.events.JiuJiuWarpsTeleportEvent;
import com.artillexstudios.jiujiuwarps.category.Category;
import com.artillexstudios.jiujiuwarps.database.impl.Base;
import com.artillexstudios.jiujiuwarps.enums.Access;
import com.artillexstudios.jiujiuwarps.enums.AccessList;
import com.artillexstudios.jiujiuwarps.hooks.HookManager;
import com.artillexstudios.jiujiuwarps.placeholders.WarpPlaceholders;
import com.artillexstudios.jiujiuwarps.utils.FormatUtils;
import org.bukkit.Bukkit;
import one.oth3r.directionhud.WarpBridge;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.CONFIG;
import static com.artillexstudios.jiujiuwarps.JiuJiuWarps.MESSAGEUTILS;

public class Warp {
    private volatile Integer id;
    private volatile UUID owner;
    private volatile String ownerName;
    private volatile Location location;
    private volatile String name;
    private volatile @Nullable String description;
    private volatile @Nullable Category category;
    private final long created;
    private volatile Access access;
    private volatile @Nullable String currency;
    private volatile double teleportPrice;
    private volatile double earnedMoney;
    private volatile Material icon;
    private volatile int favorites;
    private record Ratings(long sum,int count){}
    private volatile Ratings rating=new Ratings(0,0);
    private volatile int visits;
    private volatile int uniqueVisits;
    private volatile List<Base.AccessPlayer> whitelisted = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile List<Base.AccessPlayer> blacklisted = new java.util.concurrent.CopyOnWriteArrayList<>();
    private volatile String worldName;

    public Warp(Integer id, long created, @Nullable String description, String name,
                Location location, String worldName, @Nullable Category category,
                UUID owner, String ownerName, Access access, @Nullable String currency,
                double teleportPrice, double earnedMoney, @Nullable Material icon
    ) {
        location.setX(location.getBlockX());
        location.setY(location.getBlockY());
        location.setZ(location.getBlockZ());
        location.add(0.5, 0, 0.5);
        this.created = created;
        this.description = description;
        this.name = name;
        this.location = location.clone();
        this.worldName = worldName;
        this.category = category;
        this.owner = owner;
        this.ownerName = ownerName;
        this.access = access;
        this.currency = currency;
        this.teleportPrice = teleportPrice;
        this.earnedMoney = earnedMoney;
        this.icon = icon;
        if (id != null) setId(id);
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public UUID getOwner() {
        return owner;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        WarpBridge.invalidate();
    }

    public Location getLocation() {
        return location.clone();
    }

    public void setLocation(Location location) {
        this.location = location.clone();
        this.worldName = location.getWorld().getName();
        WarpBridge.invalidate();
    }

    public String getName() {
        return name;
    }

    public void applyStoredText(String name,String description) { String old=this.name; this.name=name; this.description=description; WarpManager.rename(this,old); WarpBridge.invalidate(); }

    public boolean setName(String name) {
        if (JiuJiuWarps.getDatabase().warpExists(name)) return false;
        String old=this.name;
        this.name = name;
        WarpManager.rename(this,old);
        WarpBridge.invalidate();
        return true;
    }

    public String getDescription() {
        if (description == null) {
            return CONFIG.getString("warp-description.default", "");
        }
        return description;
    }

    @Nullable
    public String getRealDescription() {
        return description;
    }

    public void setDescription(@Nullable String description) {
        this.description = description;
        WarpBridge.invalidate();
    }

    public void setDescription(List<String> description) {
        String newDesc = String.join("\n", description);
        this.description = newDesc.isBlank() ? null : newDesc;
        WarpBridge.invalidate();
    }

    @Nullable
    public Category getCategory() {
        return category;
    }

    public void setCategory(@Nullable Category category) {
        this.category = category;
        WarpBridge.invalidate();
    }

    public long getCreated() {
        return created;
    }

    public Access getAccess() {
        return access;
    }

    public void setAccess(Access access) {
        this.access = access;
        WarpBridge.invalidate();
    }

    @Nullable
    public String getCurrency() {
        return currency;
    }

    @Nullable
    public CurrencyIntegration getCurrencyIntegration() {
        return CurrencyIntegration.one(currency);
    }

    @Nullable
    public HookManager.CurrencyOptions getCurrencyOptions() {
        CurrencyIntegration integration = getCurrencyIntegration();
        if (integration == null) return null;
        return HookManager.getCurrencyOptions(integration);
    }

    public void setCurrency(@Nullable CurrencyIntegration currency) {
        this.currency = currency == null ? null : currency.getFormattedName();
    }

    public double getTeleportPrice() {
        return teleportPrice;
    }

    public void setTeleportPrice(double teleportPrice) {
        this.teleportPrice = teleportPrice;
    }

    public double getEarnedMoney() {
        return earnedMoney;
    }

    public void setEarnedMoney(double earnedMoney) {
        this.earnedMoney = earnedMoney;
    }

    public Material getIcon() {
        if (icon == null) {
            return Material.matchMaterial(CONFIG.getString("default-material", "PLAYER_HEAD"));
        }
        return icon;
    }

    public void setIcon(Material icon) {
        this.icon = icon;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
        WarpBridge.invalidate();
    }

    public int getFavorites() {
        return favorites;
    }

    public void setFavorites(int favorites) {
        this.favorites = favorites;
    }

    public void ratingStats(long sum,int count){rating=new Ratings(sum,count);}
    public float getRating(){var r=rating;return r.count==0?0:(float)r.sum/r.count;}
    public int getRatingAmount(){return rating.count;}

    public int getVisits() {
        return visits;
    }

    public void setVisits(int visits) {
        this.visits = visits;
    }

    public int getUniqueVisits() { return uniqueVisits; }
    public void setUniqueVisits(int count) { uniqueVisits = count; }

    public List<Base.AccessPlayer> getBlacklisted() {
        return blacklisted;
    }

    public List<Base.AccessPlayer> getWhitelisted() {
        return whitelisted;
    }

    public List<Base.AccessPlayer> getAccessList(AccessList al) {
        return al == AccessList.WHITELIST ? whitelisted : blacklisted;
    }

    public String getWorldName() {
        return worldName;
    }

    public boolean isPaid() { return false; }

    private static boolean hazardous(Material material){
        return switch(material.name()){
            case "LAVA","MAGMA_BLOCK","CACTUS","FIRE","SOUL_FIRE","CAMPFIRE","SOUL_CAMPFIRE",
                 "POWDER_SNOW","SWEET_BERRY_BUSH","WITHER_ROSE","POINTED_DRIPSTONE","END_PORTAL","NETHER_PORTAL" -> true;
            default -> false;
        };
    }

    public CompletableFuture<Boolean> isDangerous() {
        if (!CONFIG.getBoolean("check-unsafe-warps",true)) return CompletableFuture.completedFuture(false);
        Location target=location.clone();
        if(target.getWorld()==null) return CompletableFuture.completedFuture(true);
        CompletableFuture<Boolean> result=new CompletableFuture<>();
        target.getWorld().getChunkAtAsync(target).whenComplete((chunk,error) -> {
            if(error!=null) { result.completeExceptionally(error); return; }
            if(result.isDone())return;
            try{Tasks.region(target, () -> {
                try {
                    if(result.isDone())return;
                    if(!target.isWorldLoaded() || !target.getWorld().isChunkLoaded(target.getBlockX()>>4,target.getBlockZ()>>4))
                        throw new IllegalStateException("Target unloaded");
                    Block at=target.getBlock();
                    if(hazardous(at.getType()) || hazardous(at.getRelative(BlockFace.UP).getType()) ||
                            hazardous(at.getRelative(BlockFace.DOWN).getType()))throw new UnsafeLanding();
                    result.complete(!at.getType().isAir() || !at.getRelative(BlockFace.UP).getType().isAir() || !at.getRelative(BlockFace.DOWN).getType().isSolid());
                } catch(Throwable failure) { result.completeExceptionally(failure); }
            });}catch(RuntimeException ex){result.completeExceptionally(ex);}
        });
        return result.orTimeout(10,java.util.concurrent.TimeUnit.SECONDS);
    }

    private static final class UnsafeLanding extends RuntimeException {}
    public void clearPlayer(Player player) { WarpQueue.clearConfirmation(player); }

    public void teleportPlayer(Player player) {
        if (!Tasks.owns(player)) { Tasks.player(player, () -> teleportPlayer(player)); return; }
        if (!one.oth3r.directionhud.Landmarks.canTravel(player)) return;
        if (one.oth3r.directionhud.Landmarks.delay(player)==0) {
            WarpQueue.remove(player);
            completeTeleportPlayer(player);
            return;
        }
        // Arm the timer immediately; only its current owner may validate the destination.
        player.closeInventory();
        WarpQueue.addToQueue(player,this);
    }

    public void validateTeleport(Player player, boolean noConfirm, Consumer<Boolean> response) {
        if (!Tasks.owns(player)) { Tasks.player(player, () -> validateTeleport(player,noConfirm,response)); return; }
        validateLanding(player,acceptedLanding(player),response);
    }

    private Location acceptedLanding(Player player){
        Location here=getLocation();
        return WarpQueue.confirmed(player,id,here)?here:null;
    }

    private void validateLanding(Player player, Location accepted, Consumer<Boolean> response) {
        if (WarpManager.getWarp(id)!=this || !player.isOnline()) { response.accept(false); return; }
        if (!location.isWorldLoaded()) {
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                one.oth3r.directionhud.Landmarks.missing(player,this);
                MESSAGEUTILS.sendLang(player, "errors.invalid-world");
                response.accept(false);
                return;
            }
            Location rebound=location.clone();
            rebound.setWorld(world);
            location=rebound;
        }

        boolean bypass=player.hasPermission("jiujiuwarps.admin.bypass");
        Location checked=location.clone();

        boolean isOwner = player.getUniqueId().equals(owner);
        isDangerous().whenComplete((dangerous,error) -> Tasks.player(player, () -> {
            if(error instanceof UnsafeLanding){one.oth3r.directionhud.WarpMessages.error(player,"落点不安全，已取消传送");response.accept(false);return;}
            if (error != null) { MESSAGEUTILS.sendLang(player,"errors.invalid-world"); response.accept(false); return; }
            if (WarpManager.getWarp(id)!=this || !checked.equals(location)) { response.accept(false); return; }
            if(bypass){response.accept(true);return;}
            {
                if (dangerous && !checked.equals(accepted)) {
                    WarpQueue.confirm(player,id,checked, CONFIG.getLong("confirmation-milliseconds"));
                    MESSAGEUTILS.sendLang(player, "confirm.unsafe", Map.of("%warp%", getName()));
                    response.accept(false);
                    return;
                }

                // check whitelist/blacklist, check access state
                if (access == Access.PRIVATE && !isOwner) {
                    MESSAGEUTILS.sendLang(player, "errors.private", Map.of("%warp%", getName()));
                    response.accept(false);
                    return;
                }
            }

            if (blacklisted.stream().anyMatch(accessPlayer -> accessPlayer.uuid().equals(player.getUniqueId()))) {
                MESSAGEUTILS.sendLang(player, "errors.blacklisted", Map.of("%warp%", getName()));
                response.accept(false);
                return;
            }

            if (access == Access.WHITELISTED && !isOwner && whitelisted.stream().noneMatch(accessPlayer -> accessPlayer.uuid().equals(player.getUniqueId()))) {
                MESSAGEUTILS.sendLang(player, "errors.whitelisted", Map.of("%warp%", getName()));
                response.accept(false);
                return;
            }

            response.accept(true);
        }).exceptionally(failure->{response.accept(false);return null;}));
    }

    public void completeTeleportPlayer(Player player) {
        if (!Tasks.owns(player)) { Tasks.player(player, () -> completeTeleportPlayer(player)); return; }
        completeTeleportPlayer(player,acceptedLanding(player),null);
    }

    void completeTeleportPlayer(Player player, Location accepted, Location origin) {
        if (!one.oth3r.directionhud.Landmarks.canTravel(player)) return;
        UUID traveler=player.getUniqueId();
        Object flight=WarpQueue.begin(player);
        if(flight==null)return;
        try{validateLanding(player,accepted,valid -> {
            if(!WarpQueue.current(traveler,flight))return;
            if(!valid) { WarpQueue.finish(traveler,flight); return; }
            try {
                if(origin!=null && !WarpQueue.stationary(origin,player.getLocation())){
                    WarpQueue.finish(traveler,flight);
                    MESSAGEUTILS.sendLang(player,"errors.moved");
                    return;
                }
                var event=new JiuJiuWarpsPreTeleportEvent(player,this,0);
                Bukkit.getPluginManager().callEvent(event);
                if(event.isCancelled() || event.getTeleportPrice()!=0) { WarpQueue.finish(traveler,flight); return; }
                Location destination=location.clone();
                player.closeInventory();
                var slot=JiuJiuWarps.getThreadedQueue().reserve();
                if(slot==null){
                    WarpQueue.finish(traveler,flight);
                    com.artillexstudios.jiujiuwarps.guis.Admission.busy(player);
                    return;
                }
                try {
                    if(!one.oth3r.directionhud.Landmarks.before(player,this) || !WarpQueue.current(traveler,flight)
                            || WarpManager.getWarp(id)!=this || !destination.equals(location) || !player.isOnline()){
                        slot.close();WarpQueue.finish(traveler,flight);return;
                    }
                    player.teleportAsync(destination).copy().orTimeout(20,java.util.concurrent.TimeUnit.SECONDS).whenComplete((ok,err)->{
                        if(!WarpQueue.current(traveler,flight)){slot.close();return;}
                        if(err!=null || !Boolean.TRUE.equals(ok)){
                            slot.close();
                            WarpQueue.finish(traveler,flight);
                            Tasks.player(player,()->MESSAGEUTILS.sendLang(player,"errors.invalid-world"));
                            return;
                        }
                        slot.submit(()->{
                            if(WarpManager.getWarp(id)==this)JiuJiuWarps.getDatabase().addVisit(player,this);
                        });
                        Tasks.player(player,()->{
                            one.oth3r.directionhud.Landmarks.arrived(player);
                            MESSAGEUTILS.sendLang(player,"teleport.success",Map.of("%warp%",getName()));
                            clearPlayer(player);
                            for(String command:CONFIG.getStringList("teleport-commands")){
                                String parsed=PlaceholderHandler.parse(command.replace("%player%",player.getName()),this,player);
                                Tasks.global(()->Bukkit.dispatchCommand(Bukkit.getConsoleSender(),parsed));
                            }
                            Bukkit.getPluginManager().callEvent(new JiuJiuWarpsTeleportEvent(player,this,0));
                        }).whenComplete((v,e)->WarpQueue.finish(traveler,flight));
                    }).exceptionally(ex->{slot.close();WarpQueue.finish(traveler,flight);return null;});
                } catch(RuntimeException error){slot.close();throw error;}
            } catch(RuntimeException error){WarpQueue.finish(traveler,flight);throw error;}
        });}catch(RuntimeException ex){WarpQueue.finish(traveler,flight);throw ex;}
    }

    public void delete() {
        Player player = Bukkit.getPlayer(owner);

        JiuJiuWarpsDeleteEvent deleteEvent = new JiuJiuWarpsDeleteEvent(player, this);
        Bukkit.getServer().getPluginManager().callEvent(deleteEvent);
        if (deleteEvent.isCancelled()) return;

        JiuJiuWarps.getThreadedQueue().submit(() -> {
            JiuJiuWarps.getDatabase().deleteWarp(this);
            if (player != null) Tasks.player(player, () -> MESSAGEUTILS.sendLang(player, "delete.deleted", Map.of("%warp%", getName())));
        });
    }

    private boolean withdrawing;
    public void withdrawMoney() {
        Player player=Bukkit.getPlayer(owner);
        if(player==null) return;
        if(!Tasks.owns(player)) { Tasks.player(player,this::withdrawMoney); return; }
        CurrencyIntegration integration=getCurrencyIntegration();
        double amount;
        synchronized(this) {
            if(withdrawing || earnedMoney<=0 || currency==null || integration==null) {
                MESSAGEUTILS.sendLang(player,"errors.nothing-withdrawable"); return;
            }
            amount=earnedMoney;
            withdrawing=true;
            earnedMoney=0;
        }
        var reservation=JiuJiuWarps.getThreadedQueue().reserve();
        if(reservation==null) {
            synchronized(this) { earnedMoney+=amount; withdrawing=false; }
            com.artillexstudios.jiujiuwarps.guis.Admission.busy(player); return;
        }
        CompletableFuture<Boolean> transfer;
        try { transfer=integration.giveBalance(owner,amount); }
        catch(Throwable error) { reservation.close(); synchronized(this) { earnedMoney+=amount; withdrawing=false; } throw error; }
        transfer.whenComplete((success,error)->{
            if(error!=null || !Boolean.TRUE.equals(success)) {
                reservation.close(); synchronized(this) { earnedMoney+=amount; withdrawing=false; } return;
            }
            reservation.submit(()->JiuJiuWarps.getDatabase().updateWarp(this)).whenComplete((v,e)->{
                synchronized(this) { withdrawing=false; }
                if(e==null) Tasks.player(player,()->MESSAGEUTILS.sendLang(player,"money.got",Map.of("%price%",FormatUtils.formatCurrency(integration,amount))));
            });
        });
    }
}
