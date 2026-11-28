package com.btcusdt.lab.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.btcusdt.lab.model.PineAssetFile
import com.btcusdt.lab.ui.LabUiState
import com.btcusdt.lab.ui.components.PineCodeViewer
import com.btcusdt.lab.ui.theme.LocalLabColors

@Composable
fun PineViewerScreen(
    state: LabUiState,
    onOpenDrawer: () -> Unit,
    onSelectPineAsset: (PineAssetFile) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onExportPine: (String, String) -> Unit
) {
    val lab = LocalLabColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(lab.chartBg)
    ) {
        Surface(color = lab.panelBg) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("pine_viewer_drawer_button")
                ) {
                    Icon(Icons.Default.Menu, contentDescription = "Open navigation drawer", tint = lab.textPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pine Script Reader",
                        style = MaterialTheme.typography.titleMedium,
                        color = lab.textPrimary
                    )
                    Text(
                        text = state.selectedPineAsset?.let { "assets/${it.assetPath}" } ?: "Bundled .pine strategies",
                        style = MaterialTheme.typography.labelSmall,
                        color = lab.accentCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalDivider(color = lab.subtleBorder)

        PineCodeViewer(
            files = state.pineAssets,
            selectedFile = state.selectedPineAsset,
            code = state.selectedPineAssetCode,
            onSelectFile = onSelectPineAsset,
            onCopyFeedback = onCopyFeedback,
            onExportPine = onExportPine,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        )
    }
}
