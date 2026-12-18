package one.oth3r.directionhud;

import com.artillexstudios.jiujiuwarps.enums.Access;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import one.oth3r.directionhud.SharedPlaces.Place;
import org.bukkit.entity.Player;

import static one.oth3r.directionhud.PlaceBoard.text;

/** A public listing reference, not a command or a retained player callback. */
record Publication(int id,long created,String author,String name) {
    static final String PREFIX="view/";

    static Publication committed(Place added,String error){
        if(error!=null || added==null || !added.visible())return null;
        Warp w=WarpManager.getWarp(added.name(),true);
        if(w==null || w.getAccess()!=Access.PUBLIC || !added.owner().equals(w.getOwner()))return null;
        return new Publication(w.getId(),w.getCreated(),added.author(),added.name());
    }
    // Existing CE animated speaker plus its -10 px advance correction.
    private static final Component SPEAKER=text(Character.toString(0xF7C21)+"\uF809 ",0xffffff)
            .font(Key.key("minecraft:default"));

    Component message(Player p){
        return message(Landmarks.on("notice-speaker") && p.hasResourcePack(),
                Landmarks.loreText(p,"notice-title","发现新地标","New landmark"),
                Landmarks.loreText(p,"notice-from","来自","by"),
                Landmarks.loreText(p,"notice-button","去看看","View"));
    }
    Component message(boolean speaker,String title,String from,String view){
        return (speaker?SPEAKER:Component.empty())
                .append(text(title+" ",0xFFDE99))
                .append(text("「"+name+"」",0xffffff))
                .append(text("  "+from+" ",0xB2A9C8))
                .append(text(author,0xA2E4DD))
                .append(text("  ["+view+"]",0xFFDE99)
                        .clickEvent(ClickEvent.custom(Key.key("jjwarp",PREFIX+id+"/"+created))));
    }

    static Warp resolve(String path){
        if(!path.startsWith(PREFIX) || path.length()>36)return null;
        int slash=path.indexOf('/',PREFIX.length());
        if(slash<0)return null;
        try {
            int id=Integer.parseInt(path,PREFIX.length(),slash,10);
            long created=Long.parseLong(path,slash+1,path.length(),10);
            Warp w=WarpManager.getWarp(id);
            return w!=null && w.getCreated()==created && w.getAccess()==Access.PUBLIC?w:null;
        } catch(NumberFormatException ignored){return null;}
    }
}
