package jiamin.chen.orangecloud.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

// Cloudflare Alerting / Notifications（account 级 alerting/v3 端点，对应 iOS CFAlertingModels）。
// 读侧字段尽量可选、容错解码。

@Serializable
data class CFAvailableAlert(
    val type: String,
    @SerialName("display_name") val displayName: String? = null,
    val name: String? = null,
    val description: String? = null,
    /**
     * 原始 filter_options（available_alerts 的筛选选项）。
     * 形态：[{Key, ComparisonOperator, Range, AvailableValues}]，其中 AvailableValues
     * 是对象数组 [{ID, Description}] 或 null——2026-12-04 的教训：把它当 [String]
     * 建模导致整页"数据解析失败"。这里只读 Range 字段判断是否必填，用 JsonElement
     * 兜底，任何形态都不抛错。
     */
    @SerialName("filter_options") val filterOptions: JsonElement? = null,
) {
    val label: String get() = displayName ?: name ?: type

    /**
     * 是否有必填筛选条件（Range 以 "1" 开头，如 "1-n" / "1-1"）：这类告警建策略时
     * filters 不能传空，否则 Cloudflare 报 17103（Filters selection must be provided）。
     */
    val requiresFilters: Boolean get() {
        val options = filterOptions as? JsonArray ?: return false
        return options.any { option ->
            val range = (option as? JsonObject)?.get("Range") as? JsonPrimitive
            (range?.contentOrNull ?: "").startsWith("1")
        }
    }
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
