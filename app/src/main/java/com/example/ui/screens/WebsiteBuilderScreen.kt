package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.model.JarvisSettings
import com.example.model.WebsiteProject
import com.example.ui.components.GeminiApiStatusBanner
import com.example.ui.components.JarvisGlassCard
import com.example.ui.theme.LocalJarvisPalette

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebsiteBuilderScreen(
    settings: JarvisSettings,
    activeProject: WebsiteProject?,
    savedProjects: List<WebsiteProject>,
    isGenerating: Boolean,
    storedOpenRouterKey: String,
    isGeminiConfigured: Boolean = false,
    onBack: () -> Unit,
    onGenerate: (siteType: String, requirements: String) -> Unit,
    onSaveEdits: (html: String, css: String, js: String) -> Unit,
    onSelectProject: (WebsiteProject) -> Unit,
    onSaveOpenRouter: (endpoint: String, model: String, key: String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current

    var siteType by remember { mutableStateOf("AI SaaS Portfolio") }
    var requirements by remember { mutableStateOf("Hero banner, interactive accent switcher, 3 feature cards, and responsive layout.") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0=Preview, 1=HTML, 2=CSS, 3=JS, 4=Provider

    var htmlDraft by remember(activeProject?.id, activeProject?.htmlCode) {
        mutableStateOf(activeProject?.htmlCode.orEmpty())
    }
    var cssDraft by remember(activeProject?.id, activeProject?.cssCode) {
        mutableStateOf(activeProject?.cssCode.orEmpty())
    }
    var jsDraft by remember(activeProject?.id, activeProject?.jsCode) {
        mutableStateOf(activeProject?.jsCode.orEmpty())
    }

    var endpointInput by remember(settings.openRouterEndpoint) { mutableStateOf(settings.openRouterEndpoint) }
    var modelInput by remember(settings.openRouterModel) { mutableStateOf(settings.openRouterModel) }
    var keyInput by remember(storedOpenRouterKey) { mutableStateOf(storedOpenRouterKey) }
    var exportStatus by remember { mutableStateOf<String?>(null) }

    val combinedHtmlDocument = remember(htmlDraft, cssDraft, jsDraft) {
        val bodyHtml = htmlDraft
            .replace("<link rel=\"stylesheet\" href=\"styles.css\" />", "<style>$cssDraft</style>")
            .replace("<script src=\"app.js\"></script>", "<script>$jsDraft</script>")
        if (bodyHtml.contains("<style>")) bodyHtml else "<style>$cssDraft</style>\n$bodyHtml\n<script>$jsDraft</script>"
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(combinedHtmlDocument.toByteArray())
                }
                exportStatus = "Exported bundle successfully via Android Storage Access Framework."
            }.onFailure {
                exportStatus = "Export failed: ${it.localizedMessage}"
            }
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.primary,
        unfocusedBorderColor = palette.glassBorder,
        focusedTextColor = palette.textPrimary,
        unfocusedTextColor = palette.textPrimary
    )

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
                    Text(
                        text = "AI WEBSITE BUILDER",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.primary
                    )
                    Text(
                        text = "Prompt, Preview, Edit, Save & Export Source",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item { GeminiApiStatusBanner(isKeyConfigured = isGeminiConfigured) }

                item {
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "1. What type of website do you need?",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = siteType,
                            onValueChange = { siteType = it },
                            label = { Text("Website Type (e.g., Portfolio, Agency, Store)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("website_type_input"),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = requirements,
                            onValueChange = { requirements = it },
                            label = { Text("Design & Feature Requirements") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("website_req_input"),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = { onGenerate(siteType, requirements) },
                            enabled = !isGenerating,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("generate_website_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.backgroundDeep
                            )
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = palette.backgroundDeep,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Web, contentDescription = "Generate website")
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Generate HTML / CSS / JS")
                            }
                        }
                    }
                }

                if (activeProject != null || htmlDraft.isNotBlank()) {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            TabRow(
                                selectedTabIndex = selectedTab,
                                containerColor = palette.backgroundDeep,
                                contentColor = palette.primary
                            ) {
                                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Preview") })
                                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("HTML") })
                                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("CSS") })
                                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("JS") })
                                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Provider") })
                            }
                            Spacer(modifier = Modifier.height(10.dp))

                            when (selectedTab) {
                                0 -> {
                                    AndroidView(
                                        factory = { ctx ->
                                            WebView(ctx).apply {
                                                this.settings.javaScriptEnabled = true
                                                webViewClient = WebViewClient()
                                            }
                                        },
                                        update = { webView ->
                                            webView.loadDataWithBaseURL(
                                                null,
                                                combinedHtmlDocument,
                                                "text/html",
                                                "UTF-8",
                                                null
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(340.dp)
                                    )
                                }
                                1 -> {
                                    OutlinedTextField(
                                        value = htmlDraft,
                                        onValueChange = { htmlDraft = it },
                                        label = { Text("index.html") },
                                        minLines = 8,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = fieldColors
                                    )
                                }
                                2 -> {
                                    OutlinedTextField(
                                        value = cssDraft,
                                        onValueChange = { cssDraft = it },
                                        label = { Text("styles.css") },
                                        minLines = 8,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = fieldColors
                                    )
                                }
                                3 -> {
                                    OutlinedTextField(
                                        value = jsDraft,
                                        onValueChange = { jsDraft = it },
                                        label = { Text("app.js") },
                                        minLines = 8,
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = fieldColors
                                    )
                                }
                                4 -> {
                                    Text(
                                        text = "Optional OpenRouter-Compatible Provider (Stored in Android Keystore)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = palette.textSecondary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = endpointInput,
                                        onValueChange = { endpointInput = it },
                                        label = { Text("Endpoint URL") },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = fieldColors
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = modelInput,
                                        onValueChange = { modelInput = it },
                                        label = { Text("Model ID") },
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = fieldColors
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    OutlinedTextField(
                                        value = keyInput,
                                        onValueChange = { keyInput = it },
                                        label = { Text("OpenRouter API Key") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = fieldColors
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = { onSaveOpenRouter(endpointInput, modelInput, keyInput) },
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        Text("Save Provider Config")
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onSaveEdits(htmlDraft, cssDraft, jsDraft) },
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = "Save edits", tint = palette.primary)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Edits", color = palette.primary)
                                }
                                Button(
                                    onClick = {
                                        val fileName = "${(activeProject?.name ?: "jarvis_site").replace(" ", "_").lowercase()}.html"
                                        exportLauncher.launch(fileName)
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.secondary,
                                        contentColor = palette.textPrimary
                                    )
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Export HTML")
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export HTML")
                                }
                            }
                            exportStatus?.let {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(it, style = MaterialTheme.typography.labelSmall, color = palette.success)
                            }
                        }
                    }
                }

                if (savedProjects.isNotEmpty()) {
                    item {
                        Text(
                            text = "SAVED PROJECTS",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.primary
                        )
                    }
                    items(savedProjects, key = { it.id }) { proj ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.glassSurface,
                            border = BorderStroke(1.dp, palette.glassBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectProject(proj) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(proj.name, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    Text(proj.siteType, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                }
                                Icon(Icons.Rounded.Code, contentDescription = "Load project", tint = palette.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
