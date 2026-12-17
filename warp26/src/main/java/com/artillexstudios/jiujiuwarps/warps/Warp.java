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
    private volatile Map<UUID, Integer> rating = new java.util.concurrent.ConcurrentHashMap<>();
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
        JiuJiuWarps.getThreadedQueue().submit(() -> {
            favorites = JiuJiuWarps.getDatabase().getFavorites(this);
            rating = new java.util.concurrent.ConcurrentHashMap<>(JiuJiuWarps.getDatabase().getAllRatings(this));
            visits = JiuJiuWarps.getDatabase().getVisits(this);
            uniqueVisits = JiuJiuWarps.getDatabase().getUniqueVisits(this);
            whitelisted = new java.util.concurrent.CopyOnWriteArrayList<>(JiuJiuWarps.getDatabase().getAccessList(this, AccessList.WHITELIST));
            blacklisted = new java.util.concurrent.CopyOnWriteArrayList<>(JiuJiuWarps.getDatabase().getAccessList(this, AccessList.BLACKLIST));
        });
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

    public void applyStoredText(String name,String description) { this.name=name; this.description=description; WarpBridge.invalidate(); }

    public boolean setName(String name) {
        if (JiuJiuWarps.getDatabase().warpExists(name)) return false;
        this.name = name;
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

    public Map<UUID, Integer> getAllRatings() {
        return rating;
    }

    public float getRating() {
        return (float) rating.values().stream().mapToDouble(Integer::doubleValue).average().orElse(0);
    }

    public int getRatingAmount() {
        return rating.size();
    }

    public void setRating(HashMap<UUID, Integer> rating) {
        this.rating = new java.util.concurrent.ConcurrentHashMap<>(rating);
    }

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

    public boolean isPaid() {
        return currency != null && teleportPrice > 0 && getCurrencyOptions() != null;
    }

    public CompletableFuture<Boolean> isDangerous() {
        if (!CONFIG.getBoolean("check-unsafe-warps",true)) return CompletableFuture.completedFuture(false);
        Location target=location.clone();
        if(target.getWorld()==null) return CompletableFuture.completedFuture(true);
        CompletableFuture<Boolean> result=new CompletableFuture<>();
        target.getWorld().getChunkAtAsync(target).whenComplete((chunk,error) -> {
            if(error!=null) { result.completeExceptionally(error); return; }
            Tasks.region(target, () -> {
                try {
                    Block at=target.getBlock();
                    result.complete(!at.getType().isAir() || !at.getRelative(BlockFace.UP).getType().isAir() || !at.getRelative(BlockFace.DOWN).getType().isSolid());
                } catch(Throwable failure) { result.completeExceptionally(failure); }
            });
        });
        return result;
    }

    private final ExpiringIds confirmUnsafe = new ExpiringIds();
    private final ExpiringIds confirmPaid = new ExpiringIds();
    public void clearPlayer(Player player) { confirmUnsafe.remove(player.getUniqueId()); confirmPaid.remove(player.getUniqueId()); }

    public void teleportPlayer(Player player) {
        if (!Tasks.owns(player)) { Tasks.player(player, () -> teleportPlayer(player)); return; }
        if (CONFIG.getInt("teleport-delay-seconds",3)<=0 || player.hasPermission("jiujiuwarps.delay-bypass")) {
            completeTeleportPlayer(player);
            return;
        }
        validateTeleport(player, false, bool -> {
            if (!bool) return;
            Scheduler.get().run(player, task -> {
                player.closeInventory();
            }, () -> {});
            WarpQueue.addToQueue(player, this);
        });
    }

    public void validateTeleport(Player player, boolean noConfirm, Consumer<Boolean> response) {
        if (!Tasks.owns(player)) { Tasks.player(player, () -> validateTeleport(player,noConfirm,response)); return; }
        if (WarpManager.getWarp(id)!=this || !player.isOnline()) { response.accept(false); return; }
        if (!location.isWorldLoaded()) {
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                MESSAGEUTILS.sendLang(player, "errors.invalid-world");
                response.accept(false);
                return;
            }
            location.setWorld(world);
        }

        if (player.hasPermission("jiujiuwarps.admin.bypass")) {
            response.accept(true);
            return;
        }

        boolean isOwner = player.getUniqueId().equals(owner);
        if (!isOwner && isPaid() && !confirmPaid.has(player.getUniqueId())) {
            confirmPaid.add(player.getUniqueId(), CONFIG.getLong("confirmation-milliseconds"));
            MESSAGEUTILS.sendLang(player, "confirm.paid",
                    Map.of("%warp%", getName(), "%price%",
                            getCurrencyOptions().displayName()
                                    .replace("%price%", WarpPlaceholders.format(teleportPrice))
                    ));
            response.accept(false);
            return;
        }

        isDangerous().whenComplete((dangerous,error) -> Tasks.player(player, () -> {
            if (error != null) { MESSAGEUTILS.sendLang(player,"errors.invalid-world"); response.accept(false); return; }
            if (WarpManager.getWarp(id)!=this) { response.accept(false); return; }
            {
                if (dangerous && !confirmUnsafe.has(player.getUniqueId())) {
                    confirmUnsafe.add(player.getUniqueId(), CONFIG.getLong("confirmation-milliseconds"));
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

            // check balance
            if (!isOwner && isPaid() && getCurrencyIntegration().getBalance(player) < teleportPrice) {
                MESSAGEUTILS.sendLang(player, "errors.not-enough-balance");
                response.accept(false);
                return;
            }

            response.accept(true);
        }));
    }

    public void completeTeleportPlayer(Player player) {
        if (!Tasks.owns(player)) { Tasks.player(player, () -> completeTeleportPlayer(player)); return; }
        if (!WarpQueue.begin(player)) return;
        validateTeleport(player,true,valid -> {
            if(!valid) { WarpQueue.finish(player); return; }
            boolean paid=!player.getUniqueId().equals(owner) && isPaid();
            var integration=getCurrencyIntegration();
            var event=new JiuJiuWarpsPreTeleportEvent(player,this,paid?teleportPrice:0);
            Bukkit.getPluginManager().callEvent(event);
            if(event.isCancelled()) { WarpQueue.finish(player); return; }
            double price=event.getTeleportPrice();
            if(!Double.isFinite(price) || price<0) { WarpQueue.finish(player); return; }
            var paymentSlot=JiuJiuWarps.getThreadedQueue().reserve();
            var visitSlot=JiuJiuWarps.getThreadedQueue().reserve();
            if(paymentSlot==null || visitSlot==null) {
                if(paymentSlot!=null) paymentSlot.close();
                if(visitSlot!=null) visitSlot.close();
                WarpQueue.finish(player);
                com.artillexstudios.jiujiuwarps.guis.Admission.busy(player);
                return;
            }
            Location destination=location.clone();
            player.closeInventory();
            CompletableFuture<Boolean> payment;
            try { payment=paid && price>0 ? integration.takeBalance(player.getUniqueId(),price) : CompletableFuture.completedFuture(true); }
            catch(Throwable failure) { paymentSlot.close(); visitSlot.close(); WarpQueue.finish(player); throw failure; }
            payment.whenComplete((success,error)->{
                if(error!=null || !Boolean.TRUE.equals(success)) {
                    paymentSlot.close(); visitSlot.close(); WarpQueue.finish(player);
                    Tasks.player(player,()->MESSAGEUTILS.sendLang(player,"errors.not-enough-balance"));
                    return;
                }
                boolean charged=paid && price>0;
                var settled=new java.util.concurrent.atomic.AtomicBoolean();
                Runnable abort=()->{
                    if(!settled.compareAndSet(false,true))return;
                    paymentSlot.close();
                    visitSlot.close();
                    WarpQueue.finish(player);
                    if(charged) {
                        String details="传送退款待核对 player="+player.getUniqueId()+" warp="+id+" amount="+price;
                        try {
                            integration.giveBalance(player.getUniqueId(),price).whenComplete((ok,failure)->{
                                if(failure!=null || !Boolean.TRUE.equals(ok)) JiuJiuWarps.getInstance().getLogger().severe(details);
                            });
                        } catch(RuntimeException failure){ JiuJiuWarps.getInstance().getLogger().severe(details); }
                    }
                    Tasks.player(player,()->MESSAGEUTILS.sendLang(player,"errors.invalid-world"));
                };
                try {
                    Tasks.player(player,()->{
                        if(WarpManager.getWarp(id)!=this || !destination.equals(location) || !player.isOnline()){
                            abort.run(); return;
                        }
                        player.teleportAsync(destination).whenComplete((teleported,teleportError)->{
                            if(teleportError!=null || !Boolean.TRUE.equals(teleported)) { abort.run(); return; }
                            if(!settled.compareAndSet(false,true))return;
                            if(charged) paymentSlot.submit(()->{
                                synchronized(this) { earnedMoney+=price; }
                                JiuJiuWarps.getDatabase().updateWarp(this);
                            });
                            else paymentSlot.close();
                            visitSlot.submit(()->JiuJiuWarps.getDatabase().addVisit(player,this));
                            Tasks.player(player,()->{
                                MESSAGEUTILS.sendLang(player,"teleport.success",Map.of("%warp%",getName()));
                                clearPlayer(player);
                                for(String command:CONFIG.getStringList("teleport-commands")) {
                                    String parsed=PlaceholderHandler.parse(command.replace("%player%",player.getName()),this,player);
                                    Tasks.global(()->Bukkit.dispatchCommand(Bukkit.getConsoleSender(),parsed));
                                }
                                Bukkit.getPluginManager().callEvent(new JiuJiuWarpsTeleportEvent(player,this,paid?price:0));
                            }).whenComplete((v,e)->WarpQueue.finish(player));
                        });
                    }).whenComplete((v,e)->{if(e!=null)abort.run();});
                } catch(RuntimeException failure) {abort.run();}
            });
        });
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
