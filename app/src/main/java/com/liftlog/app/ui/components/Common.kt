package com.liftlog.app.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.EmojiEvents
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
            .clip(RoundedCornerShape(14.dp))
            .background(C.Surface)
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

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color = C.Accent, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(48.dp), shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, textColor: Color = C.Text, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = modifier.height(48.dp), shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.Surface2, contentColor = textColor),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, fontWeight = FontWeight.Medium, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val sel = o == selected
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (sel) C.Accent else C.Surface2)
                    .clickable { onSelect(o) }.padding(horizontal = 14.dp, vertical = 7.dp)
            ) { Text(label(o), color = if (sel) Color.White else C.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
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
@Composable
fun WorkoutCard(w: Workout, d: AppData, onClick: () -> Unit) {
    val lk = d.lookup()
    val prs = remember(w.id, d.workouts.size) { workoutPrs(w, d.workouts, lk).size }
    Panel(onClick = onClick) {
        Text(w.name, style = MaterialTheme.typography.titleMedium)
        Text(Fmt.relative(w.startMs) + " · " + Fmt.time(w.startMs), color = C.Text2, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Row {
            StatCol("Time", Fmt.duration(w.durationMs), Modifier.weight(1f))
            StatCol("Volume", Fmt.bigWeight(w.volumeKg(lk), d.settings.weightUnit), Modifier.weight(1.3f))
            StatCol("Records", prs.toString(), Modifier.weight(1f), icon = if (prs > 0) Icons.Default.EmojiEvents else null)
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp), color = C.Surface2)
        w.exercises.take(3).forEach { we ->
            val ex = lk[we.exerciseId]
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ExerciseAvatar(ex, 36.dp)
                Spacer(Modifier.width(12.dp))
                Text("${we.sets.size} sets ${ex.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (w.exercises.size > 3) {
            val more = w.exercises.size - 3
            Text("See $more more exercise${if (more > 1) "s" else ""}", color = C.Text2, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
