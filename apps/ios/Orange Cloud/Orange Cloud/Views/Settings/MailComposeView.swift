//
//  MailComposeView.swift
//  Orange Cloud
//
//  邮件撰写器（MessageUI 包装），TestFlight 停用通知在用。
//

import SwiftUI
import MessageUI
import UIKit

struct MailData: Identifiable {
    let id = UUID()
    let recipients: [String]
    let subject: String
    let body: String
    let attachmentURL: URL?
}

struct MailComposeView: UIViewControllerRepresentable {
    let data: MailData
    let onFinish: () -> Void

    func makeUIViewController(context: Context) -> MFMailComposeViewController {
        let controller = MFMailComposeViewController()
        controller.mailComposeDelegate = context.coordinator
        controller.setToRecipients(data.recipients)
        controller.setSubject(data.subject)
        controller.setMessageBody(data.body, isHTML: false)
        if let url = data.attachmentURL, let bytes = try? Data(contentsOf: url) {
            controller.addAttachmentData(bytes, mimeType: "text/plain", fileName: url.lastPathComponent)
        }
        return controller
    }

    func updateUIViewController(_ controller: MFMailComposeViewController, context: Context) {}

    func makeCoordinator() -> Coordinator { Coordinator(onFinish: onFinish) }

    final class Coordinator: NSObject, MFMailComposeViewControllerDelegate {
        let onFinish: () -> Void
        init(onFinish: @escaping () -> Void) { self.onFinish = onFinish }
        func mailComposeController(
            _ controller: MFMailComposeViewController,
            didFinishWith result: MFMailComposeResult,
            error: (any Error)?
        ) {
            onFinish()
        }
    }
}
