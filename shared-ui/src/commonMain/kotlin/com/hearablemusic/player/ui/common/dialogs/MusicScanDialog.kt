package com.hearablemusic.player.ui.common.dialogs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hearablemusic.player.ui.common.design.metrics.LayoutConstraints
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.dialogs.base.ScrimDialog
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.util.HazeRenderSettings
import com.hearablemusic.player.ui.common.util.LocalHazeRenderSettings
import com.hearablemusic.player.ui.common.util.ProvideHazeRenderSettings
import com.hearablemusic.player.ui.common.util.hazeStyleForIntensity
import com.hearablemusic.player.ui.common.util.hazeContainerColor
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.ok
import com.hearablemusic.player.ui.generated.resources.scan_complete_desc
import com.hearablemusic.player.ui.generated.resources.scan_music_title
import com.hearablemusic.player.ui.generated.resources.scanning_desc
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun MusicScanDialog(
    isLoading: Boolean,
    musicCount: Int,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
    hazeRenderSettings: HazeRenderSettings? = null,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val resolvedHazeRenderSettings = hazeRenderSettings ?: LocalHazeRenderSettings.current
    val typo = LocalHmpTypo.current

    ProvideHazeRenderSettings(settings = resolvedHazeRenderSettings) {
        ScrimDialog(
            onDismissRequest = onDismiss,
            enableScrimDismiss = !isLoading,
        ) {
            // 7.7 弹窗尺寸统一：不超过 92% 视口宽，也不超过 em(HERO×1.5)≈480dp；
            // 高度不超过 85% 视口。此前两个弹窗 fillMaxWidth 铺满平板整屏、四个 wrap 无上限。
            val dialogScope = LocalProportionalScope.current
            val dialogMaxWidth = dialogScope
                ?.let { minOf(it.w(0.92f), it.em(ProportionalSteps.HERO * 1.5f)) }
                ?: LayoutConstraints.DialogMaxWidth
            val dialogMaxHeight = dialogScope?.h(0.85f) ?: LayoutConstraints.DialogMaxHeightLarge
            val dialogShape = RoundedCornerShape(pSection)
            Card(
                modifier = Modifier
                    .widthIn(max = dialogMaxWidth)
                    .heightIn(max = dialogMaxHeight)
                    .padding(pSection)
                    .clip(dialogShape)
                    .then(
                        if (hazeState != null) {
                            Modifier.hazeEffect(
                                state = hazeState,
                                style = hazeStyleForIntensity(),
                            )
                        } else {
                            Modifier
                        },
                    ),
                shape = dialogShape,
                colors = CardDefaults.cardColors(
                    containerColor = if (hazeState != null) {
                        hazeContainerColor()
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier
                        .padding(pSection)
                        .fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(Res.string.scan_music_title),
                        style = typo.subtitle.copy(
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = pCozy),
                    )

                    if (isLoading) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(Res.string.scanning_desc),
                                style = typo.body,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(pSection))
                            CircularProgressIndicator(
                                modifier = Modifier.size(pBar),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(pSection))
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(Res.string.scan_complete_desc, musicCount),
                                style = typo.body,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(pSection))
                        }
                    }

                    if (!isLoading) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                onClick = onDismiss,
                                shape = RoundedCornerShape(pBase),
                            ) {
                                Text(stringResource(Res.string.ok))
                            }
                        }
                    }
                }
            }
        }
    }
}
