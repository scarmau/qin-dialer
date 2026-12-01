package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CallDirection
import com.example.data.RecentCall
import com.example.ui.DialerUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
fun RecentsScreen(
    state: DialerUiState,
    onSelectIndex: (Int) -> Unit,
    onOpenRecentMenu: (Int) -> Unit,
    onLongPressRecent: (Int) -> Unit,
    onToggleSelectRecent: (Int) -> Unit,
    onToggleSelectAllRecents: () -> Unit,
    onCancelSelection: () -> Unit,
    onDeleteSelectedRecents: () -> Unit,
    onPickMultiTapCandidate: (Int) -> Unit,
    onClearFilter: () -> Unit,
    onRefresh: () -> Unit,
    onOpenOptionsMenu: () -> Unit,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val recents = state.filteredRecentCalls
    val hasSearchQuery = state.recentFilterQuery.isNotEmpty()
    val isSelectionMode = state.isRecentsSelectionMode
    val selectedIds = state.selectedRecentIdsForDeletion
    val allVisibleSelected = recents.isNotEmpty() && recents.all { it.id in selectedIds }

    LaunchedEffect(state.selectedRecentIndex, recents.size) {
        val idx = state.selectedRecentIndex
        if (recents.isNotEmpty() && idx in recents.indices) {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            val viewportStart = layoutInfo.viewportStartOffset
            val viewportEnd = layoutInfo.viewportEndOffset
            val viewportHeight = (viewportEnd - viewportStart).coerceAtLeast(0)
            val itemInfo = visibleItems.firstOrNull { it.index == idx }

            if (itemInfo != null && viewportHeight > 0) {
                val itemCenter = itemInfo.offset + itemInfo.size / 2
                val viewportCenter = viewportStart + viewportHeight / 2
                val delta = (itemCenter - viewportCenter).toFloat()
                if (abs(delta) > 4f) {
                    if ((delta > 0f && listState.canScrollForward) || (delta < 0f && listState.canScrollBackward)) {
                        listState.animateScrollBy(
                            value = delta,
                            animationSpec = tween(
                                durationMillis = 180,
                                easing = FastOutSlowInEasing,
                            ),
                        )
                    }
                }
            } else {
                if (idx == 0) {
                    val isNearTop = listState.firstVisibleItemIndex in 1..3 ||
                        (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset > 0)
                    if (isNearTop) {
                        listState.animateScrollToItem(index = 0, scrollOffset = 0)
                    } else {
                        listState.scrollToItem(index = 0, scrollOffset = 0)
                    }
                } else {
                    val estimatedItemHeight = visibleItems.firstOrNull()?.size ?: 0
                    val centerOffset = ((viewportHeight - estimatedItemHeight) / 2).coerceAtLeast(0)
                    listState.scrollToItem(index = idx, scrollOffset = -centerOffset)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Selection header takes priority; otherwise show search bar ONLY while typing
            when {
                isSelectionMode -> {
                    RecentsSelectionHeader(
                        selectedCount = selectedIds.size,
                        allSelected = allVisibleSelected,
                        onCloseSelection = onCancelSelection,
                        onToggleSelectAll = onToggleSelectAllRecents,
                    )
                }
                hasSearchQuery -> {
                    RecentsSearchBar(
                        committedText = state.recentSearchCommitted,
                        pendingChar = state.pendingRecentMultiTapChar,
                        selectedIndex = state.selectedRecentIndex,
                        totalCount = recents.size,
                        onClearFilter = onClearFilter,
                    )
                }
                else -> {
                    RecentsTitleHeader(
                        selectedIndex = state.selectedRecentIndex,
                        totalCount = recents.size,
                        onOpenOptionsMenu = onOpenOptionsMenu,
                    )
                }
            }

            // Compact inline multi-tap candidate strip while cycling a key in Recents
            AnimatedVisibility(
                visible = !isSelectionMode && state.pendingRecentMultiTapCandidates.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                RecentsMultiTapStrip(
                    activeKey = state.pendingRecentMultiTapKey,
                    candidates = state.pendingRecentMultiTapCandidates,
                    selectedIndex = state.pendingRecentMultiTapIndex,
                    onPickCandidate = onPickMultiTapCandidate,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    !state.hasCallLogPermission -> {
                        RecentsPermissionCard(
                            onGrantClick = onRequestPermissions,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    state.isLoadingRecents && state.recentCalls.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    recents.isEmpty() -> {
                        EmptyRecentsCard(
                            query = state.recentFilterQuery,
                            onClearFilter = onClearFilter,
                            onRefresh = onRefresh,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("recents_lazy_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                        ) {
                            itemsIndexed(
                                items = recents,
                                key = { _, item -> item.id },
                            ) { index, recent ->
                                val isSelected = index == state.selectedRecentIndex
                                val isCheckedForDeletion = recent.id in selectedIds
                                RecentCallRow(
                                    recent = recent,
                                    isSelected = isSelected,
                                    isSelectionMode = isSelectionMode,
                                    isCheckedForDeletion = isCheckedForDeletion,
                                    onSelect = {
                                        if (isSelectionMode) {
                                            onToggleSelectRecent(index)
                                        } else if (isSelected) {
                                            onOpenRecentMenu(index)
                                        } else {
                                            onSelectIndex(index)
                                        }
                                    },
                                    onLongPress = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (isSelectionMode) {
                                            onToggleSelectRecent(index)
                                        } else {
                                            onLongPressRecent(index)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Dedicated bottom action bar while selecting recent calls to delete
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                RecentsSelectionActionBar(
                    selectedCount = selectedIds.size,
                    isDeleting = state.isDeletingRecents,
                    onCancel = onCancelSelection,
                    onDelete = onDeleteSelectedRecents,
                )
            }
        }
    }
}

@Composable
private fun RecentsSelectionHeader(
    selectedCount: Int,
    allSelected: Boolean,
    onCloseSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recents_selection_header"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = onCloseSelection,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("recents_selection_close"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_exit_selection),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp),
                )
            }

            Text(
                text = if (selectedCount == 1) {
                    stringResource(R.string.recents_selection_count_one)
                } else {
                    stringResource(R.string.recents_selection_count_many, selectedCount)
                },
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("recents_selection_count_text"),
            )

            Surface(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(onClick = onToggleSelectAll)
                    .testTag("recents_select_all_button"),
                shape = RoundedCornerShape(percent = 50),
                color = if (allSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = BorderStroke(
                    width = 1.dp,
                    color = if (allSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.SelectAll,
                        contentDescription = null,
                        tint = if (allSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (allSelected) {
                            stringResource(R.string.recents_deselect_all)
                        } else {
                            stringResource(R.string.recents_select_all)
                        },
                        fontFamily = SpaceGroteskFontFamily,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (allSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 1.5.dp,
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.65f),
        )
    }
}

@Composable
private fun RecentsSelectionActionBar(
    selectedCount: Int,
    isDeleting: Boolean,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val canDelete = selectedCount > 0 && !isDeleting

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recents_selection_action_bar"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        tonalElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Subtle "Annulla" button on the left
            Surface(
                modifier = Modifier
                    .weight(0.85f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(enabled = !isDeleting, onClick = onCancel)
                    .testTag("recents_selection_cancel"),
                shape = RoundedCornerShape(percent = 50),
                color = Color.Transparent,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.recents_cancel_selection),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Prominent red "Elimina (N)" button on the right
            Surface(
                modifier = Modifier
                    .weight(1.35f)
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(enabled = canDelete, onClick = onDelete)
                    .testTag("recents_selection_delete"),
                shape = RoundedCornerShape(percent = 50),
                color = if (canDelete) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shadowElevation = if (canDelete) 4.dp else 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (isDeleting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onError,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.recents_delete_button),
                            tint = if (canDelete) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedCount > 0) {
                                stringResource(R.string.recents_delete_selected, selectedCount)
                            } else {
                                stringResource(R.string.recents_delete_button)
                            },
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (canDelete) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentsTitleHeader(
    selectedIndex: Int,
    totalCount: Int,
    onOpenOptionsMenu: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recents_header_bar"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 0.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = stringResource(R.string.recents_header),
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (totalCount > 0) {
                Surface(
                    shape = RoundedCornerShape(percent = 50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = stringResource(
                            R.string.contacts_count_format,
                            selectedIndex + 1,
                            totalCount,
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
            IconButton(
                onClick = onOpenOptionsMenu,
                modifier = Modifier
                    .size(38.dp)
                    .testTag("recents_options_menu_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.cd_recents_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        HorizontalDivider(
            thickness = 1.5.dp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
        )
    }
}

@Composable
private fun RecentsSearchBar(
    committedText: String,
    pendingChar: Char?,
    selectedIndex: Int,
    totalCount: Int,
    onClearFilter: () -> Unit,
) {
    val pendingBg = MaterialTheme.colorScheme.secondaryContainer
    val pendingFg = MaterialTheme.colorScheme.secondary

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .testTag("recents_filter_bar"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (pendingChar != null) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.primary
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
            )
            val annotated = buildAnnotatedString {
                append(committedText)
                if (pendingChar != null) {
                    val displayPending = if (pendingChar == ' ') "␣" else pendingChar.toString()
                    withStyle(
                        SpanStyle(
                            color = pendingFg,
                            background = pendingBg,
                            fontWeight = FontWeight.ExtraBold,
                            textDecoration = TextDecoration.Underline,
                        )
                    ) {
                        append(displayPending)
                    }
                }
            }
            Text(
                text = annotated,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("recents_search_query_text"),
            )
            if (totalCount > 0) {
                Text(
                    text = stringResource(R.string.contacts_count_format, selectedIndex + 1, totalCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onClearFilter,
                modifier = Modifier
                    .size(38.dp)
                    .testTag("clear_recents_filter_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_clear_filter),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun RecentsMultiTapStrip(
    activeKey: Char?,
    candidates: List<Char>,
    selectedIndex: Int,
    onPickCandidate: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("recents_multitap_candidate_strip"),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (activeKey != null) {
                Text(
                    text = "$activeKey:",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            candidates.forEachIndexed { idx, ch ->
                val isCurrent = idx == selectedIndex
                val label = if (ch == ' ') "␣" else ch.toString()
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isCurrent) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        )
                        .clickable { onPickCandidate(idx) }
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.onSecondary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentCallRow(
    recent: RecentCall,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    isCheckedForDeletion: Boolean,
    onSelect: () -> Unit,
    onLongPress: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = when {
            isSelectionMode && isCheckedForDeletion -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(140),
        label = "recentBg",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isSelectionMode && isSelected -> MaterialTheme.colorScheme.primary
            isSelectionMode && isCheckedForDeletion -> MaterialTheme.colorScheme.error
            isSelected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        animationSpec = tween(140),
        label = "recentBorder",
    )

    val directionIcon = when (recent.direction) {
        CallDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
        CallDirection.INCOMING -> Icons.AutoMirrored.Filled.CallReceived
        CallDirection.MISSED -> Icons.AutoMirrored.Filled.CallMissed
        CallDirection.REJECTED -> Icons.Filled.CallEnd
    }
    val directionTint = when (recent.direction) {
        CallDirection.MISSED, CallDirection.REJECTED -> MaterialTheme.colorScheme.error
        CallDirection.OUTGOING -> MaterialTheme.colorScheme.primary
        CallDirection.INCOMING -> MaterialTheme.colorScheme.tertiary
    }
    val titleColor = if (recent.direction == CallDirection.MISSED && !isSelected && !isCheckedForDeletion) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val dateTimeColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    // Show ONLY contact name if saved; otherwise ONLY the phone number
    val hasSavedName = recent.displayName.isNotBlank() && recent.displayName != recent.phoneNumber
    val titleText = if (hasSavedName) {
        recent.displayName
    } else {
        recent.phoneNumber.ifBlank { stringResource(R.string.recents_unknown_number) }
    }

    val (dateLine, timeLine) = formatRecentDateAndTime(
        timestampMillis = recent.timestampMillis,
        todayLabel = stringResource(R.string.recents_today),
        yesterdayLabel = stringResource(R.string.recents_yesterday),
    )

    val nameScrollState = rememberScrollState()
    val density = LocalDensity.current
    val hasHorizontalOverflow = nameScrollState.maxValue > 0

    LaunchedEffect(isSelected, titleText, hasHorizontalOverflow) {
        nameScrollState.scrollTo(0)
        if (!isSelected || !hasHorizontalOverflow) return@LaunchedEffect
        val pixelsPerSecond = with(density) { 44.dp.toPx() }.coerceAtLeast(1f)
        while (true) {
            delay(1000L)
            val maxScroll = nameScrollState.maxValue
            if (maxScroll <= 0) break
            val durationMs = ((maxScroll / pixelsPerSecond) * 1000f).toInt().coerceAtLeast(600)
            nameScrollState.animateScrollTo(
                value = maxScroll,
                animationSpec = tween(
                    durationMillis = durationMs,
                    easing = LinearEasing,
                ),
            )
            delay(1000L)
            nameScrollState.scrollTo(0)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onSelect,
                onLongClick = onLongPress,
            )
            .testTag("recent_row_${recent.id}"),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected || isCheckedForDeletion) 2.dp else 1.dp, borderColor),
        tonalElevation = if (isSelected || isCheckedForDeletion) 4.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left bar marks hardware focus (emerald) or checked item (red)
            Box(
                modifier = Modifier
                    .width(if (isSelected || (isSelectionMode && isCheckedForDeletion)) 5.dp else 0.dp)
                    .fillMaxHeight()
                    .background(
                        if (isSelectionMode && isCheckedForDeletion) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("recent_checkbox_${recent.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isCheckedForDeletion) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Outlined.RadioButtonUnchecked
                            },
                            contentDescription = stringResource(R.string.cd_select_recent_item),
                            tint = if (isCheckedForDeletion) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(26.dp),
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSelected) {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = directionIcon,
                            contentDescription = stringResource(R.string.cd_call_direction),
                            tint = directionTint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                // Contact name (or unsaved number) with smooth right-edge fade when too long,
                // plus explicit call direction text when this row is selected
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val fadeLeft = nameScrollState.value > 0
                    val fadeRight = hasHorizontalOverflow && nameScrollState.value < nameScrollState.maxValue
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                if (fadeLeft || fadeRight) {
                                    val stops = buildList {
                                        if (fadeLeft) {
                                            add(0.0f to Color.Transparent)
                                            add(0.10f to Color.Black)
                                        } else {
                                            add(0.0f to Color.Black)
                                        }
                                        if (fadeRight) {
                                            add(0.82f to Color.Black)
                                            add(1.0f to Color.Transparent)
                                        } else {
                                            add(1.0f to Color.Black)
                                        }
                                    }.toTypedArray()
                                    drawRect(
                                        brush = Brush.horizontalGradient(*stops),
                                        blendMode = BlendMode.DstIn,
                                    )
                                }
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(nameScrollState, enabled = false),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = titleText,
                                fontFamily = if (hasSavedName) SpaceGroteskFontFamily else JetBrainsMonoFontFamily,
                                fontSize = if (hasSavedName) 21.sp else 19.sp,
                                lineHeight = 25.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = titleColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }

                    if (isSelected) {
                        val directionLabel = when (recent.direction) {
                            CallDirection.OUTGOING -> stringResource(R.string.recents_type_outgoing)
                            CallDirection.INCOMING -> stringResource(R.string.recents_type_incoming)
                            CallDirection.MISSED -> stringResource(R.string.recents_type_missed)
                            CallDirection.REJECTED -> stringResource(R.string.recents_type_rejected)
                        }
                        Text(
                            text = directionLabel,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = directionTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("recent_selected_direction_label"),
                        )
                    }
                }

                // Fixed-width two-line Date + Time column on the right
                Column(
                    modifier = Modifier.width(72.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (dateLine.isNotEmpty()) {
                        Text(
                            text = dateLine,
                            fontFamily = SpaceGroteskFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = dateTimeColor,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.End,
                        )
                    }
                    if (timeLine.isNotEmpty()) {
                        Text(
                            text = timeLine,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 15.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else dateTimeColor,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentsPermissionCard(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .testTag("recents_permission_card"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = stringResource(R.string.recents_permission_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.recents_permission_rationale),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onGrantClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("grant_call_log_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = stringResource(R.string.contacts_permission_grant),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun EmptyRecentsCard(
    query: String,
    onClearFilter: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = if (query.isNotEmpty()) {
                    stringResource(R.string.contacts_no_match_title, query)
                } else {
                    stringResource(R.string.recents_empty_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (query.isNotEmpty()) {
                    stringResource(R.string.contacts_no_match_subtitle)
                } else {
                    stringResource(R.string.recents_empty_subtitle)
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .clickable(onClick = if (query.isNotEmpty()) onClearFilter else onRefresh)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = if (query.isNotEmpty()) {
                        stringResource(R.string.contacts_clear_filter)
                    } else {
                        stringResource(R.string.contacts_reload)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun formatRecentDateAndTime(
    timestampMillis: Long,
    todayLabel: String,
    yesterdayLabel: String,
): Pair<String, String> {
    if (timestampMillis <= 0L) return "" to ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestampMillis }
    val dateObj = Date(timestampMillis)
    val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    val dateFmt = SimpleDateFormat("dd/MM", Locale.getDefault())

    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)

    val dateLine = when {
        sameYear && dayDiff == 0 -> todayLabel
        sameYear && dayDiff == 1 -> yesterdayLabel
        else -> dateFmt.format(dateObj)
    }
    val timeLine = timeFmt.format(dateObj)
    return dateLine to timeLine
}
