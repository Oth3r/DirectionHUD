package one.oth3r.directionhud.utils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import one.oth3r.directionhud.DirectionHUD;
import one.oth3r.directionhud.PacketHelper;
import one.oth3r.directionhud.PlayerLoops;
import one.oth3r.directionhud.common.Assets;
import one.oth3r.directionhud.common.files.playerdata.CachedPData;
import one.oth3r.directionhud.common.files.playerdata.PlayerData;
import one.oth3r.directionhud.common.files.playerdata.PData;
import one.oth3r.directionhud.common.hud.module.ModuleInstructions;
import one.oth3r.directionhud.common.utils.*;
import one.oth3r.directionhud.common.template.PlayerTemplate;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.util.RayTraceResult;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public class DPlayer extends PlayerTemplate {
    private static final Gson PACKETS = new GsonBuilder().disableHtmlEscaping().create();
    private org.bukkit.entity.Player player;
    private PlayerLoops.Position remote;
    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null || getClass() != obj.getClass()) {
            return false;
        }
        DPlayer other = (DPlayer) obj;
        return player == other.player;
    }
    @Override
    public int hashCode() {
        return System.identityHashCode(player);
    }

    @Override public boolean openSettings(String page) {
        if(player==null)return false;
        DirectionHUD plugin=DirectionHUD.getPlugin(DirectionHUD.class);
        if(!plugin.hasBoard() || !player.hasPermission("jjcoor.board") || !player.hasPermission("directionhud.destination"))return false;
        runOwned(()->plugin.openSettings(player,page));
        return true;
    }

    public DPlayer() {}

    public DPlayer(org.bukkit.entity.Player bukkitPlayer) {
        player = bukkitPlayer;
    }

    public DPlayer(String identifier) {
        if (identifier == null || identifier.isBlank()) return;
        if (identifier.length() == 36 && identifier.contains("-")) {
            try { player = Bukkit.getPlayer(UUID.fromString(identifier)); }
            catch (IllegalArgumentException malformed) { return; }
        } else player = Bukkit.getPlayerExact(identifier);
        if (player != null && !Bukkit.isOwnedByCurrentRegion(player)) {
            remote = PlayerLoops.snapshot(player);
            if (remote == null) player = null;
        }
    }

    @Override
    public boolean isValid() {
        return player != null;
    }

    @Override
    public String trackingKey() {
        return player == null || !one.oth3r.directionhud.common.files.FileData.socialEnabled()
                ? null : PlayerLoops.trackingKey(player);
    }

    @Override
    public boolean allows(String feature) {
        return player != null && one.oth3r.directionhud.common.files.FileData.socialEnabled()
                && PlayerLoops.allows(player, feature);
    }

    @Override
    public void settingsChanged() { PlayerLoops.refresh(this); }

    @Override
    public void reloadData() { PlayerLoops.reload(this); }

    @Override
    public void runOwned(Runnable action) {
        if (player == null || !PlayerLoops.ready(player)) return;
        schedule(() -> { if (PlayerLoops.ready(player)) action.run(); });
    }

    @Override
    public void reloadDataOwned() { schedule(this::reloadData); }

    private void schedule(Runnable action) {
        if (player == null) return;
        if (Bukkit.isOwnedByCurrentRegion(player)) action.run();
        else if (DirectionHUD.getData().getPlugin().isEnabled())
            player.getScheduler().run(DirectionHUD.getData().getPlugin(), ignored -> {
                if (player.isOnline()) action.run();
            }, null);
    }

    @Override
    public void performCommand(String cmd) {
        player.performCommand(cmd);
    }

    @Override
    public void sendMessage(CTxT message) {
        var text = message.b();
        runOwned(() -> one.oth3r.directionhud.WarpMessages.chat(player,text));
    }

    @Override
    public void sendActionBar(CTxT message) {
        player.sendActionBar(message.b());
    }

    @Override
    public void displayBossBar(CTxT message) {
        DirectionHUD.getData().getBossBarManager().display(this,message);
    }

    @Override
    public void removeBossBar() {
        DirectionHUD.getData().getBossBarManager().removePlayer(this);
    }

    @Override
    public void sendPDataPackets() {
        // if player has DirectionHUD on client, send pData to client
        if (DirectionHUD.getData().getClientPlayers().contains(this)) {
            PacketHelper.sendPacket(this,Assets.packets.PLAYER_DATA,PACKETS.toJson(this.getPData()));
        }
    }

    @Override
    public void sendHUDPackets(ModuleInstructions instructions) {
        PacketHelper.sendPacket(this, Assets.packets.HUD, Helper.getGson().toJson(instructions));
    }

    @Override
    public String getName() {
        return player.getName();
    }

    @Override
    public PData getPData() {
        return PlayerData.getPData(this);
    }

    @Override
    public CachedPData getPCache() {
        return PlayerData.getPCache(this);
    }

    @Override
    public String getUUID() {
        return player.getUniqueId().toString();
    }

    @Override
    public String getSpawnDimension() {
        return "";
    }

    public CompletableFuture<String> getRespawnLocationAsync() {
        CompletableFuture<String> future = new CompletableFuture<>();

        var task = player.getScheduler().run(DirectionHUD.getData().getPlugin(), ignored -> {
            try {
            Location location = player.getRespawnLocation();
            World world;
            if (location == null) world = Bukkit.getWorlds().getFirst();
            else world = location.getWorld();

            future.complete(Utl.dim.format(world));
            } catch (RuntimeException ex) { future.completeExceptionally(ex); }
        }, () -> future.cancel(false));
        if (task == null) future.cancel(false);

        return future;
    }

    @Override
    public String getDimension() {
        return remote != null && !Bukkit.isOwnedByCurrentRegion(player) ? remote.dimension() : Utl.dim.format(player.getWorld());
    }

    @Override
    public int getTimeOfDay() {
        return (int) player.getWorld().getTime() % 24000;
    }

    @Override
    public long getWorldTime() {
        // this is the player time, fix when there is an issue todo
        return player.getPlayerTime();
    }

    @Override
    public boolean hasStorm() {
        return player.getWorld().hasStorm();
    }

    @Override
    public boolean hasThunderstorm() {
        return player.getWorld().isThundering();
    }

    /**
     * gets the light level.
     *
     * @param lookTarget if enabled, it will get the light level of the next closest target after the player's target-look block
     * @return an int array, 2 in length, first entry for the skylight, second entry for the block light. -1 is returned if not found
     */
    @Override
    public int[] getLightLevels(boolean lookTarget) {
        Location location = player.getLocation();

        // if getting the look target
        if (lookTarget) {
            // ray trace
            RayTraceResult result = player.rayTraceBlocks(5);
            // if possible
            if (result != null && result.getHitBlock() != null) {
                Block block = result.getHitBlock();
                // if not passible, the block that is the hit face
                if (!block.isPassable()) {
                    BlockFace face = result.getHitBlockFace();
                    // if null, null, but else get the location
                    if (face == null) location = null;
                    else {
                        location = block.getRelative(face).getLocation();
                    }
                }
                // else get the passible block location
                else location = block.getLocation();
            }
            // if not possible, null
            else location = null;

            // if null return bad data
            if (location == null) return new int[]{-1,-1};
        }

        // return the gathered data
        return new int[]{
                location.getBlock().getLightFromSky(),
                location.getBlock().getLightFromBlocks()
        };
    }

    @Override
    public float getYaw() {
        return player.getLocation().getYaw();
    }

    @Override
    public float getPitch() {
        return player.getLocation().getPitch();
    }

    @Override
    public Vec getVec() {
        if (remote != null && !Bukkit.isOwnedByCurrentRegion(player)) return remote.vector();
        Location loc = player.getLocation();
        return new Vec(loc.getX(), loc.getY(), loc.getZ());
    }

    @Override
    public Loc getLoc() {
        if (isValid()) return new Loc(this);
        else return new Loc();
    }

    public org.bukkit.entity.Player getPlayer() {
        return player;
    }

    @Override
    public void spawnParticle(ParticleType particleType, Vec position) {
        player.spawnParticle(Particle.DUST,position.getX(),position.getY(),position.getZ(),1,getParticle(particleType));
    }

    public Particle.DustOptions getParticle(ParticleType particleType) {
        String color;
        float size;

        switch (particleType) {
            case DEST -> {
                color = this.getPData().getDEST().getSetting().getParticles().getDestColor();
                size = 3;
            }
            case LINE -> {
                color = this.getPData().getDEST().getSetting().getParticles().getLineColor();
                size = 1;
            }
            case TRACKING -> {
                color = this.getPData().getDEST().getSetting().getParticles().getTrackingColor();
                size = 0.5f;
            }
            default -> {
                color = "#000000";
                size = 1;
            }
        }

        int[] rgb = CUtl.color.RGB(color);
        // return the particle options
        return new Particle.DustOptions(Color.fromRGB(rgb[0],rgb[1],rgb[2]), size);
    }
}
