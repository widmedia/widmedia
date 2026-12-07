package ch.widmedia.tageswert

import android.net.Uri
import android.os.Bundle
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import ch.widmedia.tageswert.data.db.TagesWertDatabase
import ch.widmedia.tageswert.data.repository.EintragRepository
import ch.widmedia.tageswert.security.BiometricHelper
import ch.widmedia.tageswert.security.SecurityManager
import ch.widmedia.tageswert.ui.MainViewModel
import ch.widmedia.tageswert.ui.TagesWertNavigation
import ch.widmedia.tageswert.ui.screens.AuthStatus
import ch.widmedia.tageswert.ui.screens.SperrScreen
import ch.widmedia.tageswert.ui.theme.AppBackground
import ch.widmedia.tageswert.ui.theme.TagesWertTheme

class MainActivity : FragmentActivity() {

    // Only set after the user authenticated and the database was opened
    private var viewModel by mutableStateOf<MainViewModel?>(null)
    private var onPickerResult: ((Uri?) -> Unit)? = null

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        onPickerResult?.invoke(uri)
        onPickerResult = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        // On a configuration change (e.g. rotation) the database stays open and the
        // ViewModel is retained, so the user does not have to authenticate again.
        // A fresh start always begins locked: the DB is opened only after authentication.
        if (savedInstanceState != null) {
            TagesWertDatabase.getOpenInstance()?.let { attachViewModel(it) }
        }

        setContent {
            TagesWertTheme {
                AppBackground {
                    AppContent()
                }
            }
        }
    }

    /**
     * Helper to launch file picker using Activity Result API
     */
    fun launchFilePicker(defaultFileName: String, callback: (Uri?) -> Unit) {
        onPickerResult = callback
        filePickerLauncher.launch(defaultFileName)
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        viewModel?.resetInactivityTimer()
    }

    override fun onDestroy() {
        // Leaving the app (not just rotating) closes the database again
        if (isFinishing && !isChangingConfigurations) {
            TagesWertDatabase.destroyInstance()
        }
        super.onDestroy()
    }

    private fun attachViewModel(db: TagesWertDatabase) {
        val repository = EintragRepository(db.tagEintragDao(), db.einstellungDao())
        viewModel = ViewModelProvider(
            this,
            MainViewModel.Factory(repository)
        )[MainViewModel::class.java].also {
            it.ladeExportPasswort(applicationContext)
        }
    }

    /** Closes the database and restarts the activity on the lock screen. */
    private fun lockApp() {
        TagesWertDatabase.destroyInstance()
        // Restart activity to ensure all components are re-initialized with a fresh DB session
        finish()
        startActivity(intent)
        overrideActivityTransition(
            OVERRIDE_TRANSITION_OPEN,
            android.R.anim.fade_in,
            android.R.anim.fade_out
        )
    }

    @Composable
    private fun AppContent() {
        val vm = viewModel
        var entsperrt by remember { mutableStateOf(value = vm != null) }
        var authStatus by remember { mutableStateOf(value = AuthStatus.WAITING) }
        var fehlermeldung by remember { mutableStateOf<String?>(value = null) }

        // Lock after inactivity: close the database, back to the lock screen
        if (vm != null) {
            val shouldLock by vm.shouldLock.collectAsState()
            LaunchedEffect(shouldLock) {
                if (shouldLock && entsperrt) lockApp()
            }
        }

        val showError: (String) -> Unit = { msg ->
            fehlermeldung = msg
            authStatus = AuthStatus.ERROR
        }

        val triggerAuth: () -> Unit = triggerAuth@{
            if (!BiometricHelper.isAuthenticationAvailable(this)) {
                showError(getString(R.string.auth_no_biometric))
                return@triggerAuth
            }
            val cipher = try {
                SecurityManager.createDbUnlockCipher(this)
            } catch (_: KeyPermanentlyInvalidatedException) {
                showError(getString(R.string.auth_key_invalidated))
                return@triggerAuth
            } catch (_: Exception) {
                showError(getString(R.string.auth_error))
                return@triggerAuth
            }

            authStatus = AuthStatus.SCANNING
            BiometricHelper.showBiometricPrompt(
                activity = this,
                title = getString(R.string.auth_prompt),
                subtitle = getString(R.string.auth_subtitle),
                cipher = cipher,
                onSuccess = { authenticatedCipher ->
                    try {
                        // The passphrase can only be decrypted with the authenticated cipher
                        val passphrase = SecurityManager.unlockDbPassphrase(this, authenticatedCipher)
                        val db = TagesWertDatabase.getInstance(this, passphrase)
                        passphrase.fill('\u0000')
                        attachViewModel(db)
                        authStatus = AuthStatus.SUCCESS
                    } catch (_: Exception) {
                        showError(getString(R.string.auth_error))
                    }
                },
                onError = showError,
                onFailed = {
                    authStatus = AuthStatus.FAILED
                },
                onCanceled = {
                    // Not WAITING, otherwise the prompt would re-open automatically on resume
                    authStatus = AuthStatus.FAILED
                },
            )
        }

        // Auto-trigger the prompt when the lock screen is shown
        val lifecycleOwner = LocalLifecycleOwner.current

        LaunchedEffect(lifecycleOwner) {
            lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                if (!entsperrt && (authStatus == AuthStatus.WAITING)) {
                    triggerAuth()
                }
            }
        }

        AnimatedContent(
            targetState = entsperrt && vm != null,
            transitionSpec = {
                if (targetState) {
                    fadeIn(tween(500)) + slideInVertically(tween(500)) { it / 4 } togetherWith
                    fadeOut(tween(300))
                } else {
                    fadeIn(tween(300)) togetherWith fadeOut(tween(300))
                }
            },
            label = "authTransition",
            modifier = Modifier.fillMaxSize()
        ) { isUnlocked ->
            val unlockedVm = viewModel
            if (isUnlocked && unlockedVm != null) {
                TagesWertNavigation(
                    viewModel = unlockedVm,
                    onLock = { lockApp() },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                SperrScreen(
                    onAuthentifiziert = {
                        viewModel?.let {
                            entsperrt = true
                            it.checkStreak(this@MainActivity)
                            it.resetInactivityTimer()
                        }
                    },
                    onTriggerAuth = triggerAuth,
                    authStatus = authStatus,
                    fehlermeldung = fehlermeldung,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
