package jiamin.chen.orangecloud.ui.alerting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import jiamin.chen.orangecloud.R
import jiamin.chen.orangecloud.core.design.SkyBackground
import jiamin.chen.orangecloud.core.design.SkyEmptyState
import jiamin.chen.orangecloud.core.design.SkyHeader
import jiamin.chen.orangecloud.core.design.onSky
import jiamin.chen.orangecloud.core.design.rememberSkyPhase
import jiamin.chen.orangecloud.data.model.CFAvailableAlert
import jiamin.chen.orangecloud.ui.toolbox.ToolResultCard

@Composable
fun CFAlertingScreen(onBack: () -> Unit, viewModel: CFAlertingViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val phase = rememberSkyPhase()
    val onSky = phase.onSky

    SkyBackground(phase = phase) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            SkyHeader(
                title = stringResource(R.string.alerting_title),
                onSky = onSky,
                isLoading = state.isLoading,
                onRefresh = { viewModel.load() },
                onBack = onBack,
                titleSize = 22,
                backDescription = stringResource(R.string.common_back),
                refreshDescription = stringResource(R.string.common_refresh),
            )
            Text(
                stringResource(R.string.alerting_subtitle),
                color = onSky.copy(alpha = 0.8f),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
            )
            when {
                state.missingScope ->
                    SkyEmptyState(Icons.Outlined.Lock, stringResource(R.string.alerting_missing_scope), onSky, stringResource(R.string.common_refresh)) { viewModel.load() }

                state.noEndpoint ->
                    SkyEmptyState(Icons.Outlined.NotificationsActive, stringResource(R.string.alerting_no_endpoint), onSky, stringResource(R.string.common_refresh)) { viewModel.load() }

                state.groups.isEmpty() && state.isLoading ->
                    Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = onSky) }

                state.groups.isEmpty() && state.error ->
                    SkyEmptyState(Icons.Outlined.NotificationsActive, stringResource(R.string.error_generic), onSky, stringResource(R.string.common_refresh)) { viewModel.load() }

                state.groups.isEmpty() ->
                    SkyEmptyState(Icons.Outlined.NotificationsActive, stringResource(R.string.alerting_empty), onSky, stringResource(R.string.common_refresh)) { viewModel.load() }

                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.errorMessage?.let { message ->
                        item(key = "error_banner") {
                            ToolResultCard {
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        message,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { viewModel.dismissError() }) {
                                        Text("知道了", fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                    state.groups.forEach { group ->
                        item(key = "h_${group.category}") {
                            Text(
                                group.category,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = onSky.copy(alpha = 0.9f),
                                modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                            )
                        }
                        item(key = "c_${group.category}") {
                            ToolResultCard {
                                group.alerts.forEach { alert ->
                                    AlertRow(
                                        alert = alert,
                                        enabled = alert.type in state.enabledTypes,
                                        busy = state.busyType == alert.type,
                                        onToggle = { viewModel.toggle(alert) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.pagesFilterAlert?.let {
        PagesFilterDialog(
            state = state,
            onProjectToggle = { id, selected -> viewModel.toggleProjectSelected(id, selected) },
            onEnvironmentToggle = { value, selected -> viewModel.toggleEnvironmentSelected(value, selected) },
            onEventToggle = { value, selected -> viewModel.toggleEventSelected(value, selected) },
            onConfirm = { viewModel.confirmPagesFilter() },
            onDismiss = { viewModel.dismissPagesFilter() },
        )
    }
}

@Composable
private fun AlertRow(alert: CFAvailableAlert, enabled: Boolean, busy: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                alert.label,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            alert.description?.takeIf { it.isNotBlank() }?.let {
                Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            // 需要必填筛选、App 内又不支持的类型，先在行里说明，免得点了才报错。
            if (!enabled && alert.requiresFilters && alert.type != "pages_event_alert") {
                Text(
                    "需在 Cloudflare 控制台选筛选条件，App 内暂不支持开启",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (busy) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
        } else {
            Switch(checked = enabled, onCheckedChange = { onToggle() })
        }
    }
}

/**
 * Pages 告警筛选（pages_event_alert 建策略必须带 filters：project_id / environment /
 * event 三项都是 1-n 必填，否则报 17103）。默认值全选。
 */
@Composable
private fun PagesFilterDialog(
    state: AlertingUiState,
    onProjectToggle: (String, Boolean) -> Unit,
    onEnvironmentToggle: (String, Boolean) -> Unit,
    onEventToggle: (String, Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canConfirm = state.selectedProjectIds.isNotEmpty() &&
        state.selectedEnvironments.isNotEmpty() &&
        state.selectedEvents.isNotEmpty() &&
        state.busyType == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pages 告警筛选", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("项目", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (state.pagesProjects.isEmpty()) {
                    Text("没有 Pages 项目", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    state.pagesProjects.forEach { project ->
                        FilterCheckRow(
                            label = project.name,
                            checked = project.id in state.selectedProjectIds,
                            onCheckedChange = { onProjectToggle(project.id, it) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("环境", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                AlertingUiState.pagesEnvironments.forEach { env ->
                    FilterCheckRow(
                        label = environmentLabel(env),
                        checked = env in state.selectedEnvironments,
                        onCheckedChange = { onEnvironmentToggle(env, it) },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text("事件", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                AlertingUiState.pagesEvents.forEach { event ->
                    FilterCheckRow(
                        label = eventLabel(event),
                        checked = event in state.selectedEvents,
                        onCheckedChange = { onEventToggle(event, it) },
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "默认全部选中，即所选项目的部署开始、失败、成功都会推送。",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = canConfirm) { Text("开启") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun FilterCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, fontSize = 14.sp)
    }
}

private fun environmentLabel(value: String): String = when (value) {
    "ENVIRONMENT_PRODUCTION" -> "生产环境"
    "ENVIRONMENT_PREVIEW" -> "预览环境"
    else -> value
}

private fun eventLabel(value: String): String = when (value) {
    "EVENT_DEPLOYMENT_STARTED" -> "部署开始"
    "EVENT_DEPLOYMENT_FAILED" -> "部署失败"
    "EVENT_DEPLOYMENT_SUCCESS" -> "部署成功"
    else -> value
}
