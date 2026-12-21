package com.fitaa.seal

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.security.PinStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Stage { LOADING, SET_PIN, LOCKED, CREATE_PROFILE, HOME }

/**
 * The lock only guards the SCREEN. The SMS receiver never waits for it,
 * so payments are captured while Seal is locked.
 */
@Composable
fun AppRoot(stage: MutableState<Stage>) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (stage.value == Stage.LOADING) {
            val hasPin = withContext(Dispatchers.IO) { PinStore.hasPin(ctx) }
            stage.value = if (hasPin) Stage.LOCKED else Stage.SET_PIN
        }
    }

    fun afterAuth() {
        scope.launch {
            stage.value = if (hasTillProfile(ctx)) Stage.HOME else Stage.CREATE_PROFILE
        }
    }

    when (stage.value) {
        Stage.LOADING -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        Stage.SET_PIN -> SetPinScreen(onPinSet = { afterAuth() })
        Stage.LOCKED -> UnlockScreen(onUnlocked = { afterAuth() })
        Stage.CREATE_PROFILE -> CreateProfileScreen(onCreated = { stage.value = Stage.HOME })
        Stage.HOME -> HomeHost()
    }
}

private suspend fun hasTillProfile(ctx: Context): Boolean = withContext(Dispatchers.IO) {
    DatabaseProvider.get(ctx).profileDao().getAll().any { it.type == ProfileType.TILL }
}
