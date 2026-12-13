package com.gabigod.voltbattery.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.gabigod.voltbattery.R
import com.gabigod.voltbattery.data.BatteryLive
import com.gabigod.voltbattery.databinding.ActivityMainBinding
import com.gabigod.voltbattery.service.MonitorService
import com.gabigod.voltbattery.util.Fmt

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* no-op */ }

    private val liveListener: (com.gabigod.voltbattery.data.Snapshot) -> Unit = { snap ->
        try {
            binding.hdrLevel.text = Fmt.pct(snap.level)
        } catch (_: Exception) {
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            boot(savedInstanceState)
        } catch (t: Throwable) {
            com.gabigod.voltbattery.util.CrashLog.write(this, t, "MainActivity.onCreate")
            android.util.Log.e("Volt", "startup failed", t)
            android.widget.Toast.makeText(
                this,
                "Erro ao iniciar o app — detalhes em crash.txt",
                android.widget.Toast.LENGTH_LONG
            ).show()
            finish()
        }
    }

    private fun boot(savedInstanceState: Bundle?) {
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.hdrLevel.text = Fmt.pct(BatteryLive.snap.level)
        BatteryLive.addListener(liveListener)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.container, DischargeFragment(), TAB_DISCHARGE)
                .commit()
        }

        binding.bottomNav.setOnItemSelectedListener { item ->
            val tag = when (item.itemId) {
                R.id.nav_discharge -> TAB_DISCHARGE
                R.id.nav_charge -> TAB_CHARGE
                R.id.nav_health -> TAB_HEALTH
                R.id.nav_history -> TAB_HISTORY
                else -> return@setOnItemSelectedListener false
            }
            val existing = supportFragmentManager.findFragmentByTag(tag)
            val tx = supportFragmentManager.beginTransaction()
            supportFragmentManager.fragments.forEach { tx.hide(it) }
            if (existing != null) tx.show(existing)
            else tx.add(R.id.container, newTabFragment(tag), tag)
            tx.commit()
            true
        }

        maybeRequestNotificationPermission()
        MonitorService.start(this)
    }

    override fun onDestroy() {
        BatteryLive.removeListener(liveListener)
        super.onDestroy()
    }

    private fun newTabFragment(tag: String) = when (tag) {
        TAB_CHARGE -> ChargeFragment()
        TAB_HEALTH -> HealthFragment()
        TAB_HISTORY -> HistoryFragment()
        else -> DischargeFragment()
    }

    private fun maybeRequestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** Navega programaticamente para uma aba (atalho dos cards). */
    fun goToTab(tag: String) {
        val itemId = when (tag) {
            TAB_CHARGE -> R.id.nav_charge
            TAB_HEALTH -> R.id.nav_health
            TAB_HISTORY -> R.id.nav_history
            else -> R.id.nav_discharge
        }
        binding.bottomNav.selectedItemId = itemId
    }

    companion object {
        const val TAB_DISCHARGE = "tab_discharge"
        const val TAB_CHARGE = "tab_charge"
        const val TAB_HEALTH = "tab_health"
        const val TAB_HISTORY = "tab_history"
    }
}
