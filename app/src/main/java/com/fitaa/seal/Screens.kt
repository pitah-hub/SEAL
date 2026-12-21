package com.fitaa.seal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.Profile
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.security.PinHasher
import com.fitaa.seal.security.PinStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun SetupFrame(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SealLogo(Modifier.size(36.dp))
            Text("Seal", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(28.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        content()
    }
}

@Composable
private fun PinField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c.isDigit() }.take(6)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun SetPinScreen(onPinSet: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    SetupFrame("Set a PIN", "Seal locks itself. There is no PIN recovery, so pick one you will remember.") {
        GlowCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PinField(pin, "PIN (4 to 6 digits)") { pin = it }
                PinField(confirm, "Repeat PIN") { confirm = it }
            }
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(20.dp))
        Button(
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                when {
                    !PinHasher.isValidFormat(pin) -> error = "Use 4 to 6 digits."
                    pin != confirm -> error = "The two PINs do not match."
                    else -> {
                        busy = true
                        scope.launch {
                            withContext(Dispatchers.IO) { PinStore.setPin(ctx, pin) }
                            onPinSet()
                        }
                    }
                }
            }
        ) { Text(if (busy) "Saving..." else "Save PIN") }
    }
}

@Composable
fun CreateProfileScreen(onCreated: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var till by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    SetupFrame("Your till", "The till number is required. The business name is just a friendly label.") {
        GlowCard(Modifier.fillMaxWidth(), glow = MaterialTheme.colorScheme.secondary) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = till,
                    onValueChange = { till = it.filter { c -> c.isDigit() }.take(10) },
                    label = { Text("Till number") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Business name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(20.dp))
        Button(
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                if (till.length < 5) {
                    error = "Enter your till number (at least 5 digits)."
                } else {
                    busy = true
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            val profiles = DatabaseProvider.get(ctx).profileDao()
                            profiles.insert(
                                Profile(
                                    tillNumber = till,
                                    businessName = name.trim().ifBlank { null },
                                    type = ProfileType.TILL
                                )
                            )
                            // The personal M-PESA line gets its own profile from day one.
                            profiles.insert(Profile(businessName = "Personal M-PESA", type = ProfileType.PERSONAL))
                        }
                        onCreated()
                    }
                }
            }
        ) { Text(if (busy) "Saving..." else "Create till profile") }
    }
}
