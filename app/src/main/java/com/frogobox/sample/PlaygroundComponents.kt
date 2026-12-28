package com.frogobox.sample

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frogobox.sample.ui.theme.StatusCappedBgDark
import com.frogobox.sample.ui.theme.StatusCappedBgLight
import com.frogobox.sample.ui.theme.StatusCappedFgDark
import com.frogobox.sample.ui.theme.StatusCappedFgLight
import com.frogobox.sample.ui.theme.StatusErrorBgDark
import com.frogobox.sample.ui.theme.StatusErrorBgLight
import com.frogobox.sample.ui.theme.StatusErrorFgDark
import com.frogobox.sample.ui.theme.StatusErrorFgLight
import com.frogobox.sample.ui.theme.StatusIdleBgDark
import com.frogobox.sample.ui.theme.StatusIdleBgLight
import com.frogobox.sample.ui.theme.StatusIdleFgDark
import com.frogobox.sample.ui.theme.StatusIdleFgLight
import com.frogobox.sample.ui.theme.StatusLoadingBgDark
import com.frogobox.sample.ui.theme.StatusLoadingBgLight
import com.frogobox.sample.ui.theme.StatusLoadingFgDark
import com.frogobox.sample.ui.theme.StatusLoadingFgLight
import com.frogobox.sample.ui.theme.StatusReadyBgDark
import com.frogobox.sample.ui.theme.StatusReadyBgLight
import com.frogobox.sample.ui.theme.StatusReadyFgDark
import com.frogobox.sample.ui.theme.StatusReadyFgLight

@Composable
internal fun ConsoleSectionPanel(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
internal fun StatusBadgePill(
    status: PlaygroundStatus,
    remainingCooldownSec: Int
) {
    val dark = isSystemInDarkTheme()
    val (bg, fg, label) = when (status) {
        PlaygroundStatus.IDLE -> Triple(
            if (dark) StatusIdleBgDark else StatusIdleBgLight,
            if (dark) StatusIdleFgDark else StatusIdleFgLight,
            "IDLE"
        )
        PlaygroundStatus.LOADING -> Triple(
            if (dark) StatusLoadingBgDark else StatusLoadingBgLight,
            if (dark) StatusLoadingFgDark else StatusLoadingFgLight,
            "LOADING"
        )
        PlaygroundStatus.READY -> Triple(
            if (dark) StatusReadyBgDark else StatusReadyBgLight,
            if (dark) StatusReadyFgDark else StatusReadyFgLight,
            "READY"
        )
        PlaygroundStatus.CAPPED -> Triple(
            if (dark) StatusCappedBgDark else StatusCappedBgLight,
            if (dark) StatusCappedFgDark else StatusCappedFgLight,
            if (remainingCooldownSec > 0) "CAPPED ${remainingCooldownSec}s" else "CAPPED"
        )
        PlaygroundStatus.ERROR -> Triple(
            if (dark) StatusErrorBgDark else StatusErrorBgLight,
            if (dark) StatusErrorFgDark else StatusErrorFgLight,
            "ERROR"
        )
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Text field over the full width by default, one line high: every form of the playground uses it. */
@Composable
internal fun PlaygroundTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth()
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier
    )
}

/** Same as [PlaygroundTextField], but it only takes digits. */
@Composable
internal fun PlaygroundNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit)) },
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}

@Composable
internal fun <T> PlaygroundChoiceRow(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size)
            ) {
                Text(label(option), fontSize = 11.sp, maxLines = 1)
            }
        }
    }
}
