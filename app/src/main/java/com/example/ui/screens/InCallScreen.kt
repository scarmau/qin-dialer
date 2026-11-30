package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.telecom.ActiveCallUiState
import com.example.telecom.CallPhase
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.delay

private val InCallDtmfRows = listOf(
    listOf('1', '2', '3'),
    listOf('4', '5', '6'),
    listOf('7', '8', '9'),
    listOf('*', '0', '#'),
)

@Composable
fun InCallScreen(
    state: ActiveCallUiState,
    onAnswer: () -> Unit,
    onHangUp: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleKeypad: () -> Unit,
    onToggleMute: () -> Unit,
    onSendDtmf: (Char) -> Unit,
    modifier: Modifier = Modifier,
) {
    var elapsedSeconds by remember(state.connectTimeMillis, state.phase) {
        mutableLongStateOf(
            if (state.phase == CallPhase.ACTIVE && state.connectTimeMillis > 0L) {
                ((System.currentTimeMillis() - state.connectTimeMillis) / 1000L).coerceAtLeast(0L)
            } else {
                0L
            }
        )
    }

    LaunchedEffect(state.phase, state.connectTimeMillis) {
        if (state.phase == CallPhase.ACTIVE) {
            val baseTime = if (state.connectTimeMillis > 0L) state.connectTimeMillis else System.currentTimeMillis()
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - baseTime) / 1000L).coerceAtLeast(0L)
                delay(1000L)
            }
        }
    }

    val isEnded = state.phase == CallPhase.DISCONNECTED || state.phase == CallPhase.DISCONNECTING

    val bgGradient = Brush.verticalGradient(
        colors = listOf(
            if (isEnded) {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f)
            },
            MaterialTheme.colorScheme.background,
            MaterialTheme.colorScheme.background,
        )
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgGradient)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isCompact = maxHeight < 460.dp
        val isUltraTight = maxHeight < 360.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Caller identity centered nicely toward the middle-lower upper space when keypad is closed
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!state.isKeypadVisible) {
                            Modifier
                                .weight(1f)
                                .padding(top = if (isUltraTight) 14.dp else 24.dp)
                        } else {
                            Modifier.padding(top = 4.dp)
                        }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (!state.isKeypadVisible) {
                    Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                } else {
                    Arrangement.spacedBy(3.dp)
                },
            ) {
                val displayCaller = state.callerName.ifBlank {
                    state.phoneNumber.ifBlank { stringResource(R.string.recents_unknown_number) }
                }
                val baseNameFontSize = when {
                    state.isKeypadVisible -> 26.sp
                    isUltraTight -> 32.sp
                    isCompact -> 38.sp
                    else -> 44.sp
                }
                var fittedNameSize by remember(displayCaller, baseNameFontSize) {
                    mutableStateOf(baseNameFontSize)
                }

                Text(
                    text = displayCaller,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = fittedNameSize,
                    lineHeight = (fittedNameSize.value + 4f).sp,
                    letterSpacing = (-0.5).sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    onTextLayout = { result ->
                        if (result.hasVisualOverflow && fittedNameSize > 22.sp) {
                            fittedNameSize = (fittedNameSize.value - 2f).sp
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("incall_caller_name"),
                )

                if (state.phoneNumber.isNotBlank() && state.phoneNumber != state.callerName && !state.isKeypadVisible) {
                    Text(
                        text = state.phoneNumber,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = if (isCompact) 18.sp else 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("incall_phone_number"),
                    )
                }

                if (isEnded) {
                    // High-contrast prominent "Chiamata terminata" pill
                    Surface(
                        shape = RoundedCornerShape(percent = 50),
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .testTag("incall_status_text"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CallEnd,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.incall_status_ended),
                                fontFamily = SpaceGroteskFontFamily,
                                fontSize = if (isCompact) 18.sp else 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                            )
                        }
                    }
                } else {
                    val statusText = when (state.phase) {
                        CallPhase.CONNECTING, CallPhase.DIALING -> stringResource(R.string.incall_status_dialing)
                        CallPhase.RINGING -> stringResource(R.string.incall_status_ringing)
                        CallPhase.ACTIVE -> formatDuration(elapsedSeconds)
                        CallPhase.HOLDING -> stringResource(R.string.incall_status_holding)
                        else -> ""
                    }
                    if (statusText.isNotEmpty()) {
                        Text(
                            text = statusText,
                            fontFamily = if (state.phase == CallPhase.ACTIVE) JetBrainsMonoFontFamily else SpaceGroteskFontFamily,
                            fontSize = if (state.phase == CallPhase.ACTIVE) 20.sp else 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (state.phase) {
                                CallPhase.ACTIVE -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.secondary
                            },
                            maxLines = 1,
                            modifier = Modifier.testTag("incall_status_text"),
                        )
                    }
                }

                // Typed DTMF digits readout
                if (state.dtmfDigits.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .testTag("incall_dtmf_display"),
                    ) {
                        Text(
                            text = state.dtmfDigits,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Expandable in-call DTMF keypad (numbers only, large digits)
            AnimatedVisibility(
                visible = state.isKeypadVisible && state.phase != CallPhase.RINGING && !isEnded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                val keyHeight = when {
                    isUltraTight -> 36.dp
                    isCompact -> 42.dp
                    else -> 50.dp
                }
                InCallDtmfPad(
                    keyHeight = keyHeight,
                    onDigitClick = onSendDtmf,
                )
            }

            // Bottom controls: Left=Muto, Center=Tastierino, Right=Vivavoce + Large 100%-rounded Red Pill Hangup
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (isCompact || state.isKeypadVisible) 10.dp else 16.dp),
            ) {
                if (state.phase == CallPhase.RINGING) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CallActionCircle(
                            icon = Icons.Filled.CallEnd,
                            label = stringResource(R.string.incall_reject),
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            size = if (isCompact) 64.dp else 72.dp,
                            onClick = onHangUp,
                            modifier = Modifier.testTag("incall_reject_button"),
                        )
                        CallActionCircle(
                            icon = Icons.Filled.Call,
                            label = stringResource(R.string.incall_answer),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            size = if (isCompact) 64.dp else 72.dp,
                            onClick = onAnswer,
                            modifier = Modifier.testTag("incall_answer_button"),
                        )
                    }
                } else {
                    val toggleSize = when {
                        state.isKeypadVisible && isCompact -> 50.dp
                        state.isKeypadVisible -> 56.dp
                        isCompact -> 62.dp
                        else -> 70.dp
                    }
                    val toggleIconSize = if (toggleSize <= 56.dp) 25.dp else 30.dp

                    // Exact requested order: Left = Muto, Center = Tastierino, Right = Vivavoce
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InCallToggleControl(
                            icon = if (state.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                            label = stringResource(R.string.incall_mute),
                            active = state.isMuted,
                            focused = state.focusedControlIndex == 0,
                            circleSize = toggleSize,
                            iconSize = toggleIconSize,
                            onClick = onToggleMute,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("incall_mute_button"),
                        )
                        InCallToggleControl(
                            icon = Icons.Filled.Dialpad,
                            label = stringResource(R.string.incall_keypad),
                            active = state.isKeypadVisible,
                            focused = state.focusedControlIndex == 1,
                            circleSize = toggleSize,
                            iconSize = toggleIconSize,
                            onClick = onToggleKeypad,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("incall_keypad_button"),
                        )
                        InCallToggleControl(
                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                            label = stringResource(R.string.incall_speaker),
                            active = state.isSpeakerOn,
                            focused = state.focusedControlIndex == 2,
                            circleSize = toggleSize,
                            iconSize = toggleIconSize,
                            onClick = onToggleSpeaker,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("incall_speaker_button"),
                        )
                    }

                    // Large rectangular 100%-rounded (pill) Red Hangup button
                    val hangupHeight = when {
                        state.isKeypadVisible && isCompact -> 52.dp
                        isCompact -> 62.dp
                        else -> 68.dp
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .padding(bottom = 4.dp)
                            .height(hangupHeight)
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable(onClick = onHangUp)
                            .testTag("incall_hangup_button"),
                        shape = RoundedCornerShape(percent = 50),
                        color = MaterialTheme.colorScheme.error,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CallEnd,
                                contentDescription = stringResource(R.string.incall_hangup),
                                tint = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.size(if (hangupHeight <= 54.dp) 30.dp else 36.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InCallToggleControl(
    icon: ImageVector,
    label: String,
    active: Boolean,
    focused: Boolean,
    circleSize: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val circleColor by animateColorAsState(
        targetValue = when {
            active -> MaterialTheme.colorScheme.primary
            focused -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = tween(120),
        label = "inCallToggleBg",
    )
    val iconTint by animateColorAsState(
        targetValue = when {
            active -> MaterialTheme.colorScheme.onPrimary
            else -> MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(120),
        label = "inCallToggleIcon",
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Surface(
            modifier = Modifier.size(circleSize),
            shape = CircleShape,
            color = circleColor,
            border = BorderStroke(
                width = if (focused) 2.dp else 1.dp,
                color = when {
                    focused -> MaterialTheme.colorScheme.secondary
                    active -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                },
            ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
        Text(
            text = label,
            fontFamily = SpaceGroteskFontFamily,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = if (active || focused) FontWeight.Bold else FontWeight.Medium,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CallActionCircle(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = modifier
                .size(size)
                .clip(CircleShape)
                .background(containerColor)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(32.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun InCallDtmfPad(
    keyHeight: Dp,
    onDigitClick: (Char) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("incall_dtmf_pad"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        InCallDtmfRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                row.forEach { digit ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(keyHeight)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onDigitClick(digit) }
                            .testTag("incall_dtmf_key_$digit"),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = digit.toString(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (keyHeight <= 38.dp) 20.sp else 24.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatDuration(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
