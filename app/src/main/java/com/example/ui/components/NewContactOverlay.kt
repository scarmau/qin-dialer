package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.NewContactDraft
import com.example.ui.NewContactField
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

/**
 * In-window New Contact modal designed for Qin F25 physical Multi-Tap ABC entry.
 * Supports Nome, Cognome, selectable save destination (Google account by default),
 * and Preferito toggle.
 */
@Composable
fun NewContactOverlay(
    draft: NewContactDraft,
    canSwitchTarget: Boolean,
    onSelectField: (NewContactField) -> Unit,
    onClearField: (NewContactField) -> Unit,
    onCycleSaveTarget: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPickCandidate: (Int) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNameFieldActive = draft.activeField == NewContactField.FIRST_NAME ||
        draft.activeField == NewContactField.LAST_NAME
    val scrollState = rememberScrollState()

    LaunchedEffect(draft.activeField) {
        when (draft.activeField) {
            NewContactField.FIRST_NAME -> scrollState.animateScrollTo(0)
            NewContactField.SAVE_ACCOUNT,
            NewContactField.FAVORITE,
            NewContactField.ACTIONS -> scrollState.animateScrollTo(scrollState.maxValue)
            else -> Unit
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.76f))
            .clickable(onClick = onCancel)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 390.dp)
                .clickable(enabled = false, onClick = {})
                .testTag("new_contact_overlay"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(scrollState)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = stringResource(R.string.new_contact_title),
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Pre-filled phone number
                Text(
                    text = draft.phoneNumber,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("new_contact_phone_number"),
                )

                // Nome
                EditFieldCard(
                    label = stringResource(R.string.edit_contact_first_name_label),
                    committedValue = draft.firstNameCommitted,
                    pendingChar = if (draft.activeField == NewContactField.FIRST_NAME) draft.pendingChar else null,
                    placeholder = stringResource(R.string.edit_contact_first_name_placeholder),
                    isFocused = draft.activeField == NewContactField.FIRST_NAME,
                    fontFamily = SpaceGroteskFontFamily,
                    onFocus = { onSelectField(NewContactField.FIRST_NAME) },
                    onClear = { onClearField(NewContactField.FIRST_NAME) },
                    modifier = Modifier.testTag("new_contact_first_name_field"),
                )

                // Cognome
                EditFieldCard(
                    label = stringResource(R.string.edit_contact_last_name_label),
                    committedValue = draft.lastNameCommitted,
                    pendingChar = if (draft.activeField == NewContactField.LAST_NAME) draft.pendingChar else null,
                    placeholder = stringResource(R.string.edit_contact_last_name_placeholder),
                    isFocused = draft.activeField == NewContactField.LAST_NAME,
                    fontFamily = SpaceGroteskFontFamily,
                    onFocus = { onSelectField(NewContactField.LAST_NAME) },
                    onClear = { onClearField(NewContactField.LAST_NAME) },
                    modifier = Modifier.testTag("new_contact_last_name_field"),
                )

                // Inline Multi-Tap candidate strip
                AnimatedVisibility(
                    visible = isNameFieldActive && draft.pendingCandidates.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        draft.pendingKey?.let { key ->
                            Text(
                                text = "$key:",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        draft.pendingCandidates.forEachIndexed { idx, ch ->
                            val isCurrent = idx == draft.pendingIndex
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
                                )
                            }
                        }
                    }
                }

                // Salva in (Google by default, switchable)
                SaveTargetSelectorRow(
                    target = draft.selectedTarget,
                    canCycle = canSwitchTarget,
                    isFocused = draft.activeField == NewContactField.SAVE_ACCOUNT,
                    onCycle = onCycleSaveTarget,
                    modifier = Modifier.testTag("new_contact_save_target"),
                )

                // Preferito toggle
                FavoriteToggleRow(
                    isStarred = draft.isStarred,
                    isFocused = draft.activeField == NewContactField.FAVORITE,
                    onToggle = onToggleFavorite,
                    modifier = Modifier.testTag("new_contact_favorite_toggle"),
                )

                Spacer(modifier = Modifier.height(2.dp))

                // Action buttons: Annulla | Salva (matching ContactActionOverlay button contrast)
                val actionsFocused = draft.activeField == NewContactField.ACTIONS
                val cancelFocused = actionsFocused && draft.focusedButtonIndex == 1
                val saveFocused = actionsFocused && draft.focusedButtonIndex == 0

                val saveBgColor = if (saveFocused) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
                val saveContentColor = if (saveFocused) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.primary
                }
                val saveBorderColor = if (saveFocused) {
                    Color.White
                } else {
                    MaterialTheme.colorScheme.primary
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable(enabled = !draft.isSaving, onClick = onCancel)
                            .testTag("new_contact_cancel_button"),
                        shape = RoundedCornerShape(percent = 50),
                        color = if (cancelFocused) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            Color.Transparent
                        },
                        border = BorderStroke(
                            width = if (cancelFocused) 2.dp else 1.dp,
                            color = if (cancelFocused) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.new_contact_cancel),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (cancelFocused) FontWeight.Bold else FontWeight.Medium,
                                color = if (cancelFocused) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 52.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable(enabled = !draft.isSaving, onClick = onSave)
                            .testTag("new_contact_save_button"),
                        shape = RoundedCornerShape(percent = 50),
                        color = saveBgColor,
                        border = BorderStroke(
                            width = if (saveFocused) 3.dp else 1.5.dp,
                            color = saveBorderColor,
                        ),
                        shadowElevation = if (saveFocused) 6.dp else 2.dp,
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        ) {
                            if (draft.isSaving) {
                                CircularProgressIndicator(
                                    color = saveContentColor,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.new_contact_save),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = saveContentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
