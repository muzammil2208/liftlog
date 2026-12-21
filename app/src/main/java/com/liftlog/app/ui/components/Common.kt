package com.liftlog.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liftlog.app.data.*
import com.liftlog.app.ui.theme.C

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = C.Bg),
    )
}

@Composable
fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(C.Surface)
            .border(1.dp, C.Border, RoundedCornerShape(24.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

@Composable
fun StatCol(label: String, value: String, modifier: Modifier = Modifier, icon: ImageVector? = null, iconTint: Color = C.Gold) {
    Column(modifier) {
        Text(label, color = C.Text2, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = iconTint, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)) }
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Splits "36min" / "4,926 kg" into a big number and a small unit. */
fun splitUnit(v: String): Pair<String, String> {
    val m = Regex("^([\\d.,:+-]+)\\s?(/?[a-zA-Z%]+)$").matchEntire(v.trim()) ?: return v to ""
    return m.groupValues[1] to m.groupValues[2]
}

/** Outlined stat tile: small label on top, big value with a small unit. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, gold: Boolean = false) {
    val (num, unit) = splitUnit(value)
    val tint = if (gold) C.Gold else C.Text
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).border(1.dp, if (gold) C.Gold else C.Border, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(label, color = if (gold) C.Gold else C.Text2, fontSize = 14.sp, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(num, color = tint, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (unit.isNotEmpty()) Text(" $unit", color = if (gold) C.Gold else C.Text2, fontSize = 15.sp, maxLines = 1, modifier = Modifier.padding(bottom = 2.dp))
        }
    }
}

/** Round icon button on a raised circle (the ⋮ / action style). */
@Composable
fun CircleIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(C.Surface2).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription, tint = C.Text, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = C.Light, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(52.dp), shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = if (color == C.Light) C.OnLight else Color.White,
            disabledContainerColor = C.Surface2, disabledContentColor = C.Text3),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, textColor: Color = C.Text, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = modifier.height(52.dp), shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = C.Surface, contentColor = textColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, C.Border),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val sel = o == selected
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (sel) C.Select else C.Surface2)
                    .border(1.dp, if (sel) C.Accent.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(50))
                    .clickable { onSelect(o) }.padding(horizontal = 16.dp, vertical = 9.dp)
            ) { Text(label(o), color = if (sel) C.Accent else C.Text, fontSize = 14.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium) }
        }
    }
}

/** Round badge showing an exercise's initials, tinted by muscle group. */
@Composable
fun ExerciseAvatar(ex: Exercise, size: Dp = 44.dp) {
    val color = muscleColor(ex.primary)
    val initials = ex.name.split(' ', '-', '(').filter { it.isNotBlank() && it[0].isLetter() }.take(2).joinToString("") { it.take(1).uppercase() }
    Box(Modifier.size(size).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(initials, color = color, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.34f).sp)
    }
}

fun muscleColor(m: Muscle): Color = when (MuscleGroup.of(m)) {
    MuscleGroup.CHEST -> Color(0xFFFF6A1F)
    MuscleGroup.BACK -> Color(0xFF4DA3FF)
    MuscleGroup.SHOULDERS -> Color(0xFFFFC53D)
    MuscleGroup.ARMS -> Color(0xFF8E7CFF)
    MuscleGroup.LEGS -> Color(0xFF34C759)
    MuscleGroup.CORE -> Color(0xFFFF5FA2)
    null -> Color(0xFF9C9CA3)
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String = "Confirm", destructive: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Surface,
        title = { Text(title) }, text = { Text(text, color = C.Text2) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, color = if (destructive) C.Red else C.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = C.Text2) } }
    )
}

@Composable
fun TextInputDialog(title: String, initial: String = "", placeholder: String = "", confirm: String = "Save", onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Surface, title = { Text(title) },
        text = { OutlinedTextField(text, { text = it }, placeholder = { Text(placeholder) }, singleLine = true) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()); onDismiss() }) { Text(confirm, color = C.Accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = C.Text2) } }
    )
}

val restOptions = listOf(0, 5, 10, 15, 20, 30, 45, 60, 75, 90, 105, 120, 150, 180, 210, 240, 300, 360, 420, 480, 600)

@Composable
fun RestPickerDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.Surface, title = { Text("Rest Timer") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(restOptions) { s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onPick(s); onDismiss() }
                            .background(if (s == current) C.AccentDim else Color.Transparent).padding(14.dp)
                    ) { Text(Fmt.rest(s), color = if (s == current) C.Accent else C.Text) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = C.Text2) } }
    )
}

@Composable
fun MenuItem(text: String, icon: ImageVector? = null, color: Color = C.Text, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text, color = color) }, onClick = onClick,
        leadingIcon = icon?.let { { Icon(it, null, tint = color) } }
    )
}

@Composable
fun Pill(text: String, color: Color = C.Accent, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.18f)).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Workout summary card used in the home feed, profile and history. */
/** Round badge for a workout: teal runner for cardio-only sessions, red dumbbell otherwise. */
@Composable
fun WorkoutBadge(w: Workout, lk: Lookup, size: Dp = 52.dp) {
    val cardio = w.isCardio(lk)
    val tint = if (cardio) C.Teal else C.Accent
    Box(Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Icon(if (cardio) Icons.Default.DirectionsWalk else Icons.Default.FitnessCenter, null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** Workout summary card used in the home feed, profile and history. */
@Composable
fun WorkoutCard(w: Workout, d: AppData, onClick: () -> Unit) {
    val lk = d.lookup()
    val prs = d.prsOf(w).size
    Panel(onClick = onClick, padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WorkoutBadge(w, lk)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(w.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Fmt.relative(w.startMs) + " · " + Fmt.time(w.startMs) + (w.source?.let { " · $it" } ?: ""), color = C.Text2, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (prs > 0) StatTile("PRs", prs.toString(), gold = true)
            StatTile("Duration", Fmt.duration(w.durationMs))
            val vol = w.volumeKg(lk)
            if (vol > 0) StatTile("Volume", Fmt.bigWeight(vol, d.settings.weightUnit))
            val km = w.distanceKm()
            if (km > 0) StatTile("Distance", "${Fmt.dist(km, d.settings.distanceUnit)} ${d.settings.distanceUnit.label}")
            if (w.externalId == null) StatTile("Sets", w.setCount().toString())
            else w.avgHr?.let { StatTile("Avg HR", "$it bpm") }
        }
        Spacer(Modifier.height(10.dp))
        w.exercises.take(4).forEach { we ->
            val ex = lk[we.exerciseId]
            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                ExerciseAvatar(ex, 40.dp)
                Spacer(Modifier.width(12.dp))
                Text("${we.sets.size}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(" × ", color = C.Text2, fontSize = 16.sp)
                Text(ex.name, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (w.exercises.size > 4) {
            val more = w.exercises.size - 4
            Text("+ $more more exercise${if (more > 1) "s" else ""}", color = C.Text2, modifier = Modifier.padding(top = 6.dp, start = 52.dp))
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = C.Text3, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(text, color = C.Text2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
fun SettingRow(title: String, subtitle: String? = null, value: String? = null, icon: ImageVector? = null, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) { Icon(icon, null, tint = C.Text2); Spacer(Modifier.width(16.dp)) }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = C.Text2, fontSize = 13.sp)
        }
        if (value != null) Text(value, color = C.Text2)
        trailing?.invoke()
    }
}
