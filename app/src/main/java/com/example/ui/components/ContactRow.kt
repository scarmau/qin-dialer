package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Star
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

@Composable
fun ContactRow(
    match: ContactMatch,
    isSelected: Boolean,
    compact: Boolean = false,
    onSelect: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contact = match.contact

    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(100),
        label = "contactRowBg",
    )

    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        animationSpec = tween(100),
        label = "contactRowBorder",
    )

    val highlightColor = MaterialTheme.colorScheme.secondary
    val baseNameColor = if (isSelected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.94f)
    }
    val baseNumberColor = if (isSelected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 54.dp else 74.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .testTag("contact_row_${contact.id}"),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        tonalElevation = if (isSelected) 4.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Vivid emerald left bar clearly marks the hardware-highlighted item
            Box(
                modifier = Modifier
                    .width(if (isSelected) 5.dp else 0.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary),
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
                val initialsContainNonAlnum = contact.initials.any { !it.isLetterOrDigit() }
                Box(
                    modifier = Modifier
                        .size(if (compact) 30.dp else 40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ),
                    contentAlignment = Alignment.Center,
                ) {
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

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = baseNameColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (contact.isStarred) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = stringResource(R.string.cd_favorite_contact),
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier
                                    .size(if (compact) 14.dp else 17.dp)
                                    .testTag("contact_star_${contact.id}"),
                            )
                        }
                    }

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
            }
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
