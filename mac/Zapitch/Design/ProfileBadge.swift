import SwiftUI
import ZapitchCore

/// A profile's first letter on its color.
struct ProfileBadge: View {
    let profile: Profile
    let side: CGFloat

    var body: some View {
        Text(profile.name.prefix(1).uppercased())
            .font(.system(size: side / 2, weight: .semibold))
            .foregroundStyle(.deepGreen)
            .frame(width: side, height: side)
            .background(Color(profile.color), in: .circle)
            .accessibilityHidden(true)
    }
}
