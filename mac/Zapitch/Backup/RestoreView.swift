import AppKit
import SwiftUI
import ZapitchCore

/// Opens a backup with its code, then puts back the profiles the person chooses.
struct RestoreView: View {
    let container: AppleContainer
    let close: () -> Void
    @StateObject private var restore: Held<RestoreViewModel>
    @State private var file: URL?
    @State private var code = ""
    @State private var problem: LocalizedStringKey?
    @State private var locked: Locked?

    /// A profile here that its PIN keeps from being replaced.
    private struct Locked {
        let index: Int32
        let profile: Profile
    }

    init(container: AppleContainer, watching: Profile?, close: @escaping () -> Void) {
        self.container = container
        self.close = close
        _restore = StateObject(wrappedValue: Held(container.restore(watching: watching)))
    }

    var body: some View {
        if let locked {
            PinView(
                container.unlock(profile: locked.profile),
                unlocked: {
                    restore.model.unlock(index: locked.index)
                    self.locked = nil
                },
                cancel: { self.locked = nil })
        } else {
            steps
        }
    }

    private var steps: some View {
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
                                if let note = note(profile) {
                                    Text(note).font(.caption).foregroundStyle(.softChalk)
                                }
                            }
                        }
                    }
                    .disabled(!profile.canBeChosen)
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
        Binding(
            get: { profile.chosen },
            set: { _ in
                if let owner = profile.locked {
                    locked = Locked(index: Int32(index), profile: owner)
                } else {
                    restore.model.toggle(index: Int32(index))
                }
            })
    }

    private func note(_ profile: BackedUpProfile) -> LocalizedStringKey? {
        if !profile.canBeChosen { return "Can't be replaced: one of its sources isn't in this backup" }
        if profile.locked != nil { return "Needs its PIN. Replaces what this profile has on this Mac now" }
        if profile.replaces { return "Replaces what this profile has on this Mac now" }
        return profile.incomplete ? "One of its sources isn't in this backup" : nil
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
