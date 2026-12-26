package com.shrobon.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import com.shrobon.R
import com.shrobon.ui.localizedStringResource
import com.shrobon.ui.theme.ShrobonSpacing
import kotlin.math.abs
import kotlin.math.roundToInt

// Preference row
@Composable
fun ShrobonPreferenceRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    summaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    enabled: Boolean = true,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (summary != null) ShrobonSpacing.twoLineRowHeight else ShrobonSpacing.singleLineRowHeight)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { role = Role.Button }
            .padding(
                horizontal = ShrobonSpacing.medium,
                vertical = ShrobonSpacing.small,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        val compact = maxWidth / LocalDensity.current.fontScale < 280.dp
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline,
                )
                Spacer(modifier = Modifier.width(ShrobonSpacing.medium))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = titleColor,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyLarge,
                )
                summary?.let {
                    Spacer(modifier = Modifier.height(ShrobonSpacing.extraSmall))
                    Text(
                        text = it,
                        color = summaryColor,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (compact && trailingContent != null) {
                    Spacer(modifier = Modifier.height(ShrobonSpacing.small))
                    trailingContent()
                }
            }
            if (trailingContent == null) {
                Spacer(modifier = Modifier.width(ShrobonSpacing.small))
                Icon(
                    painter = painterResource(R.drawable.ic_chevron),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (!compact) {
                Spacer(modifier = Modifier.width(ShrobonSpacing.small))
                trailingContent()
            }
        }
    }
}

// Toggle row
@Composable
fun ShrobonToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val state = localizedStringResource(if (checked) R.string.enabled else R.string.disabled)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (summary != null) ShrobonSpacing.twoLineRowHeight else ShrobonSpacing.singleLineRowHeight)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .semantics { stateDescription = state }
            .padding(
                horizontal = ShrobonSpacing.medium,
                vertical = ShrobonSpacing.small,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ShrobonToggleLabel(
                title = title,
                summary = summary,
                icon = icon,
                enabled = enabled,
                leadingContent = leadingContent,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(ShrobonSpacing.medium))
            ShrobonSettingSwitch(checked, enabled)
        }
    }
}

