package org.voegtle.weatherwidget.diagram

import android.os.Bundle
import android.view.MenuItem
import org.voegtle.weatherwidget.R

class GrossenbrodeDiagramActivity : DiagramActivity() {
  override val placeHolderId: Int = R.drawable.station_grossenbrode
  override fun getCaption() = getString(R.string.city_grossenbrode_full)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    addDiagram(DiagramEnum.grossenbrode_7days)
    addDiagram(DiagramEnum.grossenbrode_rain)
    addDiagram(DiagramEnum.grossenbrode_solarradiation)
    addDiagram(DiagramEnum.grossenbrode_wind)
  }

  override fun getMenu(): List<Pair<Int, () -> Unit>> {
    return listOf(
      Pair(R.string.action_7_days) { updatePage(0) },
      Pair(R.string.action_rain) { updatePage(1) },
      Pair(R.string.action_solarradiation) { updatePage(2) },
      Pair(R.string.action_wind) { updatePage(3) }
    )
  }

  override fun onCustomItemSelected(item: MenuItem): Boolean = false
}
