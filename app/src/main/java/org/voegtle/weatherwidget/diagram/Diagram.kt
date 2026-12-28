package org.voegtle.weatherwidget.diagram

import java.util.Date

class Diagram(val id: DiagramEnum, val html: String, val updateTimestamp: Date) {
    constructor(id: DiagramEnum, html: String) : this(id, html, Date())

  fun isOld() = Date().time - updateTimestamp.time > ONE_HOUR_IN_MILLISECONDS()

  private fun ONE_HOUR_IN_MILLISECONDS(): Int = 60 * 60 * 1000
}
