package com.fitaa.seal

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.Category
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TransactionType
import com.fitaa.seal.data.TxSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Money that never touches M-Pesa: cash spent, gig money typed as KES. */
@Composable
fun AddEntryDialog(database: AppDatabase, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var income by remember { mutableStateOf(false) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<Category?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Add entry") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceButton("Spent", !income, { income = false }, Modifier.weight(1f))
                    ChoiceButton("Received", income, { income = true }, Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }.take(12) },
                    label = { Text("Amount in KES") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(60) },
                    label = { Text("What was it? (optional)") },
                    singleLine = true
                )
                if (!income) {
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        ChoiceButton("Essential", category == Category.ESSENTIAL, { category = Category.ESSENTIAL }, Modifier.weight(1f))
                        ChoiceButton("Debt", category == Category.DEBT_SERVICING, { category = Category.DEBT_SERVICING }, Modifier.weight(1f))
                        ChoiceButton("Fun", category == Category.DISCRETIONARY, { category = Category.DISCRETIONARY }, Modifier.weight(1f))
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amount = amountText.toDoubleOrNull()
                if (amount == null || amount <= 0.0) {
                    error = "Enter an amount above zero."
                } else {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            val personal = database.profileDao().getAll().firstOrNull { it.type == ProfileType.PERSONAL }
                            if (personal == null) false else {
                                val now = System.currentTimeMillis()
                                database.transactionDao().insert(
                                    Transaction(
                                        profileId = personal.id,
                                        code = "MANUAL-$now",
                                        type = if (income) TransactionType.MANUAL_INCOME else TransactionType.MANUAL_EXPENSE,
                                        amount = amount,
                                        date = LocalDate.now().format(DateTimeFormatter.ofPattern("d/M/yy")),
                                        time = "",
                                        rawMessage = noteText,
                                        timestamp = now,
                                        category = if (income) Category.INCOME else category,
                                        source = TxSource.MANUAL,
                                        note = noteText.ifBlank { null }
                                    )
                                )
                                true
                            }
                        }
                        if (saved) onDone() else error = "No personal profile found."
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } }
    )
}
