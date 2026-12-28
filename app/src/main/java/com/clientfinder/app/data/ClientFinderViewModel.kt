package com.clientfinder.app.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

class ClientFinderViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = ClientDatabase.get(application).clientDao()
    private val api = ClientFinderApi()
    private val keyStore = SecureApiKeyStore(application)

    val leads = dao.observeLeads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings = dao.observeSettings()
        .filterNotNull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    val draft = dao.observeDraft()
        .filterNotNull()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WebsiteDraft())

    private val _businesses = MutableStateFlow<List<Business>>(emptyList())
    val businesses: StateFlow<List<Business>> = _businesses.asStateFlow()
    private val _working = MutableStateFlow(false)
    val working: StateFlow<Boolean> = _working.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _message = MutableStateFlow("")
    val message: StateFlow<String> = _message.asStateFlow()
    private val _generatedHtml = MutableStateFlow("")
    val generatedHtml: StateFlow<String> = _generatedHtml.asStateFlow()
    private val _apiKeyConfigured = MutableStateFlow(false)
    val apiKeyConfigured: StateFlow<Boolean> = _apiKeyConfigured.asStateFlow()
    private var lastCity = ""
    private var lastCategory = ""
    private var lastWebsiteRequirements = ""
    private var lastWebsiteHtml = ""
    private var lastWebsiteInstruction = ""
    private var currentMessageId: String? = null
    private val pendingMessageSaves = mutableMapOf<String, Job>()

    init {
        viewModelScope.launch {
            try {
                dao.insertSettingsIfMissing(AppSettings())
                _apiKeyConfigured.value = withContext(Dispatchers.IO) { keyStore.read().isNotBlank() }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = "Could not initialize local settings: ${error.message ?: "storage error"}"
            }
        }
    }

    fun find(city: String, category: String) {
        lastCity = city.trim()
        lastCategory = category
        viewModelScope.launch {
            _working.value = true
            _error.value = null
            _businesses.value = emptyList()
            try {
                _businesses.value = withContext(Dispatchers.IO) {
                    api.findBusinesses(lastCity, category)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = error.message ?: "Search failed. Please retry."
            } finally {
                _working.value = false
            }
        }
    }

    fun retrySearch() = find(lastCity, lastCategory)

    suspend fun saveBusiness(business: Business): Boolean = withContext(Dispatchers.IO) {
        dao.insertLead(
            Lead(
                id = "${business.osmType}/${business.osmId}",
                osmType = business.osmType,
                osmId = business.osmId,
                name = business.name,
                address = business.address,
                phone = business.phone,
                category = business.category
            )
        ) != -1L
    }

    fun updateLead(lead: Lead, status: String, notes: String, followUpDate: String) {
        viewModelScope.launch {
            try {
                dao.updateLead(lead.id, status, notes, followUpDate)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = "Could not save lead changes: ${error.message ?: "storage error"}"
            }
        }
    }

    fun updateSettings(settings: AppSettings) {
        viewModelScope.launch {
            try {
                dao.saveSettings(settings)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = "Could not save settings: ${error.message ?: "storage error"}"
            }
        }
    }

    fun saveApiKey(value: String) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { keyStore.write(value.trim()) }
                _apiKeyConfigured.value = value.isNotBlank()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = "Could not secure the API key: ${error.message ?: "keystore error"}"
            }
        }
    }

    fun openMessage(business: Business) {
        val id = "${business.osmType}/${business.osmId}"
        currentMessageId = id
        _message.value = ""
        _error.value = null
        _working.value = true
        viewModelScope.launch {
            var generationStarted = false
            try {
                val savedMessage = withContext(Dispatchers.IO) { dao.getMessageDraft(id)?.message }
                if (!savedMessage.isNullOrBlank()) {
                    if (_message.value.isBlank()) _message.value = savedMessage
                } else if (_message.value.isBlank()) {
                    generationStarted = true
                    generateMessage(business)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = "Could not load the saved message: ${error.message ?: "storage error"}"
            } finally {
                if (!generationStarted) _working.value = false
            }
        }
    }

    fun generateMessage(business: Business) {
        currentMessageId = "${business.osmType}/${business.osmId}"
        _message.value = ""
        viewModelScope.launch {
            _working.value = true
            _error.value = null
            try {
                val currentSettings = settings.value
                val prompt = MessagePrompts.create(business, currentSettings)
                _message.value = withContext(Dispatchers.IO) {
                    api.generateText(keyStore.read(), prompt)
                }
                persistMessageDraft(_message.value)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = error.message ?: "Could not write the message. Please retry."
            } finally {
                _working.value = false
            }
        }
    }

    fun editMessage(value: String) {
        _message.value = value
        persistMessageDraft(value)
    }

    private fun persistMessageDraft(value: String) {
        val id = currentMessageId ?: return
        pendingMessageSaves[id]?.cancel()
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            delay(300)
            try {
                withContext(Dispatchers.IO) { dao.saveMessageDraft(MessageDraft(id, value)) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = "Could not save the message draft: ${error.message ?: "storage error"}"
            } finally {
                if (pendingMessageSaves[id] === coroutineContext[Job]) pendingMessageSaves.remove(id)
            }
        }
        pendingMessageSaves[id] = job
        job.start()
    }

    fun generateWebsite(requirements: String, currentHtml: String = "", instruction: String = "") {
        lastWebsiteRequirements = requirements
        lastWebsiteHtml = currentHtml
        lastWebsiteInstruction = instruction
        viewModelScope.launch {
            _working.value = true
            _error.value = null
            try {
                val prompt = WebsitePrompts.create(requirements, currentHtml, instruction)
                val html = withContext(Dispatchers.IO) {
                    api.generateText(keyStore.read(), prompt)
                }.let(::stripCodeFence)
                _generatedHtml.value = html
                dao.saveDraft(WebsiteDraft(requirements = requirements, html = html))
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = error.message ?: "Could not create the website. Please retry."
            } finally {
                _working.value = false
            }
        }
    }

    fun retryWebsite() = generateWebsite(lastWebsiteRequirements, lastWebsiteHtml, lastWebsiteInstruction)

    fun updateDraft(requirements: String, html: String) {
        _generatedHtml.value = html
        viewModelScope.launch {
            try {
                dao.saveDraft(WebsiteDraft(requirements = requirements, html = html))
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _error.value = "Could not save the website draft: ${error.message ?: "storage error"}"
            }
        }
    }

    fun clearError() {
        _error.value = null
    }
}
