package io.wlanmask.app.ui.screens

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.wlanmask.app.config.DnsProvider
import io.wlanmask.app.config.ProfileType
import io.wlanmask.app.config.SplitMode
import io.wlanmask.app.config.TunnelSettings
import io.wlanmask.app.info.Fmt
import io.wlanmask.app.ui.UiState
import io.wlanmask.app.ui.screenInsets
import io.wlanmask.app.ui.theme.MaskAccent
import io.wlanmask.app.ui.theme.MaskBg
import io.wlanmask.app.ui.theme.MaskLine
import io.wlanmask.app.ui.theme.MaskMuted
import io.wlanmask.app.ui.theme.MaskSurface
import io.wlanmask.app.ui.theme.MaskText

@Composable
fun SettingsScreen(
    state: UiState,
    onBack: () -> Unit,
    onSave: (TunnelSettings) -> Unit,
    onDisablePin: () -> Unit,
    onLock: () -> Unit,
) {
    val settingsContext = LocalContext.current
    fun openUrl(url: String) {
        runCatching {
            settingsContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }
    var draft by remember(state.settings) { mutableStateOf(state.settings) }
    var showApps by remember { mutableStateOf(false) }
    var showPin by remember { mutableStateOf(false) }
    val dirty = draft != state.settings

    Column(
        Modifier
            .fillMaxSize()
            .background(MaskBg)
            .screenInsets()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("< BACK", style = MaterialTheme.typography.labelSmall, color = MaskMuted, modifier = Modifier.clickable(onClick = onBack))
            Spacer(Modifier.weight(1f))
            Text("SETTINGS", style = MaterialTheme.typography.labelSmall, color = MaskText)
            Spacer(Modifier.weight(1f))
            Text(
                if (dirty) "SAVE" else " ",
                style = MaterialTheme.typography.labelSmall,
                color = MaskAccent,
                modifier = Modifier.clickable(enabled = dirty) { onSave(draft) },
            )
        }

        Label("TUNNEL")
        Segmented(
            options = ProfileType.entries.map { it.name },
            selected = draft.profileType.name,
            onSelect = { name ->
                val type = ProfileType.valueOf(name)
                draft = draft.copy(profileType = type, port = when (type) {
                    ProfileType.DIRECT -> 0
                    ProfileType.SOCKS5 -> 1080
                    ProfileType.HTTP_CONNECT -> 8080
                })
            },
        )
        if (draft.usesProxy) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(draft.host, { draft = draft.copy(host = it) }, "HOST", Modifier.weight(2f))
                Field(draft.port.toString(), { v -> v.toIntOrNull()?.let { draft = draft.copy(port = it) } }, "PORT", Modifier.weight(1f), KeyboardType.Number)
            }
            Field(draft.username, { draft = draft.copy(username = it) }, "USER (optional)")
            Field(draft.password, { draft = draft.copy(password = it) }, "PASS (optional)")
        }

        Label("DPI EVASION")
        Toggle("ENABLED", draft.dpiEvasionEnabled) { draft = draft.copy(dpiEvasionEnabled = it) }
        if (draft.dpiEvasionEnabled) {
            Segmented(
                options = SplitMode.entries.map { it.name },
                selected = draft.splitMode.name,
                onSelect = { draft = draft.copy(splitMode = SplitMode.valueOf(it)) },
            )
            SliderRow("FRAGMENT DELAY", "${draft.fragmentDelayMs}ms", draft.fragmentDelayMs.toFloat(), 0f..120f, 24) {
                draft = draft.copy(fragmentDelayMs = it.toInt())
            }
            if (draft.splitMode == SplitMode.FIXED) {
                SliderRow("FRAGMENT SIZE", "${draft.fragmentSize}B", draft.fragmentSize.toFloat(), 1f..32f, 30) {
                    draft = draft.copy(fragmentSize = it.toInt())
                }
            }
            Toggle("EXTRA SNI MASK", draft.sniObfuscate) { draft = draft.copy(sniObfuscate = it) }
            Toggle("SPLIT TLS 1.3 RECORDS", draft.splitTlsRecords) { draft = draft.copy(splitTlsRecords = it) }
            Toggle("TRAFFIC MASKING", draft.trafficMasking) { draft = draft.copy(trafficMasking = it) }
            if (draft.trafficMasking) {
                Segmented(
                    options = listOf("LIGHT", "AGGRESSIVE"),
                    selected = if (draft.maskingLevel >= 2) "AGGRESSIVE" else "LIGHT",
                    onSelect = { draft = draft.copy(maskingLevel = if (it == "AGGRESSIVE") 2 else 1) },
                )
            }
        }

        Label("UDP / QUIC")
        Toggle("CARRY UDP (QUIC / WEBRTC)", draft.quicEnabled) { draft = draft.copy(quicEnabled = it) }
        Text(
            when {
                !draft.quicEnabled -> "UDP is dropped; apps fall back to TCP"
                draft.profileType == ProfileType.SOCKS5 -> "QUIC + WebRTC ride your SOCKS5 UDP ASSOCIATE"
                draft.profileType == ProfileType.HTTP_CONNECT -> "HTTP CONNECT cannot carry UDP; QUIC will fall back"
                else -> "direct UDP with per-flow sockets"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaskMuted,
        )

        Label("COMPATIBILITY")
        Toggle("DNS-ONLY SAFE MODE", draft.dnsOnlyMode) { draft = draft.copy(dnsOnlyMode = it) }
        Text(
            "Only DNS goes through the tunnel; internet traffic keeps using the normal network. " +
                "Use it if a device shows PROTECTED but nothing loads — ad blocking and encrypted " +
                "DNS still work, port-based DPI evasion does not.",
            style = MaterialTheme.typography.bodySmall,
            color = MaskMuted,
        )

        Label("AD BLOCK")
        Toggle("AGGRESSIVE BLOCKER", draft.adBlockEnabled) { draft = draft.copy(adBlockEnabled = it) }
        Toggle("PARANOID MODE", draft.paranoidBlocking) { draft = draft.copy(paranoidBlocking = it) }
        if (draft.adBlockEnabled) {
            Text(
                "blocks ads, trackers and telemetry at the DNS layer — nothing leaves the device",
                style = MaterialTheme.typography.bodySmall,
                color = MaskMuted,
            )
            Spacer(Modifier.height(6.dp))
            Field(
                draft.adBlockWhitelist.joinToString(","),
                { v -> draft = draft.copy(adBlockWhitelist = v.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()) },
                "ALLOWLIST (comma separated)",
            )
        }

        Label("TORRENT")
        Toggle("TORRENT BOOST", draft.torrentBoost) { draft = draft.copy(torrentBoost = it) }
        Toggle("LARGE SOCKET BUFFERS", draft.largeSocketBuffers) { draft = draft.copy(largeSocketBuffers = it) }

        Label("DNS")
        Segmented(
            options = DnsProvider.entries.map { it.name },
            selected = draft.dnsProvider.name,
            onSelect = { draft = draft.copy(dnsProvider = DnsProvider.valueOf(it)) },
        )
        if (draft.dnsProvider == DnsProvider.CUSTOM) {
            Field(draft.customDohUrl, { draft = draft.copy(customDohUrl = it) }, "DOH URL")
        }
        Toggle("PLAINTEXT FALLBACK", draft.dnsFallback) { draft = draft.copy(dnsFallback = it) }

        Label("PRIVACY")
        Toggle("KILL SWITCH", draft.killSwitch) { draft = draft.copy(killSwitch = it) }
        Toggle("BLOCK NON-DNS UDP", draft.blockUdp) { draft = draft.copy(blockUdp = it) }
        Toggle("ALLOW LAN", draft.allowLan) { draft = draft.copy(allowLan = it) }
        Toggle("IPV6", draft.ipv6Enabled) { draft = draft.copy(ipv6Enabled = it) }
        Toggle("SHOW PUBLIC IP", draft.showPublicIp) { draft = draft.copy(showPublicIp = it) }
        Toggle("LIVE LOG", draft.liveLog) { draft = draft.copy(liveLog = it) }
        Toggle("CONNECT ON BOOT", draft.autoStart) { draft = draft.copy(autoStart = it) }

        Label("APP LOCK")
        Toggle("PIN ON LAUNCH", draft.pinEnabled) { enabled ->
            if (enabled) showPin = true else onDisablePin()
        }
        if (draft.pinEnabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MiniAction("CHANGE PIN") { showPin = true }
                MiniAction("LOCK NOW") { onLock() }
            }
        }

        Label("APPS")
        Row(
            Modifier.fillMaxWidth().clickable { showApps = true }.padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("ONLY SELECTED APPS", style = MaterialTheme.typography.titleSmall, color = MaskText)
                Text(
                    if (draft.pinnedApps.isEmpty()) "all apps" else "${draft.pinnedApps.size} apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaskMuted,
                )
            }
            Text(">", style = MaterialTheme.typography.titleMedium, color = MaskAccent)
        }

        Label("DEVICE")
        InfoLine("MODEL", state.device.display.ifBlank { "—" })
        InfoLine("ANDROID", "${state.device.android} · SDK ${state.device.sdk}")
        InfoLine("ABI", state.device.abi)
        InfoLine("BLOCKED", "${Fmt.count(state.tunnel.stats.adsBlocked)} ads")
        Spacer(Modifier.height(10.dp))

        Label("ABOUT")
        InfoLine("APP", "W-LAN//MASK ${io.wlanmask.app.BuildConfig.VERSION_NAME}")
        InfoLine("LICENSE", "GPL-3.0-or-later")
        InfoLine("SOURCE", "github.com/Edipcm-hash/wlan-mask", onClick = { openUrl("https://github.com/Edipcm-hash/wlan-mask") })
        InfoLine("RELEASE", "latest release / APK", onClick = { openUrl("https://github.com/Edipcm-hash/wlan-mask/releases/latest") })
        InfoLine("ISSUES", "report a bug / send logs", onClick = { openUrl("https://github.com/Edipcm-hash/wlan-mask/issues") })
        InfoLine("NETWORK", state.network.isp.ifBlank { "—" })
        Spacer(Modifier.height(40.dp))
    }

    if (showApps) {
        AppPickerDialog(
            selected = draft.pinnedApps,
            onDismiss = { showApps = false },
            onConfirm = { draft = draft.copy(pinnedApps = it); showApps = false },
        )
    }
    if (showPin) {
        AlertDialog(
            onDismissRequest = { showPin = false; draft = draft.copy(pinEnabled = state.settings.pinEnabled) },
            containerColor = MaskSurface,
            title = { Text("SET PIN", style = MaterialTheme.typography.labelSmall, color = MaskMuted) },
            text = {
                PinSetupPanel(
                    onSave = { pin ->
                        showPin = false
                        draft = draft.copy(pinEnabled = true)
                        onSavePin(pin, onSave, draft)
                    },
                    onCancel = {
                        showPin = false
                        if (!state.settings.pinEnabled) draft = draft.copy(pinEnabled = false)
                    },
                )
            },
            confirmButton = {},
            dismissButton = {},
        )
    }
}

