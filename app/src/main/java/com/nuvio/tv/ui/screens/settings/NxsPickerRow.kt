package com.nuvio.tv.ui.screens.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * NxS: a setting with several choices. OK opens the list of choices (the current one ticked and
 * selected); pick one with OK, or Back to leave it as it is. (Before, each OK silently moved to
 * the next choice, so you had to click round to the one you wanted.)
 */
@Composable
internal fun <T> SettingsPickerRow(
    title: String,
    subtitle: String?,
    options: List<SettingsPickerOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    /** Shown as the row's value instead of the choice's own name (e.g. with a size estimate). */
    valueText: String? = null
) {
    var open by remember { mutableStateOf(false) }
    SettingsActionRow(
        title = title,
        subtitle = subtitle,
        value = valueText ?: options.firstOrNull { it.value == selected }?.title,
        onClick = { open = true },
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = Icons.Default.KeyboardArrowDown
    )
    if (open) {
        SettingsSingleChoiceDialog(
            title = title,
            options = options,
            selectedValue = selected,
            onOptionSelected = { v -> open = false; if (v != selected) onSelect(v) },
            onDismiss = { open = false },
            maxHeight = androidx.compose.ui.unit.Dp(420f)
        )
    }
}

