package com.fitaa.seal

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity

// FragmentActivity (a ComponentActivity subclass) is what BiometricPrompt needs.
class MainActivity : FragmentActivity() {
    private val stage = mutableStateOf(Stage.LOADING)
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SealTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) { AppRoot(stage) }
            }
        }
    }

    override fun onStop() {
        stoppedAt = SystemClock.elapsedRealtime()
        super.onStop()
    }

    // Come back after more than 30 s away and the PIN is asked again.
    override fun onStart() {
        super.onStart()
        if (stage.value == Stage.HOME && stoppedAt > 0 &&
            SystemClock.elapsedRealtime() - stoppedAt > RELOCK_AFTER_MS
        ) {
            stage.value = Stage.LOCKED
        }
    }

    private companion object {
        const val RELOCK_AFTER_MS = 30_000L
    }
}
