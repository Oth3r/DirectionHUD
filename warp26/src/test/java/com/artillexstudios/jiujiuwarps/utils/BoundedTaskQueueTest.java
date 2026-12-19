package com.artillexstudios.jiujiuwarps.utils;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;
class BoundedTaskQueueTest {
    private BoundedTaskQueue queue() { return new BoundedTaskQueue("queue-regression",64,Logger.getAnonymousLogger()); }
    @Test void rejectsOverflowWithoutBlockingAndDrainsAcceptedWritesBeforeClose() throws Exception {
        var queue=queue(); var release=new CountDownLatch(1); var entered=new CountDownLatch(1); var closed=new CountDownLatch(1);
        var ran=new AtomicInteger();
        queue.submit(()->{ entered.countDown(); try { release.await(); } catch(InterruptedException e) { throw new RuntimeException(e); } ran.incrementAndGet(); });
        assertTrue(entered.await(2,TimeUnit.SECONDS));
        for(int i=0;i<63;i++) queue.submit(ran::incrementAndGet);
        assertTimeout(java.time.Duration.ofMillis(200),()->assertThrows(RejectedExecutionException.class,()->queue.submit(()->{})));
        assertEquals(63,queue.pending());
        assertTimeout(java.time.Duration.ofMillis(200),()->queue.closeAfterDrain(()->{ assertEquals(64,ran.get()); closed.countDown(); }));
        assertThrows(RejectedExecutionException.class,()->queue.submit(()->{}));
        assertFalse(closed.await(30,TimeUnit.MILLISECONDS));
        release.countDown();
        assertTrue(closed.await(3,TimeUnit.SECONDS));
    }
    @Test void idleFreezeRejectsNewReservationsBeforeUnload() {
        var queue=queue();
        assertTrue(queue.freezeIfIdle());
        assertNull(queue.reserve());
        assertThrows(RejectedExecutionException.class,()->queue.submit(()->{}));
        queue.closeAfterDrain(()->{});
    }

    @Test void reservedPaymentWriteCanFinishAfterStopBegins() throws Exception {
        var queue=queue(); var slot=queue.reserve(); var closed=new CountDownLatch(1); var saved=new AtomicInteger();
        assertNotNull(slot); queue.closeAfterDrain(closed::countDown);
        assertNull(queue.reserve()); assertFalse(closed.await(25,TimeUnit.MILLISECONDS));
        slot.submit(saved::incrementAndGet).get(2,TimeUnit.SECONDS);
        assertTrue(closed.await(2,TimeUnit.SECONDS)); assertEquals(1,saved.get());
    }
    @Test void nestedWritesDoNotDeadlockOrNeedAnotherSlot() throws Exception {
        var queue=queue(); var ran=new AtomicInteger();
        queue.submit(()->queue.submit(ran::incrementAndGet).join()).get(2,TimeUnit.SECONDS);
        assertEquals(1,ran.get()); queue.closeAfterDrain(()->{});
    }
    @Test void unusedAndConsumedAdmissionDoNotLeakCapacity() throws Exception {
        var queue=queue();
        for(int i=0;i<1000;i++) assertTrue(queue.withAdmission(()->{}));
        for(int i=0;i<100;i++) {
            var future=new CompletableFuture<Void>();
            assertTrue(queue.withAdmission(()->queue.submit(()->{}).whenComplete((v,e)->future.complete(null))));
            future.get(2,TimeUnit.SECONDS);
        }
        var reserved=new ArrayList<BoundedTaskQueue.Reservation>();
        for(int i=0;i<64;i++) { var slot=queue.reserve(); assertNotNull(slot); reserved.add(slot); }
        assertNull(queue.reserve()); reserved.forEach(BoundedTaskQueue.Reservation::close);
        queue.closeAfterDrain(()->{});
    }
    @Test void failuresCompleteAndReleaseCapacity() throws Exception {
        var queue=queue();
        assertThrows(ExecutionException.class,()->queue.submit(()->{ throw new IllegalArgumentException("expected probe"); }).get(2,TimeUnit.SECONDS));
        queue.submit(()->{}).get(2,TimeUnit.SECONDS);
        queue.closeAfterDrain(()->{});
    }
}
