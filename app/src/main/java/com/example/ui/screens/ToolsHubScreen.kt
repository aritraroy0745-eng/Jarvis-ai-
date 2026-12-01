package com.example.ui.screens

import android.media.AudioManager
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ActionConfirmation
import com.example.model.AiMemoryItem
import com.example.model.CustomCommand
import com.example.model.DeviceTelemetry
import com.example.model.JarvisSettings
import com.example.model.NoteItem
import com.example.model.ReminderItem
import com.example.model.WeatherInfo
import com.example.platform.AppLauncherManager
import com.example.platform.CommandRouter
import com.example.platform.ContactMatch
import com.example.platform.ContactManager
import com.example.platform.InstalledAppInfo
import com.example.platform.PhoneControlManager
import com.example.ui.components.ActionConfirmationDialog
import com.example.ui.components.GeminiApiStatusBanner
import com.example.ui.components.JarvisGlassCard
import com.example.ui.theme.LocalJarvisPalette

@Composable
fun ToolsHubScreen(
    initialTab: Int = 0,
    settings: JarvisSettings,
    telemetry: DeviceTelemetry,
    installedApps: List<InstalledAppInfo>,
    contacts: List<ContactMatch>,
    reminders: List<ReminderItem>,
    notes: List<NoteItem>,
    memories: List<AiMemoryItem>,
    customCommands: List<CustomCommand>,
    weather: WeatherInfo?,
    weatherError: String?,
    codeAssistantOutput: String?,
    isGeminiConfigured: Boolean = false,
    phoneControl: PhoneControlManager,
    contactManager: ContactManager,
    appLauncher: AppLauncherManager,
    onSearchContacts: (String) -> Unit,
    onAddReminder: (String, Long) -> Unit,
    onToggleReminder: (Long, Boolean) -> Unit,
    onDeleteReminder: (Long) -> Unit,
    onSaveNote: (String, String) -> Unit,
    onEditNote: (Long, String, String) -> Unit = { _, _, _ -> },
    onDeleteNote: (Long) -> Unit,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onAddCustomCommand: (String, String, String) -> Unit,
    onDeleteCustomCommand: (Long) -> Unit,
    onFetchWeather: (String) -> Unit,
    onRunCodeAssist: (String, String) -> Unit,
    onSaveEmergencyContact: (String, String) -> Unit,
    onToggleAiMemory: (Boolean) -> Unit,
    onTogglePrivacyMode: (Boolean) -> Unit,
    onClearAllHistory: () -> Unit,
    onWipeVault: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }
    var pendingConfirm by remember { mutableStateOf<ActionConfirmation?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.primary,
        unfocusedBorderColor = palette.glassBorder,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary
    )

    pendingConfirm?.let { conf ->
        ActionConfirmationDialog(
            confirmation = conf,
            onConfirm = {
                when (conf) {
                    is ActionConfirmation.MakeCall -> phoneControl.placeCallOrDial(conf.phoneNumber, conf.simSlot)
                    is ActionConfirmation.SendSms -> phoneControl.composeSms(conf.recipient, conf.message)
                    is ActionConfirmation.SendWhatsApp -> phoneControl.composeWhatsApp(conf.phoneOrQuery, conf.message)
                    is ActionConfirmation.AccessibilityAction -> conf.onConfirm()
                }
                pendingConfirm = null
            },
            onDismiss = { pendingConfirm = null }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(palette.backgroundDeep, palette.backgroundSurface, palette.backgroundDeep)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = palette.primary
                    )
                }
                Column {
                    Text("JARVIS COMMAND DECK", style = MaterialTheme.typography.titleLarge, color = palette.primary)
                    Text("Phone Control, Productivity, Weather, Code & Privacy", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = palette.backgroundSurface,
                contentColor = palette.primary
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Device") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Productivity") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("AI & Privacy") })
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (selectedTab) {
                0 -> DeviceAndPhoneTab(
                    settings = settings,
                    telemetry = telemetry,
                    installedApps = installedApps,
                    contacts = contacts,
                    phoneControl = phoneControl,
                    contactManager = contactManager,
                    appLauncher = appLauncher,
                    fieldColors = fieldColors,
                    onSearchContacts = onSearchContacts,
                    onRequestConfirm = { pendingConfirm = it },
                    onSaveEmergencyContact = onSaveEmergencyContact
                )
                1 -> ProductivityTab(
                    context = context,
                    reminders = reminders,
                    notes = notes,
                    weather = weather,
                    weatherError = weatherError,
                    phoneControl = phoneControl,
                    fieldColors = fieldColors,
                    onAddReminder = onAddReminder,
                    onToggleReminder = onToggleReminder,
                    onDeleteReminder = onDeleteReminder,
                    onSaveNote = onSaveNote,
                    onEditNote = onEditNote,
                    onDeleteNote = onDeleteNote,
                    onFetchWeather = onFetchWeather
                )
                2 -> AiAndPrivacyTab(
                    settings = settings,
                    isGeminiConfigured = isGeminiConfigured,
                    memories = memories,
                    customCommands = customCommands,
                    codeAssistantOutput = codeAssistantOutput,
                    fieldColors = fieldColors,
                    onAddMemory = onAddMemory,
                    onDeleteMemory = onDeleteMemory,
                    onAddCustomCommand = onAddCustomCommand,
                    onDeleteCustomCommand = onDeleteCustomCommand,
                    onRunCodeAssist = onRunCodeAssist,
                    onToggleAiMemory = onToggleAiMemory,
                    onTogglePrivacyMode = onTogglePrivacyMode,
                    onClearAllHistory = onClearAllHistory,
                    onWipeVault = onWipeVault
                )
            }
        }
    }
}

