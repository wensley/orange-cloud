//
//  CFAlertingView.swift
//  Orange Cloud
//
//  CF 告警管理（登录后）：选账号 → 全量告警类型逐项开关 → 自动接线到推送端点。
//

import SwiftUI

struct CFAlertingView: View {

    let endpointURL: String

    @Environment(AuthManager.self) private var auth
    @State private var vm: CFAlertingViewModel?
    @State private var customWebhookText = PushConfig.customWebhookURL

    var body: some View {
        Group {
            if !auth.hasScope("notifications.read") {
                noScope
            } else if let vm {
                content(vm)
            } else {
                ProgressView().frame(maxWidth: .infinity).padding(.top, 40)
            }
        }
        .background { SkyBackground() }
        .navigationTitle("CF 告警推送")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            if vm == nil { vm = CFAlertingViewModel(auth: auth, endpointURL: endpointURL) }
            await vm?.load()
        }
    }

    private var noScope: some View {
        ScrollView {
            ToolNotice(
                systemImage: "lock",
                title: "需要「通知」权限",
                message: String(localized: "管理 Cloudflare 告警需要 Notifications 权限。请到 设置 → 你的账号 重新登录以授予。"),
                tint: .orange
            )
            .padding(OCLayout.pagePadding)
        }
    }

    @ViewBuilder private func content(_ vm: CFAlertingViewModel) -> some View {
        ScrollView {
            VStack(spacing: OCLayout.islandGap) {
                if vm.accounts.count > 1 { accountPicker(vm) }
                customWebhookField
                webhookStatus(vm)

                if vm.isLoading && vm.groups.isEmpty {
                    ProgressView().padding(.top, 20)
                } else if let error = vm.error, vm.groups.isEmpty {
                    ToolNotice(systemImage: "exclamationmark.triangle", title: "加载失败", message: error, tint: .orange)
                } else {
                    if let error = vm.error {
                        ToolNotice(systemImage: "exclamationmark.triangle", title: "出错了", message: error, tint: .orange)
                    }
                    ForEach(vm.groups, id: \.category) { group in
                        alertGroup(vm, category: group.category, alerts: group.alerts)
                    }
                }
            }
            .padding(OCLayout.pagePadding)
        }
        .refreshable { await vm.load() }
        .sheet(item: Binding(
            get: { vm.pagesFilterAlert },
            set: { vm.pagesFilterAlert = $0 }
        )) { _ in
            PagesFilterSheet(vm: vm)
        }
    }

    private func accountPicker(_ vm: CFAlertingViewModel) -> some View {
        Menu {
            ForEach(vm.accounts, id: \.id) { account in
                Button(account.name) { vm.selectAccount(account.id) }
            }
        } label: {
            HStack {
                TintIcon(systemImage: "person.crop.circle", color: .ocOrange)
                Text("账号").foregroundStyle(.secondary)
                Spacer()
                Text(vm.accounts.first(where: { $0.id == vm.selectedAccountId })?.name ?? String(localized: "选择"))
                    .foregroundStyle(.primary)
                Image(systemName: "chevron.up.chevron.down").font(.caption).foregroundStyle(.tertiary)
            }
            .padding(OCLayout.islandPadding)
            .frame(maxWidth: .infinity)
            .glassIsland()
        }
        .tint(.ocOrange)
    }

    private var customWebhookField: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("自定义 Webhook 地址")
                .font(.caption)
                .foregroundStyle(.secondary)
            TextField("粘贴 Bark 中继地址，如 https://bark-relay.ailaodao.workers.dev/cf", text: $customWebhookText)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .keyboardType(.URL)
                .font(.callout.monospaced())
                .onChange(of: customWebhookText) { saveCustomWebhook() }
                .onSubmit { saveCustomWebhook() }
            Text("填自建中继地址（如 Bark 中继 https://bark-relay.ailaodao.workers.dev/cf），告警就发到那里；端点推送可用时留空则用默认推送端点。改地址后，已开启的告警仍指向旧地址，需关闭重开。")
                .font(.caption2)
                .foregroundStyle(.secondary)
        }
        .padding(OCLayout.islandPadding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .glassIsland()
    }

    private func saveCustomWebhook() {
        PushConfig.customWebhookURL = customWebhookText.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private func webhookStatus(_ vm: CFAlertingViewModel) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Image(systemName: vm.pushWebhookId != nil ? "checkmark.seal.fill" : "link")
                    .foregroundStyle(vm.pushWebhookId != nil ? .green : Color.ocOrange)
                if vm.pushWebhookId != nil {
                    Text("已接到推送端点").font(.subheadline)
                } else {
                    Text("开启任一告警即自动接线").font(.subheadline)
                }
            }
            if vm.cfWebhookURL.isEmpty {
                Text("未启用端点推送时请填写自定义 Webhook 地址，否则无法接线。")
                    .font(.caption)
                    .foregroundStyle(.orange)
            } else {
                Text(vm.cfWebhookURL)
                    .font(.caption.monospaced())
                    .foregroundStyle(.secondary)
                    .textSelection(.enabled)
                    .lineLimit(1)
                    .truncationMode(.middle)
            }
        }
        .padding(OCLayout.islandPadding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .glassIsland()
    }

    private func alertGroup(_ vm: CFAlertingViewModel, category: String, alerts: [CFAvailableAlert]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(category)
                .font(.caption)
                .foregroundStyle(.secondary)
                .padding(.horizontal, 4)
            VStack(spacing: 0) {
                ForEach(Array(alerts.enumerated()), id: \.element.id) { index, alert in
                    if index > 0 { Divider().padding(.leading, OCLayout.islandPadding) }
                    alertRow(vm, alert)
                }
            }
            .glassIsland()
        }
    }

    private func alertRow(_ vm: CFAlertingViewModel, _ alert: CFAvailableAlert) -> some View {
        let on = vm.policy(for: alert.type) != nil
        return HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text(alert.label).font(.callout)
                if let description = alert.description, !description.isEmpty {
                    Text(description).font(.caption2).foregroundStyle(.secondary).lineLimit(2)
                }
                // 需要必填筛选、App 内又不支持的类型，先在行里说明，免得点了才报错。
                if !on && alert.requiresFilters && alert.type != "pages_event_alert" {
                    Text("需在 Cloudflare 控制台选筛选条件，App 内暂不支持开启")
                        .font(.caption2).foregroundStyle(.orange)
                }
            }
            Spacer(minLength: 8)
            if vm.busyAlertType == alert.type {
                ProgressView()
            } else {
                Toggle("", isOn: Binding(
                    get: { on },
                    set: { _ in Task { await vm.toggle(alertType: alert.type, displayName: alert.label) } }
                ))
                .labelsHidden()
                .tint(Color.ocOrange)
            }
        }
        .padding(.horizontal, OCLayout.islandPadding)
        .padding(.vertical, 9)
    }
}

