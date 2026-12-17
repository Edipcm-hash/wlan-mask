package io.wlanmask.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import io.wlanmask.app.diagnostics.DiagnosticsReport
import io.wlanmask.app.ui.screenInsets
import io.wlanmask.app.ui.theme.MaskAccent
import io.wlanmask.app.ui.theme.MaskBg
import io.wlanmask.app.ui.theme.MaskLine
import io.wlanmask.app.ui.theme.MaskMuted
import io.wlanmask.app.ui.theme.MaskSurface
import io.wlanmask.app.ui.theme.MaskText
import kotlinx.coroutines.launch

/**
 * Error report screen: shows the full diagnostic text, copies it, shares the file or
 * opens a pre-filled GitHub issue. This is the "hatayı direkt at" path for the user.
 */
@Composable
fun ReportScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var report by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    androidx.compose.runtime.LaunchedEffect(Unit) {
        report = runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                DiagnosticsReport.build(context)
            }
        }.getOrElse { "report failed: $it" }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaskBg)
            .screenInsets()
            .padding(horizontal = 14.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("< BACK", style = MaterialTheme.typography.labelSmall, color = MaskMuted, modifier = Modifier.clickable(onClick = onBack))
            Spacer(Modifier.weight(1f))
            Text("ERROR REPORT", style = MaterialTheme.typography.labelSmall, color = MaskText)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Share this with the developer if the tunnel connects but nothing loads.",
            style = MaterialTheme.typography.bodySmall,
            color = MaskMuted,
        )
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            ReportAction("COPY") {
                if (report.isEmpty()) return@ReportAction
                val cm = context.getSystemService(ClipboardManager::class.java)
                cm.setPrimaryClip(ClipData.newPlainText("W-Lan//Mask report", report))
                copied = true
            }
            ReportAction("SHARE") {
                if (report.isEmpty()) return@ReportAction
                scope.launch {
                    // Write the already generated report; never re-run the self test here.
                    val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching { DiagnosticsReport.writeText(context, report) }.getOrNull()
                    } ?: return@launch
                    val uri = runCatching {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                    }.getOrNull()
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "W-Lan//Mask error report")
                        putExtra(Intent.EXTRA_TEXT, report)
                        if (uri != null) {
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, "Share report")) }
                }
            }
            ReportAction("GITHUB") {
                if (report.isEmpty()) return@ReportAction
                val body = Uri.encode(report.take(6000))
                val model = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
                val url = "https://github.com/Edipcm-hash/wlan-mask/issues/new?title=" +
                    Uri.encode("Connected but no internet — $model (Android ${android.os.Build.VERSION.RELEASE})") +
                    "&labels=bug&body=$body"
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        if (copied) {
            Spacer(Modifier.height(6.dp))
            Text("copied to clipboard", style = MaterialTheme.typography.labelSmall, color = MaskAccent)
        }
        Spacer(Modifier.height(10.dp))

        Text(
            report.ifEmpty { "collecting diagnostics…" },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaskSurface)
                .border(1.dp, MaskLine, RoundedCornerShape(12.dp))
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                lineHeight = 13.sp,
            ),
            color = MaskText,
            maxLines = Int.MAX_VALUE,
            overflow = TextOverflow.Visible,
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ReportAction(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaskSurface)
            .border(1.dp, MaskLine, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaskText)
    }
}
