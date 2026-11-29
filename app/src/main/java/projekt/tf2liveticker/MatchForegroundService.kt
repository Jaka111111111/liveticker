package projekt.tf2liveticker

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.ServiceCompat
import androidx.work.ListenableWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import projekt.tf2liveticker.helper_classes.NotificationHelper
import projekt.tf2liveticker.helper_classes.WakeLockBuilder


class MatchForegroundService() : Service() {

    private val serviceScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(p0: Intent?): IBinder? = null



    @SuppressLint("ScheduleExactAlarm")
    @RequiresApi(Build.VERSION_CODES.Q)
    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            NotificationHelper.buildForegroundNotification(this),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )


        val wakeLock = WakeLockBuilder().createWakeLock(
            MilliSecondConverter.HOURS_3, //hmmm
            applicationContext)

        serviceScope.launch {
            val storageRepository = MatchStorageRepository(applicationContext!!)
            val repository = MatchRepository()
            var matchesToUpdate = storageRepository.getActiveMatches()
            var updateCounter = 0
            try {
                while (matchesToUpdate.isNotEmpty()) {
                    wakeLock.acquire(MilliSecondConverter.MINUTE_03)
                    NotificationHelper.updateForegroundNotification(applicationContext,
                        NOTIFICATION_ID,
                        matchesToUpdate.size,
                        wakeLock.isHeld,
                        updateCounter)

                    matchesToUpdate.forEach {
                        if (it.selected) {
                            repository.refreshResults(it, applicationContext)
                            storageRepository.updateMatch(it)

//                            if (matchesToUpdate.size > 2) {
//                                withContext(Dispatchers.IO) {
//                                    Thread.sleep(MilliSecondConverter.SECONDS_30)
//                                }
                            //}
                        }
                    }
                    updateCounter++
                    Thread.sleep(MilliSecondConverter.MINUTE_01)
                    matchesToUpdate = storageRepository.getActiveMatches()
                    wakeLock.release()
                }
            } catch (e: Exception) {
                Log.e("MatchService", "Match-Abfrage fehlgeschlagen", e)
                NotificationHelper.showDebugNotification(
                    applicationContext, "Error while updating matches",
                    e.message.toString(), 2
                )
            } finally {
//                if (matchesToUpdate.isNotEmpty()) {
//                    AlarmScheduler().scheduleForegroundWakeup(
//                        applicationContext,
//                        System.currentTimeMillis() + MinuteToMS.MINUTE_01
//                    )
//                }
                ListenableWorker.Result.success()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf(startId)
                wakeLock.release()
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "match_service"
        private const val NOTIFICATION_ID = 1001
    }
}