@Composable
private fun DeviceAndPhoneTab(
    settings: JarvisSettings,
    telemetry: DeviceTelemetry,
    installedApps: List<InstalledAppInfo>,
    contacts: List<ContactMatch>,
    phoneControl: PhoneControlManager,
    contactManager: ContactManager,
    appLauncher: AppLauncherManager,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onSearchContacts: (String) -> Unit,
    onRequestConfirm: (ActionConfirmation) -> Unit,
    onSaveEmergencyContact: (String, String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    var torchState by remember { mutableStateOf(phoneControl.isTorchOn) }
    var contactQuery by remember { mutableStateOf("") }
    var dialNumber by remember { mutableStateOf("") }
    var appSearch by remember { mutableStateOf("") }
    var navDest by remember { mutableStateOf("") }
    var emergencyName by remember(settings.emergencyContactName) { mutableStateOf(settings.emergencyContactName) }
    var emergencyNum by remember(settings.emergencyContactNumber) { mutableStateOf(settings.emergencyContactNumber) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Device Dashboard
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("DEVICE TELEMETRY DASHBOARD", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Text("${telemetry.deviceModel} • ${telemetry.androidVersion}", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text("Battery: ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"})", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Text("RAM: ${telemetry.ramUsedGb} / ${telemetry.ramTotalGb} (${telemetry.ramUsedPercent}%)", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Text("Storage Free: ${telemetry.storageFreeGb} (${telemetry.storageUsedPercent}% used)", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Text("Network: ${telemetry.networkLabel}", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
            }
        }

        // Hardware & Media Controls
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("HARDWARE, MEDIA & SETTINGS PANELS", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val next = !torchState
                            if (phoneControl.setFlashlight(next)) torchState = next
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.FlashlightOn, contentDescription = "Flashlight")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (torchState) "Torch: ON" else "Torch: OFF")
                    }
                    OutlinedButton(
                        onClick = { phoneControl.adjustMediaVolume(AudioManager.ADJUST_RAISE) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Vol +") }
                    OutlinedButton(
                        onClick = { phoneControl.adjustMediaVolume(AudioManager.ADJUST_LOWER) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Vol -") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { phoneControl.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Prev") }
                    OutlinedButton(
                        onClick = { phoneControl.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = "Play/Pause")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play/Pause")
                    }
                    OutlinedButton(
                        onClick = { phoneControl.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Next") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { phoneControl.openWifiPanel() }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Wi-Fi") }
                    OutlinedButton(onClick = { phoneControl.openBluetoothSettings() }, modifier = Modifier.weight(1f).height(48.dp)) { Text("BT") }
                    OutlinedButton(onClick = { phoneControl.openLocationSettings() }, modifier = Modifier.weight(1f).height(48.dp)) { Text("GPS") }
                    OutlinedButton(onClick = { phoneControl.openDisplaySettings() }, modifier = Modifier.weight(1f).height(48.dp)) { Text("Display") }
                }
            }
        }

        // Calling, Contacts, SMS & WhatsApp
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("CALLING, CONTACTS & MESSAGING", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = dialNumber,
                    onValueChange = { dialNumber = it },
                    label = { Text("Phone Number or Message Recipient") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = dialNumber.isNotBlank(),
                        onClick = {
                            onRequestConfirm(ActionConfirmation.MakeCall(null, dialNumber, settings.preferredSimSlot))
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Call, contentDescription = "Call")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Call")
                    }
                    OutlinedButton(
                        enabled = dialNumber.isNotBlank(),
                        onClick = { onRequestConfirm(ActionConfirmation.SendSms(dialNumber, "")) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Sms, contentDescription = "SMS")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("SMS")
                    }
                    OutlinedButton(
                        onClick = { phoneControl.composeWhatsApp(dialNumber, "Hello from JARVIS") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("WhatsApp")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = contactQuery,
                        onValueChange = {
                            contactQuery = it
                            onSearchContacts(it)
                        },
                        label = { Text("Search Contacts") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = fieldColors
                    )
                    OutlinedButton(
                        onClick = { contactManager.openCreateContactIntent(contactQuery, dialNumber) },
                        modifier = Modifier.height(54.dp)
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = "Create contact")
                    }
                }
                contacts.take(5).forEach { match ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.backgroundDeep,
                        modifier = Modifier.fillMaxWidth().clickable {
                            onRequestConfirm(ActionConfirmation.MakeCall(match.displayName, match.phoneNumber, settings.preferredSimSlot))
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(match.displayName, color = palette.textPrimary, style = MaterialTheme.typography.titleMedium)
                                Text(match.phoneNumber, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                            Icon(Icons.Rounded.PhoneInTalk, contentDescription = "Call ${match.displayName}", tint = palette.primary)
                        }
                    }
                }
            }
        }

        // Emergency Contact Shortcut
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.error.copy(alpha = 0.5f)) {
                Text("EMERGENCY CONTACT SHORTCUT", style = MaterialTheme.typography.labelMedium, color = palette.error)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emergencyName,
                        onValueChange = { emergencyName = it },
                        label = { Text("Name") },
                        modifier = Modifier.weight(1f),
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        value = emergencyNum,
                        onValueChange = { emergencyNum = it },
                        label = { Text("Number") },
                        modifier = Modifier.weight(1f),
                        colors = fieldColors
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSaveEmergencyContact(emergencyName, emergencyNum) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Save ICE") }
                    Button(
                        enabled = settings.emergencyContactNumber.isNotBlank(),
                        onClick = {
                            onRequestConfirm(
                                ActionConfirmation.MakeCall(
                                    settings.emergencyContactName.ifBlank { "Emergency" },
                                    settings.emergencyContactNumber,
                                    settings.preferredSimSlot
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.error),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Call ICE") }
                }
            }
        }

        // App Launcher & Navigation
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("APP LAUNCHER, MAPS & WEB", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = navDest,
                    onValueChange = { navDest = it },
                    label = { Text("Search Web, YouTube, or Navigate to Place") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        enabled = navDest.isNotBlank(),
                        onClick = { phoneControl.openWebSearch(navDest) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Web search")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Web")
                    }
                    OutlinedButton(
                        enabled = navDest.isNotBlank(),
                        onClick = { phoneControl.openYouTubeSearch(navDest) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("YouTube") }
                    OutlinedButton(
                        enabled = navDest.isNotBlank(),
                        onClick = { phoneControl.openMapNavigation(navDest) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = "Navigate")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Maps")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    label = { Text("Search Installed Apps (${installedApps.size})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors
                )
                val filteredApps = installedApps.filter {
                    appSearch.isBlank() || it.label.contains(appSearch, ignoreCase = true)
                }.take(6)
                filteredApps.forEach { app ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = palette.backgroundDeep,
                        modifier = Modifier.fillMaxWidth().clickable { appLauncher.launchPackage(app.packageName) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(app.label, color = palette.textPrimary)
                            Text("Launch", color = palette.primary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductivityTab(
    context: android.content.Context,
    reminders: List<ReminderItem>,
    notes: List<NoteItem>,
    weather: WeatherInfo?,
    weatherError: String?,
    phoneControl: PhoneControlManager,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onAddReminder: (String, Long) -> Unit,
    onToggleReminder: (Long, Boolean) -> Unit,
    onDeleteReminder: (Long) -> Unit,
    onSaveNote: (String, String) -> Unit,
    onEditNote: (Long, String, String) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onFetchWeather: (String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    var reminderTitle by remember { mutableStateOf("") }
    var reminderMins by remember { mutableStateOf("10") }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var editingNote by remember { mutableStateOf<NoteItem?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editBody by remember { mutableStateOf("") }
    var cityInput by remember { mutableStateOf("New Delhi") }
    var mathInput by remember { mutableStateOf("(25 * 4) + 18") }
    var mathResult by remember { mutableStateOf("118") }
    var convertInput by remember { mutableStateOf("convert 10 km to miles") }
    var convertResult by remember { mutableStateOf("") }
    var clipboardPreview by remember { mutableStateOf("") }
    var pickedFileName by remember { mutableStateOf<String?>(null) }

    editingNote?.let { target ->
        AlertDialog(
            onDismissRequest = { editingNote = null },
            containerColor = palette.backgroundSurface,
            title = { Text("Edit Note", color = palette.primary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        value = editBody,
                        onValueChange = { editBody = it },
                        label = { Text("Content") },
                        minLines = 3,
                        colors = fieldColors
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editBody.isNotBlank()) {
                            onEditNote(target.id, editTitle, editBody)
                        }
                        editingNote = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { editingNote = null }) {
                    Text("Cancel", color = palette.textPrimary)
                }
            }
        )
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val preview = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(300) }
            }.getOrNull()
            pickedFileName = "Selected: ${uri.lastPathSegment ?: uri}\n${preview.orEmpty()}"
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        // Live Weather
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("LIVE WEATHER (OPEN-METEO)", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        label = { Text("City") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = fieldColors
                    )
                    Button(
                        onClick = { onFetchWeather(cityInput) },
                        modifier = Modifier.height(54.dp)
                    ) {
                        Icon(Icons.Rounded.WbSunny, contentDescription = "Fetch weather")
                    }
                }
                weather?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("${it.city}: ${it.temperatureC}°C (${it.condition})", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                    Text("Feels like ${it.feelsLikeC}°C • Humidity ${it.humidityPercent}% • Wind ${it.windKmh} km/h", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                }
                weatherError?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = palette.error)
                }
            }
        }

        // Alarm & Calendar Shortcuts
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("ALARM & CALENDAR INTEGRATION", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { phoneControl.setAlarm(7, 30, "JARVIS Morning Briefing") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Alarm, contentDescription = "Set alarm")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Alarm 07:30")
                    }
                    OutlinedButton(
                        onClick = { phoneControl.openCalendarInsert("JARVIS Scheduled Event") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Event, contentDescription = "Create event")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Event")
                    }
                }
            }
        }

        // WorkManager Reminders
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("REMINDERS (WORKMANAGER)", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reminderTitle,
                        onValueChange = { reminderTitle = it },
                        label = { Text("Reminder") },
                        modifier = Modifier.weight(1f),
                        colors = fieldColors
                    )
                    OutlinedTextField(
                        value = reminderMins,
                        onValueChange = { reminderMins = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Min") },
                        modifier = Modifier.width(78.dp),
                        colors = fieldColors
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onAddReminder(reminderTitle, reminderMins.toLongOrNull() ?: 10L)
                        reminderTitle = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Schedule Reminder") }
                reminders.forEach { rem ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Checkbox(checked = rem.isCompleted, onCheckedChange = { onToggleReminder(rem.id, it) })
                            Text(rem.title, color = palette.textPrimary)
                        }
                        IconButton(onClick = { onDeleteReminder(rem.id) }) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete reminder", tint = palette.error)
                        }
                    }
                }
            }
        }

        // Notes Manager
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("NOTES MANAGER (ROOM)", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = noteTitle, onValueChange = { noteTitle = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = noteBody, onValueChange = { noteBody = it }, label = { Text("Note Content") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (noteBody.isNotBlank()) {
                            onSaveNote(noteTitle, noteBody)
                            noteTitle = ""
                            noteBody = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Save Note") }
                notes.forEach { note ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(shape = RoundedCornerShape(10.dp), color = palette.backgroundDeep, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(note.title, style = MaterialTheme.typography.titleMedium, color = palette.primary)
                                Text(note.body, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            }
                            IconButton(onClick = {
                                editingNote = note
                                editTitle = note.title
                                editBody = note.body
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit note", tint = palette.primary)
                            }
                            IconButton(onClick = { onDeleteNote(note.id) }) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete note", tint = palette.error)
                            }
                        }
                    }
                }
            }
        }

        // Calculator & Unit Converter
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("CALCULATOR & UNIT CONVERTER", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = mathInput, onValueChange = { mathInput = it }, label = { Text("Expression") }, modifier = Modifier.weight(1f), colors = fieldColors)
                    Button(
                        onClick = {
                            mathResult = CommandRouter.evaluateMath(mathInput)?.toString() ?: "Invalid"
                        },
                        modifier = Modifier.height(54.dp)
                    ) { Text("=") }
                }
                Text("Result: $mathResult", style = MaterialTheme.typography.titleMedium, color = palette.success)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = convertInput, onValueChange = { convertInput = it }, label = { Text("e.g. convert 10 km to miles") }, modifier = Modifier.weight(1f), colors = fieldColors)
                    Button(
                        onClick = {
                            convertResult = CommandRouter.tryUnitConversion(convertInput.lowercase()) ?: "Try: convert 5 kg to lbs"
                        },
                        modifier = Modifier.height(54.dp)
                    ) { Text("Go") }
                }
                if (convertResult.isNotBlank()) {
                    Text(convertResult, style = MaterialTheme.typography.titleMedium, color = palette.primary)
                }
            }
        }

        // File Manager (SAF) & Clipboard
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("FILE INSPECTOR (SAF) & CLIPBOARD", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { filePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = "Open document")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Inspect File")
                    }
                    OutlinedButton(
                        onClick = {
                            clipboardPreview = phoneControl.readClipboardText().ifBlank { "Clipboard is empty" }
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Read Clipboard") }
                }
                pickedFileName?.let {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
                if (clipboardPreview.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Clipboard: $clipboardPreview", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun AiAndPrivacyTab(
    settings: JarvisSettings,
    isGeminiConfigured: Boolean,
    memories: List<AiMemoryItem>,
    customCommands: List<CustomCommand>,
    codeAssistantOutput: String?,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onAddCustomCommand: (String, String, String) -> Unit,
    onDeleteCustomCommand: (Long) -> Unit,
    onRunCodeAssist: (String, String) -> Unit,
    onToggleAiMemory: (Boolean) -> Unit,
    onTogglePrivacyMode: (Boolean) -> Unit,
    onClearAllHistory: () -> Unit,
    onWipeVault: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    var memTitle by remember { mutableStateOf("") }
    var memContent by remember { mutableStateOf("") }
    var cmdTrigger by remember { mutableStateOf("") }
    var cmdPayload by remember { mutableStateOf("") }
    var codePrompt by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item { GeminiApiStatusBanner(isKeyConfigured = isGeminiConfigured) }

        // Code Assistant
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("AI CODING ASSISTANT & EXPLAINER", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = codePrompt,
                    onValueChange = { codePrompt = it },
                    label = { Text("Paste code to explain or describe function to generate") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = codePrompt.isNotBlank(),
                        onClick = { onRunCodeAssist(codePrompt, "GENERATE") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Generate") }
                    OutlinedButton(
                        enabled = codePrompt.isNotBlank(),
                        onClick = { onRunCodeAssist(codePrompt, "EXPLAIN") },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Explain") }
                }
                codeAssistantOutput?.let {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                }
            }
        }

        // AI Memory
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("AI PERSONAL MEMORY", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                    Switch(checked = settings.aiMemoryEnabled, onCheckedChange = onToggleAiMemory)
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = memTitle, onValueChange = { memTitle = it }, label = { Text("Memory Key") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = memContent, onValueChange = { memContent = it }, label = { Text("Preference / Context") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        onAddMemory(memTitle, memContent)
                        memTitle = ""
                        memContent = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Save Memory") }
                memories.forEach { m ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(shape = RoundedCornerShape(10.dp), color = palette.backgroundDeep, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.title, color = palette.primary, style = MaterialTheme.typography.titleMedium)
                                Text(m.content, color = palette.textPrimary, style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton(onClick = { onDeleteMemory(m.id) }) {
                                Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete memory", tint = palette.error)
                            }
                        }
                    }
                }
            }
        }

        // Custom Voice Commands
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("CUSTOM VOICE COMMANDS", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = cmdTrigger, onValueChange = { cmdTrigger = it }, label = { Text("Trigger Phrase (e.g. morning routine)") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(value = cmdPayload, onValueChange = { cmdPayload = it }, label = { Text("Spoken Response") }, modifier = Modifier.fillMaxWidth(), colors = fieldColors)
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    enabled = cmdTrigger.isNotBlank() && cmdPayload.isNotBlank(),
                    onClick = {
                        onAddCustomCommand(cmdTrigger, "SPEAK_RESPONSE", cmdPayload)
                        cmdTrigger = ""
                        cmdPayload = ""
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Save Custom Command") }
                customCommands.forEach { cmd ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("\"${cmd.triggerPhrase}\" → ${cmd.actionPayload}", color = palette.textPrimary, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDeleteCustomCommand(cmd.id) }) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = "Delete command", tint = palette.error)
                        }
                    }
                }
            }
        }

        // Privacy Dashboard
        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.error.copy(alpha = 0.45f)) {
                Text("PRIVACY & DATA PROTECTION DASHBOARD", style = MaterialTheme.typography.labelMedium, color = palette.primary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Privacy Mode (Mask Sensitive Data)", color = palette.textPrimary)
                    Switch(checked = settings.privacyMode, onCheckedChange = onTogglePrivacyMode)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onClearAllHistory,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("clear_history_button"),
                        border = BorderStroke(1.dp, palette.error)
                    ) { Text("Clear History & Memory", color = palette.error) }
                    OutlinedButton(
                        onClick = onWipeVault,
                        modifier = Modifier.weight(1f).height(48.dp),
                        border = BorderStroke(1.dp, palette.error)
                    ) { Text("Wipe Keystore Vault", color = palette.error) }
                }
            }
        }
    }
}
