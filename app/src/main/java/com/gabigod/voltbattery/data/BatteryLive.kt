package com.gabigod.voltbattery.data

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Holds the latest [Snapshot] and lets UI components observe updates.
 * Listeners are invoked on the monitor's (main) thread.
 */
object BatteryLive {

    @Volatile
    var snap: Snapshot = Snapshot.EMPTY
        private set

    private val listeners = CopyOnWriteArrayList<(Snapshot) -> Unit>()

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
}
