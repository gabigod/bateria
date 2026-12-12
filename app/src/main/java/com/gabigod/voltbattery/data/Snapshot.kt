package com.gabigod.voltbattery.data

/** Immutable snapshot of the battery published by the monitor service on every tick. */
data class Snapshot(
    val ts: Long = 0L,
    val level: Int = 0,
    val status: Int = 0,
    val plugged: Int = 0,
    /** Signed current in mA: negative = discharging, positive = charging. */
    val currentMa: Float = 0f,
    val voltageMv: Int = 0,
    val tempC: Float = 0f,
    /** Remaining capacity reported by the fuel gauge, in mAh. -1 when unsupported. */
    val chargeCounterMah: Float = -1f,
    val screenOn: Boolean = false,
    /** Battery cycle count. -1 when unsupported. */
    val cycleCount: Int = -1,
    val health: Int = 0,
    val session: SessionStats = SessionStats(),
    val rates: Rates = Rates(),
    /** Estimated full capacity in mAh. -1 when unknown. */
    val fullMah: Float = -1f
) {
    val isCharging: Boolean
        get() = plugged != 0

    companion object {
        val EMPTY = Snapshot()
    }
}

/** Live accumulators of the current charge/discharge session. */
data class SessionStats(
    val type: Int = TYPE_DISCHARGE,
    val startTs: Long = 0L,
    val startLevel: Int = 0,
    val mah: Float = 0f,
    val energyWh: Float = 0f,
    val screenOnS: Long = 0L,
    val screenOffS: Long = 0L,
    val screenOnMah: Float = 0f,
    val screenOffMah: Float = 0f,
    val maxTempC: Float = 0f,
    /** Time-weighted average current magnitude in mA. */
    val avgCurrentMa: Float = 0f
) {
    companion object {
        const val TYPE_DISCHARGE = 0
        const val TYPE_CHARGE = 1
    }
}

/** Discharge rates in percent per hour. -1 means "not enough data". */
data class Rates(
    val screenOn: Float = -1f,
    val screenOff: Float = -1f,
    val combined: Float = -1f,
    /** Share of session time spent with the screen on, 0..1. */
    val shareScreenOn: Float = 0.5f
)
