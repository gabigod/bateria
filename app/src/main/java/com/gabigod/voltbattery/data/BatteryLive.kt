package com.gabigod.voltbattery.data

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Holds the latest [Snapshot] and lets UI components observe updates.
 * Listeners are invoked on the monitor's (main) thread.
 * Also keeps a short in-memory window of recent current readings for the
 * real-time sparkline (last ~35 minutes, capped at 1200 points).
 */
object BatteryLive {

    @Volatile
    var snap: Snapshot = Snapshot.EMPTY
        private set

    private val listeners = CopyOnWriteArrayList<(Snapshot) -> Unit>()

    private val bufLock = Any()
    private val currentBuf = ArrayDeque<Pair<Long, Float>>()

    fun publish(snapshot: Snapshot) {
        snap = snapshot
        for (l in listeners) {
            try {
                l(snapshot)
            } catch (_: Exception) {
                // A broken listener must not kill the monitor loop.
            }
        }
    }

    fun addListener(listener: (Snapshot) -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: (Snapshot) -> Unit) {
        listeners.remove(listener)
    }

    /** Called by the monitor on every tick; keeps the sparkline fed. */
    fun pushCurrent(ts: Long, ma: Float) {
        synchronized(bufLock) {
            currentBuf.addLast(ts to ma)
            val cutoff = ts - 35 * 60_000L
            while (currentBuf.size > 1200 || currentBuf.first().first < cutoff) {
                currentBuf.removeFirst()
            }
        }
    }

    /** Signed current readings (mA) from the last [windowMs] milliseconds. */
    fun currentWindow(windowMs: Long): List<Float> {
        val cutoff = System.currentTimeMillis() - windowMs
        synchronized(bufLock) {
            val out = ArrayList<Float>(currentBuf.size)
            for ((ts, ma) in currentBuf) {
                if (ts >= cutoff) out.add(ma)
            }
            return out
        }
    }
}
