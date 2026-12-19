package one.oth3r.directionhud;

import java.util.UUID;
import java.util.logging.Logger;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.time.Duration;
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
    private SharedPlaces.Place listing() {
        return new SharedPlaces.Place(target,player,"tester","test","","PLAYER_HEAD","world",0,64,0,true,1);
    }

    private void awaitIdle(SharedPlaces board, BoundedTaskQueue queue) throws Exception {
        // The completion callback can run just before the worker's finally block.
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
        while(!board.prepareUnload(queue)) {
            if(System.nanoTime()>=deadline)fail("writer did not quiesce");
            Thread.sleep(1);
        }
    }

    @Test void unloadIsRejectedWhileWalletSettlementIsInFlightAndAcceptedAfterDrain()throws Exception{
        var entered=new java.util.concurrent.CountDownLatch(1);
        var release=new java.util.concurrent.CountDownLatch(1);
        when(wallet.withdrawAndGetBalance(player,"u",5)).thenAnswer(inv->{
            entered.countDown();
            assertTrue(release.await(3,java.util.concurrent.TimeUnit.SECONDS));
            return CurrencyService.Result.success(0);
        });
        var q=new BoundedTaskQueue("unload-test",64,Logger.getAnonymousLogger());
        try(var b=board()){
            var owner=player;
            var place=listing();
            var done=new java.util.concurrent.CompletableFuture<String>();
            b.submit(null,state->state.change(owner,null,place,false,30),place,5,wallet,"u",null,null,done::complete);
            assertTrue(entered.await(2,java.util.concurrent.TimeUnit.SECONDS));
            assertTimeout(Duration.ofMillis(200),()->assertFalse(b.prepareUnload(q)));
            assertTrue(q.hasCapacity());
            release.countDown();
            assertNull(done.get(3,java.util.concurrent.TimeUnit.SECONDS));
            awaitIdle(b,q);
            assertNull(q.reserve());
            assertTrue(b.read().places().contains(place));
            verify(wallet,times(1)).withdrawAndGetBalance(player,"u",5);
            assertFalse(Files.exists(root.resolve("pending-"+player+".json")));
        } finally {
            release.countDown();
            q.closeAfterDrain(()->{});
        }
    }

    @Test void unloadIsRejectedWhenTheSharedDatabaseQueueIsBusy()throws Exception{
        var q=new BoundedTaskQueue("unload-test",64,Logger.getAnonymousLogger());
        try(var b=board()){
            var slot=q.reserve();
            assertNotNull(slot);
            assertFalse(b.prepareUnload(q));
            slot.close();
            assertTrue(b.prepareUnload(q));
            b.resumeAfterVeto(q);
            assertTrue(q.hasCapacity());
            var done=new CompletableFuture<String>();
            b.submit(state->state,done::complete);
            assertNull(done.get(3,TimeUnit.SECONDS));
            awaitIdle(b,q);
        } finally {
            q.closeAfterDrain(()->{});
        }
    }

    @Test void forcedCloseNeverJoinsWalletOrDebitsQueuedWorkAndPreservesUncertainReceipt() throws Exception {
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var callbacks=new AtomicInteger();
        when(wallet.withdrawAndGetBalance(player,"u",5)).thenAnswer(inv->{
            entered.countDown();
            if(!release.await(5,TimeUnit.SECONDS)) throw new IllegalStateException("test timeout");
            return CurrencyService.Result.success(0);
        });
        var place=listing();
        var b=board();
        try {
            b.submit(null,s->s.change(player,null,place,false,30),place,5,wallet,"u",null,null,e->callbacks.incrementAndGet());
            assertTrue(entered.await(3,TimeUnit.SECONDS));
            b.submit(null,s->s,place,5,wallet,"u",null,null,e->callbacks.incrementAndGet());
            assertTimeout(Duration.ofMillis(200),b::close);
            assertTrue(Files.exists(root.resolve("pending-"+player+".json")));
        } finally {
            release.countDown();
            b.close();
        }
        assertTrue(b.awaitStopped(3,TimeUnit.SECONDS));
        assertEquals(0,callbacks.get());
        assertTrue(b.read().places().isEmpty());
        try(var next=board()){
            assertThrows(IllegalArgumentException.class,()->next.settle(player,target,"publish",5,"u",wallet,()->fail("retry")));
        }
        verify(wallet,times(1)).withdrawAndGetBalance(player,"u",5);
        verify(wallet,never()).depositAndGetBalance(any(),anyString(),anyDouble());
    }

    @Test void stopBeforeWithdrawalLeavesNoFalsePendingReceipt() throws Exception {
        try(var b=board()){
            when(wallet.available("u")).thenAnswer(inv->{ b.close(); return true; });
            assertThrows(IllegalArgumentException.class,()->b.settle(player,target,"publish",5,"u",wallet,()->fail("save")));
            assertFalse(Files.exists(root.resolve("pending-"+player+".json")));
            verify(wallet,never()).withdrawAndGetBalance(any(),anyString(),anyDouble());
        }
    }

    @Test void approvedUnloadBlocksNewChargesAndDoesNotLeakSlotsAfterVeto() throws Exception {
        var q=new BoundedTaskQueue("unload-test",64,Logger.getAnonymousLogger());
        try(var b=board()){
            var place=listing();
            var rejected=new AtomicInteger();
            for(int i=0;i<100;i++){
                assertTrue(b.prepareUnload(q));
                assertFalse(b.prepareUnload(q));
                assertNull(q.reserve());
                b.submit(null,s->s,place,5,wallet,"u",null,null,e->{if(e!=null)rejected.incrementAndGet();});
                b.resumeAfterVeto(q);
            }
            assertEquals(100,rejected.get());
            assertTrue(q.hasCapacity());
            verify(wallet,never()).withdrawAndGetBalance(any(),anyString(),anyDouble());
        } finally {q.closeAfterDrain(()->{});}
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
