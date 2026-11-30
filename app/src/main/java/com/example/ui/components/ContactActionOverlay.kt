package com.example.ui.components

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.Contact
import com.example.ui.ContactDialogAction
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

/**
 * In-screen overlay modal (not a separate Window Dialog) so MainActivity.dispatchKeyEvent
 * continues to intercept D-Pad, Green Call, and numeric shortcut keys 100% reliably.
 *
 * Layout:
 * - Large contact name & number header
 * - Upper list of management options (Modifica / Salva contatto, Invia SMS, Elimina contatto)
 * - Separated bottom action bar with subtle "Chiudi" on the left and prominent green "Chiama" on the right
 */
@Composable
fun ContactActionOverlay(
    contact: Contact,
    upperActions: List<ContactDialogAction>,
    selectedAction: ContactDialogAction,
    onActionSelected: (ContactDialogAction) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSavedContact = contact.contactId > 0L

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.76f))
            .clickable(onClick = onDismiss)
            .padding(horizontal = 14.dp, vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 390.dp)
                .clickable(enabled = false, onClick = {})
                .testTag("contact_action_overlay"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Large contact display name & phone number
                Text(
                    text = contact.displayName,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 23.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("dialog_contact_name"),
                )
                Text(
                    text = contact.phoneNumber,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 19.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("dialog_contact_number"),
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Upper options section (Modifica, Riordina preferito, Invia SMS, Elimina contatto)
                upperActions.forEachIndexed { idx, action ->
                    val focused = action == selectedAction
                    val shortcut = (idx + 2).toString()
                    val (label, icon) = when (action) {
                        ContactDialogAction.EDIT -> Pair(
                            if (isSavedContact) {
                                stringResource(R.string.dialog_action_edit)
                            } else {
                                stringResource(R.string.dialog_action_save_contact)
                            },
                            if (isSavedContact) Icons.Filled.Edit else Icons.Filled.PersonAdd,
                        )
                        ContactDialogAction.REORDER_FAVORITE -> Pair(
                            stringResource(R.string.dialog_action_reorder_favorite),
                            Icons.Filled.SwapVert,
                        )
                        ContactDialogAction.SEND_SMS -> Pair(
                            stringResource(R.string.dialog_action_sms),
                            Icons.AutoMirrored.Filled.Message,
                        )
                        ContactDialogAction.DELETE -> Pair(
                            stringResource(R.string.dialog_action_delete),
                            Icons.Filled.Delete,
                        )
                        else -> return@forEachIndexed
                    }

                    DialogOptionRow(
                        shortcut = shortcut,
                        label = label,
                        icon = icon,
                        focused = focused,
                        isDestructiveAction = action == ContactDialogAction.DELETE,
                        onClick = { onActionSelected(action) },
                        modifier = Modifier.testTag("dialog_action_${action.name.lowercase()}"),
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                )
                Spacer(modifier = Modifier.height(4.dp))

                // Dedicated bottom action bar: subtle "Chiudi" (left) + prominent emerald "Chiama" (right)
                val closeFocused = selectedAction == ContactDialogAction.CLOSE
                val callFocused = selectedAction == ContactDialogAction.CALL

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_bottom_action_bar"),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Understated outlined "Chiudi" button on the left
                    Surface(
                        modifier = Modifier
                            .weight(0.85f)
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable { onActionSelected(ContactDialogAction.CLOSE) }
                            .testTag("dialog_action_close"),
                        shape = RoundedCornerShape(percent = 50),
                        color = if (closeFocused) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            Color.Transparent
                        },
                        border = BorderStroke(
                            width = if (closeFocused) 2.dp else 1.dp,
                            color = if (closeFocused) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.dialog_action_close),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (closeFocused) FontWeight.Bold else FontWeight.Medium,
                                color = if (closeFocused) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Prominent "Chiama" button on the bottom-right with unmistakable focus state:
                    // Unfocused = dark emerald fill + green border; Focused = bright solid green + thick white border
                    val callBgColor = if (callFocused) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    }
                    val callContentColor = if (callFocused) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    val callBorderColor = if (callFocused) {
                        Color.White
                    } else {
                        MaterialTheme.colorScheme.primary
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 70.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable { onActionSelected(ContactDialogAction.CALL) }
                            .testTag("dialog_action_call"),
                        shape = RoundedCornerShape(percent = 50),
                        color = callBgColor,
                        border = BorderStroke(
                            width = if (callFocused) 3.dp else 1.5.dp,
                            color = callBorderColor,
                        ),
                        shadowElevation = if (callFocused) 6.dp else 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Call,
                                contentDescription = stringResource(R.string.dialog_action_call),
                                tint = callContentColor,
                                modifier = Modifier.size(23.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.dialog_action_call),
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = callContentColor,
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

@Composable
private fun DialogOptionRow(
    shortcut: String,
    label: String,
    icon: ImageVector,
    focused: Boolean,
    isDestructiveAction: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = when {
        focused && isDestructiveAction -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val textColor = when {
        focused && isDestructiveAction -> MaterialTheme.colorScheme.onError
        isDestructiveAction -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        focused && isDestructiveAction -> MaterialTheme.colorScheme.error
        focused -> MaterialTheme.colorScheme.primary
        isDestructiveAction -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (focused) 2.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(
                        color = if (focused && isDestructiveAction) {
                            MaterialTheme.colorScheme.onError.copy(alpha = 0.2f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = RoundedCornerShape(6.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = shortcut,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = textColor,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
