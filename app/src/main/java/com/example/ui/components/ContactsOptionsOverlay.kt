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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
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
import com.example.i18n.AppLanguage
import com.example.i18n.AppLanguageManager
import com.example.ui.ContactsOptionsAction
import com.example.ui.ContactsOptionsMenuState
import com.example.ui.DialerTab
import com.example.ui.OptionsMenuPage
import com.example.ui.theme.SpaceGroteskFontFamily

/**
 * In-window Contacts Options & Language Selection overlay.
 * Uses an in-screen Compose overlay (not an Android Window Dialog) so MainActivity.dispatchKeyEvent
 * keeps full control over physical D-Pad, OK, Back, and numeric shortcut keys.
 */
@Composable
fun ContactsOptionsOverlay(
    menuState: ContactsOptionsMenuState,
    activeTab: DialerTab,
    selectedLanguage: AppLanguage,
    onActionSelected: (ContactsOptionsAction) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onBackFromLanguagePicker: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolvedSystemLanguage = remember(selectedLanguage) {
        AppLanguageManager.resolveEffectiveLanguage(AppLanguage.SYSTEM)
    }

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
                .testTag("contacts_options_overlay"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
            tonalElevation = 8.dp,
        ) {
            when (menuState.page) {
                OptionsMenuPage.MAIN -> {
                    ContactsOptionsMainPage(
                        activeTab = activeTab,
                        selectedAction = menuState.selectedAction,
                        selectedLanguage = selectedLanguage,
                        resolvedSystemLanguage = resolvedSystemLanguage,
                        onActionSelected = onActionSelected,
                    )
                }

                OptionsMenuPage.LANGUAGE_PICKER -> {
                    LanguagePickerPage(
                        selectedLanguage = selectedLanguage,
                        focusedLanguageIndex = menuState.focusedLanguageIndex,
                        resolvedSystemLanguage = resolvedSystemLanguage,
                        onSelectLanguage = onSelectLanguage,
                        onBack = onBackFromLanguagePicker,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactsOptionsMainPage(
    activeTab: DialerTab,
    selectedAction: ContactsOptionsAction,
    selectedLanguage: AppLanguage,
    resolvedSystemLanguage: AppLanguage,
    onActionSelected: (ContactsOptionsAction) -> Unit,
) {
    val isRecents = activeTab == DialerTab.RECENTS
    val activeLanguageBadge = if (selectedLanguage == AppLanguage.SYSTEM) {
        resolvedSystemLanguage.nativeName
    } else {
        selectedLanguage.nativeName
    }

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.options_menu_title),
            fontFamily = SpaceGroteskFontFamily,
            fontSize = 22.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("options_menu_title"),
        )

        Spacer(modifier = Modifier.height(2.dp))

        OptionsMenuRow(
            shortcut = "1",
            label = stringResource(
                if (isRecents) R.string.options_action_refresh_recents else R.string.options_action_refresh
            ),
            icon = Icons.Filled.Refresh,
            focused = selectedAction == ContactsOptionsAction.REFRESH,
            trailingBadge = null,
            showChevron = false,
            onClick = { onActionSelected(ContactsOptionsAction.REFRESH) },
            modifier = Modifier.testTag("options_action_refresh"),
        )

        OptionsMenuRow(
            shortcut = "2",
            label = stringResource(
                if (isRecents) R.string.options_action_select_recents else R.string.options_action_select_contacts
            ),
            icon = Icons.Filled.SelectAll,
            focused = selectedAction == ContactsOptionsAction.SELECT,
            trailingBadge = null,
            showChevron = false,
            onClick = { onActionSelected(ContactsOptionsAction.SELECT) },
            modifier = Modifier.testTag("options_action_select"),
        )

        OptionsMenuRow(
            shortcut = "3",
            label = stringResource(R.string.options_action_language),
            icon = Icons.Filled.Language,
            focused = selectedAction == ContactsOptionsAction.LANGUAGE,
            trailingBadge = activeLanguageBadge,
            showChevron = true,
            onClick = { onActionSelected(ContactsOptionsAction.LANGUAGE) },
            modifier = Modifier.testTag("options_action_language"),
        )

        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        )
        Spacer(modifier = Modifier.height(4.dp))

        val closeFocused = selectedAction == ContactsOptionsAction.CLOSE
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(percent = 50))
                .clickable { onActionSelected(ContactsOptionsAction.CLOSE) }
                .testTag("options_action_close"),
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
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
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
    }
}

private sealed interface LanguagePickerListItem {
    val key: String

    data class Header(
        override val key: String,
        val titleResId: Int,
        val testTag: String,
    ) : LanguagePickerListItem

    data class Option(
        val language: AppLanguage,
        val selectableIndex: Int,
    ) : LanguagePickerListItem {
        override val key: String = language.storageKey
    }
}

