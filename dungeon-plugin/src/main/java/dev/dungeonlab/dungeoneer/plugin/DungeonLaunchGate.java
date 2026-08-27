package dev.dungeonlab.dungeoneer.plugin;

import java.util.concurrent.atomic.AtomicBoolean;

public final class DungeonLaunchGate {
    private final AtomicBoolean active = new AtomicBoolean();

    public boolean tryAcquire() {
        return active.compareAndSet(false, true);
    }

    public void release() {
        active.set(false);
    }

    public boolean active() {
        return active.get();
    }
}
