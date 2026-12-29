import SwiftUI
import ZapitchCore

/// Signing in, choosing a profile or watching, as the shared app state says.
struct RootView: View {
    let container: AppleContainer
    let syncing: Syncing
    let backups: AutomaticBackups
    let removed: RemovedProfiles
    @StateObject private var app: Held<AppViewModel>
    /// Leaving a kids profile needs its PIN.
    @State private var gate = LockGate()
    @State private var asked: Question?
    @State private var sheet: Sheet?

    /// What's done with every profile at once.
    private enum Sheet: Identifiable {
        case sync, makeBackup, automatic, restore
        var id: Self { self }
    }

    private struct Question: Identifiable {
        let profile: Profile
        var id: String { "\(profile.id)" }
    }

    init(
        container: AppleContainer, syncing: Syncing, backups: AutomaticBackups, removed: RemovedProfiles
    ) {
        self.container = container
        self.syncing = syncing
        self.backups = backups
        self.removed = removed
        _app = StateObject(wrappedValue: Held(container.app()))
    }

    var body: some View {
        Observing(app.model.state) { state in
            switch onEnum(of: state) {
            case .loading:
                ProgressView()
            case .firstRun:
                SignInView(
                    container: container,
                    actions: isAsking
                        ? nil
                        : ProfileActions(
                            sync: { show(.sync) }, makeBackup: nil, restore: { show(.restore) },
                            automatic: nil)
                )
            case .pickProfile(let pick):
                ProfilePicker(profiles: pick.profiles) { app.model.select(profile: $0.id) }
            case .unlock(let unlock):
                PinView(
                    container.unlock(profile: unlock.profile),
                    unlocked: { app.model.unlocked(profile: unlock.profile.id) },
                    cancel: unlock.canCancel ? { app.model.cancelUnlock() } : nil
                )
                .id(unlock.profile.id)
            case .watching(let watching):
                ShellView(
                    container: container, profile: watching.profile,
                    switchProfile: watching.canSwitch
                        ? {
                            gate.run(action: LockedActionLeave(profile: watching.profile)) { app.model.switchProfile() }
                        }
                        : nil,
                    actions: isAsking
                        ? nil
                        : ProfileActions(
                            sync: { show(.sync, over: watching.profile) },
                            makeBackup: { show(.makeBackup, over: watching.profile) },
                            restore: { show(.restore, over: watching.profile) },
                            automatic: { show(.automatic, over: watching.profile) })
                )
                .id(watching.profile.id)
                .sheet(item: $asked) { question in
                    PinView(container.unlock(profile: question.profile), unlocked: gate.unlocked, cancel: gate.cancel)
                        .frame(width: 420, height: 380)
                        .zapitchTheme()
                }
                .task {
                    for await profile in gate.asking { asked = profile.map(Question.init) }
                }
            }
        }
        .zapitchTheme()
        // Here, where it stays while the profiles beneath are replaced.
        .sheet(item: $sheet) { shown in
            Group {
                switch shown {
                case .sync: SyncView(syncing: syncing) { sheet = nil }
                case .makeBackup: MakeBackupView(container: container) { sheet = nil }
                case .automatic: AutomaticBackupsView(backups: backups) { sheet = nil }
                case .restore:
                    RestoreView(
                        container: container, backups: backups,
                        watching: (app.model.state.value as? AppStateWatching)?.profile
                    ) {
                        sheet = nil
                    }
                }
            }
            .frame(width: 480, height: 420)
            .zapitchTheme()
        }
        .onReceive(removed.asked, perform: bringBack)
        // Once SwiftUI has centered the window, which it does after it's shown.
        .background(
            HostWindow { window in
                DispatchQueue.main.async { window.map(WindowPlace.keep) }
            })
    }

    /// The menu still works over a sheet, and would replace it: a restore at work, or a code not written down yet.
    private var isAsking: Bool { sheet != nil || asked != nil }

    /// The menu can lag behind what's open, so it isn't trusted with it.
    private func show(_ sheet: Sheet) {
        if !isAsking { self.sheet = sheet }
    }

    /// Not for whoever watches as a kids profile to decide.
    private func bringBack(_ choice: RemovedChoice) {
        guard !isAsking else { return }
        if let watching = app.model.state.value as? AppStateWatching {
            gate.run(action: LockedActionOpenSettings(profile: watching.profile)) { removed.bringBack(choice) }
        } else {
            removed.bringBack(choice)
        }
    }

    /// These show, share or replace everyone's logins, so a kids profile asks for its PIN.
    private func show(_ sheet: Sheet, over profile: Profile) {
        guard !isAsking else { return }
        gate.run(action: LockedActionOpenSettings(profile: profile)) { self.sheet = sheet }
    }
}

private struct ProfilePicker: View {
    let profiles: [Profile]
    let pick: (Profile) -> Void

    var body: some View {
        VStack(spacing: 24) {
            Text("Who's watching?").font(.playing)
            HStack(spacing: 16) {
                ForEach(profiles, id: \.id) { profile in
                    Button {
                        pick(profile)
                    } label: {
                        VStack(spacing: 10) {
                            ProfileBadge(profile: profile, side: 72)
                            Text(profile.name).font(.lead)
                        }
                        .padding(16)
                        .contentShape(.rect)
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .padding()
    }
}
