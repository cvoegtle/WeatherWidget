package org.voegtle.weatherwidget.diagram

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.io.IOException
import java.util.Date

internal class DiagramCache(private val context: Context) {
    private val DIAGRAM_CACHE = "DIAGRAM_CACHE"
    private val DIAGRAM_HTML_AGE = "_HTML_AGE"
    private val CURRENT_DIAGRAM = "CURRENT_DIAGRAM"

    val diagramPreferences: SharedPreferences = context.getSharedPreferences(DIAGRAM_CACHE, 0)

    fun saveCurrentDiagram(identifier: String, currentIndex: Int) {
        diagramPreferences.edit {
            putInt(CURRENT_DIAGRAM + identifier, currentIndex)
        }
    }

    fun readCurrentDiagram(identifier: String): Int {
        val diagramIndex = diagramPreferences.getInt(CURRENT_DIAGRAM + identifier, -1)
        return if (diagramIndex > 0) diagramIndex else 0
    }

    fun read(diagramId: DiagramEnum): Diagram? {
        val age = diagramPreferences.getLong(getAgeKey(diagramId), -1)
        return try {
            if (age > 0) readInternal(diagramId, age) else null
        } catch (ex: IOException) {
            clear(diagramId)
            null
        }
    }

    fun clear(diagramId: DiagramEnum) {
        diagramPreferences.edit {
            putLong(getAgeKey(diagramId), -1)
        }
        context.deleteFile(diagramId.htmlFilename)
    }

    @Throws(IOException::class)
    fun readInternal(diagramId: DiagramEnum, age: Long): Diagram {
        context.openFileInput(diagramId.htmlFilename).use { inputStream ->
            val html = inputStream.bufferedReader(Charsets.UTF_8).readText()
            if (html.isBlank()) {
                throw IOException("HTML is empty")
            }
            return Diagram(diagramId, html, Date(age))
        }
    }

    fun write(diagram: Diagram) {
        diagramPreferences.edit {
            putLong(getAgeKey(diagram.id), diagram.updateTimestamp.time)
        }

        saveAsHtmlFile(diagram)
    }

    private fun saveAsHtmlFile(diagram: Diagram) {
        context.openFileOutput(diagram.id.htmlFilename, Context.MODE_PRIVATE).use { outputStream ->
            outputStream.write(diagram.html.toByteArray(Charsets.UTF_8))
        }
    }

    private fun getAgeKey(diagramId: DiagramEnum): String {
        return "$diagramId$DIAGRAM_HTML_AGE"
    }
}
