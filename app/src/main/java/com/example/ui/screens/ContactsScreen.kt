package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.example.data.Contact
import com.example.ui.DialerUiState
import com.example.ui.components.ContactRow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun ContactsScreen(
    state: DialerUiState,
    onSelectIndex: (Int) -> Unit,
    onOpenContactMenu: (Int) -> Unit,
    onLongPressContact: (Int) -> Unit,
    onToggleSelectContact: (Int) -> Unit,
    onToggleSelectAllContacts: () -> Unit,
    onCancelSelection: () -> Unit,
    onDeleteSelectedContacts: () -> Unit,
    onCallContact: (Contact) -> Unit,
    onPickMultiTapCandidate: (Int) -> Unit,
    onClearFilter: () -> Unit,
    onRefresh: () -> Unit,
    onOpenOptionsMenu: () -> Unit,
    onSearchBarTap: () -> Unit,
    onRequestPermissions: () -> Unit,
    onMoveFavoriteUp: () -> Unit,
    onMoveFavoriteDown: () -> Unit,
    onMoveFavoriteTo: (Int) -> Unit,
    onConfirmReorderFavorite: () -> Unit,
    onCancelReorderFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val haptic = LocalHapticFeedback.current
    val isSelectionMode = state.isContactsSelectionMode
    val selectedIds = state.selectedContactIdsForDeletion
    val allVisibleSelected = state.filteredContacts.isNotEmpty() &&
        state.filteredContacts.all { it.contact.contactId > 0L && it.contact.contactId in selectedIds }
    val favoriteContacts = if (state.contactFilterQuery.isEmpty()) {
        state.filteredContacts.filter { it.contact.isStarred }
    } else {
        emptyList()
    }
    val regularContacts = if (favoriteContacts.isNotEmpty()) {
        state.filteredContacts.filter { !it.contact.isStarred }
    } else {
        state.filteredContacts
    }
    val showFavoriteSections = favoriteContacts.isNotEmpty()
    val favoriteCount = favoriteContacts.size
    val reorderingIndex = if (state.isReorderingFavorite) {
        favoriteContacts.indexOfFirst { it.contact.favoriteOrderKey == state.reorderingFavoriteKey }
            .coerceAtLeast(0)
    } else {
        0
    }

    LaunchedEffect(state.selectedContactIndex, state.filteredContacts.size, showFavoriteSections, favoriteCount) {
        val idx = state.selectedContactIndex
        if (state.filteredContacts.isNotEmpty() && idx in state.filteredContacts.indices) {
            val targetLazyIndex = if (!showFavoriteSections) {
                idx
            } else if (idx < favoriteCount) {
                idx + 1 // Offset by "Preferiti" section header
            } else {
                idx + 2 // Offset by "Preferiti" + "Tutti i contatti" headers
            }

            if (idx == 0) {
                val isNearTop = listState.firstVisibleItemIndex in 1..3 ||
                    (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset > 0)
                if (isNearTop) {
                    listState.animateScrollToItem(index = 0, scrollOffset = 0)
                } else {
                    listState.scrollToItem(index = 0, scrollOffset = 0)
                }
                return@LaunchedEffect
            }

            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            val viewportStart = layoutInfo.viewportStartOffset
            val viewportEnd = layoutInfo.viewportEndOffset
            val viewportHeight = (viewportEnd - viewportStart).coerceAtLeast(0)
            val itemInfo = visibleItems.firstOrNull { it.index == targetLazyIndex }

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
                val estimatedItemHeight = visibleItems.firstOrNull()?.size ?: 0
                val centerOffset = ((viewportHeight - estimatedItemHeight) / 2).coerceAtLeast(0)
                listState.scrollToItem(index = targetLazyIndex, scrollOffset = -centerOffset)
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
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            when {
                state.isReorderingFavorite -> {
                    FavoriteReorderBar(
                        currentPosition = reorderingIndex + 1,
                        totalFavorites = favoriteCount,
                        onConfirm = onConfirmReorderFavorite,
                        onCancel = onCancelReorderFavorite,
                    )
                }
                isSelectionMode -> {
                    ContactsSelectionHeader(
                        selectedCount = selectedIds.size,
                        allSelected = allVisibleSelected,
                        onCloseSelection = onCancelSelection,
                        onToggleSelectAll = onToggleSelectAllContacts,
                    )
                }
                else -> {
                    ContactsSearchBar(
                        committedText = state.contactSearchCommitted,
                        pendingChar = state.pendingMultiTapChar,
                        selectedIndex = state.selectedContactIndex,
                        totalCount = state.filteredContacts.size,
                        onClearFilter = onClearFilter,
                        onOpenOptionsMenu = onOpenOptionsMenu,
                        onSearchBarTap = onSearchBarTap,
                    )

                    // Compact inline multi-tap letter picker strip (visible only while cycling a key)
                    AnimatedVisibility(
                        visible = state.pendingMultiTapCandidates.isNotEmpty(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        MultiTapCandidateStrip(
                            activeKey = state.pendingMultiTapKey,
                            candidates = state.pendingMultiTapCandidates,
                            selectedIndex = state.pendingMultiTapIndex,
                            onPickCandidate = onPickMultiTapCandidate,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    !state.hasContactsPermission -> {
                        PermissionRequiredCard(
                            onGrantClick = onRequestPermissions,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    state.isLoadingContacts && state.allContacts.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    state.filteredContacts.isEmpty() -> {
                        EmptyContactsCard(
                            query = state.contactFilterQuery,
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
                                .testTag("contacts_lazy_list"),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            contentPadding = PaddingValues(top = 2.dp, bottom = 8.dp),
                        ) {
                            if (showFavoriteSections) {
                                item(key = "section_favorites") {
                                    ContactsSectionHeader(
                                        title = stringResource(R.string.contacts_section_favorites),
                                        isFavorites = true,
                                    )
                                }
                                itemsIndexed(
                                    items = favoriteContacts,
                                    key = { _, item -> "contact_${item.contact.id}" },
                                ) { index, match ->
                                    val isSelected = index == state.selectedContactIndex
                                    val isBeingReordered = state.isReorderingFavorite &&
                                        match.contact.favoriteOrderKey == state.reorderingFavoriteKey
                                    val isChecked = match.contact.contactId in selectedIds
                                    ContactRow(
                                        match = match,
                                        isSelected = isSelected && !state.isReorderingFavorite,
                                        compact = false,
                                        isBeingReordered = isBeingReordered,
                                        reorderSlotNumber = if (state.isReorderingFavorite && !isBeingReordered) {
                                            index + 1
                                        } else {
                                            null
                                        },
                                        canMoveUp = index > 0,
                                        canMoveDown = index < favoriteContacts.lastIndex,
                                        onMoveUp = if (isBeingReordered) onMoveFavoriteUp else null,
                                        onMoveDown = if (isBeingReordered) onMoveFavoriteDown else null,
                                        isSelectionMode = isSelectionMode,
                                        isCheckedForDeletion = isChecked,
                                        onSelect = {
                                            when {
                                                isBeingReordered -> onConfirmReorderFavorite()
                                                state.isReorderingFavorite -> onMoveFavoriteTo(index)
                                                isSelectionMode -> onToggleSelectContact(index)
                                                isSelected -> onOpenContactMenu(index)
                                                else -> onSelectIndex(index)
                                            }
                                        },
                                        onLongPress = if (!state.isReorderingFavorite) {
                                            {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (isSelectionMode) {
                                                    onToggleSelectContact(index)
                                                } else {
                                                    onLongPressContact(index)
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        onCall = { onCallContact(match.contact) },
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                                if (regularContacts.isNotEmpty()) {
                                    item(key = "section_all_contacts") {
                                        ContactsSectionHeader(
                                            title = stringResource(R.string.contacts_section_all),
                                            isFavorites = false,
                                            modifier = Modifier.alpha(if (state.isReorderingFavorite) 0.35f else 1f),
                                        )
                                    }
                                    itemsIndexed(
                                        items = regularContacts,
                                        key = { _, item -> "contact_${item.contact.id}" },
                                    ) { localIndex, match ->
                                        val globalIndex = favoriteCount + localIndex
                                        val isSelected = !state.isReorderingFavorite &&
                                            globalIndex == state.selectedContactIndex
                                        val isChecked = match.contact.contactId in selectedIds
                                        ContactRow(
                                            match = match,
                                            isSelected = isSelected,
                                            compact = false,
                                            clickEnabled = !state.isReorderingFavorite,
                                            isSelectionMode = isSelectionMode,
                                            isCheckedForDeletion = isChecked,
                                            onSelect = {
                                                when {
                                                    isSelectionMode -> onToggleSelectContact(globalIndex)
                                                    isSelected -> onOpenContactMenu(globalIndex)
                                                    else -> onSelectIndex(globalIndex)
                                                }
                                            },
                                            onLongPress = if (!state.isReorderingFavorite) {
                                                {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    if (isSelectionMode) {
                                                        onToggleSelectContact(globalIndex)
                                                    } else {
                                                        onLongPressContact(globalIndex)
                                                    }
                                                }
                                            } else {
                                                null
                                            },
                                            onCall = { onCallContact(match.contact) },
                                            modifier = Modifier.alpha(if (state.isReorderingFavorite) 0.35f else 1f),
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(
                                    items = state.filteredContacts,
                                    key = { _, item -> "contact_${item.contact.id}" },
                                ) { index, match ->
                                    val isSelected = index == state.selectedContactIndex
                                    val isChecked = match.contact.contactId in selectedIds
                                    ContactRow(
                                        match = match,
                                        isSelected = isSelected,
                                        compact = false,
                                        isSelectionMode = isSelectionMode,
                                        isCheckedForDeletion = isChecked,
                                        onSelect = {
                                            when {
                                                isSelectionMode -> onToggleSelectContact(index)
                                                isSelected -> onOpenContactMenu(index)
                                                else -> onSelectIndex(index)
                                            }
                                        },
                                        onLongPress = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (isSelectionMode) {
                                                onToggleSelectContact(index)
                                            } else {
                                                onLongPressContact(index)
                                            }
                                        },
                                        onCall = { onCallContact(match.contact) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Dedicated bottom action bar while selecting contacts to delete
            AnimatedVisibility(
                visible = isSelectionMode,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                ContactsSelectionActionBar(
                    selectedCount = selectedIds.size,
                    isDeleting = state.isDeletingContacts,
                    onCancel = onCancelSelection,
                    onDelete = onDeleteSelectedContacts,
                )
            }
        }
    }
}

@Composable
private fun ContactsSelectionHeader(
    selectedCount: Int,
    allSelected: Boolean,
    onCloseSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contacts_selection_header"),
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
                    .testTag("contacts_selection_close"),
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
                    stringResource(R.string.contacts_selection_count_one)
                } else {
                    stringResource(R.string.contacts_selection_count_many, selectedCount)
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
                    .testTag("contacts_selection_count_text"),
            )

            Surface(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(onClick = onToggleSelectAll)
                    .testTag("contacts_select_all_button"),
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
                            stringResource(R.string.contacts_deselect_all)
                        } else {
                            stringResource(R.string.contacts_select_all)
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
private fun ContactsSelectionActionBar(
    selectedCount: Int,
    isDeleting: Boolean,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val canDelete = selectedCount > 0 && !isDeleting

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contacts_selection_action_bar"),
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
            Surface(
                modifier = Modifier
                    .weight(0.85f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(enabled = !isDeleting, onClick = onCancel)
                    .testTag("contacts_selection_cancel"),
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

            Surface(
                modifier = Modifier
                    .weight(1.35f)
                    .heightIn(min = 50.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(enabled = canDelete, onClick = onDelete)
                    .testTag("contacts_selection_delete"),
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
private fun FavoriteReorderBar(
    currentPosition: Int,
    totalFavorites: Int,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("favorites_reorder_bar"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.SwapVert,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(R.string.contacts_reorder_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = stringResource(
                            R.string.contacts_reorder_position_format,
                            currentPosition,
                            totalFavorites,
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                    )
                }
                Text(
                    text = stringResource(R.string.contacts_reorder_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("cancel_reorder_favorite_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_reorder_cancel),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }

            Surface(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onConfirm)
                    .testTag("confirm_reorder_favorite_button"),
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = stringResource(R.string.cd_reorder_confirm),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.contacts_reorder_done),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactsSectionHeader(
    title: String,
    isFavorites: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = 4.dp,
                end = 4.dp,
                top = if (isFavorites) 2.dp else 8.dp,
                bottom = 2.dp,
            )
            .testTag(if (isFavorites) "contacts_favorites_header" else "contacts_all_header"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (isFavorites) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = title,
            fontFamily = SpaceGroteskFontFamily,
            fontSize = 14.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (isFavorites) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = if (isFavorites) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            },
        )
    }
}

@Composable
private fun ContactsSearchBar(
    committedText: String,
    pendingChar: Char?,
    selectedIndex: Int,
    totalCount: Int,
    onClearFilter: () -> Unit,
    onOpenOptionsMenu: () -> Unit,
    onSearchBarTap: () -> Unit,
) {
    val hasQuery = committedText.isNotEmpty() || pendingChar != null
    val pendingBg = MaterialTheme.colorScheme.secondaryContainer
    val pendingFg = MaterialTheme.colorScheme.secondary
    var tapPulseTick by remember { mutableIntStateOf(0) }
    var isHintPulsing by remember { mutableStateOf(false) }

    LaunchedEffect(tapPulseTick) {
        if (tapPulseTick > 0) {
            isHintPulsing = true
            delay(1300L)
            isHintPulsing = false
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .testTag("contacts_filter_bar"),
        shape = RoundedCornerShape(10.dp),
        color = if (isHintPulsing && !hasQuery) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (hasQuery || isHintPulsing) 1.5.dp else 1.dp,
            color = when {
                pendingChar != null || isHintPulsing -> MaterialTheme.colorScheme.secondary
                hasQuery -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        tapPulseTick += 1
                        onSearchBarTap()
                    }
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("contacts_search_touch_area"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (hasQuery) Icons.Filled.Search else Icons.Filled.Dialpad,
                    contentDescription = null,
                    tint = if (hasQuery || isHintPulsing) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp),
                )

                if (hasQuery) {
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
                            .testTag("contacts_search_query_text"),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.contacts_search_placeholder),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isHintPulsing) FontWeight.Bold else FontWeight.Normal,
                        color = if (isHintPulsing) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.80f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (totalCount > 0) {
                Text(
                    text = stringResource(R.string.contacts_count_format, selectedIndex + 1, totalCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }

            if (hasQuery) {
                IconButton(
                    onClick = onClearFilter,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("clear_contacts_filter_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_clear_filter),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                IconButton(
                    onClick = onOpenOptionsMenu,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("contacts_options_menu_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_contacts_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiTapCandidateStrip(
    activeKey: Char?,
    candidates: List<Char>,
    selectedIndex: Int,
    onPickCandidate: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("multitap_candidate_strip"),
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
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("multitap_candidate_$idx"),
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

@Composable
private fun PermissionRequiredCard(
    onGrantClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .testTag("contacts_permission_card"),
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
                imageVector = Icons.Filled.Contacts,
                contentDescription = stringResource(R.string.cd_contact_icon),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = stringResource(R.string.contacts_permission_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.contacts_permission_rationale),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onGrantClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .testTag("grant_permissions_button"),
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
private fun EmptyContactsCard(
    query: String,
    onClearFilter: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
            .testTag("contacts_empty_card"),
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
                imageVector = Icons.Filled.Contacts,
                contentDescription = stringResource(R.string.cd_contact_icon),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = if (query.isNotEmpty()) {
                    stringResource(R.string.contacts_no_match_title, query)
                } else {
                    stringResource(R.string.contacts_empty_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = if (query.isNotEmpty()) {
                    stringResource(R.string.contacts_no_match_subtitle)
                } else {
                    stringResource(R.string.contacts_empty_subtitle)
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
