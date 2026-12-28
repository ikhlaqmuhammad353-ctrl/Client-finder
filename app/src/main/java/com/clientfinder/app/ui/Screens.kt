package com.clientfinder.app.ui

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.clientfinder.app.data.AppSettings
import com.clientfinder.app.data.Business
import com.clientfinder.app.data.Lead
import com.clientfinder.app.data.LeadStatus
import com.clientfinder.app.data.MessageLanguage
import com.clientfinder.app.data.WhatsAppLinks

private val categories = listOf(
    "Restaurants & cafes",
    "Beauty & hair",
    "Retail shops",
    "Professional services",
    "Auto services",
    "Hotels & stays"
)

@Composable
fun FindClientsScreen(onFind: (String, String) -> Unit) {
    var city by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(categories.first()) }

    SectionCard("Find local businesses") {
        Text("Search public OpenStreetMap listings. Results only include listings without a website field; that does not prove a business has no website.")
        OutlinedTextField(
            value = city,
            onValueChange = { city = it },
            label = { Text("City or town") },
            placeholder = { Text("e.g. Lahore") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        ChoiceField("Business category", category, categories) { category = it }
        Button(
            onClick = { onFind(city, category) },
            enabled = city.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Find clients") }
        Text("Search uses OpenStreetMap and public Nominatim/Overpass servers. © OpenStreetMap contributors (ODbL). Please use the results respectfully.")
    }
}

@Composable
fun ResultsScreen(
    businesses: List<Business>,
    leads: List<Lead>,
    showEmptyState: Boolean,
    onBack: () -> Unit,
    onSave: (Business) -> Unit,
    onMessage: (Business) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("← Back to search") }
    }
    if (businesses.isEmpty() && showEmptyState) {
        SectionCard("No results") {
            Text("No matching businesses were returned for this search. Try another category or city.")
        }
    } else if (businesses.isNotEmpty()) {
        Text("${businesses.size} businesses listed without a website field")
        Text("Showing at most 100 results for this search.")
        Text("© OpenStreetMap contributors (ODbL)")
        businesses.forEach { business ->
            val isSaved = leads.any { it.id == "${business.osmType}/${business.osmId}" }
            SectionCard(business.name) {
                Text(business.category)
                Text("Address: ${business.address}")
                Text("Phone: ${business.phone ?: "Not listed"}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onSave(business) }, enabled = !isSaved) {
                        Text(if (isSaved) "Saved" else "Save")
                    }
                    Button(onClick = { onMessage(business) }) { Text("Write message") }
                }
            }
        }
    }
}

@Composable
fun MessageScreen(
    business: Business,
    value: String,
    working: Boolean,
    onChange: (String) -> Unit,
    onGenerate: () -> Unit,
    onSend: () -> Unit,
    onBack: () -> Unit
) {
    TextButton(onClick = onBack) { Text("← Back") }
    SectionCard("Message for ${business.name}") {
        Text("Phone: ${business.phone ?: "Not listed"}")
        Text("Confirm the details and edit the message before you choose to open WhatsApp.")
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text("Editable message") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5
        )
        OutlinedButton(onClick = onGenerate, enabled = !working) { Text("Write with Gemini") }
        Button(
            onClick = onSend,
            enabled = business.phone?.isNotBlank() == true && WhatsAppLinks.create(business.phone, value) != null && !working,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Open WhatsApp to send") }
        Text("WhatsApp opens with a draft only. You review and send it yourself. A polite opt-out is included in AI-written messages.")
    }
}

