package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.model.JarvisSettings
import com.example.model.OrbState
import com.example.ui.components.GeminiApiStatusBanner
import com.example.ui.components.JarvisGlassCard
import com.example.ui.components.RoboticHudBackground
import com.example.ui.components.VoiceFlowVisualizer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalJarvisPalette

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CodingStudioScreen(
    settings: JarvisSettings,
    orbState: OrbState,
    audioAmplitude: Float,
    partialTranscript: String,
    codeOutput: String?,
    isBusy: Boolean,
    isAiConfigured: Boolean,
    onBack: () -> Unit,
    onStartVoiceCoding: () -> Unit,
    onGenerateCode: (prompt: String, mode: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val stacks = listOf(
        "Web App (Live)" to "HTML/CSS/JS responsive single-file app",
        "Kotlin / Compose" to "Android Jetpack Compose screen & state",
        "Android Feature" to "Android Kotlin utility / service / intent",
        "Python" to "Clean Python 3 script",
        "HTML / CSS / JS" to "Interactive web UI bundle"
    )
    val modes = listOf("GENERATE", "EDIT", "EXPLAIN", "DEBUG")

    var selectedStack by remember { mutableStateOf(stacks.first().first) }
    var selectedMode by remember { mutableStateOf("GENERATE") }
    var promptText by remember { mutableStateOf("") }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Code Viewer, 1 = Live HTML Preview

    val htmlPreviewCandidate = remember(codeOutput) { extractHtmlBlock(codeOutput) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null && !codeOutput.isNullOrBlank()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(codeOutput.toByteArray(Charsets.UTF_8))
                }
                onShowMessage("Code exported successfully.")
            }.onFailure {
                onShowMessage("Export failed: ${it.localizedMessage}")
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.primary,
        unfocusedBorderColor = palette.glassBorder,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary
    )

    RoboticHudBackground(
        modifier = Modifier
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .align(Alignment.Center)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("coding_studio_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = palette.primary
                        )
                    }
                    Column {
                        Text(
                            text = "AI CODING STUDIO",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.primary
                        )
                        Text(
                            text = "Voice-Driven App & Code Generator • ${settings.aiProvider.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary
                        )
                    }
                }
                FloatingActionButton(
                    onClick = onStartVoiceCoding,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("coding_voice_mic"),
                    shape = CircleShape,
                    containerColor = if (orbState == OrbState.LISTENING) palette.success else palette.primary,
                    contentColor = palette.backgroundDeep
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Speak coding instruction"
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            GeminiApiStatusBanner(
                isKeyConfigured = isAiConfigured,
                providerLabel = settings.aiProvider.displayName
            )

            Spacer(modifier = Modifier.height(8.dp))

            VoiceFlowVisualizer(
                orbState = orbState,
                audioAmplitude = audioAmplitude,
                partialTranscript = partialTranscript,
                activeProviderLabel = "${settings.aiProvider.badge} ${settings.selectedModelId}"
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Stack selector chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                stacks.forEach { (stackName, _) ->
                    val selected = selectedStack == stackName
                    Surface(
                        onClick = { selectedStack = stackName },
                        modifier = Modifier.height(40.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) palette.primary.copy(alpha = 0.24f) else palette.glassSurface,
                        border = BorderStroke(1.dp, if (selected) palette.primary else palette.glassBorder)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stackName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) palette.primary else palette.textPrimary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Mode selector + prompt input
            JarvisGlassCard(chamfered = true, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    modes.forEach { m ->
                        val active = selectedMode == m
                        Surface(
                            onClick = { selectedMode = m },
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) palette.secondary.copy(alpha = 0.25f) else palette.backgroundDeep.copy(alpha = 0.6f),
                            border = BorderStroke(1.dp, if (active) palette.secondary else palette.glassBorder)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = m,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) palette.primary else palette.textSecondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    label = { Text("Describe app or speak (e.g. \"একটা ক্যালকুলেটর অ্যাপের কোডিং করো\")") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coding_studio_prompt_input"),
                    colors = fieldColors
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !isBusy && promptText.isNotBlank(),
                        onClick = {
                            val stackHint = stacks.firstOrNull { it.first == selectedStack }?.second.orEmpty()
                            val combined = if (selectedMode == "EDIT" && !codeOutput.isNullOrBlank()) {
                                "Existing code:\n${codeOutput.take(3500)}\n\nEdit instruction ($stackHint): $promptText"
                            } else {
                                "[$selectedStack - $stackHint] $promptText"
                            }
                            onGenerateCode(combined, selectedMode)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("coding_studio_generate_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.backgroundDeep
                        )
                    ) {
                        Icon(Icons.Rounded.Code, contentDescription = "Generate code")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isBusy) "Generating..." else "Run AI Studio", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onStartVoiceCoding,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = "Voice Code", tint = palette.primary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Speak", color = palette.primary)
                    }
                }

                if (isBusy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.primary,
                        trackColor = palette.backgroundDeep
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Starter chips when output is empty
            if (codeOutput.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Build a neon scientific calculator web app",
                        "Create a Pomodoro focus timer in HTML/CSS/JS",
                        "Write Kotlin Jetpack Compose login card",
                        "Build animated JARVIS portfolio landing page"
                    ).forEach { starter ->
                        OutlinedButton(
                            onClick = {
                                promptText = starter
                                onGenerateCode("[$selectedStack] $starter", "GENERATE")
                            },
                            modifier = Modifier.height(42.dp)
                        ) {
                            Text(starter, color = palette.primary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Output Tab Row + Actions
            TabRow(
                selectedTabIndex = activeTab,
                containerColor = palette.backgroundSurface,
                contentColor = palette.primary
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Code Output") }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Live preview", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (htmlPreviewCandidate != null) "Live Preview ●" else "Live Preview")
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            JarvisGlassCard(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        enabled = !codeOutput.isNullOrBlank(),
                        onClick = {
                            clipboard.setText(AnnotatedString(codeOutput.orEmpty()))
                            onShowMessage("Code copied to clipboard")
                        },
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy code", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        enabled = !codeOutput.isNullOrBlank(),
                        onClick = {
                            val ext = if (htmlPreviewCandidate != null) "jarvis_app.html" else "jarvis_code.txt"
                            exportLauncher.launch(ext)
                        },
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Export code", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (activeTab == 0) {
                    val scrollState = rememberScrollState()
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                    ) {
                        Text(
                            text = codeOutput ?: "Speak a coding command like \"Build a snake game web app\" or \"এই অ্যাপের কোডিং করো\" and JARVIS will write the complete code here.",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (codeOutput != null) palette.textPrimary else palette.textSecondary
                        )
                    }
                } else {
                    if (htmlPreviewCandidate != null) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).also { wv ->
                                    wv.settings.javaScriptEnabled = true
                                    wv.settings.domStorageEnabled = true
                                    wv.webViewClient = WebViewClient()
                                }
                            },
                            update = { webView ->
                                webView.loadDataWithBaseURL(null, htmlPreviewCandidate, "text/html", "UTF-8", null)
                            }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Live preview activates automatically when you generate an HTML/Web App.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun extractHtmlBlock(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val htmlFence = Regex("```(?:html|htm)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE).find(raw)
    val candidate = (htmlFence?.groupValues?.getOrNull(1) ?: raw).trim()
    return if (candidate.contains("<html", ignoreCase = true) ||
        candidate.contains("<!doctype", ignoreCase = true) ||
        (candidate.contains("<body", ignoreCase = true) && candidate.contains("<script", ignoreCase = true))
    ) {
        candidate
    } else null
}