// MARK: - Pages 告警筛选
//
// pages_event_alert 建策略必须带 filters（project_id / environment / event 三项
// 都是 1-n 必填），否则报 17103。默认值全选：全部项目、两种环境、三种事件。

private struct PagesFilterSheet: View {

    var vm: CFAlertingViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                Section("项目") {
                    if vm.pagesProjects.isEmpty {
                        Text("没有 Pages 项目").foregroundStyle(.secondary)
                    } else {
                        ForEach(vm.pagesProjects) { project in
                            Toggle(project.name, isOn: Binding(
                                get: { vm.selectedProjectIds.contains(project.id) },
                                set: { if $0 { vm.selectedProjectIds.insert(project.id) } else { vm.selectedProjectIds.remove(project.id) } }
                            ))
                        }
                    }
                }
                Section("环境") {
                    ForEach(CFAlertingViewModel.pagesEnvironments, id: \.self) { env in
                        Toggle(environmentLabel(env), isOn: Binding(
                            get: { vm.selectedEnvironments.contains(env) },
                            set: { if $0 { vm.selectedEnvironments.insert(env) } else { vm.selectedEnvironments.remove(env) } }
                        ))
                    }
                }
                Section("事件") {
                    ForEach(CFAlertingViewModel.pagesEvents, id: \.self) { event in
                        Toggle(eventLabel(event), isOn: Binding(
                            get: { vm.selectedEvents.contains(event) },
                            set: { if $0 { vm.selectedEvents.insert(event) } else { vm.selectedEvents.remove(event) } }
                        ))
                    }
                }
                Section {
                    Text("默认全部选中，即所选项目的部署开始、失败、成功都会推送。")
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
            .navigationTitle("Pages 告警筛选")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("开启") {
                        Task {
                            await vm.confirmPagesFilter()
                            dismiss()
                        }
                    }
                    .disabled(vm.selectedProjectIds.isEmpty
                        || vm.selectedEnvironments.isEmpty
                        || vm.selectedEvents.isEmpty
                        || vm.busyAlertType != nil)
                }
            }
        }
    }

    private func environmentLabel(_ value: String) -> String {
        switch value {
        case "ENVIRONMENT_PRODUCTION": return "生产环境"
        case "ENVIRONMENT_PREVIEW": return "预览环境"
        default: return value
        }
    }

    private func eventLabel(_ value: String) -> String {
        switch value {
        case "EVENT_DEPLOYMENT_STARTED": return "部署开始"
        case "EVENT_DEPLOYMENT_FAILED": return "部署失败"
        case "EVENT_DEPLOYMENT_SUCCESS": return "部署成功"
        default: return value
        }
    }
}
