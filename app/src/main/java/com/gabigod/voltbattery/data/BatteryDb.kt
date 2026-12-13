package com.gabigod.voltbattery.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class SessionRow(
    val id: Long,
    val type: Int,
    val startTs: Long,
    val endTs: Long,
    val isOpen: Boolean,
    val startLevel: Int,
    val endLevel: Int,
    val mah: Float,
    val energyWh: Float,
    val screenOnS: Long,
    val screenOffS: Long,
    val screenOnMah: Float,
    val screenOffMah: Float,
    val maxTempC: Float
) {
    val durationMs: Long get() = (if (endTs > 0) endTs else System.currentTimeMillis()) - startTs
}

data class LevelSample(val ts: Long, val level: Int, val screenOn: Boolean)

/** Amostra completa para o gráfico detalhado (%/mA/°C). */
data class MetricSample(val ts: Long, val level: Int, val screenOn: Boolean, val tempC: Float, val ma: Float)

class BatteryDb(context: Context) : SQLiteOpenHelper(context, "volt.db", null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE sessions(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                type INTEGER NOT NULL,
                start_ts INTEGER NOT NULL,
                end_ts INTEGER NOT NULL DEFAULT 0,
                is_open INTEGER NOT NULL DEFAULT 0,
                start_level INTEGER NOT NULL,
                end_level INTEGER NOT NULL,
                mAh REAL NOT NULL DEFAULT 0,
                energy_wh REAL NOT NULL DEFAULT 0,
                screen_on_s INTEGER NOT NULL DEFAULT 0,
                screen_off_s INTEGER NOT NULL DEFAULT 0,
                screen_on_mah REAL NOT NULL DEFAULT 0,
                screen_off_mah REAL NOT NULL DEFAULT 0,
                max_temp_c REAL NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL(
            """CREATE TABLE samples(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                level INTEGER NOT NULL,
                screen_on INTEGER NOT NULL,
                temp_c REAL NOT NULL,
                current_ma REAL NOT NULL
            )"""
        )
        db.execSQL("CREATE INDEX idx_sessions_start ON sessions(start_ts)")
        db.execSQL("CREATE INDEX idx_samples_ts ON samples(ts)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // v1: no migrations yet.
    }

    fun insertOpenSession(type: Int, ts: Long, level: Int): Long {
        val values = ContentValues().apply {
            put("type", type)
            put("start_ts", ts)
            put("end_ts", 0L)
            put("is_open", 1)
            put("start_level", level)
            put("end_level", level)
        }
        return writableDatabase.insert("sessions", null, values)
    }

    fun updateSession(
        id: Long,
        endTs: Long,
        endLevel: Int,
        mah: Float,
        energyWh: Float,
        screenOnS: Long,
        screenOffS: Long,
        screenOnMah: Float,
        screenOffMah: Float,
        maxTempC: Float
    ) {
        val values = ContentValues().apply {
            put("end_ts", endTs)
            put("end_level", endLevel)
            put("mAh", mah.toDouble())
            put("energy_wh", energyWh.toDouble())
            put("screen_on_s", screenOnS)
            put("screen_off_s", screenOffS)
            put("screen_on_mah", screenOnMah.toDouble())
            put("screen_off_mah", screenOffMah.toDouble())
            put("max_temp_c", maxTempC.toDouble())
        }
        writableDatabase.update("sessions", values, "id=?", arrayOf(id.toString()))
    }

    fun closeSession(id: Long, endTs: Long, endLevel: Int) {
        val values = ContentValues().apply {
            put("end_ts", endTs)
            put("end_level", endLevel)
            put("is_open", 0)
        }
        writableDatabase.update("sessions", values, "id=?", arrayOf(id.toString()))
    }

    fun lastOpenSession(): SessionRow? {
        readableDatabase.rawQuery(
            "SELECT * FROM sessions WHERE is_open=1 ORDER BY id DESC LIMIT 1", null
        ).use { c ->
            return if (c.moveToFirst()) readSession(c) else null
        }
    }

    fun recentSessions(limit: Int): List<SessionRow> {
        val out = ArrayList<SessionRow>(limit)
        readableDatabase.rawQuery(
            "SELECT * FROM sessions WHERE is_open=0 OR end_ts>0 ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) out.add(readSession(c))
        }
        return out
    }

    fun insertSample(ts: Long, level: Int, screenOn: Boolean, tempC: Float, currentMa: Float) {
        val values = ContentValues().apply {
            put("ts", ts)
            put("level", level)
            put("screen_on", if (screenOn) 1 else 0)
            put("temp_c", tempC.toDouble())
            put("current_ma", currentMa.toDouble())
        }
        writableDatabase.insert("samples", null, values)
    }

    fun samplesSince(ts: Long): List<LevelSample> {
        val out = ArrayList<LevelSample>()
        readableDatabase.rawQuery(
            "SELECT ts, level, screen_on FROM samples WHERE ts>=? ORDER BY ts ASC",
            arrayOf(ts.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(LevelSample(c.getLong(0), c.getInt(1), c.getInt(2) != 0))
            }
        }
        return out
    }

    /** Amostras completas (com corrente e temperatura) desde [ts], para o gráfico detalhado. */
    fun metricSamplesSince(ts: Long): List<MetricSample> {
        val out = ArrayList<MetricSample>()
        readableDatabase.rawQuery(
            "SELECT ts, level, screen_on, temp_c, current_ma FROM samples WHERE ts>=? ORDER BY ts ASC",
            arrayOf(ts.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    MetricSample(
                        c.getLong(0), c.getInt(1), c.getInt(2) != 0,
                        c.getFloat(3), c.getFloat(4)
                    )
                )
            }
        }
        return out
    }

    data class Totals(val dischargeMah: Float, val chargeMah: Float, val screenOnS: Long, val screenOffS: Long)

    /** Totals for sessions that ended after [sinceTs]. */
    fun totalsSince(sinceTs: Long): Totals {
        var discharge = 0f
        var charge = 0f
        var onS = 0L
        var offS = 0L
        readableDatabase.rawQuery(
            "SELECT type, mAh, screen_on_s, screen_off_s FROM sessions WHERE end_ts>=? OR is_open=1",
            arrayOf(sinceTs.toString())
        ).use { c ->
            while (c.moveToNext()) {
                if (c.getInt(0) == SessionStats.TYPE_CHARGE) charge += c.getFloat(1)
                else discharge += c.getFloat(1)
                onS += c.getLong(2)
                offS += c.getLong(3)
            }
        }
        return Totals(discharge, charge, onS, offS)
    }

    fun deleteOlderThan(ts: Long) {
        writableDatabase.delete("sessions", "is_open=0 AND end_ts<?", arrayOf(ts.toString()))
        writableDatabase.delete("samples", "ts<?", arrayOf(ts.toString()))
    }

    private fun readSession(c: android.database.Cursor): SessionRow = SessionRow(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        type = c.getInt(c.getColumnIndexOrThrow("type")),
        startTs = c.getLong(c.getColumnIndexOrThrow("start_ts")),
        endTs = c.getLong(c.getColumnIndexOrThrow("end_ts")),
        isOpen = c.getInt(c.getColumnIndexOrThrow("is_open")) != 0,
        startLevel = c.getInt(c.getColumnIndexOrThrow("start_level")),
        endLevel = c.getInt(c.getColumnIndexOrThrow("end_level")),
        mah = c.getFloat(c.getColumnIndexOrThrow("mAh")),
        energyWh = c.getFloat(c.getColumnIndexOrThrow("energy_wh")),
        screenOnS = c.getLong(c.getColumnIndexOrThrow("screen_on_s")),
        screenOffS = c.getLong(c.getColumnIndexOrThrow("screen_off_s")),
        screenOnMah = c.getFloat(c.getColumnIndexOrThrow("screen_on_mah")),
        screenOffMah = c.getFloat(c.getColumnIndexOrThrow("screen_off_mah")),
        maxTempC = c.getFloat(c.getColumnIndexOrThrow("max_temp_c"))
    )

    companion object {
        private const val DB_VERSION = 1
    }
}
