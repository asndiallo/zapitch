import AppKit
import SwiftUI
import ZapitchCore

/// Opens a backup with its code, then puts back the profiles the person chooses.
struct RestoreView: View {
    let close: () -> Void
    @StateObject private var restore: Held<RestoreViewModel>
    @State private var file: URL?
    @State private var code = ""
    @State private var problem: LocalizedStringKey?

    init(container: AppleContainer, close: @escaping () -> Void) {
        self.close = close
        _restore = StateObject(wrappedValue: Held(container.restore()))
    }

    var body: some View {
        Observing(restore.model.state) { state in
            VStack(spacing: 18) {
                Text("Restore a Backup").font(.title2.weight(.semibold))
                Spacer(minLength: 0)
                switch onEnum(of: state) {
                case .idle: opening
                case .reading: ProgressView()
                case .choosing(let choosing): choices(choosing)
                case .running:
                    ProgressView()
                    Text("Loading your channels…")
                case .done(let done): finished(unloaded: done.unloaded)
                case .unusable:
                    SheetNote("This version of Zapitch can't use that backup. Update Zapitch, then try again.")
                case .failed(let failed):
                    SheetNote(failed.error.message)
                    SheetNote("Nothing on this Mac was changed.")
                }
                Spacer(minLength: 0)
                // Not while loading: there's nothing left to stop that would leave things clearer.
                if !(state is RestoreStateRunning) {
                    Button(isOver(state) ? "Close" : "Cancel", action: close).keyboardShortcut(.cancelAction)
                }
            }
            .multilineTextAlignment(.center)
            .padding(24)
            .interactiveDismissDisabled(state is RestoreStateRunning)
        }
    }

    private func isOver(_ state: RestoreState) -> Bool {
        state is RestoreStateDone || state is RestoreStateUnusable || state is RestoreStateFailed
    }

    @ViewBuilder private var opening: some View {
        SheetNote("Bring back profiles with their logins, favorites and history, from a backup made on any device.")
        Button(action: choose) {
            if let file { Text(file.lastPathComponent) } else { Text("Choose the File…") }
        }
        TextField("Recovery code", text: $code)
            .textFieldStyle(.roundedBorder)
            .font(.body.monospaced())
            .frame(width: 300)
            .onSubmit(open)
        Button("Open", action: open)
            .buttonStyle(PrimaryButtonStyle())
            .keyboardShortcut(.defaultAction)
            .disabled(file == nil || code.isEmpty)
        if let problem { Text(problem).foregroundStyle(.red).fixedSize(horizontal: false, vertical: true) }
    }

    @ViewBuilder private func choices(_ choosing: RestoreStateChoosing) -> some View {
        SheetNote("Choose the profiles to bring back. The others on this Mac stay as they are.")
        ScrollView {
            VStack(alignment: .leading, spacing: 10) {
                ForEach(Array(choosing.profiles.enumerated()), id: \.offset) { index, profile in
                    Toggle(isOn: toggled(index, profile)) {
                        HStack(spacing: 10) {
                            ProfileBadge(name: profile.name, color: profile.color, side: 28)
                            VStack(alignment: .leading) {
                                Text(profile.name)
                                if profile.replaces {
                                    Text("Replaces what this profile has on this Mac now")
                                        .font(.caption).foregroundStyle(.softChalk)
                                }
                            }
                        }
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(maxHeight: 180)
        Button(choosing.confirming ? "Click Again to Replace" : "Restore") { restore.model.restore() }
            .buttonStyle(PrimaryButtonStyle())
            .disabled(!choosing.canRestore)
    }

    @ViewBuilder private func finished(unloaded: [String]) -> some View {
        SheetNote("Your profiles are back.")
        if !unloaded.isEmpty {
            SheetNote("These sources' channels couldn't be loaded. Refresh them once they work:")
            Text(unloaded.joined(separator: "\n"))
        }
    }

    private func toggled(_ index: Int, _ profile: BackedUpProfile) -> Binding<Bool> {
        Binding(get: { profile.chosen }, set: { _ in restore.model.toggle(index: Int32(index)) })
    }

    private func choose() {
        let panel = NSOpenPanel()
        guard panel.runModal() == .OK else { return }
        file = panel.url
        problem = nil
    }

    private func open() {
        guard let file, !code.isEmpty else { return }
        problem = nil
        // Mapped, so a huge file chosen by mistake is told apart by its first bytes, without reading the rest.
        guard let sealed = try? Data(contentsOf: file, options: .mappedIfSafe) else {
            problem = "That file couldn't be read."
            return
        }
        do throws(BackupFile.Failure) {
            // Said of the file before the code, as no code opens the wrong one.
            restore.model.open(text: try BackupFile.open(sealed, code: RecoveryCode.shared.of(typed: code) ?? ""))
        } catch {
            problem =
                switch error {
                case .wrongCode: "That code doesn't open this file. Check the code, and that it's this backup's."
                case .wrongFile: "That isn't a Zapitch backup, or it's from a newer version of Zapitch."
                }
        }
    }
}
