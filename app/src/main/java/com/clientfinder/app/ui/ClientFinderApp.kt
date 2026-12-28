package com.clientfinder.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.clientfinder.app.data.Business
import com.clientfinder.app.data.ClientFinderViewModel
import com.clientfinder.app.data.Lead
import com.clientfinder.app.data.WhatsAppLinks
import kotlinx.coroutines.launch

private enum class Screen(val title: String) {
    FIND("Find Clients"),
    RESULTS("Results"),
    MESSAGE("Write Message"),
    SAVED("Saved Leads"),
    BUILDER("Build Website"),
    SETTINGS("Settings")
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ClientFinderApp(viewModel: ClientFinderViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val leads by viewModel.leads.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val draft by viewModel.draft.collectAsState()
    val businesses by viewModel.businesses.collectAsState()
    val message by viewModel.message.collectAsState()
    val htmlState by viewModel.generatedHtml.collectAsState()
    val error by viewModel.error.collectAsState()
    val working by viewModel.working.collectAsState()
    val apiKeyConfigured by viewModel.apiKeyConfigured.collectAsState()
    var screen by rememberSaveable { mutableStateOf(Screen.FIND.name) }
    var activeBusiness by remember { mutableStateOf<Business?>(null) }
    var activeLead by remember { mutableStateOf<Lead?>(null) }
    var errorDialog by remember { mutableStateOf<String?>(null) }
    val route = Screen.valueOf(screen)

    var pendingDownloadHtml by remember { mutableStateOf("") }
    val downloadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/html")
    ) { uri ->
        if (uri != null) {
            val html = pendingDownloadHtml
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(html.toByteArray(Charsets.UTF_8)) }
                    ?: throw java.io.IOException("Could not open the selected location.")
            }.onFailure { errorDialog = "Could not save the HTML file: ${it.message ?: "unknown error"}" }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(route.title, color = MaterialTheme.colorScheme.primary) }
            )
        },
        bottomBar = {
            NavigationBar {
                listOf(Screen.FIND, Screen.SAVED, Screen.BUILDER, Screen.SETTINGS).forEach { destination ->
                    NavigationBarItem(
                        selected = route == destination,
                        onClick = { screen = destination.name },
                        icon = {
                            Icon(
                                imageVector = when (destination) {
                                    Screen.FIND -> Icons.Default.Search
                                    Screen.SAVED -> Icons.Default.Business
                                    Screen.BUILDER -> Icons.Default.Build
                                    else -> Icons.Default.Settings
                                },
                                contentDescription = destination.title
                            )
                        },
                        label = { Text(destination.title) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 720.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            error?.let { message ->
                ErrorPanel(message, onRetry = {
                    when (route) {
                        Screen.RESULTS -> viewModel.retrySearch()
                        Screen.MESSAGE -> activeBusiness?.let(viewModel::generateMessage)
                        Screen.BUILDER -> viewModel.retryWebsite()
                        else -> viewModel.clearError()
                    }
                }, onDismiss = viewModel::clearError)
            }
            if (working) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator()
                    Text(" Working…", modifier = Modifier.padding(start = 10.dp))
                }
            }
            when (route) {
                Screen.FIND -> FindClientsScreen(
                    onFind = { city, category ->
                        viewModel.find(city, category)
                        screen = Screen.RESULTS.name
                    }
                )
                Screen.RESULTS -> ResultsScreen(
                    businesses = businesses,
                    leads = leads,
                    showEmptyState = !working && error == null,
                    onBack = { screen = Screen.FIND.name },
                    onSave = { business ->
                        scope.launch {
                            try {
                                val inserted = viewModel.saveBusiness(business)
                                if (!inserted) errorDialog = "${business.name} is already in Saved Leads."
                            } catch (failure: Exception) {
                                if (failure is kotlinx.coroutines.CancellationException) throw failure
                                errorDialog = "Could not save this lead: ${failure.message ?: "storage error"}"
                            }
                        }
                    },
                    onMessage = { business ->
                        activeBusiness = business
                        activeLead = null
                        viewModel.openMessage(business)
                        screen = Screen.MESSAGE.name
                    }
                )
                Screen.MESSAGE -> {
                    val business = activeBusiness
                    if (business == null) {
                        Text("Choose a business from Results or Saved Leads to write a message.")
                    } else {
                        MessageScreen(
                            business = business,
                            value = message,
                            working = working,
                            onChange = viewModel::editMessage,
                            onGenerate = { viewModel.generateMessage(business) },
                            onSend = {
                                val link = WhatsAppLinks.create(business.phone, message)
                                if (link != null) {
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                                    } catch (_: ActivityNotFoundException) {
                                        errorDialog = "No app can open this WhatsApp link."
                                    }
                                }
                            },
                            onBack = { screen = if (activeLead == null) Screen.RESULTS.name else Screen.SAVED.name }
                        )
                    }
                }
                Screen.SAVED -> SavedLeadsScreen(
                    leads = leads,
                    onMessage = { lead ->
                        activeLead = lead
                        activeBusiness = lead.toBusiness()
                        viewModel.openMessage(lead.toBusiness())
                        screen = Screen.MESSAGE.name
                    },
                    onUpdate = viewModel::updateLead
                )
                Screen.BUILDER -> WebsiteBuilderScreen(
                    initialRequirements = draft.requirements,
                    initialHtml = if (htmlState.isNotBlank()) htmlState else draft.html,
                    working = working,
                    onGenerate = { requirements -> viewModel.generateWebsite(requirements) },
                    onEdit = { requirements, html, instruction ->
                        viewModel.generateWebsite(requirements, html, instruction)
                    },
                    onHtmlChange = viewModel::updateDraft,
                    onDownload = { filename, requirements, html ->
                        viewModel.updateDraft(requirements, html)
                        pendingDownloadHtml = html
                        downloadLauncher.launch(filename.ifBlank { "client-website.html" })
                    },
                    onShare = { requirements, html ->
                        viewModel.updateDraft(requirements, html)
                        try {
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/html"
                                        putExtra(Intent.EXTRA_SUBJECT, "Website HTML")
                                        putExtra(Intent.EXTRA_TEXT, html)
                                    },
                                    "Share website HTML"
                                )
                            )
                        } catch (_: ActivityNotFoundException) {
                            errorDialog = "No app can share HTML from this device."
                        }
                    }
                )
                Screen.SETTINGS -> SettingsScreen(
                    settings = settings,
                    apiKeyConfigured = apiKeyConfigured,
                    onSave = viewModel::updateSettings,
                    onSaveApiKey = viewModel::saveApiKey
                )
            }
        }
    }

    errorDialog?.let { text ->
        AlertDialog(
            onDismissRequest = { errorDialog = null },
            title = { Text("Notice") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { errorDialog = null }) { Text("OK") } }
        )
    }
}

private fun Lead.toBusiness() = Business(osmType, osmId, name, address, phone, category)
