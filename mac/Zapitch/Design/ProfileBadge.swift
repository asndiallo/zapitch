import SwiftUI
import ZapitchCore

/// A profile's first letter on the accent.
struct ProfileBadge: View {
    let profile: Profile
    let side: CGFloat

    var body: some View {
        Text(profile.name.prefix(1).uppercased())
            .font(.system(size: side / 2, weight: .semibold))
            .foregroundStyle(.deepGreen)
            .frame(width: side, height: side)
            .background(.lime, in: .circle)
            .accessibilityHidden(true)
    }
}
