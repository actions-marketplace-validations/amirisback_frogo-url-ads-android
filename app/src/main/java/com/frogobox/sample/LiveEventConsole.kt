package com.frogobox.sample

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frogobox.sample.ui.theme.ConsoleBorder
import com.frogobox.sample.ui.theme.ConsoleSurface
import com.frogobox.sample.ui.theme.ConsoleTagError
import com.frogobox.sample.ui.theme.ConsoleTagInfo
import com.frogobox.sample.ui.theme.ConsoleTagSuccess
import com.frogobox.sample.ui.theme.ConsoleTagWarn
import com.frogobox.sample.ui.theme.ConsoleTextMuted
import com.frogobox.sample.ui.theme.ConsoleTextPrimary

internal enum class LogSeverity {
    INFO,
    SUCCESS,
    WARN,
    ERROR
}

internal data class EventLogEntry(
    val id: Long,
    val timestamp: String,
    val tag: String,
    val message: String,
    val severity: LogSeverity
)

@Composable
internal fun LiveEventConsolePanel(
    logs: List<EventLogEntry>,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ConsoleSurface)
            .border(1.dp, ConsoleBorder, RoundedCornerShape(12.dp))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LIVE CALLBACK EVENT LOG (${logs.size})",
                color = ConsoleTextMuted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
            TextButton(
                onClick = onClear,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
            ) {
                Text(
                    text = "Clear",
                    color = ConsoleTagInfo,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        HorizontalDivider(color = ConsoleBorder)
        Spacer(modifier = Modifier.height(8.dp))

        if (logs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No callback events recorded yet.",
                    color = ConsoleTextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(logs, key = { it.id }) { entry ->
                    val tagColor = when (entry.severity) {
                        LogSeverity.SUCCESS -> ConsoleTagSuccess
                        LogSeverity.INFO -> ConsoleTagInfo
                        LogSeverity.WARN -> ConsoleTagWarn
                        LogSeverity.ERROR -> ConsoleTagError
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${entry.timestamp} ",
                            color = ConsoleTextMuted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                        Text(
                            text = "[${entry.tag}] ",
                            color = tagColor,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                        Text(
                            text = entry.message,
                            color = ConsoleTextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
