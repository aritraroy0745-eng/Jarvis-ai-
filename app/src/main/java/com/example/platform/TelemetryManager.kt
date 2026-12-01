package com.example.platform

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.example.model.DeviceTelemetry
import com.example.model.SimOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TelemetryManager(private val context: Context) {

    fun collectTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalMem = memInfo.totalMem.coerceAtLeast(1L)
        val usedMem = (totalMem - memInfo.availMem).coerceAtLeast(0L)
        val ramPct = ((usedMem.toDouble() / totalMem.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        val usedGb = String.format(Locale.US, "%.1f GB", usedMem / 1_073_741_824.0)
        val totalGb = String.format(Locale.US, "%.1f GB", totalMem / 1_073_741_824.0)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorage = stat.totalBytes.coerceAtLeast(1L)
        val availStorage = stat.availableBytes
        val storageUsedPct = (((totalStorage - availStorage).toDouble() / totalStorage.toDouble()) * 100.0)
            .toInt().coerceIn(0, 100)
        val storageFreeGb = String.format(Locale.US, "%.1f GB", availStorage / 1_073_741_824.0)

        val (netConnected, netLabel) = readNetworkStatus()

        val now = Date()
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            ramUsedPercent = ramPct,
            ramUsedGb = usedGb,
            ramTotalGb = totalGb,
            storageUsedPercent = storageUsedPct,
            storageFreeGb = storageFreeGb,
            networkLabel = netLabel,
            isNetworkConnected = netConnected,
            currentTime = timeFmt.format(now),
            currentDate = dateFmt.format(now),
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
    }

    private fun readNetworkStatus(): Pair<Boolean, String> {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false to "Offline"
        val network = cm.activeNetwork ?: return false to "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return false to "Offline"
        val connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val label = when {
            !connected -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "5G/LTE"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
        return connected to label
    }

    fun getSupportedSimOptions(): List<SimOption> {
        val options = mutableListOf(SimOption(-1, "Ask", "Choose per call"))
        val hasPhoneState = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPhoneState) return options

        try {
            val subManager = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val subs = subManager?.activeSubscriptionInfoList.orEmpty()
            subs.sortedBy { it.simSlotIndex }.forEach { info ->
                val slotNum = info.simSlotIndex + 1
                val carrier = info.carrierName?.toString()?.takeIf { it.isNotBlank() } ?: "Carrier"
                options.add(SimOption(info.simSlotIndex, "SIM $slotNum", carrier))
            }
        } catch (_: SecurityException) {
            // Permission revoked mid-call
        }
        return options
    }
}
