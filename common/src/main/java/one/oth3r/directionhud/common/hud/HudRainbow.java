package one.oth3r.directionhud.common.hud;

import one.oth3r.directionhud.common.LoopManager;
import java.awt.Color;

/** A snapshot of the HUD animation phase. No reference to a player or mutable cursor. */
public record HudRainbow(float start, float step) {
    public static HudRainbow current() {
        return new HudRainbow(LoopManager.rainbowF, 5f);
    }

    public int rgb(int index) {
        return Color.HSBtoRGB((start + index * step) / 360f, 1f, 1f) & 0xffffff;
    }
}
