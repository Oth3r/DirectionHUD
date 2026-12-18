package one.oth3r.directionhud;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlaceLoreTest {
    private static final PlainTextComponentSerializer TEXT=PlainTextComponentSerializer.plainText();

    @Test void wrapsLongDigitsAndChineseWithoutLosingCharacters(){
        var lines=new ArrayList<Component>();
        PlaceBoard.description(lines,"1".repeat(34)+"\n"+"风".repeat(14)+"🌸",126);
        assertEquals(List.of("1".repeat(21),"1".repeat(13),"风".repeat(14),"🌸"),lines.stream().map(TEXT::serialize).toList());
        for(var line:lines){
            assertEquals(0xffffff,line.color().value());
            assertEquals(TextDecoration.State.FALSE,line.decoration(TextDecoration.BOLD));
        }
    }

    @Test void compactMineTooltip(){
        var e=new SharedPlaces.Place(UUID.randomUUID(),UUID.randomUUID(),"Krypton_QG","云海","", "PLAYER_HEAD","hidden",1,2,3,true,1);
        var title=PlaceBoard.placeName(e,"置顶中");
        assertEquals("云海  置顶中",TEXT.serialize(title));
        assertEquals(TextDecoration.State.TRUE,title.decoration(TextDecoration.BOLD));
        assertEquals("建筑  ·  Krypton_QG",TEXT.serialize(PlaceBoard.byline("建筑",e.author())));
        assertEquals("访问 2",TEXT.serialize(PlaceBoard.stats("访问",2,"热度",0,0)));
        assertEquals("访问 2   热度 -1   ★ 4.8",TEXT.serialize(PlaceBoard.stats("访问",2,"热度",-1,4.78f)));
    }
}
