import SwiftUI
import ZapitchCore

/// Who's watching, and the places to go.
struct Sidebar: View {
    let profile: Profile
    /// Nil when there's nobody to switch to.
    let switchProfile: (() -> Void)?
    let setUpFromTv: () -> Void
    @Binding var place: Place

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Group {
                if let switchProfile {
                    Button(action: switchProfile) { name }
                        .buttonStyle(.plain)
                        .help("Switch profile")
                } else {
                    name
                }
            }
            .padding(.bottom, 10)
            ForEach(Place.allCases, id: \.self) { item in
                let isHere = item == place
                Button {
                    place = item
                } label: {
                    HStack(spacing: 12) {
                        Image(item.icon).resizable().frame(width: 20, height: 20)
                        Text(item.label).fontWeight(isHere ? .semibold : .regular)
                        Spacer(minLength: 0)
                    }
                    .foregroundStyle(isHere ? .lime : .softChalk)
                    .padding(.horizontal, 10)
                    .frame(height: 36)
                    .background(isHere ? .lightTurf : .clear, in: .rect(cornerRadius: 8))
                    .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isHere ? .isSelected : [])
            }
            Spacer()
            Button(action: setUpFromTv) {
                HStack(spacing: 12) {
                    Image(systemName: "tv.and.mediabox").frame(width: 20, height: 20)
                    Text("Set Up from Your TV")
                    Spacer(minLength: 0)
                }
                .foregroundStyle(.softChalk)
                .padding(.horizontal, 10)
                .frame(height: 36)
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
        }
        .padding(12)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .background(.sideline)
    }

    private var name: some View {
        HStack(spacing: 12) {
            ProfileBadge(profile: profile, side: 28)
            Text(profile.name).fontWeight(.semibold).lineLimit(1)
            Spacer(minLength: 0)
        }
        .padding(8)
        .contentShape(.rect)
    }
}
