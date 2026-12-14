package app.zapitch.tv.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.zapitch.tv.di.AppContainer
import kotlinx.coroutines.flow.map

/** Whether what's removed here goes from other devices too. */
@Composable
internal fun AppContainer.isSynced(): Boolean {
    val synced by remember {
        core.pairedDevices.devices().map { it.isNotEmpty() }
    }.collectAsStateWithLifecycle(initialValue = false)
    return synced
}
