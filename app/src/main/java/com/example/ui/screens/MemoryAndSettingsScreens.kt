package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BipPersonality
import com.example.data.model.MemoryCategory
import com.example.data.model.MemoryItem
import com.example.data.model.TaskReminder
import com.example.data.model.UiState
import com.example.data.model.UserSettings
import com.example.data.model.WakeWordMode
import com.example.device.PermissionStatusSnapshot
import com.example.service.CapturedNotification
import com.example.service.NotificationBridge
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CoralError
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MidnightElevated
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.NeonLavender
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.PlasmaPurple
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.voice.BipVoiceOption
import com.example.voice.SUPPORTED_BIP_LANGUAGES
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryManagementScreen(
    memoriesState: UiState<List<MemoryItem>>,
    tasksState: UiState<List<TaskReminder>>,
    onAddMemory: (MemoryCategory, String, Boolean) -> Unit,
    onUpdateMemory: (MemoryItem, MemoryCategory, String, Boolean) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onAddTask: (String, String, Int?) -> Unit,
    onToggleTask: (TaskReminder) -> Unit,
    onDeleteTask: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedCategory by remember { mutableStateOf<MemoryCategory?>(null) }
    var editingMemory by remember { mutableStateOf<MemoryItem?>(null) }
    var showAddMemoryDialog by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianBlack, DeepSpace, ObsidianBlack)))
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
        ) {
            Column {
                Text("Memory & Tasks", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text("View, edit, and manage what BIP remembers", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Button(
                onClick = { if (selectedTab == 0) showAddMemoryDialog = true else showAddTaskDialog = true },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("add_memory_or_task_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (selectedTab == 0) "Add Memory" else "Add Task", fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = MidnightSurface,
            contentColor = ElectricBlue,
            modifier = Modifier
                .widthIn(max = 820.dp)
                .fillMaxWidth()
        ) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Personal Memory") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Reminders & Tasks") })
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedTab == 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .widthIn(max = 820.dp)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlue,
                        selectedLabelColor = ObsidianBlack
                    )
                )
                MemoryCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PlasmaPurple,
                            selectedLabelColor = TextPrimary
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            when (memoriesState) {
                UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricBlue)
                }
                is UiState.Error -> Text(memoriesState.message, color = CoralError)
                is UiState.Success -> {
                    val list = memoriesState.data
                        .filter { selectedCategory == null || it.categoryEnum() == selectedCategory }
                        .sortedByDescending { it.pinned }
                    if (list.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Filled.Psychology, contentDescription = null, tint = TextMuted, modifier = Modifier.size(44.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("No saved memories yet", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("Ask BIP to remember preferences, routines, or notes.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .widthIn(max = 820.dp)
                                .fillMaxWidth()
                        ) {
                            items(list, key = { it.id }) { mem ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                                    border = BorderStroke(1.dp, if (mem.pinned) PlasmaPurple else BorderHairline),
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Surface(
                                                    color = PlasmaPurple.copy(alpha = 0.2f),
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(
                                                        text = mem.categoryEnum().label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = NeonLavender,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                                if (mem.pinned) {
                                                    Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = ElectricBlue, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(mem.content, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                                        }
                                        IconButton(onClick = { editingMemory = mem }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "Edit memory", tint = ElectricBlue)
                                        }
                                        IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete memory", tint = TextMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (tasksState) {
                UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ElectricBlue)
                }
                is UiState.Error -> Text(tasksState.message, color = CoralError)
                is UiState.Success -> {
                    val tasks = tasksState.data
                    val fmt = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }
                    if (tasks.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No reminders or tasks yet.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .widthIn(max = 820.dp)
                                .fillMaxWidth()
                        ) {
                            items(tasks, key = { it.id }) { task ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                                    border = BorderStroke(1.dp, BorderHairline),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Checkbox(
                                            checked = task.completed,
                                            onCheckedChange = { onToggleTask(task) }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(task.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                            if (task.notes.isNotBlank()) {
                                                Text(task.notes, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                            }
                                            task.dueEpochMs?.let { due ->
                                                Text(
                                                    text = "Due ${fmt.format(Date(due))}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ElectricBlue
                                                )
                                            }
                                        }
                                        IconButton(onClick = { onDeleteTask(task.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete reminder", tint = TextMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddMemoryDialog || editingMemory != null) {
        val current = editingMemory
        var category by remember(current) { mutableStateOf(current?.categoryEnum() ?: MemoryCategory.NOTE) }
        var content by remember(current) { mutableStateOf(current?.content.orEmpty()) }
        var pinned by remember(current) { mutableStateOf(current?.pinned ?: false) }

        AlertDialog(
            onDismissRequest = {
                showAddMemoryDialog = false
                editingMemory = null
            },
            title = { Text(if (current == null) "Add Personal Memory" else "Edit Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        MemoryCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("What should BIP remember?") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = pinned, onCheckedChange = { pinned = it })
                        Text("Pin to top of AI context")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (content.isNotBlank()) {
                            if (current == null) onAddMemory(category, content, pinned)
                            else onUpdateMemory(current, category, content, pinned)
                            showAddMemoryDialog = false
                            editingMemory = null
                        }
                    }
                ) {
                    Text("Save", color = ElectricBlue)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddMemoryDialog = false
                    editingMemory = null
                }) { Text("Cancel") }
            }
        )
    }

    if (showAddTaskDialog) {
        var title by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }
        var delayMins by remember { mutableStateOf("15") }

        AlertDialog(
            onDismissRequest = { showAddTaskDialog = false },
            title = { Text("Add Reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Reminder title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = delayMins,
                        onValueChange = { delayMins = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Notify in minutes (blank for no alert)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (title.isNotBlank()) {
                        onAddTask(title, notes, delayMins.toIntOrNull())
                        showAddTaskDialog = false
                    }
                }) { Text("Save", color = ElectricBlue) }
            },
            dismissButton = {
                TextButton(onClick = { showAddTaskDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun SettingsScreen(
    settings: UserSettings,
    userEmail: String,
    availableVoices: List<BipVoiceOption>,
    wakeServiceRunning: Boolean,
    isDefaultAssistant: Boolean,
    onUpdateSettings: (UserSettings) -> Unit,
    onPreviewVoice: (UserSettings) -> Unit,
    onSetDefaultAssistant: () -> Unit,
    onOpenPermissions: () -> Unit,
    onClearHistory: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var rate by remember(settings.speechRate) { mutableFloatStateOf(settings.speechRate.toFloat()) }
    var pitch by remember(settings.speechPitch) { mutableFloatStateOf(settings.speechPitch.toFloat()) }
    var customInstr by remember(settings.customInstructions) { mutableStateOf(settings.customInstructions) }
    var showClearDialog by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianBlack, DeepSpace, ObsidianBlack)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxWidth()
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)

            // Account card
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, BorderHairline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(settings.displayName.ifBlank { "Google Account" }, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(userEmail.ifBlank { "Signed in" }, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        border = BorderStroke(1.dp, CoralError.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sign Out")
                    }
                }
            }

            // Default Digital Assistant Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(
                    1.dp,
                    if (isDefaultAssistant) EmeraldSuccess.copy(alpha = 0.5f) else ElectricBlue.copy(alpha = 0.45f)
                ),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Default Digital Assistant", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = if (isDefaultAssistant) "Active Default" else "Not Default",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDefaultAssistant) EmeraldSuccess else AmberWarning
                        )
                    }
                    Text(
                        text = if (isDefaultAssistant) {
                            "BIP is your device's default digital assistant for power/home assist shortcuts."
                        } else {
                            "Make BIP your default Android assistant so system assist gestures launch BIP directly."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = onSetDefaultAssistant,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isDefaultAssistant) MidnightElevated else ElectricBlue,
                            contentColor = if (isDefaultAssistant) EmeraldSuccess else ObsidianBlack
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_default_assistant_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isDefaultAssistant) "Manage Default Assistant" else "Set BIP as Default Assistant",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Wake Word Mode
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, BorderHairline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("\"Hey BIP\" Wake Word", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(
                            text = if (wakeServiceRunning) "Service Active" else settings.wakeWordEnum().label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (wakeServiceRunning) EmeraldSuccess else ElectricBlue
                        )
                    }
                    WakeWordMode.entries.forEach { mode ->
                        val selected = settings.wakeWordEnum() == mode
                        Surface(
                            color = if (selected) ElectricBlue.copy(alpha = 0.14f) else MidnightElevated,
                            border = BorderStroke(1.dp, if (selected) ElectricBlue else BorderHairline),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateSettings(settings.copy(wakeWordMode = mode.name)) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(mode.label, style = MaterialTheme.typography.titleMedium, color = if (selected) ElectricBlue else TextPrimary)
                                Text(mode.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            // Personality
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, BorderHairline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                    Text("AI Personality", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        BipPersonality.entries.forEach { p ->
                            FilterChip(
                                selected = settings.personalityEnum() == p,
                                onClick = { onUpdateSettings(settings.copy(personality = p.name)) },
                                label = { Text(p.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PlasmaPurple,
                                    selectedLabelColor = TextPrimary
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customInstr,
                        onValueChange = { customInstr = it },
                        label = { Text("Custom instructions for BIP") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onUpdateSettings(settings.copy(customInstructions = customInstr)) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = ObsidianBlack)
                    ) {
                        Text("Save Instructions", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Language & Voice
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, BorderHairline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Language & AI Voice", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        AssistChip(
                            onClick = { onPreviewVoice(settings.copy(speechRate = rate.toDouble(), speechPitch = pitch.toDouble())) },
                            label = { Text("Test Voice") },
                            leadingIcon = { Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            colors = AssistChipDefaults.assistChipColors(labelColor = ElectricBlue, leadingIconContentColor = ElectricBlue)
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        SUPPORTED_BIP_LANGUAGES.forEach { lang ->
                            FilterChip(
                                selected = settings.preferredLanguage == lang.code,
                                onClick = { onUpdateSettings(settings.copy(preferredLanguage = lang.code, selectedVoiceName = "")) },
                                label = { Text(lang.label) }
                            )
                        }
                    }

                    if (availableVoices.isNotEmpty()) {
                        Text("Device TTS Voices (${availableVoices.size})", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            availableVoices.forEach { v ->
                                FilterChip(
                                    selected = settings.selectedVoiceName == v.name,
                                    onClick = { onUpdateSettings(settings.copy(selectedVoiceName = v.name)) },
                                    label = { Text(v.label) }
                                )
                            }
                        }
                    }

                    Text("Speech Rate: ${"%.2f".format(rate)}x", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Slider(
                        value = rate,
                        onValueChange = { rate = it },
                        onValueChangeFinished = { onUpdateSettings(settings.copy(speechRate = rate.toDouble())) },
                        valueRange = 0.6f..1.6f,
                        colors = SliderDefaults.colors(thumbColor = ElectricBlue, activeTrackColor = ElectricBlue)
                    )

                    Text("Voice Pitch: ${"%.2f".format(pitch)}x", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Slider(
                        value = pitch,
                        onValueChange = { pitch = it },
                        onValueChangeFinished = { onUpdateSettings(settings.copy(speechPitch = pitch.toDouble())) },
                        valueRange = 0.7f..1.4f,
                        colors = SliderDefaults.colors(thumbColor = PlasmaPurple, activeTrackColor = PlasmaPurple)
                    )
                }
            }

            // Notifications & Management
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, BorderHairline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reminder Notifications", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text("Alert when scheduled BIP reminders trigger", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        Switch(
                            checked = settings.notificationsEnabled,
                            onCheckedChange = { onUpdateSettings(settings.copy(notificationsEnabled = it)) }
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenPermissions,
                        border = BorderStroke(1.dp, BorderHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_permissions_button")
                    ) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = ElectricBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Permissions & Device Integrations")
                    }
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        border = BorderStroke(1.dp, CoralError.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_clear_history_button")
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete All Conversation History")
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Delete all history?") },
            text = { Text("This removes every conversation thread and message from your cloud account.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearDialog = false
                    onClearHistory()
                }) { Text("Delete", color = CoralError) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun PermissionsSetupScreen(
    permissions: PermissionStatusSnapshot,
    capturedNotifications: List<CapturedNotification>,
    onPermissionsUpdated: () -> Unit,
    onSetDefaultAssistant: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onPermissionsUpdated()
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onPermissionsUpdated()
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        onPermissionsUpdated()
    }
    val calendarLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        onPermissionsUpdated()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ObsidianBlack, DeepSpace, ObsidianBlack)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text("Permissions & Setup", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                    Text("Grant only the capabilities you want BIP to use", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                TextButton(onClick = onBack, modifier = Modifier.testTag("permissions_done_button")) {
                    Text("Done", color = ElectricBlue)
                }
            }

            PermissionItemCard(
                title = "Default Digital Assistant",
                description = "Makes BIP your system-wide assistant when holding Power/Home or swiping from a corner.",
                granted = permissions.isDefaultAssistant,
                actionLabel = if (permissions.isDefaultAssistant) "Default" else "Set Default",
                onAction = onSetDefaultAssistant
            )

            PermissionItemCard(
                title = "Microphone (Voice & Hey BIP)",
                description = "Required for speech-to-text conversations and wake-phrase listening.",
                granted = permissions.microphone,
                onAction = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
            )

            PermissionItemCard(
                title = "Notifications",
                description = "Shows the background wake-word indicator and timed BIP reminders.",
                granted = permissions.notifications,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onOpenAppSettings()
                    }
                }
            )

            PermissionItemCard(
                title = "Coarse Location",
                description = "Used only when you ask BIP for local weather or your current location.",
                granted = permissions.location,
                onAction = { locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
            )

            PermissionItemCard(
                title = "Device Calendar",
                description = "Lets BIP read your upcoming schedule and create events after confirmation.",
                granted = permissions.readCalendar && permissions.writeCalendar,
                onAction = {
                    calendarLauncher.launch(
                        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                    )
                }
            )

            PermissionItemCard(
                title = "Notification Reader Access",
                description = "Allows BIP to summarize incoming notifications when you ask.",
                granted = permissions.notificationListener,
                actionLabel = if (permissions.notificationListener) "Configured" else "Open Settings",
                onAction = { NotificationBridge.openNotificationSettings(context) }
            )

            PermissionItemCard(
                title = "Unrestricted Battery Usage",
                description = "Optional: helps keep background \"Hey BIP\" service alive reliably.",
                granted = permissions.ignoringBatteryOptimizations,
                actionLabel = if (permissions.ignoringBatteryOptimizations) "Unrestricted" else "Battery Settings",
                onAction = onOpenBatterySettings
            )

            if (permissions.notificationListener) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, BorderHairline),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Notifications, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Live Captured Notifications (${capturedNotifications.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        if (capturedNotifications.isEmpty()) {
                            Text("No active notifications right now.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            capturedNotifications.take(4).forEach { n ->
                                Text("• [${n.appName}] ${n.title}: ${n.text}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionItemCard(
    title: String,
    description: String,
    granted: Boolean,
    actionLabel: String = if (granted) "Granted" else "Grant",
    onAction: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, if (granted) EmeraldSuccess.copy(alpha = 0.45f) else BorderHairline),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (granted) EmeraldSuccess else AmberWarning,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onAction,
                border = BorderStroke(1.dp, if (granted) EmeraldSuccess.copy(alpha = 0.5f) else ElectricBlue),
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(actionLabel, color = if (granted) EmeraldSuccess else ElectricBlue)
            }
        }
    }
}
