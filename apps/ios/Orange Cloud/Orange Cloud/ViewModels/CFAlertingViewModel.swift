//
//  CFAlertingViewModel.swift
//  Orange Cloud
//
//  CF 告警管理：把所选账号的告警类型，按需建/删指向推送端点的策略。
//  自带 CFAPIClient（由 AuthManager 造），不依赖 SessionStore——从工具箱 cover 也能用。
//

import Foundation
import Observation

@Observable
@MainActor
final class CFAlertingViewModel {

    private let auth: AuthManager
    private let endpointURL: String   // push.o-c.do/{key}

    private(set) var accounts: [Account] = []
    private(set) var selectedAccountId: String?
    private(set) var groups: [(category: String, alerts: [CFAvailableAlert])] = []
    private(set) var policies: [CFAlertPolicy] = []
    private(set) var pushWebhookId: String?
    /// 本 App 创建的策略（名字 "OC: ..."）所指的 webhook id 集合。
    private var ourWebhookIds: Set<String> = []
    var isLoading = false
    var error: String?
    var busyAlertType: String?

    init(auth: AuthManager, endpointURL: String) {
        self.auth = auth
        self.endpointURL = endpointURL
    }

    /// CF webhook 投递目标：用户填了自定义地址就用它（例如 Bark 中继），
    /// 否则用端点的 /cf；端点也没有时返回 ""（未填自定义地址前无法接线）。
    /// 匹配已有 webhook 与新建 webhook 都走这里。
    var cfWebhookURL: String {
        let custom = PushConfig.customWebhookURL.trimmingCharacters(in: .whitespacesAndNewlines)
        if !custom.isEmpty { return custom }
        return endpointURL.isEmpty ? "" : "\(endpointURL)/cf"
    }

    private var service: AlertingService { AlertingService(client: CFAPIClient(authManager: auth)) }
    private var accountService: AccountService { AccountService(client: CFAPIClient(authManager: auth)) }

    func load() async {
        isLoading = true
        error = nil
        do {
            if accounts.isEmpty {
                accounts = try await accountService.listAccounts()
                if selectedAccountId == nil { selectedAccountId = accounts.first?.id }
            }
            guard let accountId = selectedAccountId else { isLoading = false; return }

            async let availableFetch = service.availableAlerts(accountId: accountId)
            async let policiesFetch = service.policies(accountId: accountId)
            async let webhooksFetch = service.webhooks(accountId: accountId)
            let (available, pols, hooks) = try await (availableFetch, policiesFetch, webhooksFetch)

            // 等待期间用户可能已切到别的账号（selectAccount 起的是不取消的 Task）：
            // A 账号慢到的策略 / webhook id 不能顶在 B 名下，否则后续开关告警会打到错误账号的 webhook。
            guard accountId == selectedAccountId else { return }
            groups = available.map { (category: $0.key, alerts: $0.value) }.sorted { $0.category < $1.category }
            policies = pols
            // Cloudflare 返回的投递目标 URL 是打码的（只剩域名 + /...），
            // 按 URL 精确匹配永远找不到目标，开关状态就永远全灭，
            // 而且每次开告警都会重复建目标（之前因此攒出 4 个直连 Bark 的重复目标）。
            // 改为以策略为准：本 App 创建的 "OC: ..." 策略所指的 webhook 就是推送目标；
            // 没有这类策略时，再按名字 "Orange Cloud Push" 找目标。
            let ocPolicies = pols.filter { ($0.name ?? "").hasPrefix("OC: ") }
            ourWebhookIds = Set(ocPolicies.flatMap { $0.mechanisms?.webhooks?.map(\.id) ?? [] })
            pushWebhookId = ocPolicies.compactMap { $0.mechanisms?.webhooks?.first?.id }.first
                ?? hooks.first(where: { $0.name == "Orange Cloud Push" })?.id
            if let id = pushWebhookId { ourWebhookIds.insert(id) }
        } catch {
            guard !error.isCancellation else { return }
            self.error = error.localizedDescription
        }
        isLoading = false
    }

    func selectAccount(_ id: String) {
        guard id != selectedAccountId else { return }
        selectedAccountId = id
        groups = []
        policies = []
        pushWebhookId = nil
        ourWebhookIds = []
        Task { await load() }
    }

    /// 该告警类型是否已有指向我们 webhook 的策略
    func policy(for alertType: String) -> CFAlertPolicy? {
        policies.first {
            $0.alertType == alertType
            && ($0.name ?? "").hasPrefix("OC: ")
            && ($0.mechanisms?.webhooks?.contains { ourWebhookIds.contains($0.id) } ?? false)
        }
    }

    /// 确保有指向端点的 webhook destination，返回其 id
    private func ensureWebhook(accountId: String) async throws -> String {
        // 目标若是按旧地址建的（改过自定义地址后），不能复用，否则告警仍发往旧地址；
        // 本地没有创建记录（老版本建的目标）时默认当作当前地址建的。
        let createdWith = PushConfig.webhookCreatedWithURL
        if let id = pushWebhookId, createdWith.isEmpty || createdWith == cfWebhookURL { return id }
        let id = try await service.createWebhook(accountId: accountId, name: "Orange Cloud Push", url: cfWebhookURL)
        pushWebhookId = id
        ourWebhookIds.insert(id)
        PushConfig.webhookCreatedWithURL = cfWebhookURL
        return id
    }

    /// 开/关某告警类型（开=建策略指向端点；关=删策略）
    func toggle(alertType: String, displayName: String) async {
        guard let accountId = selectedAccountId else { return }
        busyAlertType = alertType
        error = nil
        do {
            if let existing = policy(for: alertType) {
                try await service.deletePolicy(accountId: accountId, id: existing.id)
            } else {
                guard !cfWebhookURL.isEmpty else {
                    self.error = String(localized: "未启用端点推送时请先填写自定义 Webhook 地址（如 Bark 中继），否则无法接线。")
                    busyAlertType = nil
                    return
                }
                let webhookId = try await ensureWebhook(accountId: accountId)
                _ = try await service.createPolicy(
                    accountId: accountId, name: "OC: \(displayName)", alertType: alertType, webhookId: webhookId
                )
            }
            policies = try await service.policies(accountId: accountId)
        } catch {
            self.error = error.localizedDescription
        }
        busyAlertType = nil
    }
}
