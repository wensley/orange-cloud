package jiamin.chen.orangecloud.ui.alerting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import jiamin.chen.orangecloud.core.auth.AuthRepository
import jiamin.chen.orangecloud.core.auth.Scopes
import jiamin.chen.orangecloud.core.network.ApiError
import jiamin.chen.orangecloud.core.push.PushRepository
import jiamin.chen.orangecloud.data.model.CFAlertPolicy
import jiamin.chen.orangecloud.data.model.CFAvailableAlert
import jiamin.chen.orangecloud.data.model.CFPagesProject
import jiamin.chen.orangecloud.data.repository.AccountStore
import jiamin.chen.orangecloud.data.repository.AlertingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AlertGroup(val category: String, val alerts: List<CFAvailableAlert>)

data class AlertingUiState(
    val isLoading: Boolean = false,
    val missingScope: Boolean = false,
    val noEndpoint: Boolean = false,
    val error: Boolean = false,
    val groups: List<AlertGroup> = emptyList(),
    val enabledTypes: Set<String> = emptySet(),
    val busyType: String? = null,
    /** 开关失败时的人话提示（如 17103）；null 表示无提示。 */
    val errorMessage: String? = null,
    /** Pages 筛选弹层：非 null 时显示。 */
    val pagesFilterAlert: CFAvailableAlert? = null,
    val pagesProjects: List<CFPagesProject> = emptyList(),
    val selectedProjectIds: Set<String> = emptySet(),
    val selectedEnvironments: Set<String> = emptySet(),
    val selectedEvents: Set<String> = emptySet(),
) {
    companion object {
        /** pages_event_alert 的筛选枚举（Cloudflare 固定值，2026-12-03 经 API 实测建策略 201 成功）。 */
        val pagesEnvironments = listOf("ENVIRONMENT_PRODUCTION", "ENVIRONMENT_PREVIEW")
        val pagesEvents = listOf("EVENT_DEPLOYMENT_STARTED", "EVENT_DEPLOYMENT_FAILED", "EVENT_DEPLOYMENT_SUCCESS")
    }
}