/** Persists the PIN immediately (it is not carried in the tunnel settings). */
private fun onSavePin(pin: String, onSave: (TunnelSettings) -> Unit, draft: TunnelSettings) {
    val stored = io.wlanmask.app.security.PinLock.create(pin)
    onSave(draft.copy(pinSalt = stored.salt, pinHash = stored.hash, pinEnabled = true))
}

@Composable
private fun Label(text: String) {
    Spacer(Modifier.height(22.dp))
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaskMuted)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = MaskText, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = MaskAccent,
                uncheckedThumbColor = MaskMuted,
                uncheckedTrackColor = MaskLine,
            ),
        )
    }
}

@Composable
private fun Segmented(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaskSurface)
            .border(1.dp, MaskLine, RoundedCornerShape(10.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (active) MaskAccent else Color.Transparent)
                    .clickable { onSelect(option) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option.replace('_', ' '),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (active) Color.Black else MaskMuted,
                )
            }
        }
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
    )
}

@Composable
private fun SliderRow(label: String, text: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 2.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaskMuted, modifier = Modifier.weight(1f))
            Text(text, style = MaterialTheme.typography.labelSmall, color = MaskAccent)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps)
    }
}

@Composable
private fun MiniAction(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, MaskLine, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) { Text(label, style = MaterialTheme.typography.labelSmall, color = MaskText) }
}

@Composable
private fun AppPickerDialog(
    selected: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    val apps = remember {
        val pm = context.packageManager
        pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .asSequence()
            .filter { it.packageName != context.packageName }
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .map { it.packageName to pm.getApplicationLabel(it).toString() }
            .sortedBy { it.second.lowercase() }
            .toList()
    }
    var chosen by remember { mutableStateOf(selected) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, apps) {
        if (query.isBlank()) apps else apps.filter { it.second.contains(query, true) || it.first.contains(query, true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaskSurface,
        title = { Text("ONLY SELECTED APPS", style = MaterialTheme.typography.labelSmall, color = MaskMuted) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("search") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    filtered.forEach { (pkg, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { chosen = if (pkg in chosen) chosen - pkg else chosen + pkg }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = pkg in chosen, onCheckedChange = null)
                            Column {
                                Text(label, style = MaterialTheme.typography.bodySmall, color = MaskText)
                                Text(pkg, style = MaterialTheme.typography.labelSmall, color = MaskMuted)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(chosen) }) { Text("APPLY", color = MaskAccent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("CANCEL", color = MaskMuted) } },
    )
}





