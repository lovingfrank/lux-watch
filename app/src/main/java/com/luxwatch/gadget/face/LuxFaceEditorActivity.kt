// Modified in the lovingfrank fork, 2026. See NOTICE and docs/FORK.md.
package com.luxwatch.gadget.face

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.ListHeader
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.wear.watchface.editor.EditorSession
import kotlinx.coroutines.launch

/**
 * The Lux face's Customize screen (long-press the face → Customize): pick
 * what the two complications show. The editor session closes itself with the
 * activity (closing it again crashed the app).
 */
class LuxFaceEditorActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(com.luxwatch.gadget.LanguageSettings.wrap(base))
    }
    private var session by mutableStateOf<EditorSession?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            session = EditorSession.createOnWatchEditorSession(this@LuxFaceEditorActivity).apply {
                // Save the choices when the editor closes (the default, made explicit).
                commitChangesOnClose = true
            }
        }
        setContent {
            MaterialTheme {
                ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
                    item { ListHeader { Text(androidx.compose.ui.res.stringResource(com.luxwatch.gadget.R.string.watch_face_label)) } }
                    item { SlotChip(androidx.compose.ui.res.stringResource(com.luxwatch.gadget.R.string.left_complication), LuxWatchFaceService.LEFT_SLOT) }
                    item { SlotChip(androidx.compose.ui.res.stringResource(com.luxwatch.gadget.R.string.right_complication), LuxWatchFaceService.RIGHT_SLOT) }
                    item {
                        Chip(
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(androidx.compose.ui.res.stringResource(com.luxwatch.gadget.R.string.done)) },
                            onClick = { finish() },
                        )
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SlotChip(label: String, slotId: Int) {
        // What the slot shows now, so a change is visible straight away.
        val sources = session?.complicationsDataSourceInfo?.collectAsState()?.value
        val current = sources?.get(slotId)?.name
        Chip(
            modifier = Modifier.fillMaxWidth(),
            label = { Text(label) },
            secondaryLabel = { Text(if (session == null) "\u2026" else current ?: androidx.compose.ui.res.stringResource(com.luxwatch.gadget.R.string.complication_empty)) },
            enabled = session != null,
            onClick = {
                val s = session ?: return@Chip
                lifecycleScope.launch { s.openComplicationDataSourceChooser(slotId) }
            },
            colors = ChipDefaults.secondaryChipColors(),
        )
    }

}
