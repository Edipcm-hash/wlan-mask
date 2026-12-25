package io.wlanmask.app.ui

import android.Manifest
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.wlanmask.app.MaskApp
import io.wlanmask.app.R
import io.wlanmask.app.config.TunnelSettings
import io.wlanmask.app.diagnostics.CheckResult
import io.wlanmask.app.diagnostics.TunnelSelfTest
import io.wlanmask.app.ui.screens.EasterEggOverlay
import io.wlanmask.app.ui.screens.GameScreen
import io.wlanmask.app.ui.screens.HomeScreen
import io.wlanmask.app.ui.screens.PinScreen
import io.wlanmask.app.ui.screens.SettingsScreen
import io.wlanmask.app.ui.screens.TerminalScreen
import io.wlanmask.app.ui.theme.MaskTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var pendingSettings: TunnelSettings? = null
    private val debugScreen = mutableStateOf<String?>(null)

    private val consentLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val settings = pendingSettings
        pendingSettings = null
        if (result.resultCode == RESULT_OK && settings != null) vm.connect(settings)
        else (application as MaskApp).tunnelState.setError(getString(R.string.err_vpn_denied))
    }

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onResume() {
        super.onResume()
        vm.setUiVisible(true)
    }

    override fun onPause() {
        vm.setUiVisible(false)
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EdgeToEdge.configure(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val startOnOpen = intent?.getBooleanExtra(EXTRA_START_ON_OPEN, false) == true
        debugScreen.value = intent?.getStringExtra(EXTRA_DEBUG_SCREEN)
        setContent {
            MaskTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                var screen by remember { mutableStateOf(Screen.HOME) }
                var secret by remember { mutableStateOf(false) }
                var testRunning by remember { mutableStateOf(false) }
                var results by remember { mutableStateOf<List<CheckResult>>(emptyList()) }

                LaunchedEffect(debugScreen.value) {
                    when (debugScreen.value) {
                        "game" -> screen = Screen.GAME
                        "settings" -> screen = Screen.SETTINGS
                        "terminal" -> screen = Screen.TERMINAL
                        "log", "report" -> screen = Screen.REPORT
                        "secret" -> secret = true
                        "test" -> {
                            testRunning = true
                            results = emptyList()
                            launch(Dispatchers.IO) {
                                results = runCatching { TunnelSelfTest.run(this@MainActivity) }.getOrDefault(emptyList())
                                testRunning = false
                            }
                        }
                    }
                }

                if (!state.unlocked) {
                    PinScreen(
                        error = state.pinError,
                        onUnlock = vm::unlock,
                        onClearError = vm::clearPinError,
                    )
                    return@MaskTheme
                }

                BackHandler(enabled = screen != Screen.HOME) { screen = Screen.HOME }

                AnimatedContent(targetState = screen, transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                }, label = "nav") { target ->
                    when (target) {
                        Screen.HOME -> HomeScreen(
                            state = state,
                            onToggle = {
                                if (state.tunnel.isRunning) vm.disconnect() else requestConnect(state.settings)
                            },
                            onSecret = { secret = true },
                            onTerminal = { screen = Screen.TERMINAL },
                            onSettings = { screen = Screen.SETTINGS },
                            onGame = { screen = Screen.GAME },
                            onReport = { screen = Screen.REPORT },
                            onRefreshNet = vm::refreshNetwork,
                            onLock = vm::lockNow,
                            onRunTest = {
                                testRunning = true
                                results = emptyList()
                                launch(Dispatchers.IO) {
                                    val r = runCatching { TunnelSelfTest.run(this@MainActivity) }.getOrDefault(emptyList())
                                    results = r
                                    testRunning = false
                                }
                            },
                            testRunning = testRunning,
                            testResults = results,
                        )
                        Screen.TERMINAL -> TerminalScreen(
                            lines = state.logs,
                            onBack = { screen = Screen.HOME },
                            onClear = vm::clearLogs,
                        )
                        Screen.REPORT -> io.wlanmask.app.ui.screens.ReportScreen(onBack = { screen = Screen.HOME })
                        Screen.SETTINGS -> SettingsScreen(
                            state = state,
                            onBack = { screen = Screen.HOME },
                            onSave = { vm.save(it); screen = Screen.HOME },
                            onDisablePin = { vm.disablePin() },
                            onLock = vm::lockNow,
                        )
                        Screen.GAME -> GameScreen(onBack = { screen = Screen.HOME })
                    }
                }

                if (secret) {
                    EasterEggOverlay(onDismiss = { secret = false })
                }

                if (startOnOpen && state.loaded && !state.tunnel.isRunning && !state.tunnel.isBusy) {
                    LaunchedEffect(Unit) { requestConnect(state.settings) }
                }
            }
        }
    }

    private fun requestConnect(settings: TunnelSettings) {
        val error = settings.validate()
        if (error != null) {
            val msg = when (error) {
                "host_required" -> getString(R.string.err_host_required)
                "port_invalid" -> getString(R.string.err_port_invalid)
                "doh_url" -> getString(R.string.err_doh_url)
                else -> getString(R.string.err_generic)
            }
            (application as MaskApp).tunnelState.setError(msg)
            return
        }
        val consent: Intent? = VpnService.prepare(this)
        if (consent == null) vm.connect(settings)
        else {
            pendingSettings = settings
            consentLauncher.launch(consent)
        }
    }

    private fun launch(dispatcher: kotlinx.coroutines.CoroutineDispatcher, block: suspend () -> Unit) {
        lifecycleScope.launch(dispatcher) { block() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_ON_OPEN, false)) {
            if (vm.state.value.loaded && !vm.state.value.tunnel.isRunning) requestConnect(vm.state.value.settings)
        }
        intent.getStringExtra(EXTRA_DEBUG_SCREEN)?.let { debugScreen.value = it }
    }

    private enum class Screen { HOME, TERMINAL, SETTINGS, GAME, REPORT }

    companion object {
        const val EXTRA_START_ON_OPEN = "start_on_open"
        const val EXTRA_RUN_TEST = "run_test"
        const val EXTRA_DEBUG_SCREEN = "screen"
    }
}
