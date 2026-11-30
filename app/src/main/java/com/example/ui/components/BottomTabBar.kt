package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.ui.DialerTab
import com.example.ui.theme.SpaceGroteskFontFamily

/**
 * Compact 3-tab bottom bar (Telefono, Contatti, Recenti) engineered for small screens
 * with magnified system font & icon settings (Qin F25).
 */
@Composable
fun BottomTabBar(
    activeTab: DialerTab,
    onSelectTab: (DialerTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                thickness = 1.dp,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomTabItem(
                    label = stringResource(R.string.tab_phone),
                    icon = if (activeTab == DialerTab.KEYPAD) Icons.Filled.Dialpad else Icons.Outlined.Dialpad,
                    contentDescription = stringResource(R.string.cd_phone_tab),
                    selected = activeTab == DialerTab.KEYPAD,
                    onClick = { onSelectTab(DialerTab.KEYPAD) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_phone"),
                )
                BottomTabItem(
                    label = stringResource(R.string.tab_contacts),
                    icon = if (activeTab == DialerTab.CONTACTS) Icons.Filled.Person else Icons.Outlined.Person,
                    contentDescription = stringResource(R.string.cd_contacts_tab),
                    selected = activeTab == DialerTab.CONTACTS,
                    onClick = { onSelectTab(DialerTab.CONTACTS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_contacts"),
                )
                BottomTabItem(
                    label = stringResource(R.string.tab_recents),
                    icon = if (activeTab == DialerTab.RECENTS) Icons.Filled.History else Icons.Outlined.History,
                    contentDescription = stringResource(R.string.cd_recents_tab),
                    selected = activeTab == DialerTab.RECENTS,
                    onClick = { onSelectTab(DialerTab.RECENTS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_recents"),
                )
            }
        }
    }
}

@Composable
private fun BottomTabItem(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = tween(120),
        label = "bottomTabBg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(120),
        label = "bottomTabContent",
    )

    Column(
        modifier = modifier
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 1.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        // Slim emerald top active indicator
        Box(
            modifier = Modifier
                .fillMaxWidth(0.45f)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
        )
        var fittedFontSize by remember(label) { mutableStateOf(17.sp) }
        Text(
            text = label,
            fontFamily = SpaceGroteskFontFamily,
            fontSize = fittedFontSize,
            lineHeight = (fittedFontSize.value + 2f).sp,
            letterSpacing = (-0.4).sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onSurface else contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result ->
                if (result.hasVisualOverflow && fittedFontSize > 12.sp) {
                    fittedFontSize = (fittedFontSize.value - 1f).sp
                }
            },
        )
    }
}
