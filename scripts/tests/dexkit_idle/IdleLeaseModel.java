import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

// Offline model only. No Android, DexKit or production code is loaded.
// Time is controlled by the test; a tick is not a proposed timeout.
public class IdleLeaseModel {
    static void require(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    static final class Fake {
        final AtomicInteger closes = new AtomicInteger();
        void query() { require(closes.get() == 0, "use after retirement"); }
        void close() { require(closes.incrementAndGet() == 1, "double close"); }
    }

    static final class Slot {
        final List<Fake> created = new ArrayList<>();
        Fake current;
        int users;
        long idleSince;

        synchronized Lease take() {
            if (current == null) {
                current = new Fake();
                created.add(current);
            }
            current.query();
            users++;
            return new Lease(this, current);
        }

        synchronized void release(Fake f, long now) {
            require(current == f && users > 0, "stale lease");
            if (--users == 0) idleSince = now;
        }

        synchronized void sweep(long now) {
            if (users == 0 && current != null && now - idleSince >= 10) {
                current.close();
                current = null;
            }
        }
    }

    static final AtomicLong clock = new AtomicLong();
    static final class Lease implements AutoCloseable {
        final Slot slot;
        final Fake bridge;
        final AtomicBoolean returned = new AtomicBoolean();
        Lease(Slot slot, Fake bridge) { this.slot=slot; this.bridge=bridge; }
        public void close() {
            if (returned.compareAndSet(false, true)) slot.release(bridge, clock.get());
        }
    }

    static final Map<String,Slot> slots = new ConcurrentHashMap<>();
    static Slot path(String name) { return slots.computeIfAbsent(name, k -> new Slot()); }

    static void independentPaths() {
        Slot a=path("a"), b=path("b");
        Lease held=a.take();
        Fake old=held.bridge;
        try (Lease ignored=b.take()) {
            throw new IllegalStateException("simulated query error");
        } catch (IllegalStateException expected) {
            require("simulated query error".equals(expected.getMessage()), "unexpected failure");
        }
        clock.set(100);
        a.sweep(100);
        b.sweep(100);
        old.query();
        require(b.created.get(0).closes.get()==1, "other path did not retire");
        held.close();
        held.close();
        a.sweep(109);
        old.query();
        a.sweep(110);
        a.sweep(110);
        require(old.closes.get()==1, "retirement count");
        clock.set(110);
        try (Lease next=a.take()) { require(next.bridge!=old, "retired instance reused"); }
        a.sweep(120);
    }

    static void race(ExecutorService pool, int round) throws Exception {
        Slot slot=path("shared");
        long now=clock.addAndGet(20);
        int before=slot.created.size();
        CyclicBarrier start=new CyclicBarrier(8);
        List<Future<Lease>> requests=new ArrayList<>();
        for (int i=0;i<8;i++) requests.add(pool.submit(() -> {
            start.await(5, TimeUnit.SECONDS);
            return path("shared").take();
        }));
        List<Lease> group=new ArrayList<>();
        for (Future<Lease> request:requests) group.add(request.get(6,TimeUnit.SECONDS));
        Lease last=group.get(0);
        require(slot.created.size()==before+1, "duplicate rebuild");
        for (int i=1;i<8;i++) {
            require(group.get(i).bridge==last.bridge, "split instance");
            group.get(i).close();
        }
        clock.set(now+50);
        CyclicBarrier gate=new CyclicBarrier(3);
        Future<?> release=pool.submit(() -> {
            gate.await(5,TimeUnit.SECONDS);
            last.close();
            return true;
        });
        Future<Lease> query=pool.submit(() -> {
            gate.await(5,TimeUnit.SECONDS);
            return slot.take();
        });
        Future<?> scan=pool.submit(() -> {
            gate.await(5,TimeUnit.SECONDS);
            slot.sweep(clock.get());
            return true;
        });
        release.get(6,TimeUnit.SECONDS);
        scan.get(6,TimeUnit.SECONDS);
        try (Lease active=query.get(6,TimeUnit.SECONDS)) {
            require(active.bridge==last.bridge, "premature retirement round "+round);
            clock.addAndGet(100);
            slot.sweep(clock.get());
            active.bridge.query();
        }
        slot.sweep(clock.addAndGet(10));
        require(last.bridge.closes.get()==1, "leak");
    }

    public static void main(String[] args) throws Exception {
        independentPaths();
        ExecutorService pool=Executors.newFixedThreadPool(8);
        try {
            for (int i=0;i<200;i++) race(pool,i);
        } finally {
            pool.shutdownNow();
        }
        int total=0;
        for (Slot slot:slots.values()) {
            require(slot.users==0, "unreturned lease");
            for (Fake f:slot.created) {
                require(f.closes.get()==1, "invalid final count");
                total++;
            }
        }
        System.out.println("PASS: 200 rounds, 8 concurrent acquisitions per round, "+total+" fake instances each closed once");
    }
}
