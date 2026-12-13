import SwiftUI
import ZapitchCore

/// A profile's first letter on its color.
struct ProfileBadge: View {
    let name: String
    let color: ProfileColor
    let side: CGFloat

    var body: some View {
        Text(name.prefix(1).uppercased())
            .font(.system(size: side / 2, weight: .semibold))
            .foregroundStyle(.deepGreen)
            .frame(width: side, height: side)
            .background(Color(color), in: .circle)
            .accessibilityHidden(true)
    }
}

extension ProfileBadge {
    init(profile: Profile, side: CGFloat) {
        self.init(name: profile.name, color: profile.color, side: side)
    }
}
