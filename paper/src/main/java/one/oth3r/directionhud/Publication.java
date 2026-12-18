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
    Component message(Player p){
        return message(Landmarks.loreText(p,"notice-prefix","[地标]","[Landmark]"),
                Landmarks.loreText(p,"notice-published","发布了","published"),
                Landmarks.loreText(p,"notice-view","查看","View"));
    }
    Component message(String prefix,String verb,String view){
        return text(prefix+" ",0xA2E4DD)
                .append(text(author,0xFFDE99)).append(text(" "+verb+" ",0xDBE7F4))
                .append(text("「"+name+"」",0xffffff))
                .append(text(" ["+view+"]",0xA2E4DD)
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
