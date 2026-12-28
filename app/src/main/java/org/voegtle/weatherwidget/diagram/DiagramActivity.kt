package org.voegtle.weatherwidget.diagram

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.MenuItem
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import org.voegtle.weatherwidget.R
import org.voegtle.weatherwidget.preferences.WeatherPreferencesReader
import org.voegtle.weatherwidget.ui.theme.WeatherWidgetTheme
import org.voegtle.weatherwidget.util.UserFeedback
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Date


abstract class DiagramActivity : AppCompatActivity() {
    protected var diagramIdList = ArrayList<DiagramEnum>()
    private val selectedPage = mutableIntStateOf(0)
    private val diagramUpdateState = mutableStateMapOf<DiagramEnum, Int>()
    private val activeWebViews = mutableMapOf<DiagramEnum, InteractiveChartWebView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val configuration = WeatherPreferencesReader(this).read()
        val diagramCache = DiagramCache(this)
        selectedPage.intValue = diagramCache.readCurrentDiagram(this.javaClass.name)

        setContent {
            WeatherWidgetTheme(appTheme = configuration.appTheme) {
                DiagramScreen()
            }
        }
    }

    override fun onDestroy() {
        activeWebViews.clear()
        super.onDestroy()
    }

    @OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
    @Composable
    fun DiagramScreen() {
        val pagerState = rememberPagerState(initialPage = selectedPage.intValue, pageCount = { diagramIdList.size })
        val coroutineScope = rememberCoroutineScope()

        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.currentPage }.collect { page ->
                selectedPage.intValue = page
            }
        }

        LaunchedEffect(selectedPage.intValue) {
            if (pagerState.currentPage != selectedPage.intValue) {
                pagerState.scrollToPage(selectedPage.intValue)
            }
        }

        Scaffold(
            topBar = {
                DiagramTopBar(
                    getCaption(),
                    getMenu(),
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onRefresh = {
                        val currentDiagram = diagramIdList[pagerState.currentPage]
                        clearImage(currentDiagram)
                        coroutineScope.launch {
                            updateDiagram(currentDiagram, true)
                        }
                    },
                    onShare = { shareCurrentImage(pagerState.currentPage) }
                )
            }
        ) { innerPadding ->
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.padding(innerPadding),
                userScrollEnabled = true
            ) { page ->
                val diagramId = diagramIdList[page]
                val updateCount = diagramUpdateState[diagramId] ?: 0
                DiagramPage(diagramId, updateCount)
            }
        }
    }

    @Composable
    fun DiagramPage(diagramId: DiagramEnum, updateCount: Int) {
        var diagram by remember { mutableStateOf<Diagram?>(null) }
        val coroutineScope = rememberCoroutineScope()

        LaunchedEffect(diagramId, updateCount) {
            val diagramCache = DiagramCache(this@DiagramActivity)
            diagram = diagramCache.read(diagramId)
            if (diagram == null || diagram!!.isOld()) {
                coroutineScope.launch {
                    updateDiagram(diagramId, false)
                }
            }
        }

        val currentDiagram = diagram
        if (currentDiagram != null && !currentDiagram.isOld()) {
            InteractiveChart(
                diagramId = diagramId,
                html = currentDiagram.html,
                updateCount = updateCount,
                placeHolderId = placeHolderId,
                onWebViewReady = { webView ->
                    activeWebViews[diagramId] = webView
                },
                onWebViewReleased = {
                    activeWebViews.remove(diagramId)
                }
            )
        } else {
            Image(
                painter = painterResource(id = placeHolderId),
                contentDescription = diagramId.toString(),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }

    private suspend fun updateDiagram(diagramId: DiagramEnum, force: Boolean) {
        val diagramManager = DiagramManager(this)
        diagramManager.updateDiagram(diagramId, force)
        incrementUpdateState(diagramId)
    }

    fun clearImage(currentDiagram: DiagramEnum) {
        val diagramCache = DiagramCache(this)
        diagramCache.clear(currentDiagram)
        incrementUpdateState(currentDiagram)
    }

    private fun incrementUpdateState(diagramId: DiagramEnum) {
        diagramUpdateState[diagramId] = (diagramUpdateState[diagramId] ?: 0) + 1
    }

    protected open fun getCaption() = getString(R.string.action_diagrams)

    override fun onPause() {
        super.onPause()
        val diagramCache = DiagramCache(this)
        diagramCache.saveCurrentDiagram(this.javaClass.name, selectedPage.value)
    }

    fun addDiagram(diagramId: DiagramEnum) {
        diagramIdList.add(diagramId)
        diagramUpdateState[diagramId] = 0
    }

    protected fun updatePage(index: Int): Boolean {
        selectedPage.value = index
        return true
    }

    abstract fun getMenu(): List<Pair<Int, () -> Unit>>

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            android.R.id.home -> { // Behandelt Klick auf den Zurück-Pfeil in der Toolbar
                onBackPressedDispatcher.onBackPressed() // Moderne Art der Zurück-Navigation
                return true
            }

            else -> return onCustomItemSelected(item)
        }
    }

    protected fun shareCurrentImage(diagramIndex: Int) {
        if (diagramIndex !in diagramIdList.indices) {
            UserFeedback(this).showMessage(R.string.message_diagram_update_failed)
            return
        }
        val diagramEnum = diagramIdList[diagramIndex]
        val webView = activeWebViews[diagramEnum]
        if (webView == null) {
            UserFeedback(this).showMessage(R.string.message_diagram_update_failed)
            return
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            val permissionCheck = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            if (permissionCheck != PackageManager.PERMISSION_GRANTED) {
                requestStoragePermission(diagramIndex)
                return
            }
        }

        webView.exportHighResPng { pngBytes ->
            if (pngBytes == null) {
                UserFeedback(this).showMessage(R.string.message_diagram_update_failed)
                return@exportHighResPng
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                shareImage(pngBytes)
            } else {
                shareImageLegacy(diagramIndex, pngBytes)
            }
        }
    }

    private fun shareImage(pngBytes: ByteArray) {
        val mimeType = "image/png"

        val values = ContentValues()
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, "Wetter Diagramm")
        values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        values.put(
            MediaStore.MediaColumns.RELATIVE_PATH,
            Environment.DIRECTORY_DOWNLOADS + File.separator + "WetterWolke"
        )

        val uri = contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
        if (uri == null) {
            UserFeedback(this).showMessage(R.string.message_diagram_update_failed)
            return
        }

        contentResolver.openOutputStream(uri)?.use { out ->
            out.write(pngBytes)
        }

        val share = Intent(Intent.ACTION_SEND)
        share.type = mimeType
        share.putExtra(Intent.EXTRA_STREAM, uri)
        startActivity(Intent.createChooser(share, "Wetterwolke Diagramm"))
    }

    private fun shareImageLegacy(diagramIndex: Int, pngBytes: ByteArray): Boolean {
        ensureWetterWolkeDirectory()
        clearImages()

        val file = writeImageBytesToFile(diagramIndex, pngBytes)
        file?.let {
            val share = Intent(Intent.ACTION_SEND)
            share.type = "image/png"
            val imageUri = FileProvider.getUriForFile(
                this,
                this.applicationContext.packageName
                    + ".org.voegtle.weatherwidget.diagram.DiagramProvider",
                it
            )
            share.putExtra(Intent.EXTRA_STREAM, imageUri)
            startActivity(Intent.createChooser(share, getString(R.string.action_share)))
        }
        return false
    }

    private fun ensureWetterWolkeDirectory() {
        val folder = wetterWolkeDirectory
        if (!folder.exists()) {
            folder.mkdirs()
        }
    }

    private val wetterWolkeDirectory: File
        get() = File(
            this.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                .toString() + File.separator + "WetterWolke"
        )

    private fun clearImages() {
        val wetterWolkeDir = wetterWolkeDirectory
        wetterWolkeDir.list { _, filename -> filename.lowercase().endsWith(".png") }?.forEach {
            File(wetterWolkeDir.toString() + File.separator + it).delete()
        }
    }

    private fun writeImageBytesToFile(diagramIndex: Int, pngBytes: ByteArray): File? {
        val diagramEnum = diagramIdList[diagramIndex]
        val filename = "$wetterWolkeDirectory${File.separator}${Date().time}-${diagramEnum.filename}"
        val file = File(filename)
        return try {
            file.createNewFile()
            FileOutputStream(file).use {
                it.write(pngBytes)
            }
            file
        } catch (e: IOException) {
            Log.e(DiagramActivity::class.java.toString(), "failed to write image", e)
            null
        }
    }

    private fun requestStoragePermission(diagramId: Int) {
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
            diagramId
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        if (grantResults.isNotEmpty()) {
            if (grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                shareCurrentImage(requestCode)
            } else {
                UserFeedback(this).showMessage(R.string.message_permission_required, true)
            }
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    protected abstract fun onCustomItemSelected(item: MenuItem): Boolean
    protected abstract val placeHolderId: Int
}
