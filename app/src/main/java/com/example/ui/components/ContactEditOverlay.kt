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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ContactSaveTarget
import com.example.ui.ContactEditDraft
import com.example.ui.EditContactField
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

/**
 * Simple in-window form for editing (or saving) a contact's Nome, Cognome, and Numero.
 * Works seamlessly with Qin F25 D-Pad + physical Multi-Tap ABC / numeric keys as well as touch.
 */
@Composable
fun ContactEditOverlay(
    draft: ContactEditDraft,
    canSwitchTarget: Boolean,
    onSelectField: (EditContactField) -> Unit,
    onClearField: (EditContactField) -> Unit,
    onCycleSaveTarget: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPickCandidate: (Int) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNameFieldActive = draft.activeField == EditContactField.FIRST_NAME ||
        draft.activeField == EditContactField.LAST_NAME
    val scrollState = rememberScrollState()

    LaunchedEffect(draft.activeField) {
        when (draft.activeField) {
            EditContactField.FIRST_NAME -> scrollState.animateScrollTo(0)
            EditContactField.SAVE_ACCOUNT,
            EditContactField.FAVORITE,
            EditContactField.ACTIONS -> scrollState.animateScrollTo(scrollState.maxValue)
            else -> Unit
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(onClick = onCancel)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 390.dp)
                .clickable(enabled = false, onClick = {})
                .testTag("contact_edit_overlay"),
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (draft.isNewContact) Icons.Filled.PersonAdd else Icons.Filled.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = if (draft.isNewContact) {
                            stringResource(R.string.new_contact_title)
                        } else {
                            stringResource(R.string.edit_contact_title)
                        },
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (draft.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    // Nome
                    EditFieldCard(
                        label = stringResource(R.string.edit_contact_first_name_label),
                        committedValue = draft.firstNameCommitted,
                        pendingChar = if (draft.activeField == EditContactField.FIRST_NAME) draft.pendingChar else null,
                        placeholder = stringResource(R.string.edit_contact_first_name_placeholder),
                        isFocused = draft.activeField == EditContactField.FIRST_NAME,
                        fontFamily = SpaceGroteskFontFamily,
                        onFocus = { onSelectField(EditContactField.FIRST_NAME) },
                        onClear = { onClearField(EditContactField.FIRST_NAME) },
                        modifier = Modifier.testTag("edit_contact_first_name_field"),
                    )

                    // Cognome
                    EditFieldCard(
                        label = stringResource(R.string.edit_contact_last_name_label),
                        committedValue = draft.lastNameCommitted,
                        pendingChar = if (draft.activeField == EditContactField.LAST_NAME) draft.pendingChar else null,
                        placeholder = stringResource(R.string.edit_contact_last_name_placeholder),
                        isFocused = draft.activeField == EditContactField.LAST_NAME,
                        fontFamily = SpaceGroteskFontFamily,
                        onFocus = { onSelectField(EditContactField.LAST_NAME) },
                        onClear = { onClearField(EditContactField.LAST_NAME) },
                        modifier = Modifier.testTag("edit_contact_last_name_field"),
                    )

                    // Inline Multi-Tap candidate strip while typing Nome or Cognome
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

                    // Numero
                    EditFieldCard(
                        label = stringResource(R.string.edit_contact_phone_label),
                        committedValue = draft.phoneNumber,
                        pendingChar = null,
                        placeholder = stringResource(R.string.edit_contact_phone_placeholder),
                        isFocused = draft.activeField == EditContactField.PHONE_NUMBER,
                        fontFamily = JetBrainsMonoFontFamily,
                        onFocus = { onSelectField(EditContactField.PHONE_NUMBER) },
                        onClear = { onClearField(EditContactField.PHONE_NUMBER) },
                        modifier = Modifier.testTag("edit_contact_phone_field"),
                    )

                    // Salva in (only shown when saving a new contact)
                    if (draft.isNewContact) {
                        SaveTargetSelectorRow(
                            target = draft.selectedTarget,
                            canCycle = canSwitchTarget,
                            isFocused = draft.activeField == EditContactField.SAVE_ACCOUNT,
                            onCycle = onCycleSaveTarget,
                            modifier = Modifier.testTag("edit_contact_save_target"),
                        )
                    }

                    // Preferito toggle
                    FavoriteToggleRow(
                        isStarred = draft.isStarred,
                        isFocused = draft.activeField == EditContactField.FAVORITE,
                        onToggle = onToggleFavorite,
                        modifier = Modifier.testTag("edit_contact_favorite_toggle"),
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Action buttons: Annulla | Salva (matching ContactActionOverlay button contrast)
                    val buttonsActive = draft.activeField == EditContactField.ACTIONS
                    val cancelFocused = buttonsActive && draft.focusedButtonIndex == 1
                    val saveFocused = buttonsActive && draft.focusedButtonIndex == 0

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
                                .testTag("edit_contact_cancel_button"),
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
                                    text = stringResource(R.string.edit_contact_cancel),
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
                                .testTag("edit_contact_save_button"),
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
                                        text = stringResource(R.string.edit_contact_save),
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
}

@Composable
internal fun EditFieldCard(
    label: String,
    committedValue: String,
    pendingChar: Char?,
    placeholder: String,
    isFocused: Boolean,
    fontFamily: FontFamily,
    onFocus: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasContent = committedValue.isNotEmpty() || pendingChar != null
    val pendingBg = MaterialTheme.colorScheme.secondaryContainer
    val pendingFg = MaterialTheme.colorScheme.secondary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (isFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onFocus),
            shape = RoundedCornerShape(10.dp),
            color = if (isFocused) {
                MaterialTheme.colorScheme.background
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
                width = if (isFocused) 2.dp else 1.dp,
                color = when {
                    isFocused && pendingChar != null -> MaterialTheme.colorScheme.secondary
                    isFocused -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (!hasContent) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        val annotated = buildAnnotatedString {
                            append(committedValue)
                            if (pendingChar != null) {
                                val displayCh = if (pendingChar == ' ') "␣" else pendingChar.toString()
                                withStyle(
                                    SpanStyle(
                                        color = pendingFg,
                                        background = pendingBg,
                                        fontWeight = FontWeight.ExtraBold,
                                        textDecoration = TextDecoration.Underline,
                                    )
                                ) {
                                    append(displayCh)
                                }
                            }
                        }
                        Text(
                            text = annotated,
                            fontFamily = fontFamily,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (isFocused && hasContent) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_clear_filter),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun FavoriteToggleRow(
    isStarred: Boolean,
    isFocused: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (isFocused) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (isFocused) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.dp,
            color = borderColor,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (isStarred) Icons.Filled.Star else Icons.Filled.StarBorder,
                contentDescription = stringResource(R.string.cd_toggle_favorite),
                tint = when {
                    isStarred && isFocused -> MaterialTheme.colorScheme.secondary
                    isStarred -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.72f)
                    isFocused -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(21.dp),
            )
            Text(
                text = stringResource(R.string.edit_contact_favorite_label),
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 16.sp,
                fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                color = if (isFocused) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = RoundedCornerShape(percent = 50),
                color = when {
                    isStarred && isFocused -> MaterialTheme.colorScheme.secondary
                    isStarred -> MaterialTheme.colorScheme.surfaceContainerHigh
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = if (isStarred && !isFocused) {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
                } else {
                    null
                },
            ) {
                Text(
                    text = if (isStarred) {
                        stringResource(R.string.edit_contact_favorite_on)
                    } else {
                        stringResource(R.string.edit_contact_favorite_off)
                    },
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 13.sp,
                    fontWeight = if (isFocused) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = when {
                        isStarred && isFocused -> MaterialTheme.colorScheme.onSecondary
                        isStarred -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.85f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
internal fun SaveTargetSelectorRow(
    target: ContactSaveTarget,
    canCycle: Boolean,
    isFocused: Boolean,
    onCycle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accentColor = if (target.isGoogle) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val containerColor = if (isFocused) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (isFocused) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val leadingIcon = when {
        target.isGoogle -> Icons.Filled.CloudDone
        target.isSim -> Icons.Filled.SimCard
        else -> Icons.Filled.PhoneAndroid
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onCycle),
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        border = BorderStroke(
            width = if (isFocused) 2.5.dp else 1.dp,
            color = borderColor,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = stringResource(R.string.cd_change_save_account),
                tint = if (isFocused) MaterialTheme.colorScheme.primary else accentColor,
                modifier = Modifier.size(22.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(R.string.contact_save_target_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isFocused) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
                val displayTargetLabel = if (target.id == ContactSaveTarget.DEVICE_TARGET_ID) {
                    stringResource(R.string.contact_target_device)
                } else {
                    target.label
                }
                Text(
                    text = displayTargetLabel,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (canCycle) {
                Icon(
                    imageVector = Icons.Filled.SwapHoriz,
                    contentDescription = stringResource(R.string.cd_change_save_account),
                    tint = if (isFocused) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

