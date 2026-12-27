package org.voegtle.wetterwolkewatch

import android.content.ComponentName
import android.content.Intent
import android.util.Log
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.WearableListenerService
import org.voegtle.weatherwidget.watch.WatchProtocol
import org.voegtle.wetterwolkewatch.complication.WeatherComplicationService
import org.voegtle.wetterwolkewatch.io.WatchDataStore

const val ACTION_DATA_UPDATED = "org.voegtle.wetterwolkewatch.DATA_UPDATED"


class DataLayerListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        Log.d("DataLayerListener", "onDataChanged: $dataEvents")
        for (event in dataEvents) {
            val dataItem = event.dataItem
            if (event.type == com.google.android.gms.wearable.DataEvent.TYPE_CHANGED &&
                dataItem.uri.path == WatchProtocol.WEATHER_DATA_PATH
            ) {
                val data: ByteArray? = dataItem.data
                data?.let {
                    WatchDataStore(this).writeLocationDataSets(it)
                    informActivityAboutUpdatedData()
                    informComplicationAboutUpdatedData()
                }
            }
        }
    }

    private fun informActivityAboutUpdatedData() {
        val intent = Intent(ACTION_DATA_UPDATED)
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent)
    }

    private fun informComplicationAboutUpdatedData() {
        val complicationDataSourceUpdateRequester =
            ComplicationDataSourceUpdateRequester.create(
                context = this,
                complicationDataSourceComponent = ComponentName(
                    this,
                    WeatherComplicationService::class.java
                )
            )
        complicationDataSourceUpdateRequester.requestUpdateAll()
    }


}
