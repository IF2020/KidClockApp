import Foundation

/// A bundled lullaby: a public-domain piece stored as a tiny MIDI file (see docs/SOUNDS.md).
struct Lullaby: Identifiable, Equatable {
    let id: String // also the .mid resource name
    let title: String
    let composer: String
}

/// Everything the sleep-sound player can play. Stored in settings as a short string id.
enum SoundChoice: Hashable {
    case lullaby(String)
    case noise(NoiseKind)
    case file(String) // file name inside the app's imported sounds folder

    init?(id: String) {
        let parts = id.split(separator: ":", maxSplits: 1).map(String.init)
        guard parts.count == 2 else { return nil }
        switch parts[0] {
        case "lullaby": self = .lullaby(parts[1])
        case "noise": guard let k = NoiseKind(rawValue: parts[1]) else { return nil }; self = .noise(k)
        case "file": self = .file(parts[1])
        default: return nil
        }
    }

    var id: String {
        switch self {
        case .lullaby(let name): return "lullaby:\(name)"
        case .noise(let kind): return "noise:\(kind.rawValue)"
        case .file(let name): return "file:\(name)"
        }
    }

    var title: String {
        switch self {
        case .lullaby(let name): return SoundCatalog.lullabies.first { $0.id == name }?.title ?? name
        case .noise(let kind): return kind.label
        case .file(let name): return SoundCatalog.displayName(forFile: name)
        }
    }
}

enum SoundCatalog {
    static let lullabies: [Lullaby] = [
        Lullaby(id: "brahms_lullaby", title: "Lullaby (Wiegenlied)", composer: "Brahms"),
        Lullaby(id: "mozart_twinkle", title: "Twinkle Twinkle (Ah vous dirai-je, Maman)", composer: "Mozart"),
        Lullaby(id: "bach_prelude", title: "Prelude in C", composer: "J. S. Bach"),
        Lullaby(id: "pachelbel_canon", title: "Canon in D", composer: "Pachelbel"),
        Lullaby(id: "greensleeves", title: "Greensleeves", composer: "Traditional"),
    ]

    static let defaultChoice = SoundChoice.lullaby("brahms_lullaby")

    static let midiExtensions: Set<String> = ["mid", "midi", "kar"]

    static func isMidi(_ fileName: String) -> Bool {
        midiExtensions.contains((fileName as NSString).pathExtension.lowercased())
    }

    static func displayName(forFile name: String) -> String {
        (name as NSString).deletingPathExtension
    }

    /// A file name that doesn't clash with ones already imported: "Song.mp3", "Song 2.mp3", ...
    static func uniqueName(for name: String, existing: Set<String>) -> String {
        let cleaned = name.replacingOccurrences(of: "/", with: "-").replacingOccurrences(of: ":", with: "-")
        guard existing.contains(cleaned) else { return cleaned }
        let base = (cleaned as NSString).deletingPathExtension
        let ext = (cleaned as NSString).pathExtension
        var n = 2
        while true {
            let candidate = ext.isEmpty ? "\(base) \(n)" : "\(base) \(n).\(ext)"
            if !existing.contains(candidate) { return candidate }
            n += 1
        }
    }
}
