package org.voegtle.weatherwidget

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.voegtle.weatherwidget.location.LocationIdentifier

/** Festbreite der Aktionsreihe: 5 IconButtons à 48dp zzgl. TopAppBar-Insets. */
private val ACTIONS_WIDTH = 260.dp

/** Mindestbreite, die der Titel noch behalten soll, damit Reload eingeblendet wird. */
private val MIN_TITLE_WIDTH = 120.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherTopAppBar(
    onReloadClicked: () -> Unit,
    onDiagramClicked: (LocationIdentifier?) -> Unit,
    onMapClicked: () -> Unit,
    onReorderClicked: () -> Unit,
    onPreferencesClicked: () -> Unit,
) {
    val fontScale = LocalContext.current.resources.configuration.fontScale
    BoxWithConstraints {
        // Groessere Systemschrift laesst den Titel wachsen: Reload frueher ausblenden
        val showReload = maxWidth >= ACTIONS_WIDTH + MIN_TITLE_WIDTH * fontScale
        TopAppBar(
            title = {
                Text(
                    text = stringResource(id = R.string.app_name),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            actions = {
                if (showReload) {
                    IconButton(onClick = onReloadClicked) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(id = R.string.action_reload))
                    }
                }
                IconButton(onClick = { onDiagramClicked(null) }) {
                    Icon(Icons.Filled.Assessment, contentDescription = stringResource(id = R.string.action_diagrams))
                }
                IconButton(onClick = { onMapClicked() }) {
                    Icon(Icons.Filled.Place, contentDescription = stringResource(id = R.string.action_map))
                }
                IconButton(onClick = { onReorderClicked() }) {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = stringResource(id = R.string.action_sort))
                }
                IconButton(onClick = onPreferencesClicked) {
                    Icon(Icons.Default.Settings, contentDescription = stringResource(id = R.string.action_preferences))
                }
            }
        )
    }
}