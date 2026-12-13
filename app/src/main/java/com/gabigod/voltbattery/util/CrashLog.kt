package com.gabigod.voltbattery.util

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Grava falhas em crash.txt (diretório externo do app) para diagnóstico:
 * o usuário pode enviar o arquivo e descobrimos a causa sem logcat.
 */
object CrashLog {

    fun write(context: Context, t: Throwable, where: String) {
        try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            val f = File(dir, "crash.txt")
            val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
            f.writeText(
                "quando: $stamp\n" +
                    "onde: $where\n" +
                    "aparelho: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
                    "android: API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})\n\n" +
                    Log.getStackTraceString(t)
            )
        } catch (_: Throwable) {
            // diagnóstico nunca pode causar outro crash
        }
    }
}
