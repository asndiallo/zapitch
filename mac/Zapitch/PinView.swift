import SwiftUI
import ZapitchCore

/// Asks for a profile's PIN, typed on the keyboard, or for a provider password once the PIN is forgotten.
struct PinView: View {
    @StateObject private var held: HeldUnlocking
    private let unlocked: () -> Void
    private let cancel: (() -> Void)?
    @State private var password = ""
    @FocusState private var typing: Field?

    private enum Field { case pin, password }

    init(_ unlocking: @autoclosure @escaping () -> Unlocking, unlocked: @escaping () -> Void, cancel: (() -> Void)?) {
        _held = StateObject(wrappedValue: HeldUnlocking(unlocking()))
        self.unlocked = unlocked
        self.cancel = cancel
    }

    var body: some View {
        let prompt = held.unlocking.prompt
        Observing(prompt.state) { state in
            VStack(spacing: 20) {
                ProfileBadge(profile: held.unlocking.profile, side: 72)
                Text("PIN for \(held.unlocking.profile.name)").font(.question)
                if state.recovering {
                    Text("The password of one of this profile's sources unlocks it.").foregroundStyle(.softChalk)
                    SecureField("Provider password", text: $password)
                        .textFieldStyle(.roundedBorder)
                        .frame(width: 260)
                        .focused($typing, equals: .password)
                        .onSubmit { prompt.recover(password: password) }
                } else {
                    dots(typed: Int(state.typed), waiting: state.waitSeconds != nil)
                        .focusable()
                        .focusEffectDisabled()
                        .focused($typing, equals: .pin)
                        .onKeyPress(characters: .decimalDigits) { press in
                            guard let digit = press.characters.first?.wholeNumberValue else { return .ignored }
                            prompt.digit(digit: Int32(digit))
                            return .handled
                        }
                        .onKeyPress(keys: [.delete]) { _ in
                            prompt.delete()
                            return .handled
                        }
                }
                Text(message(state) ?? " ").foregroundStyle(.red)
                HStack(spacing: 12) {
                    // Back to the PIN, even when there's no other profile to go back to.
                    if state.recovering {
                        Button("Cancel", action: prompt.cancelRecovery).keyboardShortcut(.cancelAction)
                    } else if let cancel {
                        Button("Cancel", action: cancel).keyboardShortcut(.cancelAction)
                    }
                    if state.recovering {
                        Button("Unlock") { prompt.recover(password: password) }.buttonStyle(PrimaryButtonStyle())
                    } else if state.canRecover {
                        Button("Forgot PIN") { prompt.startRecovery() }
                    }
                }
            }
            .padding(24)
            .onAppear { typing = .pin }
            .onChange(of: state.recovering) { _, recovering in typing = recovering ? .password : .pin }
            .onChange(of: state.unlocked) { _, done in if done { unlocked() } }
        }
    }

    private func dots(typed: Int, waiting: Bool) -> some View {
        HStack(spacing: 18) {
            ForEach(0..<Int(PinRules.shared.LENGTH), id: \.self) { index in
                Circle()
                    .strokeBorder(.chalk, lineWidth: 2)
                    .background(Circle().fill(index < typed ? .chalk : .clear))
                    .frame(width: 20, height: 20)
            }
        }
        .opacity(waiting ? 0.4 : 1)
        .padding(8)
        .contentShape(.rect)
        .accessibilityElement()
        .accessibilityLabel("PIN")
        .accessibilityValue("\(typed)/\(PinRules.shared.LENGTH)")
    }

    private func message(_ state: PinUiState) -> LocalizedStringKey? {
        if let wait = state.waitSeconds?.int64Value {
            let time = Duration.seconds(wait).formatted(.time(pattern: .minuteSecond))
            return "Too many wrong PINs. Try again in \(time)."
        }
        if state.recovering { return state.wrongPassword ? "That isn't the password of this profile's sources." : nil }
        if let tries = state.triesLeft?.intValue { return "Wrong PIN. Tries left: \(tries)." }
        return nil
    }
}

/// Keeps the question for as long as SwiftUI keeps the view, and stops its work once the view is gone.
@MainActor
private final class HeldUnlocking: ObservableObject {
    let unlocking: Unlocking

    init(_ unlocking: Unlocking) {
        self.unlocking = unlocking
    }

    isolated deinit {
        unlocking.close()
    }
}
