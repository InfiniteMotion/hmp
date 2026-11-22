package com.hearablemusic.player.ui.library.pages

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.hearablemusic.player.ui.common.components.base.TitleWidget
import com.hearablemusic.player.ui.common.design.metrics.LocalHmpMetrics
import com.hearablemusic.player.ui.common.design.typography.LocalHmpTypo
import com.hearablemusic.player.ui.common.dialogs.controller.DialogManager
import com.hearablemusic.player.ui.common.layout.LocalProportionalScope
import com.hearablemusic.player.ui.common.layout.ProportionalSteps
import com.hearablemusic.player.ui.common.pages.base.SubScreen
import com.hearablemusic.player.ui.common.util.decodeToImageBitmap
import com.hearablemusic.player.ui.generated.resources.Res
import com.hearablemusic.player.ui.generated.resources.chevron_down
import com.hearablemusic.player.ui.generated.resources.chevron_up
import com.hearablemusic.player.ui.generated.resources.choose_cover
import com.hearablemusic.player.ui.generated.resources.edit_music_tags
import com.hearablemusic.player.ui.generated.resources.edit_tags_hint
import com.hearablemusic.player.ui.generated.resources.edit_tags_unsupported
import com.hearablemusic.player.ui.generated.resources.music_not_found
import com.hearablemusic.player.ui.generated.resources.no_lyrics
import com.hearablemusic.player.ui.generated.resources.remove_cover
import com.hearablemusic.player.ui.generated.resources.retry
import com.hearablemusic.player.ui.generated.resources.save
import com.hearablemusic.player.ui.generated.resources.section_basic_info
import com.hearablemusic.player.ui.generated.resources.section_detail_info
import com.hearablemusic.player.ui.generated.resources.tag_album
import com.hearablemusic.player.ui.generated.resources.tag_artist
import com.hearablemusic.player.ui.generated.resources.tag_cover
import com.hearablemusic.player.ui.generated.resources.tag_genre
import com.hearablemusic.player.ui.generated.resources.tag_lyrics
import com.hearablemusic.player.ui.generated.resources.tag_title
import com.hearablemusic.player.ui.generated.resources.tag_track
import com.hearablemusic.player.ui.generated.resources.tag_year
import com.hearablemusic.player.ui.generated.resources.tags_save_failed
import com.hearablemusic.player.ui.generated.resources.tags_saved
import com.hearablemusic.player.ui.generated.resources.unsaved_changes
import com.hearablemusic.player.ui.library.pages.components.AlbumCover
import com.hearablemusic.player.ui.library.viewmodel.EditMusicTagsEffect
import com.hearablemusic.player.ui.library.viewmodel.EditMusicTagsViewModel
import com.hearablemusic.player.ui.player.components.MiniPlayerSafeSpacer
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun EditMusicTagsScreen(
    navController: NavBackStack<NavKey>,
    musicId: Long,
    viewModel: EditMusicTagsViewModel = koinViewModel(),
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBar = proportional?.em(ProportionalSteps.BAR) ?: metrics.bar
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pHair = proportional?.em(ProportionalSteps.HAIR) ?: metrics.hair
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pSection = proportional?.em(ProportionalSteps.SECTION) ?: metrics.section
    val dialogManager: DialogManager = koinInject()
    // 唯一状态出口：业务态、加载态、保存态都在这里
    val uiState by viewModel.uiState.collectAsState()
    val typo = LocalHmpTypo.current

    LaunchedEffect(musicId) {
        viewModel.loadTags(musicId)
    }

    // 一次性效果：VM 不持有导航器与 DialogManager，toast / 返回由组合点消费
    LaunchedEffect(Unit) {
        viewModel.effect.collect { effect ->
            when (effect) {
                is EditMusicTagsEffect.Saved -> {
                    dialogManager.showMessage(getString(Res.string.tags_saved))
                    navController.removeLastOrNull()
                }

                is EditMusicTagsEffect.Failed -> {
                    dialogManager.showMessage(
                        getString(Res.string.tags_save_failed, effect.message.orEmpty()),
                    )
                }

                is EditMusicTagsEffect.MusicNotFound -> {
                    dialogManager.showMessage(getString(Res.string.music_not_found))
                }
            }
        }
    }

    // 降级规则是一份，不散在七个 enabled 里（D2-12）
    val formPolicy = tagEditFormPolicy(uiState.canWriteTags)

    // 用户动作直接上送 VM：写权限判定与平台回调都在 VM 内，UI 不接业务结果
    val onSaveClick = viewModel::onSaveClick

    SubScreen(
        onBackClick = { navController.removeLastOrNull() },
        title = stringResource(Res.string.edit_music_tags),
        trailingContent = {
            // 本端不能写标签时**不提供保存入口**（D2-12）：原先无论哪一端都把按钮摆出来，
            // iOS 点下去只会拿到一个失败弹窗，看起来像用户自己填错了。
            if (formPolicy.showSaveAction) {
                TextButton(
                    enabled = !uiState.isLoading && !uiState.isSaving && uiState.hasChanges,
                    onClick = onSaveClick,
                ) {
                    if (uiState.isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(pCozy),
                            strokeWidth = pHair,
                        )
                    } else {
                        Text(stringResource(Res.string.save))
                    }
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .fillMaxWidth()
                .padding(horizontal = pSection, vertical = pCozy),
            verticalArrangement = Arrangement.spacedBy(pCozy),
        ) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                }

                uiState.error != null -> {
                    Text(
                        text = uiState.error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = typo.body,
                    )
                    Spacer(modifier = Modifier.height(pCompact))
                    Button(onClick = { viewModel.onRetry() }) {
                        Text(stringResource(Res.string.retry))
                    }
                }

                else -> {
                    if (uiState.hasChanges) {
                        UnsavedChangesHint()
                    }
                    SongHeaderCard(
                        albumArtUri = uiState.albumArtUri,
                        newCoverBytes = uiState.newAlbumArtBytes,
                        title = uiState.title,
                        artist = uiState.artist,
                        album = uiState.album,
                        onChooseCover = viewModel::onChooseCover,
                        onRemoveCover = { viewModel.onRemoveCover() },
                    )

                    TitleWidget(title = stringResource(Res.string.section_basic_info)) {
                        Column(verticalArrangement = Arrangement.spacedBy(pBase)) {
                            OutlinedTextField(
                                value = uiState.title,
                                onValueChange = viewModel::onTitleChange,
                                label = { Text(stringResource(Res.string.tag_title)) },
                                singleLine = true,
                                enabled = !uiState.isSaving && formPolicy.fieldsEditable,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = uiState.artist,
                                onValueChange = viewModel::onArtistChange,
                                label = { Text(stringResource(Res.string.tag_artist)) },
                                singleLine = true,
                                enabled = !uiState.isSaving && formPolicy.fieldsEditable,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = uiState.album,
                                onValueChange = viewModel::onAlbumChange,
                                label = { Text(stringResource(Res.string.tag_album)) },
                                singleLine = true,
                                enabled = !uiState.isSaving && formPolicy.fieldsEditable,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    TitleWidget(title = stringResource(Res.string.section_detail_info)) {
                        Column(verticalArrangement = Arrangement.spacedBy(pBase)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(pBase)) {
                                OutlinedTextField(
                                    value = uiState.year,
                                    onValueChange = viewModel::onYearChange,
                                    label = { Text(stringResource(Res.string.tag_year)) },
                                    singleLine = true,
                                    enabled = !uiState.isSaving && formPolicy.fieldsEditable,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = uiState.track,
                                    onValueChange = viewModel::onTrackChange,
                                    label = { Text(stringResource(Res.string.tag_track)) },
                                    singleLine = true,
                                    enabled = !uiState.isSaving && formPolicy.fieldsEditable,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            OutlinedTextField(
                                value = uiState.genre,
                                onValueChange = viewModel::onGenreChange,
                                label = { Text(stringResource(Res.string.tag_genre)) },
                                singleLine = true,
                                enabled = !uiState.isSaving && formPolicy.fieldsEditable,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    LyricsSection(
                        lyrics = uiState.lyrics,
                        onLyricsChange = viewModel::onLyricsChange,
                        enabled = !uiState.isSaving && formPolicy.fieldsEditable,
                    )
                    Text(
                        text = stringResource(
                            // 不支持时把那句"留空表示不修改"换成一句明确的申报（D2-12）：
                            // 否则表单只读、按钮消失，用户只会以为页面坏了
                            if (!formPolicy.showUnsupportedHint) {
                                Res.string.edit_tags_hint
                            } else {
                                Res.string.edit_tags_unsupported
                            },
                        ),
                        style = typo.footnote,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(pMicro))
                    if (formPolicy.showSaveAction) {
                        Button(
                            onClick = onSaveClick,
                            enabled = !uiState.isSaving && uiState.hasChanges,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (uiState.isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(pCozy),
                                    strokeWidth = pHair,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(stringResource(Res.string.save))
                            }
                        }
                    }
                    MiniPlayerSafeSpacer(height = pBar)
                }
            }
        }
    }
}

@Composable
private fun SongHeaderCard(
    albumArtUri: String?,
    newCoverBytes: ByteArray?,
    title: String,
    artist: String,
    album: String,
    onChooseCover: () -> Unit,
    onRemoveCover: () -> Unit,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pBase = proportional?.em(ProportionalSteps.BASE) ?: metrics.base
    val pCozy = proportional?.em(ProportionalSteps.COZY) ?: metrics.cozy
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val pRow = proportional?.em(ProportionalSteps.ROW) ?: metrics.row
    val typo = LocalHmpTypo.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(pCozy),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(pCozy),
            verticalArrangement = Arrangement.spacedBy(pBase),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(pCozy),
            ) {
                if (newCoverBytes != null && newCoverBytes.isNotEmpty()) {
                    val bitmap = remember(newCoverBytes) {
                        newCoverBytes.decodeToImageBitmap()
                    }
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = stringResource(Res.string.tag_cover),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(pRow)
                                .clip(RoundedCornerShape(pBase)),
                        )
                    } else {
                        AlbumCover(
                            uri = albumArtUri,
                            size = pRow,
                            corner = pBase,
                            shadow = pMicro,
                        )
                    }
                } else {
                    AlbumCover(
                        uri = albumArtUri,
                        size = pRow,
                        corner = pBase,
                        shadow = pMicro,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(pMicro),
                ) {
                    Text(
                        text = title,
                        style = typo.subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = artist,
                        style = typo.body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = album,
                        style = typo.footnote,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(pBase),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                OutlinedButton(onClick = onChooseCover) {
                    Text(stringResource(Res.string.choose_cover))
                }
                OutlinedButton(
                    onClick = onRemoveCover,
                    enabled = newCoverBytes != null || albumArtUri != null,
                ) {
                    Text(stringResource(Res.string.remove_cover))
                }
            }
        }
    }
}

@Composable
private fun LyricsSection(
    lyrics: String,
    onLyricsChange: (String) -> Unit,
    enabled: Boolean,
) {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val pMicro = proportional?.em(ProportionalSteps.MICRO) ?: metrics.micro
    val typo = LocalHmpTypo.current
    var expanded by rememberSaveable { mutableStateOf(false) }

    TitleWidget(title = stringResource(Res.string.tag_lyrics)) {
        Column(verticalArrangement = Arrangement.spacedBy(pCompact)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(pCompact))
                    .clickable { expanded = !expanded }
                    .padding(vertical = pMicro),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (lyrics.isNotBlank()) lyrics else stringResource(Res.string.no_lyrics),
                    style = typo.body,
                    color = if (lyrics.isNotBlank()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    painter = painterResource(
                        if (expanded) Res.drawable.chevron_up else Res.drawable.chevron_down,
                    ),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                OutlinedTextField(
                    value = lyrics,
                    onValueChange = onLyricsChange,
                    label = { Text(stringResource(Res.string.tag_lyrics)) },
                    minLines = 6,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun UnsavedChangesHint() {
    val metrics = LocalHmpMetrics.current
    // 7.7 比例布局：scope 为空时逐项回退旧 token
    val proportional = LocalProportionalScope.current
    val pCompact = proportional?.em(ProportionalSteps.COMPACT) ?: metrics.compact
    val typo = LocalHmpTypo.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(pCompact),
    ) {
        Box(
            modifier = Modifier
                .size(pCompact)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
        Text(
            text = stringResource(Res.string.unsaved_changes),
            style = typo.footnote,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
