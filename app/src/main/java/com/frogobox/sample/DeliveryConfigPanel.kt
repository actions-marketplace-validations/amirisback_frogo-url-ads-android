package com.frogobox.sample

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frogobox.urlads.model.ClickBehavior
import com.frogobox.urlads.model.RotationStrategy
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DeliverySecurityConfigPanel(
    rotationStrategy: RotationStrategy,
    onRotationStrategyChange: (RotationStrategy) -> Unit,
    clickBehavior: ClickBehavior,
    onClickBehaviorChange: (ClickBehavior) -> Unit,
    closeDelayState: SliderState,
    cooldownInput: String,
    onCooldownInputChange: (String) -> Unit,
    maxImpressionsInput: String,
    onMaxImpressionsInputChange: (String) -> Unit,
    unlimitedImpressions: Boolean,
    onUnlimitedImpressionsChange: (Boolean) -> Unit,
    allowedDomainsInput: String,
    onAllowedDomainsInputChange: (String) -> Unit,
    allowHttp: Boolean,
    onAllowHttpChange: (Boolean) -> Unit,
    onApplyConfig: () -> Unit
) {
    ConsoleSectionPanel(title = "DELIVERY & SECURITY CONFIG") {
        Text(
            text = "Rotation Strategy",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        PlaygroundChoiceRow(
            options = RotationStrategy.entries,
            selected = rotationStrategy,
            onSelect = onRotationStrategyChange,
            label = { it.name }
        )

        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Click Behavior",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        PlaygroundChoiceRow(
            options = ClickBehavior.entries,
            selected = clickBehavior,
            onSelect = onClickBehaviorChange,
            label = { behavior ->
                when (behavior) {
                    ClickBehavior.EXTERNAL_BROWSER -> "External"
                    ClickBehavior.IN_APP_WEBVIEW -> "In-App"
                    ClickBehavior.CALLBACK_ONLY -> "Callback"
                }
            }
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Close Delay (Better Ads 0–5s)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${closeDelayState.value.roundToInt()}s",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            state = closeDelayState,
            onValueChange = { closeDelayState.value = it }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlaygroundNumberField(
                value = cooldownInput,
                onValueChange = onCooldownInputChange,
                label = "Cooldown (sec)",
                modifier = Modifier.weight(1f)
            )
            PlaygroundNumberField(
                value = maxImpressionsInput,
                onValueChange = onMaxImpressionsInputChange,
                label = "Max / Session",
                enabled = !unlimitedImpressions,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Unlimited Session Impressions",
                style = MaterialTheme.typography.bodyMedium
            )
            Switch(
                checked = unlimitedImpressions,
                onCheckedChange = onUnlimitedImpressionsChange
            )
        }

        OutlinedTextField(
            value = allowedDomainsInput,
            onValueChange = onAllowedDomainsInputChange,
            label = { Text("Allowed Domains (comma-separated, empty = any HTTPS)") },
            placeholder = { Text("example.com, developer.android.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Allow Cleartext HTTP (Staging Only)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Default OFF (strict HTTPS-only)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = allowHttp,
                onCheckedChange = onAllowHttpChange
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onApplyConfig,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text("Apply & Re-Initialize SDK")
        }
    }
}
