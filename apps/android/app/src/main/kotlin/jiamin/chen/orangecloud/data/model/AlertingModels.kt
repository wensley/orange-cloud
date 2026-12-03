package jiamin.chen.orangecloud.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Cloudflare Alerting / Notifications（account 级 alerting/v3 端点，对应 iOS CFAlertingModels）。
// 读侧字段尽量可选、容错解码。

@Serializable
data class CFFilterOption(
    @SerialName("Key") val key: String,
    @SerialName("ComparisonOperator") val comparisonOperator: String? = null,
    @SerialName("Range") val range: String? = null,
    @SerialName("AvailableValues") val availableValues: List<String>? = null,
)

@Serializable
data class CFAvailableAlert(
    val type: String,
    @SerialName("display_name") val displayName: String? = null,
    val name: String? = null,
    val description: String? = null,
    @SerialName("filter_options") val filterOptions: List<CFFilterOption>? = null,
) {
    val label: String get() = displayName ?: name ?: type

    /**
     * 是否有必填筛选条件（Range 以 "1" 开头，如 "1-n" / "1-1"）：这类告警建策略时
     * filters 不能传空，否则 Cloudflare 报 17103（Filters selection must be provided）。
     */
    val requiresFilters: Boolean get() = filterOptions?.any { (it.range ?: "").startsWith("1") } == true
}

/** Pages 项目（pages_event_alert 的 project_id 筛选值）。 */
@Serializable
data class CFPagesProject(
    val id: String,
    val name: String,
)

@Serializable
data class CFWebhookDestination(
    val id: String,
    val name: String? = null,
    val url: String? = null,
    val type: String? = null,
)

@Serializable
data class CFWebhookCreate(val name: String, val url: String)

@Serializable
data class CFMechanismRef(val id: String)

@Serializable
data class CFAlertMechanisms(
    val webhooks: List<CFMechanismRef>? = null,
    val email: List<CFMechanismRef>? = null,
)

@Serializable
data class CFAlertPolicy(
    val id: String,
    val name: String? = null,
    @SerialName("alert_type") val alertType: String? = null,
    val enabled: Boolean? = null,
    val mechanisms: CFAlertMechanisms? = null,
)

@Serializable
data class CFAlertPolicyCreate(
    val name: String,
    @SerialName("alert_type") val alertType: String,
    val enabled: Boolean,
    val mechanisms: CFAlertMechanisms,
    val filters: Map<String, List<String>>,
)

@Serializable
data class CFAlertingId(val id: String)
