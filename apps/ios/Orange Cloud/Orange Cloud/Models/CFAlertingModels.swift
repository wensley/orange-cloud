//
//  CFAlertingModels.swift
//  Orange Cloud
//
//  Cloudflare Alerting / Notifications（account 级，/alerting/v3/*）。
//  字段按 v3 API 实测可能微调——读侧字段尽量可选，容错解码。
//

import Foundation

// MARK: - 可用告警类型（available_alerts：result 是 {分类: [告警]} ）

nonisolated struct CFAvailableAlert: Codable, Identifiable, Sendable {
    var id: String { type }
    let type: String
    let displayName: String?
    let name: String?
    let description: String?
    /// 该类型建策略时的可选筛选（available_alerts 的 filter_options）。
    let filterOptions: [CFFilterOption]?

    var label: String { displayName ?? name ?? type }

    /// 是否有必填筛选条件（Range 以 "1" 开头，如 "1-n" / "1-1"）：这类告警建策略时
    /// filters 不能传空 {}，否则 Cloudflare 报 17103（Filters selection must be provided）。
    var requiresFilters: Bool {
        filterOptions?.contains { ($0.range ?? "").hasPrefix("1") } ?? false
    }

    enum CodingKeys: String, CodingKey {
        case type
        case displayName = "display_name"
        case name
        case description
        case filterOptions = "filter_options"
    }

    /// 宽容解码：filter_options 只是"该类型要不要筛选"的提示字段，它形态不对
    /// 也绝不能拖垮整页——2026-12-04 的教训：AvailableValues 实为对象数组而非
    /// 字符串数组，严格解码导致整页"数据解析失败"。这里任何异常都降级为 nil。
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        type = (try? c.decode(String.self, forKey: .type)) ?? ""
        displayName = (try? c.decodeIfPresent(String.self, forKey: .displayName)) ?? nil
        name = (try? c.decodeIfPresent(String.self, forKey: .name)) ?? nil
        description = (try? c.decodeIfPresent(String.self, forKey: .description)) ?? nil
        filterOptions = (try? c.decode([CFFilterOption].self, forKey: .filterOptions)) ?? nil
    }
}

/// available_alerts 里每种告警的筛选选项。Range "1-n" = 至少选 1 个，"0-n" = 可不选。
nonisolated struct CFFilterOption: Codable, Sendable {
    let key: String
    let comparisonOperator: String?
    let range: String?
    /// 注意：AvailableValues 是对象数组 [{ID, Description}]，不是字符串数组；
    /// 且本 App 并不使用它——解不出时直接丢弃，绝不能因此抛错。
    let availableValues: [CFFilterOptionValue]?

    enum CodingKeys: String, CodingKey {
        case key = "Key"
        case comparisonOperator = "ComparisonOperator"
        case range = "Range"
        case availableValues = "AvailableValues"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        key = (try? c.decode(String.self, forKey: .key)) ?? ""
        comparisonOperator = (try? c.decodeIfPresent(String.self, forKey: .comparisonOperator)) ?? nil
        range = (try? c.decodeIfPresent(String.self, forKey: .range)) ?? nil
        let objectValues: [CFFilterOptionValue]? =
            (try? c.decodeIfPresent([CFFilterOptionValue].self, forKey: .availableValues)) ?? nil
        if let objectValues {
            availableValues = objectValues
        } else {
            let stringValues: [String]? =
                (try? c.decodeIfPresent([String].self, forKey: .availableValues)) ?? nil
            availableValues = stringValues?.map { CFFilterOptionValue(id: $0, description: nil) }
        }
    }
}

/// filter_options.AvailableValues 的一项：{ID, Description}。
nonisolated struct CFFilterOptionValue: Codable, Sendable {
    let id: String?
    let description: String?

    enum CodingKeys: String, CodingKey {
        case id = "ID"
        case description = "Description"
    }
}

// MARK: - Pages 项目（pages_event_alert 的 project_id 筛选值）

nonisolated struct CFPagesProject: Codable, Identifiable, Sendable {
    let id: String
    let name: String
}

// MARK: - Webhook 投递目标

nonisolated struct CFWebhookDestination: Codable, Identifiable, Sendable {
    let id: String
    let name: String?
    let url: String?
    let type: String?
}

nonisolated struct CFWebhookCreate: Codable, Sendable {
    let name: String
    let url: String
}

// MARK: - 告警策略

nonisolated struct CFMechanismRef: Codable, Sendable {
    let id: String
}

nonisolated struct CFAlertMechanisms: Codable, Sendable {
    let webhooks: [CFMechanismRef]?
    let email: [CFMechanismRef]?
}

nonisolated struct CFAlertPolicy: Codable, Identifiable, Sendable {
    let id: String
    let name: String?
    let alertType: String?
    let enabled: Bool?
    let mechanisms: CFAlertMechanisms?

    enum CodingKeys: String, CodingKey {
        case id, name, enabled, mechanisms
        case alertType = "alert_type"
    }
}

nonisolated struct CFAlertPolicyCreate: Codable, Sendable {
    let name: String
    let alertType: String
    let enabled: Bool
    let mechanisms: CFAlertMechanisms
    let filters: [String: [String]]   // 空 {} = 不限定

    enum CodingKeys: String, CodingKey {
        case name, enabled, mechanisms, filters
        case alertType = "alert_type"
    }
}

/// 创建类接口的返回（{ id }）
nonisolated struct CFAlertingIDResult: Codable, Sendable {
    let id: String
}
