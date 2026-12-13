import CoreGraphics
import Foundation
import ImageIO

/// Downloads pictures, decoded no larger than they're shown, and keeps them within the limits the TV app has.
@MainActor
final class Pictures {
    static let shared = Pictures()
    private static let megabyte = 1024 * 1024

    private let memory = NSCache<NSString, CGImage>()
    private let session: URLSession

    private init() {
        memory.totalCostLimit = 24 * Self.megabyte
        let settings = URLSessionConfiguration.default
        settings.urlCache = URLCache(memoryCapacity: 0, diskCapacity: 64 * Self.megabyte, directory: Self.folder)
        // Providers rarely say how long a logo lasts, and a channel's hardly changes.
        settings.requestCachePolicy = .returnCacheDataElseLoad
        settings.httpCookieStorage = nil
        settings.timeoutIntervalForRequest = 15
        session = URLSession(configuration: settings)
    }

    /// The picture at [address] if it's in memory, at most [pixels] on its longer side.
    func ready(_ address: String, pixels: Int) -> CGImage? {
        memory.object(forKey: key(address, pixels))
    }

    /// The same, downloaded when needed. Nil if there's none to be had, which isn't worth telling anyone.
    func load(_ address: String, pixels: Int) async -> CGImage? {
        if let picture = ready(address, pixels: pixels) { return picture }
        guard let url = URL(string: address), let picture = await Self.fetch(url, pixels: pixels, session: session)
        else { return nil }
        memory.setObject(picture, forKey: key(address, pixels), cost: picture.bytesPerRow * picture.height)
        return picture
    }

    private func key(_ address: String, _ pixels: Int) -> NSString { "\(pixels) \(address)" as NSString }

    private static var folder: URL? {
        FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first?
            .appending(path: Bundle.main.bundleIdentifier ?? "Zapitch").appending(path: "pictures")
    }

    /// Off the main thread, which is for the screen.
    @concurrent
    private nonisolated static func fetch(_ url: URL, pixels: Int, session: URLSession) async -> CGImage? {
        guard let (data, response) = try? await session.data(from: url), !Task.isCancelled,
            (response as? HTTPURLResponse)?.statusCode ?? 200 < 400,
            let source = CGImageSourceCreateWithData(data as CFData, [kCGImageSourceShouldCache: false] as CFDictionary)
        else { return nil }
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: pixels,
        ]
        return CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
    }
}
