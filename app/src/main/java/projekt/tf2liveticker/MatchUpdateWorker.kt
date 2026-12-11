package projekt.tf2liveticker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import projekt.tf2liveticker.helper_classes.MilliSecondConverter
import projekt.tf2liveticker.helper_classes.NotificationHelper

class MatchUpdateWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {
    private val storageRepository =
        MatchStorageRepository(applicationContext)

    override suspend fun doWork(): Result {
        var matchUpdateCounter = 0
        suspend fun result(): Result {
            return try {
                val matchesToUpdate = storageRepository.getSelectedMatches()
                matchesToUpdate.forEach {
                    if (it.didMatchReschedule()) {
                        matchUpdateCounter++
                        storageRepository.saveMatch(it)
                    }
                    Thread.sleep(MilliSecondConverter.SECONDS_30)
                }
                Result.success()
            } catch (e: Exception) {

                e.printStackTrace()
                NotificationHelper.showDebugNotification(
                    context = applicationContext,
                    title = "Error",
                    message = e.message.toString(),
                    notificationId = 1
                )

                Result.retry()
            }
            finally {
                NotificationHelper.showDebugNotification(
                    context = applicationContext,
                    title = "$matchUpdateCounter matches have gotten rescheduled",
                    message = "jiosgfkls" ,
                    notificationId = 1
                )
            }
        }

        return result()
    }

}