// Draws the demo provider's logos and posters, so they're invented too. macOS only:
//   scripts/demo-provider.py --art | swift scripts/demo/draw-art.swift scripts/demo/art
import AppKit

struct Piece: Decodable {
    let file: String
    let kind: String
    let text: String?
    let hue: Double?
    let motif: String?
}

let folder = URL(fileURLWithPath: CommandLine.arguments[1], isDirectory: true)
try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
let pieces = try JSONDecoder().decode([Piece].self, from: FileHandle.standardInput.readDataToEndOfFile())

func color(_ hue: Double, _ saturation: Double, _ brightness: Double, _ alpha: Double = 1) -> NSColor {
    NSColor(hue: CGFloat(hue), saturation: CGFloat(saturation), brightness: CGFloat(brightness), alpha: CGFloat(alpha))
}

func draw(width: Int, height: Int, _ paint: (NSRect) -> Void) -> NSBitmapImageRep {
    let image = NSBitmapImageRep(
        bitmapDataPlanes: nil, pixelsWide: width, pixelsHigh: height, bitsPerSample: 8, samplesPerPixel: 4,
        hasAlpha: true, isPlanar: false, colorSpaceName: .deviceRGB, bytesPerRow: 0, bitsPerPixel: 0)!
    NSGraphicsContext.saveGraphicsState()
    NSGraphicsContext.current = NSGraphicsContext(bitmapImageRep: image)
    paint(NSRect(x: 0, y: 0, width: width, height: height))
    NSGraphicsContext.restoreGraphicsState()
    return image
}

func write(_ text: String, in rect: NSRect, size: CGFloat, alignment: NSTextAlignment) {
    let style = NSMutableParagraphStyle()
    style.alignment = alignment
    style.lineBreakMode = .byWordWrapping
    let attributes: [NSAttributedString.Key: Any] = [
        .font: NSFont.systemFont(ofSize: size, weight: .heavy),
        .foregroundColor: NSColor.white,
        .paragraphStyle: style,
    ]
    NSAttributedString(string: text, attributes: attributes).draw(with: rect, options: [.usesLineFragmentOrigin])
}

func logo(_ letter: String, _ hue: Double) -> NSBitmapImageRep {
    draw(width: 128, height: 128) { bounds in
        let tile = NSBezierPath(roundedRect: bounds, xRadius: 24, yRadius: 24)
        NSGradient(starting: color(hue, 0.65, 0.92), ending: color(hue, 0.75, 0.72))!.draw(in: tile, angle: -90)
        write(letter, in: NSRect(x: 0, y: 26, width: 128, height: 80), size: 64, alignment: .center)
    }
}

func sunrise() -> NSBitmapImageRep {
    draw(width: 128, height: 128) { bounds in
        NSBezierPath(roundedRect: bounds, xRadius: 24, yRadius: 24).addClip()
        NSGradient(starting: color(0.10, 0.72, 1), ending: color(0.04, 0.80, 0.91))!.draw(in: bounds, angle: -90)
        color(0.12, 0.12, 1).setFill()
        NSBezierPath(ovalIn: NSRect(x: 35, y: 24, width: 58, height: 58)).fill()
        color(0.03, 0.84, 0.76).setFill()
        NSBezierPath(rect: NSRect(x: 0, y: 0, width: 128, height: 53)).fill()
        write("24", in: NSRect(x: 0, y: 2, width: 128, height: 44), size: 32, alignment: .center)
    }
}

func poster(_ title: String, _ hue: Double, _ motif: String) -> NSBitmapImageRep {
    draw(width: 300, height: 450) { bounds in
        NSGradient(starting: color(hue, 0.70, 0.78), ending: color(hue, 0.85, 0.22))!.draw(in: bounds, angle: -60)
        let mark = color(0, 0, 1, 0.18)
        mark.setFill()
        mark.setStroke()
        switch motif {
        case "mountains":
            let range = NSBezierPath()
            range.move(to: NSPoint(x: 0, y: 140))
            range.line(to: NSPoint(x: 110, y: 330))
            range.line(to: NSPoint(x: 190, y: 220))
            range.line(to: NSPoint(x: 300, y: 380))
            range.line(to: NSPoint(x: 300, y: 0))
            range.line(to: NSPoint(x: 0, y: 0))
            range.fill()
        case "circles":
            for radius in stride(from: 30.0, through: 150.0, by: 30.0) {
                let ring = NSBezierPath(ovalIn: NSRect(x: 150 - radius, y: 300 - radius, width: 2 * radius, height: 2 * radius))
                ring.lineWidth = 3
                ring.stroke()
            }
        case "bars":
            for (index, height) in [150.0, 210.0, 270.0, 90.0, 170.0, 230.0].enumerated() {
                NSBezierPath(rect: NSRect(x: 22 + Double(index) * 44, y: 150, width: 26, height: height)).fill()
            }
        default:
            NSBezierPath(ovalIn: NSRect(x: 130, y: 230, width: 220, height: 220)).fill()
        }
        write(title, in: NSRect(x: 18, y: 20, width: 264, height: 110), size: 30, alignment: .left)
    }
}

for piece in pieces {
    let image: NSBitmapImageRep
    switch piece.kind {
    case "sunrise": image = sunrise()
    case "logo": image = logo(piece.text!, piece.hue!)
    default: image = poster(piece.text!, piece.hue!, piece.motif!)
    }
    let jpeg = piece.file.hasSuffix(".jpg")
    let data = image.representation(using: jpeg ? .jpeg : .png, properties: jpeg ? [.compressionFactor: 0.82] : [:])!
    try data.write(to: folder.appendingPathComponent(piece.file))
}
print("Drew \(pieces.count) pictures in \(folder.path).")
