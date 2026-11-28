package com.lilactun.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lilactun.app.model.AppSettings
import com.lilactun.app.model.ConnectionState
import com.lilactun.app.model.Server
import com.lilactun.app.model.Subscription
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.lilacStore: DataStore<Preferences> by preferencesDataStore(name = "lilac_state")

/**
 * Единый источник правды о состоянии: UI, сервис, плитка шторки и виджет
 * читают одни и те же StateFlow, изменения сохраняются в DataStore.
 */
@OptIn(ExperimentalCoroutinesApi::class)
object VpnStateRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val KEY_SERVERS = stringPreferencesKey("servers")
    private val KEY_SUBS = stringPreferencesKey("subscriptions")
    private val KEY_ACTIVE = stringPreferencesKey("active_id")
    private val KEY_SETTINGS = stringPreferencesKey("settings")

    private lateinit var store: DataStore<Preferences>
    private val loaded = CompletableDeferred<Unit>()

    private val _connection = MutableStateFlow(ConnectionState.DISCONNECTED)
    private val _servers = MutableStateFlow<List<Server>>(emptyList())
    private val _subscriptions = MutableStateFlow<List<Subscription>>(emptyList())
    private val _activeId = MutableStateFlow<String?>(null)
    private val _pings = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val _httpPing = MutableStateFlow(-1)
    private val _settings = MutableStateFlow(AppSettings())
    private val _lastError = MutableStateFlow<String?>(null)

    val connection: StateFlow<ConnectionState> = _connection.asStateFlow()
    val servers: StateFlow<List<Server>> = _servers.asStateFlow()
    val subscriptions: StateFlow<List<Subscription>> = _subscriptions.asStateFlow()
    val activeId: StateFlow<String?> = _activeId.asStateFlow()
    /** мс; -1 — таймаут, -2 — не применимо (UDP) */
    val pings: StateFlow<Map<String, Int>> = _pings.asStateFlow()
    val httpPing: StateFlow<Int> = _httpPing.asStateFlow()
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    val activeServerFlow: Flow<Server?> =
        combine(_servers, _activeId) { list, id -> list.firstOrNull { it.id == id } }

    @Synchronized
    fun init(context: Context) {
        if (::store.isInitialized) return
        store = context.applicationContext.lilacStore
        scope.launch {
            val prefs = store.data.first()
            runCatching { prefs[KEY_SERVERS]?.let { _servers.value = json.decodeFromString(ListSerializer(Server.serializer()), it) } }
            runCatching { prefs[KEY_SUBS]?.let { _subscriptions.value = json.decodeFromString(ListSerializer(Subscription.serializer()), it) } }
            runCatching { prefs[KEY_SETTINGS]?.let { _settings.value = json.decodeFromString(AppSettings.serializer(), it) } }
            _activeId.value = prefs[KEY_ACTIVE]
            loaded.complete(Unit)
        }
    }

    suspend fun awaitLoaded() = loaded.await()

    fun activeServer(): Server? = _servers.value.firstOrNull { it.id == _activeId.value }
    fun serverById(id: String): Server? = _servers.value.firstOrNull { it.id == id }

    fun setConnection(state: ConnectionState) {
        _connection.value = state
        if (state != ConnectionState.DISCONNECTED) _lastError.value = null
        if (state != ConnectionState.CONNECTED) _httpPing.value = -1
    }

    fun setError(message: String?) { _lastError.value = message }
    fun setHttpPing(ms: Int) { _httpPing.value = ms }

    fun setActive(id: String?) {
        _activeId.value = id
        persist { p -> if (id == null) p.remove(KEY_ACTIVE) else p[KEY_ACTIVE] = id }
    }

    fun addServers(list: List<Server>) {
        if (list.isEmpty()) return
        _servers.update { it + list }
        if (_activeId.value == null) setActive(list.first().id)
        persistServers()
    }

    fun removeServer(id: String) {
        _servers.update { l -> l.filterNot { it.id == id } }
        _pings.update { it - id }
        if (_activeId.value == id) setActive(_servers.value.firstOrNull()?.id)
        persistServers()
    }

    fun setPing(id: String, ms: Int) { _pings.update { it + (id to ms) } }
    fun clearPings() { _pings.value = emptyMap() }

    fun addSubscription(sub: Subscription) {
        _subscriptions.update { it + sub }
        persistSubscriptions()
    }

    fun updateSubscription(sub: Subscription) {
        _subscriptions.update { l -> l.map { if (it.id == sub.id) sub else it } }
        persistSubscriptions()
    }

    fun removeSubscription(id: String) {
        _subscriptions.update { l -> l.filterNot { it.id == id } }
        _servers.update { l -> l.filterNot { it.subscriptionId == id } }
        if (_servers.value.none { it.id == _activeId.value }) setActive(_servers.value.firstOrNull()?.id)
        persistSubscriptions()
        persistServers()
    }

    fun replaceSubscriptionServers(subId: String, fresh: List<Server>) {
        _servers.update { l -> l.filterNot { it.subscriptionId == subId } + fresh }
        if (_servers.value.none { it.id == _activeId.value }) setActive(_servers.value.firstOrNull()?.id)
        persistServers()
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _settings.update(transform)
        persist { it[KEY_SETTINGS] = json.encodeToString(AppSettings.serializer(), _settings.value) }
    }

    private fun persistServers() = persist {
        it[KEY_SERVERS] = json.encodeToString(ListSerializer(Server.serializer()), _servers.value)
    }

    private fun persistSubscriptions() = persist {
        it[KEY_SUBS] = json.encodeToString(ListSerializer(Subscription.serializer()), _subscriptions.value)
    }

    private fun persist(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        scope.launch {
            loaded.await()
            store.edit { block(it) }
        }
    }
}
