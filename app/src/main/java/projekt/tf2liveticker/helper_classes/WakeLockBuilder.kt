package projekt.tf2liveticker.helper_classes

import android.content.Context
import android.content.Context.POWER_SERVICE
import android.os.PowerManager
import androidx.core.content.ContextCompat.getSystemService

class WakeLockBuilder {
    fun createWakeLock(WAKELOCK_TIMEOUT: Long, context: Context): PowerManager.WakeLock {
        val wakeLock: PowerManager.WakeLock =
            (context.getSystemService(POWER_SERVICE) as PowerManager).run {
                newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MatchForegroundService::MatchForegroundWakeLock").apply {
                    acquire(WAKELOCK_TIMEOUT)
                }
            }
        return wakeLock
    }
}