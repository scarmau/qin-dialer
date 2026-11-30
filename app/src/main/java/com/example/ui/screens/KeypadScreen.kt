package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.Contact
import com.example.ui.DialerUiState
import com.example.ui.components.ContactRow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily

private val KeypadDigitRows = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
    listOf('*', '0', '#'),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeypadScreen(
    state: DialerUiState,
    onDigitPress: (Char) -> Unit,
    onLongPressZero: () -> Unit,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
    onCallPressed: () -> Unit,
    onAddNewContact: () -> Unit,
    onSelectMatch: (Int) -> Unit,
    onCallContact: (Contact) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(state.selectedKeypadMatchIndex, state.keypadMatches.size) {
        val target = state.selectedKeypadMatchIndex
        if (target != null && target in state.keypadMatches.indices) {
            listState.animateScrollToItem(target)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        val hasMatches = state.keypadMatches.isNotEmpty()
        val showNewContact = state.canCreateNewContactFromDialer
        val isUltraTight = maxHeight < 340.dp || ((hasMatches || showNewContact) && maxHeight < 420.dp)
        val isCompact = maxHeight < 460.dp

        val keyHeight = when {
            isUltraTight -> 38.dp
            isCompact -> 46.dp
            maxHeight < 580.dp -> 52.dp
            else -> 58.dp
        }
        val keySpacing = if (isCompact) 5.dp else 7.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompact) 5.dp else 8.dp),
        ) {
            // Dialed number readout
            DialedNumberDisplay(
                dialedNumber = state.dialedNumber,
                isRawNumberFocused = state.selectedKeypadMatchIndex == null && !state.isNewContactButtonFocused,
                compact = isCompact,
                onBackspace = onBackspace,
                onClearAll = onClearAll,
            )

            // "Nuovo contatto" action when typing an unsaved number
            if (showNewContact) {
                val focused = state.isNewContactButtonFocused
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (isUltraTight) 40.dp else 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = onAddNewContact)
                        .testTag("keypad_new_contact_button"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (focused) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonAdd,
                            contentDescription = stringResource(R.string.new_contact_button),
                            tint = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.new_contact_button),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Live T9 matches fill remaining flexible space above keypad
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (hasMatches) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("keypad_t9_matches_list"),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        itemsIndexed(
                            items = state.keypadMatches,
                            key = { _, item -> item.contact.id },
                        ) { index, match ->
                            ContactRow(
                                match = match,
                                isSelected = state.selectedKeypadMatchIndex == index,
                                compact = true,
                                onSelect = { onSelectMatch(index) },
                                onCall = { onCallContact(match.contact) },
                            )
                        }
                    }
                }
            }

            // Numbers-only tactile keypad with extra-large digits
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("t9_keypad_grid"),
                verticalArrangement = Arrangement.spacedBy(keySpacing),
            ) {
                KeypadDigitRows.forEach { rowDigits ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(keySpacing),
                    ) {
                        rowDigits.forEach { digit ->
                            val isFlashing = state.lastPressedKeyChar == digit ||
                                (digit == '0' && state.lastPressedKeyChar == '+')
                            KeypadButton(
                                digit = digit,
                                height = keyHeight,
                                highlighted = isFlashing,
                                onClick = { onDigitPress(digit) },
                                onLongClick = if (digit == '0') onLongPressZero else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("keypad_key_$digit"),
                            )
                        }
                    }
                }
            }

            // Primary emerald Call CTA button
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (isUltraTight) 48.dp else 56.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .combinedClickable(onClick = onCallPressed)
                    .testTag("keypad_call_button"),
                shape = RoundedCornerShape(percent = 50),
                color = MaterialTheme.colorScheme.primary,
                border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = if (isUltraTight) 8.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = stringResource(R.string.cd_call_action),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(if (isUltraTight) 24.dp else 28.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = state.selectedKeypadContact?.displayName
                            ?: stringResource(R.string.keypad_call_button),
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = if (isUltraTight) 19.sp else 22.sp,
                        lineHeight = if (isUltraTight) 22.sp else 25.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialedNumberDisplay(
    dialedNumber: String,
    isRawNumberFocused: Boolean,
    compact: Boolean,
    onBackspace: () -> Unit,
    onClearAll: () -> Unit,
) {
    val borderColor = if (isRawNumberFocused && dialedNumber.isNotEmpty()) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val digitFontSize = when {
        dialedNumber.length > 14 -> 18.sp
        dialedNumber.length > 10 -> 22.sp
        compact -> 24.sp
        else -> 28.sp
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 46.dp else 56.dp)
            .testTag("dialed_number_display"),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (isRawNumberFocused && dialedNumber.isNotEmpty()) 1.5.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (dialedNumber.isEmpty()) {
                    Text(
                        text = stringResource(R.string.keypad_placeholder),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = dialedNumber,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = digitFontSize,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (dialedNumber.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .combinedClickable(
                            onClick = onBackspace,
                            onLongClick = onClearAll,
                        )
                        .testTag("keypad_backspace_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = stringResource(R.string.cd_delete_digit),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadButton(
    digit: Char,
    height: Dp,
    highlighted: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(90),
        label = "keyBg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(90),
        label = "keyBorder",
    )

    val digitSize = when {
        height <= 40.dp -> 22.sp
        height <= 48.dp -> 26.sp
        else -> 30.sp
    }

    Surface(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(if (highlighted) 1.5.dp else 1.dp, borderColor),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = digit.toString(),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = digitSize,
                color = if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
