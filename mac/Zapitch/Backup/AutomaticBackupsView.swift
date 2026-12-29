import AppKit
import SwiftUI
import ZapitchCore

/// Turns automatic backups on and off, and shows where they are and the code that opens them.
struct AutomaticBackupsView: View {
    @ObservedObject var backups: AutomaticBackups
    let close: () -> Void
    @State private var showsCode = false

    var body: some View {
        VStack(spacing: 16) {
            Text("Automatic Backups").font(.question)
            Spacer(minLength: 0)
            if let folder = backups.folder { settings(folder) } else { offer }
            if let problem = backups.problem {
                Text(message(problem)).foregroundStyle(.red).fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 0)
            Button("Done", action: close).keyboardShortcut(.cancelAction)
        }
        .multilineTextAlignment(.center)
        .padding(24)
    }

    @ViewBuilder private var offer: some View {
        SheetNote(
            "Zapitch can back up your logins, profiles, favorites and history by itself while it's open, into a folder you choose."
        )
        SheetNote("In iCloud Drive, they're safe even if something happens to this Mac.")
        Button("Choose a Folder…", action: choose)
            .buttonStyle(PrimaryButtonStyle())
            .keyboardShortcut(.defaultAction)
    }

    @ViewBuilder private func settings(_ folder: URL) -> some View {
        Form {
            LabeledContent("Folder") {
                Text(FileManager.default.displayName(atPath: folder.path(percentEncoded: false)))
                    .lineLimit(1).truncationMode(.middle)
            }
            Picker("Back up", selection: $backups.every) {
                Text("Every Hour").tag(AutomaticBackups.Every.hour)
                Text("Every Day").tag(AutomaticBackups.Every.day)
                Text("Every Week").tag(AutomaticBackups.Every.week)
            }
            .fixedSize()
            LabeledContent("Last") {
                if backups.isRunning {
                    Text("Now…")
                } else if let last = backups.last {
                    Text(last, format: .dateTime.day().month().hour().minute())
                } else {
                    Text("None yet")
                }
            }
        }
        HStack {
            Button("Back Up Now") { Task { await backups.make() } }.disabled(backups.isRunning)
            Button("Show in Finder") { NSWorkspace.shared.open(folder) }
            Button("Change Folder…", action: choose)
            Button("Turn Off", action: backups.turnOff)
        }
        if let code = backups.code {
            if showsCode {
                Text(RecoveryCode.shared.shown(code: code))
                    .font(.system(size: 20, weight: .semibold, design: .monospaced))
                    .textSelection(.enabled)
            } else {
                Button("Show the Recovery Code") { showsCode = true }
            }
            SheetNote("Write it down and keep it apart from the files. Without this Mac, only this code opens them.")
        }
    }

    private func message(_ problem: AutomaticBackups.Problem) -> LocalizedStringKey {
        switch problem {
        case .folder: "That folder can't be opened. Connect its disk, or choose another one."
        case .code: "The Keychain didn't give the recovery code. Open Zapitch again, and allow it if macOS asks."
        case .failed: "The last backup couldn't be saved. Zapitch keeps trying."
        }
    }

    private func choose() {
        let panel = NSOpenPanel()
        panel.canChooseFiles = false
        panel.canChooseDirectories = true
        panel.canCreateDirectories = true
        panel.prompt = String(localized: "Back Up Here")
        // iCloud Drive, when it's on.
        let cloud = URL.libraryDirectory.appending(path: "Mobile Documents/com~apple~CloudDocs")
        panel.directoryURL = backups.folder ?? cloud
        guard panel.runModal() == .OK, let folder = panel.url else { return }
        showsCode = true
        Task { await backups.use(folder) }
    }
}
