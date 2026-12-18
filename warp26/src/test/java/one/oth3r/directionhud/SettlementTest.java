package one.oth3r.directionhud;

import java.util.UUID;
import java.util.logging.Logger;
import java.nio.file.*;
import java.util.ArrayList;
import java.sql.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.artillexstudios.jiujiuwarps.utils.BoundedTaskQueue;
import city.jiujiu.lib.services.CurrencyService;

class SettlementTest {
    @TempDir Path root;
    final UUID player=UUID.randomUUID(), target=UUID.randomUUID();
    final CurrencyService wallet=mock(CurrencyService.class);
    private SharedPlaces board()throws Exception{
        when(wallet.available("u")).thenReturn(true);
        return new SharedPlaces(root.resolve("places.json"),Logger.getAnonymousLogger());
    }
    @Test void bothVotesShareTheWriterGuardButPinAndOtherPlayersDoNot()throws Exception{
        try(var b=board()){
            var place=new SharedPlaces.Place(target,UUID.randomUUID(),"System","Test","","PLAYER_HEAD","world",0,70,0,true,1);
            b.startVoteCooldown(player,0);
            assertEquals(0,b.voteRemaining(player));
            b.startVoteCooldown(player,30);
            assertEquals(0,b.voteRemaining(place.owner()));
            for(String action:java.util.List.of("up","down","pin")){
                var result=new java.util.concurrent.CompletableFuture<Long>();
                b.promote(player,place,action,10,wallet,(error,seconds)->result.complete(seconds));
                long remaining=result.get(3,java.util.concurrent.TimeUnit.SECONDS);
                if(action.equals("pin"))assertEquals(0,remaining);
                else assertTrue(remaining>0 && remaining<=30);
            }
            verify(wallet,never()).withdrawAndGetBalance(any(),anyString(),anyDouble());
            b.prune(System.currentTimeMillis()+31000L);
            assertEquals(0,b.voteRemaining(player));
        }
    }
    @Test void sqlStartupDefersLegacyParsingToMigration()throws Exception{
        Path path=root.resolve("shared-places.json");
        Files.writeString(path,"{broken");
        try(var b=new SharedPlaces(path,Logger.getAnonymousLogger(),true)){
            assertTrue(b.read().places().isEmpty());
            assertThrows(com.google.gson.JsonParseException.class,()->SharedPlaces.legacy(path));
        }
        assertEquals("{broken",Files.readString(path));
        Files.writeString(path,"{\"places\":[],\"stars\":{}}");
        assertTrue(SharedPlaces.legacy(path).places().isEmpty());
    }
    @Test void fullQueueNeverDebitsAndEveryFailureReleasesAdmission()throws Exception{
        var q=new BoundedTaskQueue("admission",64,Logger.getAnonymousLogger());
        var held=new ArrayList<BoundedTaskQueue.Reservation>();
        try(var b=board()){
            for(int n=0;n<64;n++)held.add(q.reserve());
            assertThrows(IllegalArgumentException.class,()->SharedPlaces.admitted(q,()->
                    b.settle(player,target,"publish",5,"u",wallet,()->fail("should not save"))));
            verify(wallet,never()).withdrawAndGetBalance(any(),anyString(),anyDouble());
            held.removeFirst().close();
            for(int n=0;n<80;n++)assertThrows(java.io.IOException.class,()->
                    SharedPlaces.admitted(q,()->{throw new java.io.IOException("probe");}));
            SharedPlaces.admitted(q,()->q.submit(()->{}).join());
        }finally{held.forEach(BoundedTaskQueue.Reservation::close);q.closeAfterDrain(()->{});}
    }
    @Test void unconfirmedDebitIsNotRetriedAcrossReopen()throws Exception{
        when(wallet.withdrawAndGetBalance(player,"u",5)).thenReturn(CurrencyService.Result.failure(5,"PlayerPoints transfer unconfirmed"));
        for(int i=0;i<2;i++)try(var b=board()){
            assertThrows(IllegalArgumentException.class,()->b.settle(player,target,"publish",5,"u",wallet,()->fail("should not save")));
        }
        verify(wallet,times(1)).withdrawAndGetBalance(player,"u",5);
        assertTrue(Files.exists(root.resolve("pending-"+player+".json")));
    }
    @Test void failureAfterCommitKeepsReceiptWithoutFreeListing()throws Exception{
        when(wallet.withdrawAndGetBalance(player,"u",5)).thenReturn(CurrencyService.Result.success(0));
        String url="jdbc:h2:mem:paid";
        try(var b=board();var check=DriverManager.getConnection(url);var q=check.createStatement()){
            q.execute("CREATE TABLE result(id INT PRIMARY KEY)");
            assertThrows(IllegalArgumentException.class,()->b.settle(player,target,"publish",5,"u",wallet,()->{
                try{
                    PaidWrite.save(DriverManager.getConnection(url),c->c.createStatement().executeUpdate("INSERT INTO result VALUES(1)"),
                            ignored->{throw new IllegalStateException("cache unavailable");});
                }catch(SQLException e){throw new IllegalStateException(e);}
            }));
            try(var rs=q.executeQuery("SELECT id FROM result")){assertTrue(rs.next());}
            verify(wallet,never()).depositAndGetBalance(any(),anyString(),anyDouble());
            assertTrue(Files.exists(root.resolve("pending-"+player+".json")));
        }
    }
    @Test void confirmedRollbackRefundsOnceAndAllowsRetry()throws Exception{
        when(wallet.withdrawAndGetBalance(player,"u",5)).thenReturn(CurrencyService.Result.success(0));
        when(wallet.depositAndGetBalance(player,"u",5)).thenReturn(CurrencyService.Result.success(5));
        String url="jdbc:h2:mem:rollbackPayment";
        try(var b=board();var check=DriverManager.getConnection(url);var q=check.createStatement()){
            q.execute("CREATE TABLE result(id INT PRIMARY KEY)");
            assertThrows(IllegalArgumentException.class,()->b.settle(player,target,"publish",5,"u",wallet,()->{
                try{
                    PaidWrite.save(DriverManager.getConnection(url),c->{
                        c.createStatement().executeUpdate("INSERT INTO result VALUES(1)");
                        throw new SQLException("write failure");
                    },ignored->fail("must not publish"));
                }catch(SQLException e){throw new IllegalStateException(e);}
            }));
            try(var rs=q.executeQuery("SELECT id FROM result")){assertFalse(rs.next());}
            verify(wallet,times(1)).depositAndGetBalance(player,"u",5);
            assertFalse(Files.exists(root.resolve("pending-"+player+".json")));
        }
    }
}
