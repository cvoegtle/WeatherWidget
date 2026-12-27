package org.voegtle.weatherwidget.watch

import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import org.voegtle.weatherwidget.util.StatisticUpdateWorker
import org.voegtle.weatherwidget.widget.WidgetUpdateWorker

class WatchMessageListenerService : WearableListenerService() {

    override fun onMessageReceived(messageEvent: MessageEvent) {
        if (messageEvent.path == WatchProtocol.REFRESH_DATA_PATH) {
            WatchDataPusher.markWatchKnown(this)

            val payload = messageEvent.data.toString(Charsets.UTF_8)
            val includeStatistics = payload != WatchProtocol.PAYLOAD_WEATHER_ONLY

            val networkConstraint = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val urgentInputData = workDataOf(WatchDataPusher.KEY_URGENT_WATCH_PUSH to true)

            val locationRequestBuilder = OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
                .setConstraints(networkConstraint)
                .setInputData(urgentInputData)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                locationRequestBuilder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
            val locationDataUpdateRequest = locationRequestBuilder.build()

            val workManager = WorkManager.getInstance(this)
            if (includeStatistics) {
                val statisticsUpdateRequest = OneTimeWorkRequestBuilder<StatisticUpdateWorker>()
                    .setConstraints(networkConstraint)
                    .setInputData(urgentInputData)
                    .build()
                workManager
                    .beginUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, locationDataUpdateRequest)
                    .then(statisticsUpdateRequest)
                    .enqueue()
            } else {
                workManager.enqueueUniqueWork(
                    UNIQUE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    locationDataUpdateRequest
                )
            }
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "watch-refresh"
    }
}
