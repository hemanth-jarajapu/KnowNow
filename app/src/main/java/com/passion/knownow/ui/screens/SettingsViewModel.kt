package com.passion.knownow.ui.screens

import android.app.Application
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.passion.knownow.core.security.TokenCipher
import com.passion.knownow.data.ServiceLocator
import com.passion.knownow.ui.theme.ReaderThemeMode
import com.passion.knownow.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val dataStore get() = ServiceLocator.dataStore
    private val themeKey = stringPreferencesKey("theme_mode")
    private val legacyTokenKey = stringPreferencesKey("github_token")
    private val tokenKey = stringPreferencesKey("github_token_v2")
    private val fontScaleKey = stringPreferencesKey("font_scale")
    private val sepiaKey = stringPreferencesKey("sepia")
    private val readerThemeKey = stringPreferencesKey("reader_theme")
    private val dynamicColorKey = stringPreferencesKey("dynamic_color")
    private val meteredKey = stringPreferencesKey("allow_metered_downloads")

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _readerTheme = MutableStateFlow(ReaderThemeMode.PAPER)
    val readerTheme: StateFlow<ReaderThemeMode> = _readerTheme.asStateFlow()

    private val _dynamicColor = MutableStateFlow(true)
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    val gitHubToken: StateFlow<String> = dataStore.data
        .map { prefs -> TokenCipher.decrypt(prefs[tokenKey]).orEmpty() }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val fontScale: StateFlow<Float> = dataStore.data
        .map { it[fontScaleKey]?.toFloatOrNull() ?: 1f }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1f)

    val allowMeteredDownloads: StateFlow<Boolean> = dataStore.data
        .map { it[meteredKey] == "true" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    init {
        // One-time upgrade from the old plaintext preference to Keystore-encrypted storage.
        viewModelScope.launch {
            runCatching {
                val legacy = dataStore.data.first()[legacyTokenKey]
                if (legacy.isNullOrBlank()) return@runCatching
                withContext(Dispatchers.IO) {
                    dataStore.edit { prefs ->
                        val current = prefs[legacyTokenKey]
                        if (!current.isNullOrBlank() && prefs[tokenKey].isNullOrBlank()) {
                            TokenCipher.encrypt(current)?.let { prefs[tokenKey] = it }
                        }
                        prefs.remove(legacyTokenKey)
                    }
                }
            }
        }
        viewModelScope.launch {
            dataStore.data.collect { prefs ->
                _themeMode.value = when (prefs[themeKey]) {
                    "LIGHT" -> ThemeMode.LIGHT
                    "DARK" -> ThemeMode.DARK
                    else -> ThemeMode.SYSTEM
                }
                val storedTheme = prefs[readerThemeKey]
                _readerTheme.value = when {
                    storedTheme != null -> runCatching { ReaderThemeMode.valueOf(storedTheme) }
                        .getOrDefault(ReaderThemeMode.PAPER)
                    prefs[sepiaKey] == "true" -> ReaderThemeMode.SEPIA
                    else -> ReaderThemeMode.PAPER
                }
                _dynamicColor.value = prefs[dynamicColorKey]?.toBooleanStrictOrNull() ?: true
                val token = withContext(Dispatchers.IO) {
                    TokenCipher.decrypt(prefs[tokenKey])
                }.orEmpty()
                ServiceLocator.githubToken = token.takeIf { it.isNotBlank() }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[themeKey] = when (mode) {
                    ThemeMode.LIGHT -> "LIGHT"
                    ThemeMode.DARK -> "DARK"
                    ThemeMode.SYSTEM -> "SYSTEM"
                }
            }
        }
    }

    fun readerThemeOverrideFlow(documentId: Long): kotlinx.coroutines.flow.Flow<ReaderThemeMode?> {
        val key = stringPreferencesKey("reader_theme_override_$documentId")
        return dataStore.data.map { prefs ->
            prefs[key]?.let { runCatching { ReaderThemeMode.valueOf(it) }.getOrNull() }
        }
    }

    fun setReaderThemeOverride(documentId: Long, mode: ReaderThemeMode?) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                val key = stringPreferencesKey("reader_theme_override_$documentId")
                if (mode == null) prefs.remove(key) else prefs[key] = mode.name
            }
        }
    }

    fun setReaderTheme(mode: ReaderThemeMode) {
        _readerTheme.value = mode
        viewModelScope.launch {
            dataStore.edit { prefs -> prefs[readerThemeKey] = mode.name }
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        viewModelScope.launch {
            dataStore.edit { prefs -> prefs[dynamicColorKey] = enabled.toString() }
        }
    }

    fun saveGitHubToken(token: String) {
        val trimmed = token.trim()
        ServiceLocator.githubToken = trimmed.takeIf { it.isNotBlank() }
        viewModelScope.launch {
            val encrypted = if (trimmed.isBlank()) {
                null
            } else {
                withContext(Dispatchers.IO) { TokenCipher.encrypt(trimmed) }
            }
            dataStore.edit { prefs ->
                if (encrypted == null) prefs.remove(tokenKey) else prefs[tokenKey] = encrypted
                prefs.remove(legacyTokenKey)
            }
        }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch {
            dataStore.edit { prefs -> prefs[fontScaleKey] = scale.toString() }
        }
    }

    fun setSepia(enabled: Boolean) {
        setReaderTheme(if (enabled) ReaderThemeMode.SEPIA else ReaderThemeMode.PAPER)
    }

    fun setAllowMeteredDownloads(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.edit { prefs -> prefs[meteredKey] = enabled.toString() }
            runCatching { ServiceLocator.downloadRepository.requeueQueuedForNetworkChange() }
        }
    }

    fun rebuildSearchIndex() {
        viewModelScope.launch {
            val ok = runCatching { ServiceLocator.searchRepository.rebuildIndex() }.isSuccess
            _message.value = if (ok) "Search index rebuilt" else "Couldn't rebuild the search index"
        }
    }

    fun clearReadingHistory() {
        viewModelScope.launch {
            val ok = runCatching { ServiceLocator.studyRepository.clearReadingHistory() }.isSuccess
            _message.value = if (ok) "Reading history cleared" else "Couldn't clear reading history"
        }
    }

    /** Short confirmation for actions that have no visible result of their own. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }
}
