package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.telecom.CallManager
import com.example.ui.components.BottomTabBar
import com.example.ui.components.ContactActionOverlay
import com.example.ui.components.ContactEditOverlay
import com.example.ui.components.ContactsOptionsOverlay
import com.example.ui.components.DeleteContactOverlay
import com.example.ui.components.NewContactOverlay
import com.example.ui.screens.ContactsScreen
import com.example.ui.screens.KeypadScreen
import com.example.ui.screens.RecentsScreen

@Composable
fun QinDialerApp(
    viewModel: DialerViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeCall by CallManager.callState.collectAsStateWithLifecycle()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // Live return-to-call banner if a call is active in the background
            if (activeCall.hasCall) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = viewModel::openActiveCall)
                        .testTag("return_to_call_banner"),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhoneInTalk,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.banner_return_to_call),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else if (!state.isDefaultDialer) {
                // Compact one-tap prompt to set Qin Dialer as default Phone app so calls stay in-app
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = viewModel::requestDefaultDialer)
                        .testTag("set_default_dialer_banner"),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.banner_set_default_dialer),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            val canSwipeTabs = !state.isReorderingFavorite &&
                !state.isContactsSelectionMode &&
                !state.isRecentsSelectionMode &&
                state.activeContactDialog == null &&
                state.contactsOptionsMenu == null &&
                state.contactEditDraft == null &&
                state.newContactDraft == null &&
                state.deleteContactConfirmation == null
            val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
            val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(canSwipeTabs, isRtl) {
                        if (!canSwipeTabs) return@pointerInput
                        var accumulatedDragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { accumulatedDragX = 0f },
                            onDragCancel = { accumulatedDragX = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                accumulatedDragX += dragAmount
                            },
                            onDragEnd = {
                                if (accumulatedDragX <= -swipeThresholdPx) {
                                    if (isRtl) viewModel.moveTabLeft() else viewModel.moveTabRight()
                                } else if (accumulatedDragX >= swipeThresholdPx) {
                                    if (isRtl) viewModel.moveTabRight() else viewModel.moveTabLeft()
                                }
                                accumulatedDragX = 0f
                            },
                        )
                    },
            ) {
                when (state.activeTab) {
                    DialerTab.KEYPAD -> KeypadScreen(
                        state = state,
                        onDigitPress = { viewModel.onDigitPressed(it) },
                        onLongPressZero = viewModel::onLongPressZero,
                        onBackspace = viewModel::onBackspace,
                        onClearAll = viewModel::onClearAll,
                        onCallPressed = viewModel::onCallActionPressed,
                        onAddNewContact = viewModel::openNewContactFromDialer,
                        onSelectMatch = { index ->
                            if (state.selectedKeypadMatchIndex == index) {
                                state.keypadMatches.getOrNull(index)?.contact?.let {
                                    viewModel.initiateCall(it.phoneNumber, it.displayName)
                                }
                            } else {
                                viewModel.selectKeypadMatchAt(index)
                            }
                        },
                        onCallContact = { contact ->
                            viewModel.initiateCall(contact.phoneNumber, contact.displayName)
                        },
                    )

                    DialerTab.CONTACTS -> ContactsScreen(
                        state = state,
                        onSelectIndex = viewModel::selectContactAt,
                        onOpenContactMenu = viewModel::openContactMenuAt,
                        onLongPressContact = viewModel::enterContactsSelectionMode,
                        onToggleSelectContact = viewModel::toggleContactSelectionAt,
                        onToggleSelectAllContacts = viewModel::toggleSelectAllContacts,
                        onCancelSelection = viewModel::exitContactsSelectionMode,
                        onDeleteSelectedContacts = viewModel::deleteSelectedContacts,
                        onCallContact = { contact ->
                            viewModel.initiateCall(contact.phoneNumber, contact.displayName)
                        },
                        onPickMultiTapCandidate = viewModel::pickMultiTapCandidate,
                        onClearFilter = viewModel::onClearAll,
                        onRefresh = viewModel::refreshContacts,
                        onOpenOptionsMenu = viewModel::openContactsOptionsMenu,
                        onSearchBarTap = viewModel::onContactsSearchBarTapped,
                        onRequestPermissions = viewModel::requestPermissions,
                        onMoveFavoriteUp = viewModel::moveReorderingFavoriteUp,
                        onMoveFavoriteDown = viewModel::moveReorderingFavoriteDown,
                        onMoveFavoriteTo = viewModel::moveReorderingFavoriteTo,
                        onConfirmReorderFavorite = viewModel::confirmReorderFavorite,
                        onCancelReorderFavorite = viewModel::cancelReorderFavorite,
                    )

                    DialerTab.RECENTS -> RecentsScreen(
                        state = state,
                        onSelectIndex = viewModel::selectRecentAt,
                        onOpenRecentMenu = viewModel::openRecentMenuAt,
                        onLongPressRecent = viewModel::enterRecentsSelectionMode,
                        onToggleSelectRecent = viewModel::toggleRecentSelectionAt,
                        onToggleSelectAllRecents = viewModel::toggleSelectAllRecents,
                        onCancelSelection = viewModel::exitRecentsSelectionMode,
                        onDeleteSelectedRecents = viewModel::deleteSelectedRecents,
                        onPickMultiTapCandidate = viewModel::pickRecentMultiTapCandidate,
                        onClearFilter = viewModel::onClearAll,
                        onRefresh = viewModel::refreshRecentCalls,
                        onOpenOptionsMenu = viewModel::openContactsOptionsMenu,
                        onRequestPermissions = viewModel::requestPermissions,
                    )
                }

                // Transient calling/status banner
                this@Column.AnimatedVisibility(
                    visible = state.statusBannerMessage != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    state.statusBannerMessage?.let { banner ->
                        val bannerText = if (banner.resId != null) {
                            if (banner.formatArgs.isEmpty()) {
                                stringResource(banner.resId)
                            } else {
                                stringResource(banner.resId, *banner.formatArgs.toTypedArray())
                            }
                        } else {
                            banner.fallbackText
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 6.dp,
                        ) {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            BottomTabBar(
                activeTab = state.activeTab,
                onSelectTab = viewModel::selectTab,
            )
        }

        state.contactsOptionsMenu?.let { menuState ->
            ContactsOptionsOverlay(
                menuState = menuState,
                activeTab = state.activeTab,
                selectedLanguage = state.selectedLanguage,
                onActionSelected = viewModel::executeOptionsAction,
                onSelectLanguage = viewModel::selectAppLanguage,
                onBackFromLanguagePicker = viewModel::backFromLanguagePicker,
                onDismiss = viewModel::dismissContactsOptionsMenu,
            )
        }

        state.activeContactDialog?.let { contact ->
            ContactActionOverlay(
                contact = contact,
                upperActions = state.upperDialogActions,
                selectedAction = state.selectedDialogAction,
                onActionSelected = viewModel::executeDialogAction,
                onDismiss = viewModel::dismissContactDialog,
            )
        }

        state.contactEditDraft?.let { draft ->
            ContactEditOverlay(
                draft = draft,
                canSwitchTarget = state.availableSaveTargets.size > 1,
                onSelectField = viewModel::selectEditField,
                onClearField = viewModel::clearEditField,
                onCycleSaveTarget = { viewModel.cycleEditContactSaveTarget(1) },
                onToggleFavorite = viewModel::toggleEditContactFavorite,
                onPickCandidate = viewModel::pickEditCandidate,
                onSave = viewModel::saveEditedContact,
                onCancel = viewModel::dismissContactEdit,
            )
        }

        state.deleteContactConfirmation?.let { confirmation ->
            DeleteContactOverlay(
                confirmation = confirmation,
                onConfirmDelete = viewModel::confirmDeleteContact,
                onCancel = viewModel::dismissDeleteConfirmation,
            )
        }

        state.newContactDraft?.let { draft ->
            NewContactOverlay(
                draft = draft,
                canSwitchTarget = state.availableSaveTargets.size > 1,
                onSelectField = viewModel::selectNewContactField,
                onClearField = viewModel::clearNewContactField,
                onCycleSaveTarget = { viewModel.cycleNewContactSaveTarget(1) },
                onToggleFavorite = viewModel::toggleNewContactFavorite,
                onPickCandidate = viewModel::pickNewContactCandidate,
                onSave = viewModel::saveNewContact,
                onCancel = viewModel::dismissNewContactDraft,
            )
        }
    }
}