@Composable
private fun LanguagePickerPage(
    selectedLanguage: AppLanguage,
    focusedLanguageIndex: Int,
    resolvedSystemLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onBack: () -> Unit,
) {
    val pickerItems = remember {
        buildList {
            var selectableIndex = 0
            add(LanguagePickerListItem.Option(AppLanguage.SYSTEM, selectableIndex++))

            val european = AppLanguage.europeanLanguages
            if (european.isNotEmpty()) {
                add(
                    LanguagePickerListItem.Header(
                        key = "section_language_europe",
                        titleResId = R.string.language_group_europe,
                        testTag = "language_group_header_europe",
                    )
                )
                european.forEach { lang ->
                    add(LanguagePickerListItem.Option(lang, selectableIndex++))
                }
            }

            val asian = AppLanguage.asianLanguages
            if (asian.isNotEmpty()) {
                add(
                    LanguagePickerListItem.Header(
                        key = "section_language_asia",
                        titleResId = R.string.language_group_asia,
                        testTag = "language_group_header_asia",
                    )
                )
                asian.forEach { lang ->
                    add(LanguagePickerListItem.Option(lang, selectableIndex++))
                }
            }

            val middleEast = AppLanguage.middleEastLanguages
            if (middleEast.isNotEmpty()) {
                add(
                    LanguagePickerListItem.Header(
                        key = "section_language_middle_east",
                        titleResId = R.string.language_group_middle_east,
                        testTag = "language_group_header_middle_east",
                    )
                )
                middleEast.forEach { lang ->
                    add(LanguagePickerListItem.Option(lang, selectableIndex++))
                }
            }
        }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(focusedLanguageIndex, pickerItems) {
        val targetLazyIndex = pickerItems.indexOfFirst { item ->
            item is LanguagePickerListItem.Option && item.selectableIndex == focusedLanguageIndex
        }
        if (targetLazyIndex >= 0) {
            if (focusedLanguageIndex == 0) {
                listState.animateScrollToItem(index = 0, scrollOffset = 0)
            } else {
                val layoutInfo = listState.layoutInfo
                val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset)
                    .coerceAtLeast(0)
                val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetLazyIndex }
                val estimatedItemHeight = visibleItem?.size
                    ?: layoutInfo.visibleItemsInfo.firstOrNull()?.size
                    ?: 0
                val centerOffset = ((viewportHeight - estimatedItemHeight) / 2).coerceAtLeast(0)
                listState.animateScrollToItem(index = targetLazyIndex, scrollOffset = -centerOffset)
            }
        }
    }

    Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .testTag("language_picker_back_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back_to_options),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
            Text(
                text = stringResource(R.string.language_picker_title),
                fontFamily = SpaceGroteskFontFamily,
                fontSize = 21.sp,
                lineHeight = 25.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .testTag("language_picker_title"),
            )
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 315.dp)
                .testTag("language_picker_list"),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            items(
                items = pickerItems,
                key = { it.key },
            ) { item ->
                when (item) {
                    is LanguagePickerListItem.Header -> {
                        LanguageSectionHeader(
                            title = stringResource(item.titleResId),
                            modifier = Modifier.testTag(item.testTag),
                        )
                    }

                    is LanguagePickerListItem.Option -> {
                        val language = item.language
                        val isSystem = language == AppLanguage.SYSTEM
                        val title = if (isSystem) {
                            stringResource(R.string.language_system_default)
                        } else {
                            language.nativeName
                        }
                        val subtitle = if (isSystem) {
                            stringResource(
                                R.string.language_system_subtitle,
                                resolvedSystemLanguage.nativeName,
                            )
                        } else {
                            localizedLanguageName(language).takeIf { it != title }
                        }

                        LanguageOptionRow(
                            title = title,
                            subtitle = subtitle,
                            isSystemOption = isSystem,
                            isFocused = item.selectableIndex == focusedLanguageIndex,
                            isActive = language == selectedLanguage,
                            onClick = { onSelectLanguage(language) },
                            modifier = Modifier.testTag("language_option_${language.storageKey}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 2.dp, end = 2.dp, top = 6.dp, bottom = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            fontFamily = SpaceGroteskFontFamily,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.secondary,
            maxLines = 1,
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        )
    }
}

@Composable
private fun localizedLanguageName(language: AppLanguage): String {
    return when (language) {
        AppLanguage.SYSTEM -> stringResource(R.string.language_system_default)
        AppLanguage.ENGLISH -> stringResource(R.string.language_name_english)
        AppLanguage.ITALIAN -> stringResource(R.string.language_name_italian)
        AppLanguage.SPANISH -> stringResource(R.string.language_name_spanish)
        AppLanguage.FRENCH -> stringResource(R.string.language_name_french)
        AppLanguage.GERMAN -> stringResource(R.string.language_name_german)
        AppLanguage.PORTUGUESE -> stringResource(R.string.language_name_portuguese)
        AppLanguage.CHINESE_SIMPLIFIED -> stringResource(R.string.language_name_chinese_simplified)
        AppLanguage.JAPANESE -> stringResource(R.string.language_name_japanese)
        AppLanguage.KOREAN -> stringResource(R.string.language_name_korean)
        AppLanguage.ARABIC -> stringResource(R.string.language_name_arabic)
    }
}

@Composable
private fun OptionsMenuRow(
    shortcut: String,
    label: String,
    icon: ImageVector,
    focused: Boolean,
    trailingBadge: String?,
    showChevron: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (focused) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val textColor = if (focused) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = if (focused) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (focused) 2.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                tint = if (focused) MaterialTheme.colorScheme.primary else textColor,
                modifier = Modifier.size(21.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (trailingBadge != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (focused) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (focused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            if (showChevron) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun LanguageOptionRow(
    title: String,
    subtitle: String?,
    isSystemOption: Boolean,
    isFocused: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = when {
        isFocused -> MaterialTheme.colorScheme.primaryContainer
        isActive -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = when {
        isFocused -> MaterialTheme.colorScheme.primary
        isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val titleColor = if (isFocused || isActive) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(if (isFocused) 2.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSystemOption) {
                Icon(
                    imageVector = Icons.Filled.Smartphone,
                    contentDescription = null,
                    tint = if (isFocused || isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(19.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    fontFamily = SpaceGroteskFontFamily,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (isFocused || isActive) FontWeight.Bold else FontWeight.Medium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isFocused) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (isActive) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = stringResource(R.string.cd_language_selected),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}
