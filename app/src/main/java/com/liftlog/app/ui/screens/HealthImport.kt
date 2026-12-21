package com.liftlog.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.integrations.FoundSession
import com.liftlog.app.integrations.HealthInbox
import com.liftlog.app.integrations.HealthSync
import com.liftlog.app.ui.LocalNav
import com.liftlog.app.ui.Screen
import com.liftlog.app.ui.components.*
import com.liftlog.app.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sessions from other apps that are waiting to be imported or skipped, newest first. */
@Composable
fun rememberFoundSessions(d: AppData): List<FoundSession> {
    val all by HealthInbox.sessions.collectAsState()
    return remember(all, d.workouts, d.skippedSessions, d.active?.workout?.id, d.settings.healthConnectSync) {
        if (d.settings.healthConnectSync) HealthInbox.pending(d, all) else emptyList()
    }
}

/** Imports on tap; [busy] blocks a second tap while Health Connect is being read. */
private class Importer(val busy: Boolean, val run: (List<FoundSession>) -> Unit)

@Composable
private fun rememberImporter(onDone: (List<String>) -> Unit): Importer {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    return Importer(busy) { list ->
        if (!busy) {
            busy = true
            scope.launch {
                val ids = withContext(Dispatchers.IO) { runCatching { HealthInbox.import(ctx.applicationContext, list) }.getOrNull() }
                busy = false
                if (ids == null) Toast.makeText(ctx, "Couldn't read Health Connect. Check its permissions.", Toast.LENGTH_LONG).show() else onDone(ids)
            }
        }
    }
}

private fun skip(list: List<FoundSession>) = Repository.skipSessions(list.map { SkippedSession(it.startMs, it.endMs) })

@Composable
private fun FoundHeader(s: FoundSession, caption: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(C.Teal.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.DirectionsWalk, null, tint = C.Teal, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (caption != null) Text(caption, color = C.Text2, fontSize = 14.sp)
            Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${Fmt.dateShort(s.startMs)}, ${Fmt.time(s.startMs)} · ${Fmt.duration(s.endMs - s.startMs)}", color = C.Text2, fontSize = 14.sp)
        }
    }
}

/** Home card for the newest session found, with a way to the rest. */
@Composable
fun FoundWorkoutCard(found: List<FoundSession>) {
    val nav = LocalNav.current
    val s = found.first()
    val importer = rememberImporter { ids -> ids.firstOrNull()?.let { nav.push(Screen.WorkoutDetail(it)) } }
    Panel(padding = 18.dp) {
        FoundHeader(s, "From ${s.source}")
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Import workout", Modifier.weight(1f), enabled = !importer.busy) { importer.run(listOf(s)) }
            SecondaryButton("Skip", Modifier.width(100.dp)) { skip(listOf(s)) }
        }
        if (found.size > 1) TextButton({ nav.push(Screen.HealthImport) }, Modifier.align(Alignment.CenterHorizontally)) {
            Text("See ${found.size - 1} more", color = C.Accent)
        }
    }
}

@Composable
fun HealthImportScreen() {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val d by Repository.state.collectAsState()
    val found = rememberFoundSessions(d)
    val canReadDetails by HealthInbox.canReadDetails.collectAsState()
    val scope = rememberCoroutineScope()
    var confirmAll by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val importer = rememberImporter { ids -> Toast.makeText(ctx, "Imported ${ids.size} workout${if (ids.size == 1) "" else "s"}", Toast.LENGTH_SHORT).show() }
    val permissions = rememberLauncherForActivityResult(HealthSync.permissionContract()) {
        scope.launch { failed = !withContext(Dispatchers.IO) { HealthInbox.refresh(ctx.applicationContext) } }
    }
    LaunchedEffect(Unit) { failed = !withContext(Dispatchers.IO) { HealthInbox.refresh(ctx.applicationContext) } }

    Scaffold(containerColor = C.Bg, topBar = { TopBar("Workouts from other apps", onBack = { nav.pop() }) }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Sessions that Google Fit, your watch and other apps saved to Health Connect in the last 30 days.", color = C.Text2, fontSize = 15.sp)
            }
            if (failed || !canReadDetails) item {
                Panel {
                    Text(if (failed) "LiftLog can't read your workouts" else "Get distance, heart rate, calories and steps", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text("Allow access in Health Connect" + if (failed) "." else " to fill these in on imported workouts.", color = C.Text2, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton("Open permissions", Modifier.fillMaxWidth()) { permissions.launch(HealthSync.permissions) }
                }
            }
            item {
                Panel(padding = 4.dp) {
                    SettingRow("Import automatically", "Add new sessions without asking", onClick = { setAuto(!d.settings.healthAutoImport) { confirmAll = found.isNotEmpty(); confirmAll } }, trailing = {
                        Switch(d.settings.healthAutoImport, { on -> setAuto(on) { confirmAll = found.isNotEmpty(); confirmAll } }, colors = SwitchDefaults.colors(checkedTrackColor = C.Accent))
                    })
                }
            }
            if (found.isEmpty() && !failed) item { EmptyState(Icons.Default.DirectionsWalk, "Nothing new", "New sessions show up here and on Home.") }
            items(found, key = { it.id }) { s ->
                Panel(padding = 18.dp) {
                    FoundHeader(s, s.source)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryButton("Import workout", Modifier.weight(1f), enabled = !importer.busy) { importer.run(listOf(s)) }
                        SecondaryButton("Skip", Modifier.width(100.dp)) { skip(listOf(s)) }
                    }
                }
            }
            if (found.size > 1) item { TextButton({ skip(found) }, Modifier.fillMaxWidth()) { Text("Skip all ${found.size}", color = C.Text2) } }
        }
    }
    if (confirmAll) AlertDialog(
        onDismissRequest = { confirmAll = false }, containerColor = C.Surface,
        title = { Text("Import automatically?") },
        text = { Text("This also imports the ${found.size} session${if (found.size == 1) "" else "s"} waiting now. Skip any you don't want first.", color = C.Text2) },
        confirmButton = { TextButton({ confirmAll = false; Repository.updateSettings { it.copy(healthAutoImport = true) }; importer.run(found) }) { Text("Import all", color = C.Accent) } },
        dismissButton = { TextButton({ confirmAll = false }) { Text("Cancel", color = C.Text2) } }
    )
}

/** Turning it on asks first when sessions are waiting, since they would all be imported. */
private fun setAuto(on: Boolean, askFirst: () -> Boolean) {
    if (on && askFirst()) return
    Repository.updateSettings { it.copy(healthAutoImport = on) }
}
