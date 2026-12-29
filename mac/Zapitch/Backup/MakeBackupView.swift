import AppKit
import SwiftUI
import ZapitchCore

/// Saves this Mac's logins and profiles to a file, and shows the code that opens it.
struct MakeBackupView: View {
    let container: AppleContainer
    let close: () -> Void
    @State private var step = Step.making
    /// The sources that aren't in it, since their logins couldn't be read.
    @State private var leftOut: [String] = []
    /// New for every backup, and only ever shown here.
    @State private var code = RecoveryCode.shared.make { KotlinInt(int: .random(in: 0..<$0.int32Value)) }

    private enum Step {
        case making, saved, failed
        case ready(Data)
    }

    var body: some View {
        VStack(spacing: 18) {
            Text("Make a Backup").font(.question)
            Spacer(minLength: 0)
            switch step {
            case .making:
                ProgressView()
            case .ready(let file):
                recoveryCode
                Button("Save the File…") { save(file) }
                    .buttonStyle(PrimaryButtonStyle())
                    .keyboardShortcut(.defaultAction)
            case .saved:
                recoveryCode
                SheetNote("The file is saved. Check that you kept the code before closing.")
            case .failed:
                SheetNote("The backup couldn't be saved. Please try again.")
            }
            Spacer(minLength: 0)
            Button(isSaved ? "Done" : "Cancel", action: close).keyboardShortcut(.cancelAction)
        }
        .multilineTextAlignment(.center)
        .padding(24)
        .onAppear(perform: make)
    }

    private var isSaved: Bool { if case .saved = step { true } else { false } }

    @ViewBuilder private var recoveryCode: some View {
        SheetNote("Write down this recovery code:")
        Text(RecoveryCode.shared.shown(code: code))
            .font(.system(size: 24, weight: .semibold, design: .monospaced))
            .textSelection(.enabled)
        SheetNote("Only this code opens the backup, and it isn't shown again. Keep it apart from the file.")
        if !leftOut.isEmpty {
            Text("Not in this backup, as the login couldn't be read: \(leftOut.formatted()).")
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private func make() {
        container.gatherBackup { content in
            leftOut = content?.leftOut ?? []
            step = content.map { .ready(BackupFile.seal($0.text, code: code)) } ?? .failed
        }
    }

    private func save(_ file: Data) {
        let panel = NSSavePanel()
        let day = Date.now.formatted(Date.ISO8601FormatStyle(timeZone: .current).year().month().day())
        panel.nameFieldStringValue = "Zapitch \(day).zapitch"
        guard panel.runModal() == .OK, let place = panel.url else { return }
        do {
            try file.write(to: place, options: .atomic)
            step = .saved
        } catch {
            step = .failed
        }
    }
}
