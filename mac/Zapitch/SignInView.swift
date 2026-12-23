import SwiftUI
import ZapitchCore

/// The first source: the fields come from the shared sign-in methods, so a new method needs no change here.
struct SignInView: View {
    @StateObject private var signIn: Held<SignInViewModel>
    /// Nil while something is asked over this.
    private let actions: ProfileActions?
    @State private var method: SignInMethod = .xtream
    @State private var values: [SignInField: String] = [:]

    init(container: AppleContainer, actions: ProfileActions?) {
        self.actions = actions
        _signIn = StateObject(
            wrappedValue: Held(
                container.signIn(firstProfileName: String(localized: "Me", comment: "The first profile's name"))))
    }

    var body: some View {
        Observing(signIn.model.operation) { operation in
            let running = operation is OperationRunning
            Form {
                Section {
                    Picker("How does your provider sign you in?", selection: $method) {
                        ForEach(SignInMethod.allCases, id: \.self) { method in
                            Text(method.label).tag(method)
                        }
                    }
                    .pickerStyle(.segmented)
                    ForEach(method.fields, id: \.self) { field in
                        if field == .password {
                            SecureField(field.label, text: binding(field))
                        } else {
                            TextField(field.label, text: binding(field))
                                .textContentType(field.contentType)
                        }
                    }
                }
                Section {
                    HStack {
                        Button("Sign in") { signIn.model.submit(method: method, values: values) }
                            .buttonStyle(PrimaryButtonStyle())
                            .keyboardShortcut(.defaultAction)
                            .disabled(running || method.fields.contains { values[$0, default: ""].isEmpty })
                        if !running {
                            Button("Sync with Your TV…") { actions?.sync() }
                            Button("Restore a Backup…") { actions?.restore() }
                        } else {
                            ProgressView().controlSize(.small)
                            Text("Signing in and loading channels…")
                        }
                    }
                    if case .failed(let failed) = onEnum(of: operation) {
                        Text(failed.error.message).foregroundStyle(.red)
                    }
                }
            }
            .formStyle(.grouped)
            .scrollContentBackground(.hidden)
            .disabled(running)
            .frame(maxWidth: 560)
            .navigationTitle("Zapitch")
            // Not while signing in, or both would add their sources and profiles.
            .focusedSceneValue(\.profileActions, running ? nil : actions)
        }
    }

    private func binding(_ field: SignInField) -> Binding<String> {
        Binding(get: { values[field, default: ""] }, set: { values[field] = $0 })
    }
}

extension SignInMethod {
    fileprivate var label: LocalizedStringKey {
        switch self {
        case .xtream: "Xtream"
        case .m3u: "M3U link"
        case .portal: "Portal (MAC)"
        }
    }
}

extension SignInField {
    fileprivate var label: LocalizedStringKey {
        switch self {
        case .server: "Server address"
        case .username: "Username"
        case .password: "Password"
        case .playlistUrl: "Playlist link"
        case .portalUrl: "Portal address"
        case .mac: "MAC address"
        }
    }

    fileprivate var contentType: NSTextContentType? {
        switch self {
        case .username: .username
        case .server, .playlistUrl, .portalUrl: .URL
        default: nil
        }
    }
}

extension UiError {
    var message: LocalizedStringKey {
        switch self {
        case .invalidAddress: "That server address isn't valid."
        case .invalidLogin: "The provider rejected these details."
        case .inactiveAccount: "This account isn't active."
        case .unreachable: "Couldn't reach the provider. Check the address and your connection."
        case .unexpectedResponse: "The provider sent a response Zapitch doesn't understand."
        case .webPage:
            "A web page came back instead of the provider's list. Your router or network may be blocking the provider."
        case .unknown: "Something went wrong. Please try again."
        }
    }
}
