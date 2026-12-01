package com.hearablemusic.player.ui.common.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.design.typography.medium
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.generated.resources.*
import com.hearablemusic.player.ui.generated.resources.Res
import com.hmp.domain.music.MusicExtra
import com.hmp.domain.music.MusicLabel
import org.jetbrains.compose.resources.stringResource

@Composable
fun Capsule(
    text: String,
    style: TextStyle = LocalHmpTypo.current.body,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    Text(
        text = text,
        style = style,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
            .background(
                color = color,
                shape = RoundedCornerShape(pCozy),
            )
            .padding(horizontal = pBase, vertical = pMicro),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabelsCapsule(
    extra: MusicExtra?,
    labels: List<MusicLabel?>,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val typo = LocalHmpTypo.current
    Column(
        modifier = Modifier.fillMaxSize()
            .padding(vertical = pCozy, horizontal = pCozy),
        verticalArrangement = Arrangement.Center,
    ) {
        val color = MaterialTheme.colorScheme.tertiary
        var style = typo.footnote.medium()

        Column(
            verticalArrangement = Arrangement.spacedBy(pCompact),
        ) {
            extra?.let { it1 ->
                listOf(
                    Triple(stringResource(Res.string.bitrate), it1.bitRate.toString(), "kbps"),
                    Triple(stringResource(Res.string.sample_rate), it1.sampleRate.toString(), "Hz"),
                    Triple(stringResource(Res.string.file_size), it1.fileSize.toString(), "Byte"),
                    Triple(stringResource(Res.string.format), it1.format.toString(), ""),
                ).forEach {
                    Capsule(text = "${it.first}: ${it.second} ${it.third}", color = color, style = style)
                }
            }
        }
        Spacer(modifier = Modifier.height(pCozy))
        style = typo.caption
        FlowRow(
            maxItemsInEachRow = 4,
            modifier = Modifier
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(pCompact),
            horizontalArrangement = Arrangement.spacedBy(pCompact),
        ) {
            labels.forEach {
                it?.let {
                    Capsule(text = it.label.toString(), style = style)
                }
            }
        }
    }
}