@Composable
fun SavedLeadsScreen(
    leads: List<Lead>,
    onMessage: (Lead) -> Unit,
    onUpdate: (Lead, String, String, String) -> Unit
) {
    if (leads.isEmpty()) {
        SectionCard("No saved leads yet") { Text("Save a business from Results to keep it on this device.") }
    }
    leads.forEach { lead ->
        var status by remember(lead) { mutableStateOf(LeadStatus.entries.firstOrNull { it.name == lead.status } ?: LeadStatus.NEW) }
        var notes by remember(lead) { mutableStateOf(lead.notes) }
        var date by remember(lead) { mutableStateOf(lead.followUpDate) }
        SectionCard(lead.name) {
            Text(lead.address)
            Text("Phone: ${lead.phone ?: "Not listed"}")
            ChoiceField("Status", status.label, LeadStatus.entries.map { it.label }) { label ->
                status = LeadStatus.entries.first { it.label == label }
            }
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = date,
                onValueChange = { date = it },
                label = { Text("Follow-up date (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onUpdate(lead, status.name, notes, date) }) { Text("Save changes") }
                OutlinedButton(onClick = { onMessage(lead) }) { Text("Write message") }
            }
        }
    }
}

@Composable
fun WebsiteBuilderScreen(
    initialRequirements: String,
    initialHtml: String,
    working: Boolean,
    onGenerate: (String) -> Unit,
    onEdit: (String, String, String) -> Unit,
    onHtmlChange: (String, String) -> Unit,
    onDownload: (String, String, String) -> Unit,
    onShare: (String, String) -> Unit
) {
    var requirements by rememberSaveable { mutableStateOf("") }
    var html by rememberSaveable { mutableStateOf("") }
    var instruction by rememberSaveable { mutableStateOf("") }
    var filename by rememberSaveable { mutableStateOf("client-website.html") }

    LaunchedEffect(initialRequirements, initialHtml) {
        if (requirements.isBlank()) requirements = initialRequirements
        if (html.isBlank()) html = initialHtml
    }

    SectionCard("Client requirements") {
        Text("Use only details the client provided. Review generated content before sharing it.")
        OutlinedTextField(
            value = requirements,
            onValueChange = { requirements = it },
            label = { Text("Business, services, style, contact details…") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 5
        )
        Button(onClick = { onGenerate(requirements) }, enabled = !working, modifier = Modifier.fillMaxWidth()) {
            Text("Generate single-file HTML")
        }
    }
    if (html.isNotBlank()) {
        SectionCard("Live preview") {
            AndroidView(
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = WebViewClient()
                    }
                },
                update = { it.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null) },
                modifier = Modifier.fillMaxWidth().height(440.dp)
            )
        }
        SectionCard("Edit and export") {
            OutlinedTextField(
                value = instruction,
                onValueChange = { instruction = it },
                label = { Text("Edit by instruction") },
                placeholder = { Text("e.g. Use larger headings and warmer colors") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
            Button(
                onClick = {
                    onEdit(requirements, html, instruction)
                    instruction = ""
                },
                enabled = instruction.isNotBlank() && !working,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Apply edit with Gemini") }
            OutlinedTextField(
                value = html,
                onValueChange = { html = it },
                label = { Text("HTML source (editable)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 8
            )
            OutlinedTextField(
                value = filename,
                onValueChange = { filename = it },
                label = { Text("Download filename") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = { onHtmlChange(requirements, html) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save edits") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onDownload(filename, requirements, html) }, modifier = Modifier.weight(1f)) {
                    Text("Download HTML")
                }
                OutlinedButton(onClick = { onShare(requirements, html) }, modifier = Modifier.weight(1f)) {
                    Text("Share HTML")
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    apiKeyConfigured: Boolean,
    onSave: (AppSettings) -> Unit,
    onSaveApiKey: (String) -> Unit
) {
    var name by remember(settings) { mutableStateOf(settings.userName) }
    var price by remember(settings) { mutableStateOf(settings.price) }
    var language by remember(settings) {
        mutableStateOf(MessageLanguage.entries.firstOrNull { it.name == settings.language } ?: MessageLanguage.ENGLISH)
    }
    var apiKey by rememberSaveable { mutableStateOf("") }

    SectionCard("Your details") {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Your name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = price,
            onValueChange = { price = it },
            label = { Text("Starting price (optional)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        ChoiceField("Message language", language.label, MessageLanguage.entries.map { it.label }) { label ->
            language = MessageLanguage.entries.first { it.label == label }
        }
        Button(
            onClick = { onSave(AppSettings(userName = name.trim(), price = price.trim(), language = language.name)) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save settings") }
    }
    SectionCard("Gemini API key") {
        Text(if (apiKeyConfigured) "An API key is stored encrypted on this device." else "No API key stored yet.")
        Text("Create a key in Google AI Studio and enter it here. It is encrypted with Android Keystore and is not included in the app. Google may apply free-tier quotas and terms.")
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text("Paste API key") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(
            onClick = {
                onSaveApiKey(apiKey)
                apiKey = ""
            },
            enabled = apiKey.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Save API key securely") }
        if (apiKeyConfigured) {
            TextButton(onClick = { onSaveApiKey("") }) { Text("Remove saved API key") }
        }
        Text("Firebase is not required: this app stores data locally and calls the Gemini API directly. Never share your API key.")
    }
    SectionCard("Data sources") {
        Text("Business listings: OpenStreetMap. City lookup: public Nominatim. Nearby listings: Overpass API with a backup server. Internet connection is required for searches and Gemini.")
    }
}

@Composable
fun ErrorPanel(message: String, onRetry: () -> Unit, onDismiss: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRetry) { Text("Retry") }
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            HorizontalDivider()
            content()
        }
    }
}

@Composable
private fun ChoiceField(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by rememberSaveable(label) { mutableStateOf(false) }
    Box {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            label = { Text(label) },
            readOnly = true,
            modifier = Modifier.fillMaxWidth().clickable { expanded = true },
            trailingIcon = {
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Choose $label")
                }
            }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
