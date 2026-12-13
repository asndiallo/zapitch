// Draws the Mac's app icon from the TV's, so there's one logo. Run it after changing that, from the project's folder:
//
//     swift mac/scripts/draw-icon.swift
import AppKit

let source = try String(contentsOfFile: "tv/src/main/res/drawable/icon.xml", encoding: .utf8)
let folder = URL(filePath: "mac/Zapitch/Assets.xcassets/AppIcon.appiconset")

// The first path is the background, which a Mac icon has as a rounded tile. The rest are the logo.
let paths = source.matches(of: #/fillColor="(#[0-9A-F]+)" android:pathData="([^"]+)"/#)
guard let background = paths.first, paths.count > 1 else { fatalError("icon.xml isn't as expected") }
let logo = paths.dropFirst().map { "<path fill=\"\($0.1)\" d=\"\($0.2)\"/>" }.joined()

// Apple's grid: a tile of 824 in 1024, 100 from each side, with a soft shadow in the room around it.
let tile = 824.0
let svg = """
    <svg xmlns="http://www.w3.org/2000/svg" width="1024" height="1024" viewBox="0 0 1024 1024">
    <rect x="100" y="100" width="\(tile)" height="\(tile)" rx="185" fill="\(background.1)"/>
    <g transform="translate(100 100) scale(\(tile / 96))">\(logo)</g>
    </svg>
    """
guard let icon = NSImage(data: Data(svg.utf8)) else { fatalError("The icon can't be drawn") }

func png(_ pixels: Int) -> Data {
    let bitmap = NSBitmapImageRep(
        bitmapDataPlanes: nil, pixelsWide: pixels, pixelsHigh: pixels, bitsPerSample: 8, samplesPerPixel: 4,
        hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
    let side = CGFloat(pixels)
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: bitmap)
    NSGraphicsContext.current?.imageInterpolation = .high
    let shadow = NSShadow()
    shadow.shadowColor = .black.withAlphaComponent(0.3)
    shadow.shadowBlurRadius = side * 20 / 1024
    shadow.shadowOffset = NSSize(width: 0, height: -side * 10 / 1024)
    shadow.set()
    icon.draw(in: NSRect(x: 0, y: 0, width: side, height: side))
    NSGraphicsContext.restoreGraphicsState()
    return bitmap.representation(using: .png, properties: [:])!
}

try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
var images: [String] = []
for points in [16, 32, 128, 256, 512] {
    for scale in [1, 2] {
        let name = "icon-\(points * scale).png"
        try png(points * scale).write(to: folder.appending(path: name))
        images.append(
            "    { \"filename\" : \"\(name)\", \"idiom\" : \"mac\", \"scale\" : \"\(scale)x\", "
                + "\"size\" : \"\(points)x\(points)\" }")
    }
}
let contents = """
    {
      "images" : [
    \(images.joined(separator: ",\n"))
      ],
      "info" : { "author" : "xcode", "version" : 1 }
    }

    """
try contents.write(to: folder.appending(path: "Contents.json"), atomically: true, encoding: .utf8)
