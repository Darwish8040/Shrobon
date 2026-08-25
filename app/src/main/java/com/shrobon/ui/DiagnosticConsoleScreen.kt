package com.shrobon.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrobon.R
import com.shrobon.diagnostics.DiagnosticLog
import com.shrobon.ui.theme.ShrobonSpacing

private val TerminalBg = Color(0xFF0A0E0C)
private val TerminalSurface = Color(0xFF131A16)
private val TerminalTextWhite = Color(0xFFE2E8E4)
private val TerminalTextCyan = Color(0xFF7DD3FC)
private val TerminalTextGreen = Color(0xFF67DBAC)
private val TerminalTextYellow = Color(0xFFF4C66B)
private val TerminalTextRed = Color(0xFFFF6B6B)
private val TerminalTextDim = Color(0xFF788C82)

@Composable
fun DiagnosticConsoleScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var logText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val diagnosticLogLabel = localizedStringResource(R.string.diagnostic_log_label)
    val diagnosticLogsCopied = localizedStringResource(R.string.diagnostic_logs_copied)

    fun reloadLogs() {
        logText = DiagnosticLog.export(context)
    }

    LaunchedEffect(Unit) {
        reloadLogs()
    }

    val lines = remember(logText) {
        logText.lines()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = TerminalBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalSurface)
                    .padding(horizontal = ShrobonSpacing.medium, vertical = ShrobonSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(ShrobonSpacing.minTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = localizedStringResource(R.string.back),
                        tint = TerminalTextGreen,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.width(ShrobonSpacing.small))
                Text(
                    text = localizedStringResource(R.string.diagnostic_console),
                    color = TerminalTextGreen,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = {
                        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
                            ClipData.newPlainText(diagnosticLogLabel, logText),
                        )
                        Toast.makeText(context, diagnosticLogsCopied, Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TerminalTextGreen),
                ) {
                    Text(
                        text = localizedStringResource(R.string.copy_logs),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    )
                }
                Spacer(modifier = Modifier.width(ShrobonSpacing.small))
                OutlinedButton(
                    onClick = {
                        DiagnosticLog.clear(context)
                        reloadLogs()
                        Toast.makeText(context, "Logs cleared", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TerminalTextRed),
                ) {
                    Text(
                        text = localizedStringResource(R.string.clear_logs),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                    )
                }
            }

            // Terminal log lines
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TerminalBg)
                    .padding(ShrobonSpacing.medium),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(lines) { line ->
                        TerminalLine(line)
                    }
                }
            }
        }
    }
}

@Composable
private fun TerminalLine(line: String) {
    val trimmed = line.trim()
    val color = when {
        trimmed.startsWith("ERROR") || " ERROR " in line || "Exception" in line || "failed" in line.lowercase() ->
            TerminalTextRed
        trimmed.startsWith("WARN") || " WARN " in line || "warning" in line.lowercase() || "delay" in line.lowercase() ->
            TerminalTextYellow
        trimmed.startsWith("App version:") || trimmed.startsWith("Device:") ||
            trimmed.startsWith("Android API:") || trimmed.startsWith("ABI:") ->
            TerminalTextCyan
        trimmed.startsWith("Shrobon diagnostic log") ->
            TerminalTextGreen
        trimmed.isBlank() ->
            TerminalTextDim
        else ->
            TerminalTextWhite
    }

    Text(
        text = line,
        color = color,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
}
