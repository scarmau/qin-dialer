package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ContactMatch
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContactRow(
    match: ContactMatch,
    isSelected: Boolean,
    compact: Boolean = false,
    onSelect: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onCall: () -> Unit,
    modifier: Modifier = Modifier,
    isBeingReordered: Boolean = false,
    reorderSlotNumber: Int? = null,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    clickEnabled: Boolean = true,
    isSelectionMode: Boolean = false,
    isCheckedForDeletion: Boolean = false,
    onLongPress: (() -> Unit)? = null,
) {
    val contact = match.contact

    val containerColor by animateColorAsState(
        targetValue = when {
            isBeingReordered -> MaterialTheme.colorScheme.secondaryContainer
            isSelectionMode && isCheckedForDeletion -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(140),
        label = "contactRowBg",
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            isBeingReordered -> MaterialTheme.colorScheme.secondary
            isSelectionMode && isSelected -> MaterialTheme.colorScheme.primary
            isSelectionMode && isCheckedForDeletion -> MaterialTheme.colorScheme.error
            isSelected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        animationSpec = tween(140),
        label = "contactRowBorder",
    )

    val highlightColor = MaterialTheme.colorScheme.secondary
    val baseNameColor = if (isSelected || isBeingReordered || (isSelectionMode && isCheckedForDeletion)) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.94f)
    }
    val baseNumberColor = when {
        isBeingReordered -> MaterialTheme.colorScheme.onSecondaryContainer
        isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 54.dp else 74.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                enabled = clickEnabled,
                onClick = onSelect,
                onLongClick = onLongPress,
            )
            .testTag("contact_row_${contact.id}"),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(
            width = when {
                isBeingReordered -> 2.5.dp
                isSelected || (isSelectionMode && isCheckedForDeletion) -> 2.dp
                else -> 1.dp
            },
            color = borderColor,
        ),
        tonalElevation = when {
            isBeingReordered -> 6.dp
            isSelected || (isSelectionMode && isCheckedForDeletion) -> 4.dp
            else -> 0.dp
        },
        shadowElevation = if (isBeingReordered) 4.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Vivid left bar clearly marks the hardware-highlighted, checked, or grabbed item
            Box(
                modifier = Modifier
                    .width(
                        when {
                            isBeingReordered -> 6.dp
                            isSelected || (isSelectionMode && isCheckedForDeletion) -> 5.dp
                            else -> 0.dp
                        }
                    )
                    .fillMaxHeight()
                    .background(
                        when {
                            isBeingReordered -> MaterialTheme.colorScheme.secondary
                            isSelectionMode && isCheckedForDeletion -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }
                    ),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = if (compact) 8.dp else 10.dp,
                        vertical = if (compact) 6.dp else 10.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 30.dp else 40.dp)
                            .testTag("contact_checkbox_${contact.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isCheckedForDeletion) {
                                Icons.Filled.CheckCircle
                            } else {
                                Icons.Outlined.RadioButtonUnchecked
                            },
                            contentDescription = stringResource(R.string.cd_select_contact_item),
                            tint = if (isCheckedForDeletion) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(if (compact) 22.dp else 28.dp),
                        )
                    }
                } else {
                    val initialsContainNonAlnum = contact.initials.any { !it.isLetterOrDigit() }
                    Box(
                        modifier = Modifier
                            .size(if (compact) 30.dp else 40.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isBeingReordered -> MaterialTheme.colorScheme.secondary
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isBeingReordered) {
                            Icon(
                                imageVector = Icons.Filled.SwapVert,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(22.dp),
                            )
                        } else {
                            Text(
                                text = contact.initials,
                                fontFamily = if (initialsContainNonAlnum) FontFamily.Default else SpaceGroteskFontFamily,
                                fontSize = if (compact) 12.sp else 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp),
                ) {
                    Text(
                        text = buildHighlightedName(
                            name = contact.displayName,
                            matchIndices = match.nameMatchIndices,
                            highlightColor = highlightColor,
                        ),
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = if (compact) 16.sp else 21.sp,
                        lineHeight = if (compact) 20.sp else 25.sp,
                        fontWeight = if (isSelected || isBeingReordered) FontWeight.Bold else FontWeight.SemiBold,
                        color = baseNameColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Text(
                        text = buildHighlightedNumber(
                            number = contact.phoneNumber,
                            matchRange = match.numberMatchRange,
                            highlightColor = highlightColor,
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = if (compact) 13.sp else 17.sp,
                        lineHeight = if (compact) 16.sp else 21.sp,
                        fontWeight = FontWeight.Medium,
                        color = baseNumberColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (isBeingReordered && onMoveUp != null && onMoveDown != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ReorderStepButton(
                            enabled = canMoveUp,
                            isUp = true,
                            onClick = onMoveUp,
                            modifier = Modifier.testTag("reorder_move_up_button"),
                        )
                        ReorderStepButton(
                            enabled = canMoveDown,
                            isUp = false,
                            onClick = onMoveDown,
                            modifier = Modifier.testTag("reorder_move_down_button"),
                        )
                    }
                } else if (reorderSlotNumber != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "#$reorderSlotNumber",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReorderStepButton(
    enabled: Boolean,
    isUp: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (enabled) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f)
    }
    val iconColor = if (enabled) {
        MaterialTheme.colorScheme.onSecondary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    }
    Surface(
        modifier = modifier
            .size(width = 38.dp, height = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isUp) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(
                    if (isUp) R.string.cd_reorder_move_up else R.string.cd_reorder_move_down
                ),
                tint = iconColor,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

private fun buildHighlightedName(
    name: String,
    matchIndices: Set<Int>,
    highlightColor: Color,
) = buildAnnotatedString {
    if (matchIndices.isEmpty()) {
        append(name)
    } else {
        name.forEachIndexed { idx, ch ->
            if (idx in matchIndices) {
                withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.ExtraBold)) {
                    append(ch)
                }
            } else {
                append(ch)
            }
        }
    }
}

private fun buildHighlightedNumber(
    number: String,
    matchRange: IntRange?,
    highlightColor: Color,
) = buildAnnotatedString {
    if (matchRange == null || matchRange.first < 0 || matchRange.last >= number.length) {
        append(number)
    } else {
        if (matchRange.first > 0) {
            append(number.substring(0, matchRange.first))
        }
        withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold)) {
            append(number.substring(matchRange.first, matchRange.last + 1))
        }
        if (matchRange.last + 1 < number.length) {
            append(number.substring(matchRange.last + 1))
        }
    }
}
