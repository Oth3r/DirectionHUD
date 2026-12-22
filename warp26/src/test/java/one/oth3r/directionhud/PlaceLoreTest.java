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
    @Test void listFontIsScopedToBoardWithoutChangingTitleCodes(){
        for (var tab : SharedPlaces.Tab.values()) {
            for (boolean split : new boolean[]{false,true}) {
                var title = PlaceBoard.menuTitle(tab,0,1,split);
                assertEquals("jj_post_261223:board",title.font().asString());
                assertEquals(0xffffff,title.color().value());
                String codes = TEXT.serialize(title);
                assertEquals(PlaceBoard.title(tab,0,1,split),codes);
                assertEquals(0xe102+tab.ordinal()*2,codes.charAt(5));
                assertEquals(tab==SharedPlaces.Tab.ALL && split?0xe13c:0xe10a,codes.charAt(9));
                assertEquals(0xe10c,codes.charAt(13));
                assertTrue(codes.endsWith("\ue110\ue111\ue11a\ue110\ue111"));
            }
        }
        assertEquals("jj_coords_261218_c19936a:menu",CoordinateSettings.title(0,List.of(),false).font().asString());
        String longPage=PlaceBoard.title(SharedPlaces.Tab.ALL,99,100,false);
        assertTrue(longPage.endsWith("\ue124\ue124\ue111\ue110\ue110\ue11a\ue111\ue110\ue110"));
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

    private static SharedPlaces.Place place(String name){
        return new SharedPlaces.Place(UUID.randomUUID(),UUID.randomUUID(),"Krypton_QG",name,"",
                "PLAYER_HEAD","hidden",1,2,3,true,1);
    }
    @Test void pinCardUsesTheExistingDangoAndTheApprovedFrame(){
        var e=place("云海小镇");
        var title=PlaceBoard.placeName(e,"置顶",126,true);
        assertEquals(title,PlaceBoard.placeName(e,"置顶卡",126,true));
        var card=title.children().getLast();
        assertEquals(TextDecoration.State.TRUE,title.decoration(TextDecoration.BOLD));
        assertEquals(TextDecoration.State.FALSE,card.decoration(TextDecoration.BOLD));
        assertEquals(net.kyori.adventure.text.format.ShadowColor.none(),card.shadowColor());
        assertEquals("\ub015"+"\ue121\ub016".repeat(9)+"\ue121\ub018\ue123\ue120\ue121\ue001\ue152置顶卡",TEXT.serialize(card));
        for(var part:card.children()){
            var glyph=TEXT.serialize(part);
            if(glyph.startsWith("\ue001")){
                assertEquals("jiujiu_island_arrival_20261117:icons",part.font().asString());
                assertEquals(0xffffff,part.color().value());
            }else if(glyph.equals("置顶卡")){
                assertEquals("minecraft:default",part.font().asString());
                assertEquals(0x693854,part.color().value());
            }else if(glyph.charAt(0)<0xe000){
                assertEquals("nameplates:default",part.font().asString());
                assertEquals(0xffd9cb,part.color().value());
            }else assertEquals("jj_coords_261218_c19936a:menu",part.font().asString());
        }
    }
    @Test void pinCardNeverCutsLongNamesOrInheritsBoldPadding(){
        for(int len=1;len<=18;len++){
            var name="云".repeat(len);
            var title=PlaceBoard.placeName(place(name),"置顶卡",126,true);
            var padding=title.children().getFirst();
            assertEquals(TextDecoration.State.FALSE,padding.decoration(TextDecoration.BOLD));
            assertTrue(TEXT.serialize(title).startsWith(name+"  "));
            assertEquals(Math.max(8,106-10*len),TEXT.serialize(padding).chars().map(c->c==' '?4:1).sum());
        }
    }
    @Test void customAndDisabledLabelsDoNotLeakGlyphs(){
        var e=place("海湾");
        assertEquals("海湾",TEXT.serialize(PlaceBoard.placeName(e,"",126,true)));
        for(String custom:List.of("Pinned","推荐","节日精选")){
            assertEquals(TEXT.serialize(PlaceBoard.placeName(e,custom,126,false)),
                    TEXT.serialize(PlaceBoard.placeName(e,custom,126,true)));
        }
        assertTrue(TEXT.serialize(PlaceBoard.placeName(e,"置顶",126,false)).matches("海湾 +\\[置顶卡\\]"));
    }
    @Test void pinnedAndOrdinaryRowsAreSeparatedOnTheFirstPage(){
        var first=PlaceBoard.layout(28,2,0,true);
        assertEquals(2,first.count());
        assertEquals(2,first.pinCount());
        assertEquals(0,first.index(0));
        assertEquals(1,first.index(1));
        assertEquals(-1,first.index(2));
        assertEquals(2,first.index(7));
        assertEquals(22,first.index(27));
        var second=PlaceBoard.layout(29,2,1,true);
        assertEquals(2,second.count());
        assertEquals(23,second.index(0));
        assertEquals(-1,second.index(27));
    }
    @Test void manyPinnedEntriesStayInTheirOwnTopRow(){
        var page=PlaceBoard.layout(40,10,0,true);
        assertEquals(2,page.count());
        assertEquals(0,page.index(0));
        assertEquals(6,page.index(6));
        assertEquals(10,page.index(7));
        var ordinary=PlaceBoard.layout(40,10,1,true);
        assertEquals(7,ordinary.index(0));
        assertEquals(31,ordinary.index(7));
        assertEquals(39,ordinary.index(15));
        assertEquals(-1,ordinary.index(16));
        assertEquals(-1,ordinary.index(27));
    }
    @Test void sectionSwitchKeepsTheExistingContinuousGrid(){
        var page=PlaceBoard.layout(29,2,0,false);
        assertFalse(page.split());
        assertEquals(0,page.index(0));
        assertEquals(27,page.index(27));
    }
    @Test void emptyDescriptionHasNoEmptyParagraph(){
        var e=new SharedPlaces.Place(UUID.randomUUID(),UUID.randomUUID(),"Krypton_QG","云海","", "PLAYER_HEAD","hidden",1,2,3,true,1);
        var title=PlaceBoard.placeName(e,"置顶",126,false);
        assertTrue(TEXT.serialize(title).matches("云海 {10,}\\[置顶卡\\]"));
        assertEquals("云海",TEXT.serialize(PlaceBoard.placeName(e,"",126,true)));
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
        assertEquals(name+"  [置顶卡]",TEXT.serialize(PlaceBoard.placeName(e,"置顶",126,false)));
        var lines=PlaceBoard.loreBody(e,labels(e),126,PlaceBoard.stats(false,"访问",2,"热度",12,"暂无评分",4.8f));
        assertEquals(List.of("坐标类型：建筑","发布玩家：Krypton_QG","","欢迎参观","1".repeat(21),"11111","","","访问 2   热度 12   ★ 4.8",""),
                lines.stream().map(TEXT::serialize).map(String::strip).toList());
        assertEquals(TextDecoration.State.TRUE,lines.get(7).decoration(TextDecoration.STRIKETHROUGH));
        assertEquals(1,lines.stream().filter(row->row.decoration(TextDecoration.STRIKETHROUGH)==TextDecoration.State.TRUE).count());
    }
}
