import Foundation

extension URLRequest {
    /// For a stream of the provider's, asked for as mpv would.
    init(stream url: URL, userAgent: String, referrer: String?) {
        self.init(url: url)
        setValue(userAgent, forHTTPHeaderField: "User-Agent")
        if let referrer { setValue(referrer, forHTTPHeaderField: "Referer") }
        // As it is: the parts of a file are counted in it.
        setValue("identity", forHTTPHeaderField: "Accept-Encoding")
    }
}