@HiltViewModel
class CFAlertingViewModel @Inject constructor(
    private val accountStore: AccountStore,
    private val repository: AlertingRepository,
    private val pushRepository: PushRepository,
    authRepository: AuthRepository,
) : ViewModel() {

    private val hasScope = authRepository.hasScope(Scopes.NOTIFICATIONS_READ)
    private var endpoint: String? = null
    private var pushWebhookId: String? = null
    private var ourWebhookIds: Set<String> = emptySet()
    private var accountId: String? = null

    private val _uiState = MutableStateFlow(AlertingUiState(missingScope = !hasScope, isLoading = hasScope))
    val uiState = _uiState.asStateFlow()

    init {
        if (hasScope) load()
    }

    fun load() {
        if (!hasScope) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = false, noEndpoint = false) }
            val ep = pushRepository.endpoint()
            if (ep == null) {
                _uiState.update { it.copy(isLoading = false, noEndpoint = true) }
                return@launch
            }
            endpoint = ep
            try {
                accountStore.ensureLoaded()
                val acc = accountStore.selectedAccountId.value ?: run {
                    _uiState.update { it.copy(isLoading = false, error = true) }
                    return@launch
                }
                accountId = acc
                val available = repository.availableAlerts(acc)
                val hooks = repository.webhooks(acc)
                val policies = repository.policies(acc)
                // Cloudflare 返回的投递目标 URL 是打码的（只剩域名 + /...），按 URL 精确匹配
                // 永远找不到目标，开关状态就永远全灭，还会每次重复建目标。
                // 改为以策略为准：本 App 创建的 "OC: ..." 策略所指的 webhook 就是推送目标；
                // 没有这类策略时，再按名字 "Orange Cloud Push" 找目标。
                val ocPolicies = policies.filter { (it.name ?: "").startsWith("OC: ") }
                ourWebhookIds = ocPolicies.flatMap { p -> p.mechanisms?.webhooks?.map { it.id } ?: emptyList() }.toSet()
                pushWebhookId = ocPolicies.firstNotNullOfOrNull { p -> p.mechanisms?.webhooks?.firstOrNull()?.id }
                    ?: hooks.firstOrNull { it.name == "Orange Cloud Push" }?.id
                pushWebhookId?.let { ourWebhookIds = ourWebhookIds + it }
                val groups = available.entries.map { AlertGroup(it.key, it.value) }.sortedBy { it.category }
                _uiState.update {
                    it.copy(isLoading = false, groups = groups, enabledTypes = enabledTypesOf(policies))
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = true) }
            }
        }
    }

    fun toggle(alert: CFAvailableAlert) {
        val acc = accountId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busyType = alert.type, error = false, errorMessage = null) }
            try {
                val current = repository.policies(acc)
                val existing = current.firstOrNull { p ->
                    p.alertType == alert.type && (p.name ?: "").startsWith("OC: ") &&
                        p.mechanisms?.webhooks?.any { ourWebhookIds.contains(it.id) } == true
                }
                if (existing != null) {
                    repository.deletePolicy(acc, existing.id)
                } else {
                    // 需要必填筛选的告警不能直接建策略（filters 传空会报 17103）：
                    // Pages 弹筛选框让用户选，其他类型 App 内暂不支持。
                    if (alert.requiresFilters) {
                        _uiState.update { it.copy(busyType = null) }
                        if (alert.type == "pages_event_alert") {
                            openPagesFilter(alert)
                        } else {
                            _uiState.update {
                                it.copy(errorMessage = "「${alert.label}」需要在 Cloudflare 控制台里选择筛选条件，App 内暂不支持开启。")
                            }
                        }
                        return@launch
                    }
                    val webhookId = pushWebhookId
                        ?: repository.createWebhook(acc, "Orange Cloud Push", cfWebhookUrl()).also { pushWebhookId = it }
                    repository.createPolicy(acc, "OC: ${alert.label}", alert.type, webhookId)
                }
                val updated = repository.policies(acc)
                _uiState.update { it.copy(busyType = null, enabledTypes = enabledTypesOf(updated)) }
            } catch (e: Exception) {
                _uiState.update { it.copy(busyType = null, errorMessage = friendlyError(e, alert.label)) }
            }
        }
    }

    /** 打开 Pages 筛选框：拉取账号的 Pages 项目，默认全选（全部项目 / 两种环境 / 三种事件）。 */
    private suspend fun openPagesFilter(alert: CFAvailableAlert) {
        val acc = accountId ?: return
        try {
            val projects = if (_uiState.value.pagesProjects.isEmpty()) {
                repository.pagesProjects(acc)
            } else {
                _uiState.value.pagesProjects
            }
            _uiState.update {
                it.copy(
                    pagesFilterAlert = alert,
                    pagesProjects = projects,
                    selectedProjectIds = projects.map { p -> p.id }.toSet(),
                    selectedEnvironments = AlertingUiState.pagesEnvironments.toSet(),
                    selectedEvents = AlertingUiState.pagesEvents.toSet(),
                )
            }
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = friendlyError(e, alert.label)) }
        }
    }

    /** 按筛选框里的选择创建 Pages 告警策略。 */
    fun confirmPagesFilter() {
        val alert = _uiState.value.pagesFilterAlert ?: return
        val acc = accountId ?: return
        val state = _uiState.value
        if (state.selectedProjectIds.isEmpty() || state.selectedEnvironments.isEmpty() || state.selectedEvents.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(busyType = alert.type, errorMessage = null) }
            try {
                val webhookId = pushWebhookId
                    ?: repository.createWebhook(acc, "Orange Cloud Push", cfWebhookUrl()).also { pushWebhookId = it }
                repository.createPolicy(
                    acc,
                    "OC: ${alert.label}",
                    alert.type,
                    webhookId,
                    filters = mapOf(
                        "project_id" to state.selectedProjectIds.toList(),
                        "environment" to state.selectedEnvironments.toList(),
                        "event" to state.selectedEvents.toList(),
                    ),
                )
                val updated = repository.policies(acc)
                _uiState.update {
                    it.copy(busyType = null, pagesFilterAlert = null, enabledTypes = enabledTypesOf(updated))
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(busyType = null, errorMessage = friendlyError(e, alert.label)) }
            }
        }
    }

    fun dismissPagesFilter() {
        _uiState.update { it.copy(pagesFilterAlert = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun toggleProjectSelected(id: String, selected: Boolean) {
        _uiState.update {
            it.copy(selectedProjectIds = if (selected) it.selectedProjectIds + id else it.selectedProjectIds - id)
        }
    }

    fun toggleEnvironmentSelected(value: String, selected: Boolean) {
        _uiState.update {
            it.copy(selectedEnvironments = if (selected) it.selectedEnvironments + value else it.selectedEnvironments - value)
        }
    }

    fun toggleEventSelected(value: String, selected: Boolean) {
        _uiState.update {
            it.copy(selectedEvents = if (selected) it.selectedEvents + value else it.selectedEvents - value)
        }
    }

    /** 17103（建策略没给必填筛选）翻译成人话；其他错误返回原始信息。 */
    private fun friendlyError(e: Throwable, label: String): String {
        val isFilterError = when (e) {
            is ApiError.Cloudflare -> e.errors.any { it.code == 17103 }
            is ApiError.Http -> e.cfErrors.any { it.code == 17103 }
            else -> false
        }
        return if (isFilterError) {
            "「$label」需要选择筛选条件才能开启（如 Pages 要选项目、环境和事件），请重试或在 Cloudflare 控制台开启。"
        } else {
            e.message ?: "操作失败，请稍后再试。"
        }
    }

    private fun cfWebhookUrl(): String = "$endpoint/cf"

    private fun enabledTypesOf(policies: List<CFAlertPolicy>): Set<String> {
        if (ourWebhookIds.isEmpty()) return emptySet()
        return policies
            .filter { p -> (p.name ?: "").startsWith("OC: ") &&
                p.mechanisms?.webhooks?.any { ourWebhookIds.contains(it.id) } == true }
            .mapNotNull { it.alertType }
            .toSet()
    }
}
