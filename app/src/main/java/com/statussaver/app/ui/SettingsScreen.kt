package com.statussaver.app.ui

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.statussaver.app.data.StatusRepository
import com.statussaver.app.data.WaApp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    modifier: Modifier,
    state: UiState,
    usesFolderGrant: Boolean,
    onSelectApp: (WaApp) -> Unit,
    onChangeFolder: () -> Unit,
    onDynamicColor: (Boolean) -> Unit,
) {
    val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
    Column(modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SectionLabel("Read statuses from")
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                WaApp.entries.forEachIndexed { i, app ->
                    SegmentedButton(
                        selected = state.app == app,
                        onClick = { onSelectApp(app) },
                        shape = SegmentedButtonDefaults.itemShape(i, WaApp.entries.size),
                    ) { Text(app.label) }
                }
            }

            if (usesFolderGrant) {
                ListItem(
                    colors = itemColors,
                    headlineContent = { Text("Status folder access") },
                    supportingContent = {
                        Text(if (state.hasAccess) "Granted for ${state.app.label}" else "Not granted yet")
                    },
                    trailingContent = {
                        OutlinedButton(onClick = onChangeFolder) {
                            Text(if (state.hasAccess) "Change" else "Grant")
                        }
                    },
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionLabel("Appearance")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ListItem(
                    colors = itemColors,
                    headlineContent = { Text("Wallpaper colors") },
                    supportingContent = { Text("Match the app's accent to your wallpaper") },
                    trailingContent = { Switch(checked = state.dynamicColor, onCheckedChange = onDynamicColor) },
                )
            }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionLabel("Storage")
            ListItem(
                colors = itemColors,
                headlineContent = { Text("Save location") },
                supportingContent = {
                    Text("Photos: Pictures/${StatusRepository.FOLDER}\nVideos: Movies/${StatusRepository.FOLDER}")
                },
            )
            ListItem(
                colors = itemColors,
                headlineContent = { Text("Saved statuses") },
                supportingContent = { Text("${state.saved.size} files") },
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
    )
}
