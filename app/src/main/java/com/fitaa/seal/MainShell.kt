package com.fitaa.seal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.summary.SummaryScheduler

enum class Tab(val label: String, val icon: NavIconKind) {
    DASHBOARD("Dashboard", NavIconKind.DASHBOARD),
    ACTIVITY("Activity", NavIconKind.ACTIVITY),
    RULES("Rules", NavIconKind.RULES),
    ASSETS("Assets", NavIconKind.ASSETS)
}

private enum class Sub { UNPARSED, DEV, SETTINGS }

/** Kept so the call site in AppRoot still works. */
@Composable
fun HomeHost() = MainShell()

/** Bottom navigation. The shell owns the safe-area padding, so the screens inside do not. */
@Composable
fun MainShell() {
    val ctx = LocalContext.current.applicationContext
    val db by produceState<AppDatabase?>(initialValue = null) { value = DatabaseProvider.get(ctx) }
    val database = db
    var tab by remember { mutableStateOf(Tab.DASHBOARD) }
    var sub by remember { mutableStateOf<Sub?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    AutoScan()
    // Alarms do not survive a force stop, so every open re-arms the daily summary if it is switched on.
    LaunchedEffect(Unit) { SummaryScheduler.ensure(ctx) }
    BackHandler(enabled = sub != null) { sub = null }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Box(Modifier.weight(1f)) {
            when (sub) {
                Sub.UNPARSED -> UnparsedScreen(onBack = { sub = null })
                Sub.DEV -> DevToolsScreen(onBack = { sub = null })
                Sub.SETTINGS -> SettingsScreen(onBack = { sub = null })
                null -> when (tab) {
                    Tab.DASHBOARD -> Column(Modifier.fillMaxSize()) {
                        // Health card and the one-time battery guide, above the scrolling Dashboard.
                        if (database != null) DashboardNotices(database)
                        Box(Modifier.weight(1f)) {
                            DashboardScreen(
                                onOpenUnparsed = { sub = Sub.UNPARSED },
                                onOpenSettings = { sub = Sub.SETTINGS },
                                onViewAll = { tab = Tab.ACTIVITY }
                            )
                        }
                    }
                    Tab.ACTIVITY -> ActivityScreen()
                    Tab.RULES -> RulesScreen(
                        onOpenUnparsed = { sub = Sub.UNPARSED },
                        onOpenDev = { sub = Sub.DEV },
                        onOpenSettings = { sub = Sub.SETTINGS }
                    )
                    Tab.ASSETS -> NetWorthScreen()
                }
            }
            // Floats above the list's bottom padding, so it never covers a row.
            if (sub == null && (tab == Tab.DASHBOARD || tab == Tab.ACTIVITY)) {
                ExtendedFloatingActionButton(
                    onClick = { showAdd = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) { Text("+  Add entry", style = MaterialTheme.typography.labelLarge) }
            }
        }
        BottomBar(tab) { tab = it; sub = null }
    }

    if (showAdd && database != null) AddEntryDialog(database) { showAdd = false }
}

@Composable
private fun BottomBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(vertical = 4.dp)
    ) {
        Tab.entries.forEach { t ->
            val tint = if (t == selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier.weight(1f).clickable { onSelect(t) }.padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NavIcon(t.icon, tint)
                Text(t.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
            }
        }
    }
}
