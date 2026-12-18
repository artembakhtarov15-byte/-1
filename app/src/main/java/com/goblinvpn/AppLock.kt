package com.goblinvpn

import android.app.Activity
import android.app.Application
import android.os.Bundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

class GoblinApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(AppLockLifecycle)
        AppLockSession.initialize(this)
    }
}

private object AppLockLifecycle : Application.ActivityLifecycleCallbacks {
    private var startedActivities = 0
    private var configurationChangePending = false

    override fun onActivityStarted(activity: Activity) {
        if (startedActivities == 0) {
            if (configurationChangePending) {
                configurationChangePending = false
            } else {
                AppLockSession.onForeground(activity)
            }
        }
        startedActivities++
    }

    override fun onActivityStopped(activity: Activity) {
        startedActivities = (startedActivities - 1).coerceAtLeast(0)
        if (startedActivities == 0) {
            if (activity.isChangingConfigurations) {
                configurationChangePending = true
            } else {
                AppLockSession.onBackground(activity)
            }
        }
    }

    override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

object AppLockSession {
    var locked by mutableStateOf(true)
        private set

    fun initialize(context: Application) {
        locked = SecureSettings.hasAppPin(context)
    }

    fun onForeground(activity: Activity) {
        locked = SecureSettings.hasAppPin(activity)
    }

    fun onBackground(activity: Activity) {
        if (SecureSettings.hasAppPin(activity)) locked = true
    }

    fun unlock() {
        locked = false
    }

    fun pinEnabled() {
        locked = false
    }

    fun pinDisabled() {
        locked = false
    }
}

@Composable
fun AppLockGate(
    onUnlocked: () -> Unit = {},
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var invalidPin by remember { mutableStateOf(false) }

    content()
    if (AppLockSession.locked) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false
            )
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        stringResource(R.string.app_lock_title),
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        stringResource(R.string.app_lock_prompt),
                        modifier = Modifier.padding(top = 12.dp, bottom = 20.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { value ->
                            if (value.length <= 6 && value.all { it in '0'..'9' }) {
                                pin = value
                                invalidPin = false
                            }
                        },
                        modifier = Modifier.padding(bottom = 8.dp),
                        label = { Text(stringResource(R.string.app_lock_pin)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    if (invalidPin) {
                        Text(
                            stringResource(R.string.app_lock_invalid_pin),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Button(
                        onClick = {
                            if (SecureSettings.verifyAppPin(context, pin)) {
                                pin = ""
                                invalidPin = false
                                AppLockSession.unlock()
                                onUnlocked()
                            } else {
                                pin = ""
                                invalidPin = true
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(stringResource(R.string.app_lock_unlock))
                    }
                }
            }
        }
    }
}
