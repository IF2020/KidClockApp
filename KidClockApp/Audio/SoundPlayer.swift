import AVFoundation
import Combine

/// Plays the sleep sounds: bundled lullabies (rendered from MIDI on the device), generated noise,
/// or audio files the parent imported. Loops until stopped or until the sleep timer runs out.
@MainActor
final class SoundPlayer: ObservableObject {
    static let shared = SoundPlayer()

    @Published private(set) var nowPlaying: SoundChoice?
    @Published private(set) var isLoading = false
    @Published private(set) var timer: SleepTimer?
    @Published private(set) var remaining: TimeInterval = 0
    @Published private(set) var importedFiles: [String] = []
    @Published var errorMessage: String?

    private var volume: Float = 0.5
    private var engine: AVAudioEngine?
    private var node: AVAudioPlayerNode?
    private var filePlayer: AVAudioPlayer?
    private var ticker: Timer?
    private var loadTask: Task<Void, Never>?
    private var cached: (choice: SoundChoice, buffer: AVAudioPCMBuffer)?

    private init() {
        refreshImported()
        NotificationCenter.default.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] note in
            let raw = note.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt
            guard raw == AVAudioSession.InterruptionType.ended.rawValue else { return }
            Task { @MainActor in self?.resumeAfterInterruption() }
        }
    }

    var isPlaying: Bool { nowPlaying != nil }

    // MARK: Playback

    func play(_ choice: SoundChoice, timerMinutes: Int, volume: Double) {
        stop()
        self.volume = Float(volume)
        nowPlaying = choice
        errorMessage = nil
        timer = timerMinutes > 0 ? SleepTimer(start: Date(), minutes: timerMinutes) : nil
        remaining = timer.map { $0.remaining(at: Date()) } ?? 0
        updateTicker()

        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
            // Nothing here needs quick reactions, so ask for big buffers: the processor wakes less often.
            try? AVAudioSession.sharedInstance().setPreferredIOBufferDuration(0.09)
            try AVAudioSession.sharedInstance().setActive(true)
        } catch {
            // Playback still usually works with the default session.
        }

        if case .file(let name) = choice, !SoundCatalog.isMidi(name) {
            do {
                let player = try AVAudioPlayer(contentsOf: Self.importFolder.appendingPathComponent(name))
                player.numberOfLoops = -1
                player.volume = currentVolume
                player.play()
                filePlayer = player
            } catch {
                fail("This file can't be played. Try an MP3, M4A, WAV or MIDI file.")
            }
            return
        }

        if let cached, cached.choice == choice {
            startEngine(with: cached.buffer)
            return
        }
        isLoading = true
        loadTask = Task { [weak self] in
            let samples = await Task.detached(priority: .userInitiated) { Self.samples(for: choice) }.value
            guard let self, !Task.isCancelled, self.nowPlaying == choice else { return }
            self.isLoading = false
            guard let samples, !samples.isEmpty, let buffer = Self.buffer(from: samples) else {
                self.fail("This sound couldn't be loaded.")
                return
            }
            self.cached = (choice, buffer)
            self.startEngine(with: buffer)
        }
    }

    /// Changes sound while keeping the running timer.
    func switchTo(_ choice: SoundChoice) {
        guard isPlaying, choice != nowPlaying else { return }
        let keep = timer
        play(choice, timerMinutes: 0, volume: Double(volume))
        timer = keep
        if let keep { remaining = keep.remaining(at: Date()) }
        updateTicker()
    }

    /// Starts, changes or cancels the timer for what is playing now.
    func setTimer(minutes: Int) {
        guard isPlaying else { return }
        timer = minutes > 0 ? SleepTimer(start: Date(), minutes: minutes) : nil
        remaining = timer.map { $0.remaining(at: Date()) } ?? 0
        updateTicker()
        applyVolume()
    }

    func setVolume(_ value: Double) {
        volume = Float(value)
        applyVolume()
    }

    func stop() {
        loadTask?.cancel()
        loadTask = nil
        ticker?.invalidate()
        ticker = nil
        node?.stop()
        engine?.stop()
        filePlayer?.stop()
        node = nil
        engine = nil
        filePlayer = nil
        let wasPlaying = nowPlaying != nil
        nowPlaying = nil
        timer = nil
        isLoading = false
        remaining = 0
        if wasPlaying {
            try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
        }
    }

    /// Called when Sleep Mode starts, if the parent asked for the sound to come on with it.
    func startForSleepMode(settings: AppSettings) {
        guard settings.soundWithSleepMode, !isPlaying else { return }
        play(SoundChoice(id: settings.sleepSoundID) ?? SoundCatalog.defaultChoice,
             timerMinutes: settings.sleepTimerMinutes, volume: settings.sleepVolume)
    }

    private var currentVolume: Float {
        volume * Float(timer?.volumeFactor(at: Date()) ?? 1)
    }

    private func applyVolume() {
        node?.volume = currentVolume
        filePlayer?.volume = currentVolume
    }

    /// Counts down only while a timer is set, so a sound left on all night has nothing ticking behind it.
    private func updateTicker() {
        ticker?.invalidate()
        ticker = nil
        guard timer != nil else { return }
        let t = Timer.scheduledTimer(withTimeInterval: 0.5, repeats: true) { [weak self] _ in
            Task { @MainActor in self?.tick() }
        }
        t.tolerance = 0.1
        ticker = t
    }

    private func tick() {
        guard let timer else { return }
        let now = Date()
        remaining = timer.remaining(at: now)
        if timer.isFinished(at: now) {
            stop()
            cached = nil // several MB that nobody needs for the rest of the night
        } else {
            applyVolume()
        }
    }

    private func startEngine(with buffer: AVAudioPCMBuffer) {
        let engine = AVAudioEngine()
        let node = AVAudioPlayerNode()
        engine.attach(node)
        engine.connect(node, to: engine.mainMixerNode, format: buffer.format)
        do {
            try engine.start()
        } catch {
            fail("Audio couldn't start.")
            return
        }
        node.volume = currentVolume
        node.scheduleBuffer(buffer, at: nil, options: .loops)
        node.play()
        self.engine = engine
        self.node = node
    }

    private func resumeAfterInterruption() {
        guard isPlaying else { return }
        try? AVAudioSession.sharedInstance().setActive(true)
        if let engine, let node, !engine.isRunning {
            try? engine.start()
            node.play()
        }
        filePlayer?.play()
    }

    private func fail(_ message: String) {
        stop()
        errorMessage = message
    }

    nonisolated private static func samples(for choice: SoundChoice) -> [Float]? {
        switch choice {
        case .noise(let kind):
            return NoiseSynth.render(kind)
        case .lullaby(let name):
            guard let url = Bundle.main.url(forResource: name, withExtension: "mid"),
                  let data = try? Data(contentsOf: url),
                  let notes = try? MidiSynth.parse(data) else { return nil }
            return MidiSynth.render(notes)
        case .file(let name):
            guard let data = try? Data(contentsOf: importFolder.appendingPathComponent(name)),
                  let notes = try? MidiSynth.parse(data) else { return nil }
            return MidiSynth.render(notes)
        }
    }

    nonisolated private static func buffer(from samples: [Float]) -> AVAudioPCMBuffer? {
        guard let format = AVAudioFormat(standardFormatWithSampleRate: MidiSynth.sampleRate, channels: 1),
              let buffer = AVAudioPCMBuffer(pcmFormat: format, frameCapacity: AVAudioFrameCount(samples.count)),
              let channel = buffer.floatChannelData?[0] else { return nil }
        buffer.frameLength = AVAudioFrameCount(samples.count)
        samples.withUnsafeBufferPointer { channel.update(from: $0.baseAddress!, count: samples.count) }
        return buffer
    }

    // MARK: Imported files (kept inside the app, never uploaded anywhere)

    nonisolated static var importFolder: URL {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        let url = base.appendingPathComponent("ImportedSounds", isDirectory: true)
        try? FileManager.default.createDirectory(at: url, withIntermediateDirectories: true)
        return url
    }

    func refreshImported() {
        let names = (try? FileManager.default.contentsOfDirectory(atPath: Self.importFolder.path)) ?? []
        importedFiles = names.filter { !$0.hasPrefix(".") }.sorted { $0.localizedStandardCompare($1) == .orderedAscending }
    }

    /// Copies a file the parent picked into the app. Returns the stored file name.
    @discardableResult
    func importFile(from url: URL) -> String? {
        let scoped = url.startAccessingSecurityScopedResource()
        defer { if scoped { url.stopAccessingSecurityScopedResource() } }
        let name = SoundCatalog.uniqueName(for: url.lastPathComponent, existing: Set(importedFiles))
        do {
            try FileManager.default.copyItem(at: url, to: Self.importFolder.appendingPathComponent(name))
        } catch {
            errorMessage = "Couldn't import \(url.lastPathComponent)."
            return nil
        }
        refreshImported()
        return name
    }

    func deleteImported(_ name: String) {
        if nowPlaying == .file(name) { stop() }
        if cached?.choice == .file(name) { cached = nil }
        try? FileManager.default.removeItem(at: Self.importFolder.appendingPathComponent(name))
        refreshImported()
    }
}