@Composable
private fun ShrobonToggleLabel(
    title: String,
    summary: String?,
    icon: ImageVector?,
    enabled: Boolean,
    leadingContent: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        when {
            leadingContent != null -> {
                leadingContent()
                Spacer(modifier = Modifier.width(ShrobonSpacing.medium))
            }
            icon != null -> {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outline,
                )
                Spacer(modifier = Modifier.width(ShrobonSpacing.medium))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyLarge,
            )
            summary?.let {
                Spacer(modifier = Modifier.height(ShrobonSpacing.extraSmall))
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ShrobonSettingSwitch(
    checked: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Switch(
        checked = checked,
        onCheckedChange = null,
        enabled = enabled,
        modifier = modifier.size(width = 58.dp, height = 34.dp),
        thumbContent = if (checked) {
            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
        } else null,
        colors = SwitchDefaults.colors(
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedIconColor = MaterialTheme.colorScheme.primary,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline,
        ),
    )
}

// Slider row
@Composable
fun ShrobonSliderRow(
    title: String,
    value: Int,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    valueLabel: String = "$value%",
    step: Int = 5,
    onDecrease: (() -> Unit)? = null,
    onIncrease: (() -> Unit)? = null,
) {
    val decreaseDescription = localizedStringResource(
        R.string.decrease_setting_description,
        title,
    )
    val increaseDescription = localizedStringResource(
        R.string.increase_setting_description,
        title,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ShrobonSpacing.medium, vertical = ShrobonSpacing.medium),
    ) {
        ShrobonLabelValue(
            title = title,
            value = valueLabel,
            titleStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            valueStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
            titleColor = MaterialTheme.colorScheme.onSurface,
            valueColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(ShrobonSpacing.small))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onDecrease != null) {
                IconButton(
                    onClick = onDecrease,
                    enabled = value > valueRange.start.toInt(),
                    modifier = Modifier.size(ShrobonSpacing.minTouchTarget)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                ) {
                    Text(
                        text = localizedStringResource(R.string.decrease_symbol),
                        modifier = Modifier.semantics {
                            contentDescription = decreaseDescription
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            }
            ShrobonSlider(
                value = value.toFloat(),
                onValueChange = { raw ->
                    val stepped = ((raw - valueRange.start) / step).roundToInt() * step + valueRange.start.toInt()
                    onValueChange(stepped.coerceIn(valueRange.start.toInt(), valueRange.endInclusive.toInt()))
                },
                valueRange = valueRange,
                steps = if (step > 0) ((valueRange.endInclusive - valueRange.start) / step).toInt() - 1 else 0,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = title
                        stateDescription = valueLabel
                    },
            )
            if (onIncrease != null) {
                Spacer(modifier = Modifier.width(ShrobonSpacing.small))
                IconButton(
                    onClick = onIncrease,
                    enabled = value < valueRange.endInclusive.toInt(),
                    modifier = Modifier.size(ShrobonSpacing.minTouchTarget)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = increaseDescription,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

// Balance slider
@Composable
fun ShrobonBalanceSliderRow(
    balance: Int,
    onBalanceChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = localizedStringResource(R.string.left_right_balance)
    val balanceText = when {
        balance < 0 -> localizedStringResource(R.string.balance_left_percent, -balance)
        balance > 0 -> localizedStringResource(R.string.balance_right_percent, balance)
        else -> localizedStringResource(R.string.balance_center)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ShrobonSpacing.medium, vertical = ShrobonSpacing.medium),
    ) {
        ShrobonLabelValue(
            title = title,
            value = balanceText,
            titleStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            valueStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            titleColor = MaterialTheme.colorScheme.onSurface,
            valueColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(ShrobonSpacing.small))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "L",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.width(24.dp),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            ShrobonSlider(
                value = balance.toFloat(),
                onValueChange = { raw ->
                    val rounded = (raw / 5f).roundToInt() * 5
                    val snapped = if (abs(rounded) <= 5) 0 else rounded
                    onBalanceChange(snapped.coerceIn(-100, 100))
                },
                valueRange = -100f..100f,
                centered = true,
                steps = 39,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = title
                        stateDescription = balanceText
                    },
            )
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            Text(
                text = "R",
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.width(24.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

// Segmented choices
@Composable
fun ShrobonSegmentedChoiceRow(
    title: String,
    selectedLevel: Int,
    maxLevel: Int,
    onLevelSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ShrobonSpacing.medium, vertical = ShrobonSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.small),
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(ShrobonSpacing.small),
        ) {
            for (level in 1..maxLevel) {
                val isSelected = level == selectedLevel
                val containerColor = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                }
                val contentColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onLevelSelected(level) },
                        )
                        .semantics {
                            contentDescription = "$title $level"
                            stateDescription = if (isSelected) "Selected" else "Not selected"
                        },
                    shape = MaterialTheme.shapes.small,
                    color = containerColor,
                    contentColor = contentColor,
                    border = if (isSelected) null else androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    ),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = level.toString(),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

// Stepper row
@Composable
fun ShrobonStepperRow(
    title: String,
    value: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val decreaseDescription = localizedStringResource(
        R.string.decrease_setting_description,
        title,
    )
    val increaseDescription = localizedStringResource(
        R.string.increase_setting_description,
        title,
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = ShrobonSpacing.medium,
                vertical = ShrobonSpacing.small,
            ),
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onDecrease,
                enabled = canDecrease,
                modifier = Modifier.size(ShrobonSpacing.minTouchTarget),
            ) {
                Text(
                    text = localizedStringResource(R.string.decrease_symbol),
                    modifier = Modifier.semantics {
                        contentDescription = decreaseDescription
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            IconButton(
                onClick = onIncrease,
                enabled = canIncrease,
                modifier = Modifier.size(ShrobonSpacing.minTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = increaseDescription,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

// Divider
@Composable
fun ShrobonDivider(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    HorizontalDivider(modifier = modifier, color = color)
}
