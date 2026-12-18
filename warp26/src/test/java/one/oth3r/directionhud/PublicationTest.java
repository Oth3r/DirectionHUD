package one.oth3r.directionhud;

import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import com.artillexstudios.jiujiuwarps.warps.WarpManager;
import com.artillexstudios.jiujiuwarps.warps.Warp;
import com.artillexstudios.jiujiuwarps.enums.Access;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class PublicationTest {
    @Test void onlyTheViewButtonHasAnActionAndItContainsNoPlayerText(){
        var notice=new Publication(27,123456L,"Krypton_QG","/op @a <red>");
        var line=notice.message(true,"发现新地标","来自","去看看");
        assertEquals(Character.toString(0xF7C21)+"\uF809 发现新地标 「/op @a <red>」  来自 Krypton_QG  [去看看]",
                PlainTextComponentSerializer.plainText().serialize(line));
        assertEquals("minecraft:default",line.font().asString());
        assertEquals("New landmark 「/op @a <red>」  by Krypton_QG  [View]",
                PlainTextComponentSerializer.plainText().serialize(notice.message(false,"New landmark","by","View")));
        assertNull(line.clickEvent());
        for(var part:line.children().subList(0,line.children().size()-1))assertNull(part.clickEvent());
        var event=line.children().getLast().clickEvent();
        assertEquals(ClickEvent.Action.CUSTOM,event.action());
        assertEquals("jjwarp:view/27/123456",((ClickEvent.Payload.Custom)event.payload()).key().asString());
    }
    @Test void rejectedOrUnpublishedOperationsNeverProduceANotice(){
        var draft=new SharedPlaces.Place(UUID.randomUUID(),UUID.randomUUID(),"test","house","","PLAYER_HEAD","world",1,2,3,true,1);
        assertNull(Publication.committed(null,null));
        assertNull(Publication.committed(draft,"余额不足"));
        assertNull(Publication.committed(draft.edit("house","","PLAYER_HEAD",false),null));
        assertNull(Publication.committed(draft,null));
        for(String invalid:new String[]{"view/","view/-/2","view/3/","view/2/123/1","view/1/123","view/"+"1".repeat(200)})
            assertNull(Publication.resolve(invalid));
    }
    @Test void linkOnlyResolvesToTheSamePublicListing(){
        var added=new SharedPlaces.Place(UUID.randomUUID(),UUID.randomUUID(),"Alice","展厅","","PLAYER_HEAD","world",1,2,3,true,1);
        Warp warp=mock(Warp.class);
        when(warp.getId()).thenReturn(27);
        when(warp.getCreated()).thenReturn(678L);
        when(warp.getName()).thenReturn(added.name());
        when(warp.getOwner()).thenReturn(added.owner());
        when(warp.getAccess()).thenReturn(Access.PUBLIC);
        WarpManager.add(warp);
        try {
            assertEquals(new Publication(27,678L,"Alice","展厅"),Publication.committed(added,null));
            assertNull(Publication.committed(added,"发布失败"));
            assertSame(warp,Publication.resolve("view/27/678"));
            assertNull(Publication.resolve("view/27/677"));
            when(warp.getAccess()).thenReturn(Access.PRIVATE);
            assertNull(Publication.resolve("view/27/678"));
            assertNull(Publication.committed(added,null));
        } finally { WarpManager.remove(warp); }
        assertNull(Publication.resolve("view/27/678"));
    }
}
