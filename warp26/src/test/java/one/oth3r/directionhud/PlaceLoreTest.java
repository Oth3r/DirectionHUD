package one.oth3r.directionhud;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlaceLoreTest {
    private static final PlainTextComponentSerializer TEXT=PlainTextComponentSerializer.plainText();

    private static List<Component> labels(SharedPlaces.Place e){
        return PlaceBoard.labels("建筑",e.author(),"坐标类型：","发布玩家：");
    }
    @Test void iconModePreservesZerosAndUsesOnlyTheSelectedGlyphs(){
        var row=PlaceBoard.stats(true,"访问",3,"热度",0,"暂无评分",0);
        assertEquals("\ue001 访问 3  \ue002 热度 0  \ue003 暂无评分",TEXT.serialize(row));
        assertEquals("\ue001 访问 3  \ue003 4.8",TEXT.serialize(PlaceBoard.stats(true,"访问",3,null,0,"暂无评分",4.8f)));
        assertEquals(List.of("发布玩家：测试"),PlaceBoard.labels("","测试","坐标类型：","发布玩家：").stream().map(TEXT::serialize).toList());
    }

    @Test void wrapsLongDigitsAndChineseWithoutLosingCharacters(){
        var lines=new ArrayList<Component>();
        PlaceBoard.description(lines,"1".repeat(34)+"\n"+"风".repeat(14)+"🌸",126);
        assertEquals(List.of("1".repeat(21),"1".repeat(13),"风".repeat(14),"🌸"),lines.stream().map(TEXT::serialize).toList());
        for(var line:lines){
            assertEquals(0xffffff,line.color().value());
            assertEquals(TextDecoration.State.FALSE,line.decoration(TextDecoration.BOLD));
        }
    }

    @Test void emptyDescriptionHasNoEmptyParagraph(){
        var e=new SharedPlaces.Place(UUID.randomUUID(),UUID.randomUUID(),"Krypton_QG","云海","", "PLAYER_HEAD","hidden",1,2,3,true,1);
        var title=PlaceBoard.placeName(e,"置顶",126);
        assertTrue(TEXT.serialize(title).matches("云海 {10,}\\[置顶\\]"));
        assertEquals("云海",TEXT.serialize(PlaceBoard.placeName(e,"",126)));
        assertEquals(TextDecoration.State.FALSE,title.children().getLast().decoration(TextDecoration.BOLD));
        var stats=PlaceBoard.stats(false,"访问",2,"热度",0,"暂无评分",0);
        var lines=PlaceBoard.loreBody(e,labels(e),126,stats);
        assertEquals(List.of("坐标类型：建筑","发布玩家：Krypton_QG","","","访问 2   热度 0   ★ 暂无评分",""),lines.stream().map(TEXT::serialize).map(String::strip).toList());
        assertEquals(TextDecoration.State.TRUE,lines.get(3).decoration(TextDecoration.STRIKETHROUGH));
        assertEquals(TextDecoration.State.TRUE,title.decoration(TextDecoration.BOLD));
    }

    @Test void disabledFeaturesAreDifferentFromZeroAndNoRatings(){
        assertEquals("访问 0   热度 0   ★ 暂无评分",TEXT.serialize(PlaceBoard.stats(false,"访问",0,"热度",0,"暂无评分",0)));
        assertEquals("访问 2   热度 -1   ★ 4.8",TEXT.serialize(PlaceBoard.stats(false,"访问",2,"热度",-1,"暂无评分",4.78f)));
        assertEquals("访问 2   热度 0",TEXT.serialize(PlaceBoard.stats(false,"访问",2,"热度",0,null,5)));
        assertEquals("Visits 0   ★ Not rated",TEXT.serialize(PlaceBoard.stats(false,"Visits",0,null,3,"Not rated",0)));
        assertEquals("访问 2",TEXT.serialize(PlaceBoard.stats(false,"访问",2,null,3,null,5)));
    }
    @Test void pinnedListingKeepsNameAndSeparatesTextStatsAndActions(){
        String name="云".repeat(18);
        var e=new SharedPlaces.Place(UUID.randomUUID(),UUID.randomUUID(),"Krypton_QG",name,"欢迎参观\n"+"1".repeat(26),
                "PLAYER_HEAD","hidden",1,2,3,true,1);
        assertEquals(name+"  [置顶]",TEXT.serialize(PlaceBoard.placeName(e,"置顶",126)));
        var lines=PlaceBoard.loreBody(e,labels(e),126,PlaceBoard.stats(false,"访问",2,"热度",12,"暂无评分",4.8f));
        assertEquals(List.of("坐标类型：建筑","发布玩家：Krypton_QG","","欢迎参观","1".repeat(21),"11111","","","访问 2   热度 12   ★ 4.8",""),
                lines.stream().map(TEXT::serialize).map(String::strip).toList());
        assertEquals(TextDecoration.State.TRUE,lines.get(7).decoration(TextDecoration.STRIKETHROUGH));
        assertEquals(1,lines.stream().filter(row->row.decoration(TextDecoration.STRIKETHROUGH)==TextDecoration.State.TRUE).count());
    }
}
