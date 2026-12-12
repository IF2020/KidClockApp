#!/usr/bin/env python3
"""Writes MoonRise's bundled lullaby MIDI files.

Every piece below is a public-domain composition (composers who died more than 100 years ago,
or traditional). The note data is MoonRise's own simple arrangement, typed in here by hand rather
than copied from any existing MIDI file, and is dedicated to the public domain under CC0 1.0.
See docs/SOUNDS.md.

Run from the repository root:  python3 tools/make_lullabies.py
It writes the same files to the iOS bundle folder and to the Android raw resources folder.
No third-party packages needed.
"""
import os
import struct

PPQ = 480
NAMES = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}


def midi(note):
    """'C#4' -> 61 (middle C = C4 = 60)."""
    pc = NAMES[note[0]]
    rest = note[1:]
    while rest and rest[0] in "#b":
        pc += 1 if rest[0] == "#" else -1
        rest = rest[1:]
    return 12 * (int(rest) + 1) + pc


class Piece:
    def __init__(self, title, bpm, beats_per_bar):
        self.title = title
        self.bpm = bpm
        self.beats_per_bar = beats_per_bar
        self.events = []  # (start_beat, dur_beats, midi, velocity, channel)

    def add(self, start, dur, note, vel, ch):
        self.events.append((start, dur, midi(note), vel, ch))

    def melody(self, start, notes, vel=78, ch=0):
        """notes: [(name or None for rest, beats)]. Returns the beat after the last note."""
        t = start
        for name, dur in notes:
            if name:
                self.add(t, dur, name, vel, ch)
            t += dur
        return t

    def write(self, path):
        def vlq(n):
            out = [n & 0x7F]
            n >>= 7
            while n:
                out.append((n & 0x7F) | 0x80)
                n >>= 7
            return bytes(reversed(out))

        raw = []  # (tick, order, bytes); note-offs sort before note-ons at the same tick
        for start, dur, note, vel, ch in self.events:
            on = round(start * PPQ)
            off = round((start + dur) * PPQ)
            raw.append((on, 1, bytes([0x90 | ch, note, vel])))
            raw.append((off, 0, bytes([0x80 | ch, note, 0])))
        raw.sort(key=lambda e: (e[0], e[1], e[2]))

        track = bytearray()
        title = self.title.encode("ascii")
        track += b"\x00\xFF\x03" + vlq(len(title)) + title
        track += b"\x00\xFF\x51\x03" + struct.pack(">I", round(60_000_000 / self.bpm))[1:]
        track += b"\x00\xFF\x58\x04" + bytes([self.beats_per_bar, 2, 24, 8])
        # Program changes so other players pick gentle instruments: music box melody, piano accompaniment.
        track += b"\x00\xC0\x0A" + b"\x00\xC1\x00"
        last = 0
        for tick, _, data in raw:
            track += vlq(tick - last) + data
            last = tick
        track += b"\x00\xFF\x2F\x00"
        with open(path, "wb") as f:
            f.write(b"MThd" + struct.pack(">IHHH", 6, 0, 1, PPQ))
            f.write(b"MTrk" + struct.pack(">I", len(track)) + track)


def chord_bar(p, start, bass, chord, beats=3, vel=46):
    """Waltz-style left hand: bass on beat 1, soft chord on the remaining beats."""
    p.add(start, beats, bass, vel + 6, 1)
    for b in range(1, beats):
        for n in chord:
            p.add(start + b, 1, n, vel - 6, 1)


# ---------------------------------------------------------------------------------------------
def brahms():
    """Johannes Brahms (1833-1897), Wiegenlied Op. 49 No. 4 (1868). Arranged in C major."""
    p = Piece("Brahms - Wiegenlied (Lullaby), Op. 49 No. 4", 66, 3)
    tune = [
        ("E4", .5), ("E4", .5),
        ("G4", 1.5), ("E4", .5), ("E4", 1),
        ("G4", 2), ("E4", .5), ("G4", .5),
        ("C5", 1), ("B4", 1.5), ("A4", .5),
        ("A4", 1), ("G4", 1), ("D4", .5), ("E4", .5),
        ("F4", 1), ("D4", 1), ("D4", .5), ("E4", .5),
        ("F4", 2), ("D4", .5), ("F4", .5),
        ("B4", .5), ("A4", .5), ("G4", 1), ("B4", 1),
        ("C5", 2), ("C4", .5), ("C4", .5),
        ("C5", 2), ("A4", .5), ("F4", .5),
        ("G4", 2), ("E4", .5), ("C4", .5),
        ("F4", 1), ("G4", 1), ("A4", 1),
        ("G4", 2), ("C4", .5), ("C4", .5),
        ("C5", 2), ("A4", .5), ("F4", .5),
        ("G4", 2), ("E4", .5), ("C4", .5),
        ("F4", 1), ("E4", 1), ("D4", 1),
        ("C4", 3),
    ]
    C, G7, F = ("C3", ["E3", "G3"]), ("G2", ["F3", "B3"]), ("F2", ["A3", "C4"])
    harmony = [C, C, G7, G7, G7, G7, G7, C, F, C, F, C, F, C, G7, C]
    # Verse 1 ends with the pickup into verse 2, which then starts on its first full bar.
    first = tune[:-1] + [("C4", 2), ("E4", .5), ("E4", .5)]
    t = p.melody(0, first, vel=74)
    p.melody(t, tune[2:], vel=64)
    # Left hand: bars start after the one-beat pickup; 16 bars per verse.
    for verse in range(2):
        for i, (bass, chord) in enumerate(harmony):
            chord_bar(p, 1 + verse * 48 + i * 3, bass, chord, vel=46 if verse == 0 else 40)
    return p


def mozart():
    """W. A. Mozart (1756-1791), theme of 12 Variations on "Ah vous dirai-je, Maman", K. 265 (1781)."""
    p = Piece("Mozart - Ah vous dirai-je, Maman (theme), K. 265", 76, 2)
    a = [("C5", 1), ("C5", 1), ("G5", 1), ("G5", 1), ("A5", 1), ("A5", 1), ("G5", 2),
         ("F5", 1), ("F5", 1), ("E5", 1), ("E5", 1), ("D5", 1), ("D5", 1), ("C5", 2)]
    b = [("G5", 1), ("G5", 1), ("F5", 1), ("F5", 1), ("E5", 1), ("E5", 1), ("D5", 2)]
    tune = a + b + b + a
    alberti = {
        "C": ["C3", "G3", "E3", "G3"],
        "F": ["C3", "A3", "F3", "A3"],
        "G": ["B2", "G3", "F3", "G3"],
    }
    harmony = "CCFC FCGC CGCG CGCG CCFC FCGC".replace(" ", "")
    t = 0
    for verse in range(2):
        start = t
        t = p.melody(start, tune, vel=72 if verse == 0 else 62)
        for i, ch in enumerate(harmony):
            for k, n in enumerate(alberti[ch]):
                p.add(start + i * 2 + k * .5, .5, n, 40, 1)
    p.add(t, 4, "C3", 40, 1)
    p.add(t, 4, "E4", 36, 1)
    p.add(t, 4, "C5", 50, 0)
    return p


def bach():
    """J. S. Bach (1685-1750), Prelude in C major, BWV 846 (Well-Tempered Clavier I, 1722).
    Bars 1-32 follow Bach's chords; the last bars are simplified."""
    p = Piece("Bach - Prelude in C major, BWV 846", 60, 4)
    bars = """C4 E4 G4 C5 E5|C4 D4 A4 D5 F5|B3 D4 G4 D5 F5|C4 E4 G4 C5 E5|C4 E4 A4 E5 A5|C4 D4 F#4 A4 D5|
    B3 D4 G4 D5 G5|B3 C4 E4 G4 C5|A3 C4 E4 G4 C5|D3 A3 D4 F#4 C5|G3 B3 D4 G4 B4|G3 Bb3 E4 G4 C#5|
    F3 A3 D4 A4 D5|F3 Ab3 D4 F4 B4|E3 G3 C4 G4 C5|E3 F3 A3 C4 F4|D3 F3 A3 C4 F4|G2 D3 G3 B3 F4|
    C3 E3 G3 C4 E4|C3 G3 Bb3 C4 E4|F2 F3 A3 C4 E4|F#2 C3 A3 C4 Eb4|Ab2 F3 B3 C4 D4|G2 F3 G3 B3 D4|
    G2 E3 G3 C4 E4|G2 D3 G3 C4 F4|G2 D3 G3 B3 F4|G2 Eb3 A3 C4 F#4|G2 E3 G3 C4 G4|G2 D3 G3 C4 F4|
    G2 D3 G3 B3 F4|C2 C3 G3 Bb3 E4|C2 C3 F3 A3 F4|C2 B2 G3 D4 F4"""
    t = 0
    for bar in bars.split("|"):
        n = bar.split()
        for half in range(2):
            s = t + half * 2
            p.add(s, 2, n[0], 44, 1)
            p.add(s + .25, 1.75, n[1], 44, 1)
            for k, idx in enumerate([2, 3, 4, 2, 3, 4]):
                p.add(s + .5 + k * .25, .5, n[idx], 58 if idx == 4 else 52, 0)
        t += 4
    for n in ["C2", "C3", "E4", "G4", "C5"]:
        p.add(t, 6, n, 48, 0 if n[-1] in "45" else 1)
    return p


def pachelbel():
    """Johann Pachelbel (1653-1706), Canon in D (c. 1694). A short arrangement of the opening."""
    p = Piece("Pachelbel - Canon in D", 54, 4)
    bass = ["D3", "A2", "B2", "F#2", "G2", "D2", "G2", "A2"]
    chords = [["F#3", "A3", "D4"], ["E3", "A3", "C#4"], ["F#3", "B3", "D4"], ["F#3", "A3", "C#4"],
              ["G3", "B3", "D4"], ["F#3", "A3", "D4"], ["G3", "B3", "D4"], ["E3", "A3", "C#4"]]
    v1 = [(n, 1) for n in "F#5 E5 D5 C#5 B4 A4 B4 C#5".split()]
    v2 = [(n, 1) for n in "D5 C#5 B4 A4 G4 F#4 G4 E4".split()]
    v3 = [(n, .5) for n in "D4 F#4 A4 G4 F#4 D4 F#4 E4 D4 B3 D4 A4 G4 B4 A4 G4".split()]
    v3_high = [(n[:-1] + str(int(n[-1]) + 1), d) for n, d in v3]
    plan = [[], [v1], [v1, v2], [v2, v3_high], [v1, v3_high], [v2, v3], [v1, v2], [v1]]
    for c, voices in enumerate(plan):
        t = c * 8
        for i, b in enumerate(bass):
            p.add(t + i, 1, b, 50, 1)
            for n in chords[i]:
                p.add(t + i, 1, n, 30, 1)
        for k, v in enumerate(voices):
            p.melody(t, v, vel=66 if k == 0 else 54, ch=0)
    t = len(plan) * 8
    for n, v, ch in [("D2", 48, 1), ("A3", 34, 1), ("F#4", 40, 0), ("D5", 56, 0)]:
        p.add(t, 6, n, v, ch)
    return p


def greensleeves():
    """Greensleeves, traditional English tune (16th century). Arranged in A minor."""
    p = Piece("Greensleeves (traditional)", 84, 3)
    verse_a = [("C5", 2), ("D5", 1), ("E5", 1.5), ("F5", .5), ("E5", 1), ("D5", 2), ("B4", 1),
               ("G4", 1.5), ("A4", .5), ("B4", 1)]
    tune = (
        [("A4", 1)] + verse_a + [("C5", 2), ("A4", 1), ("A4", 1.5), ("G#4", .5), ("A4", 1), ("B4", 2), ("G#4", 1),
                                 ("E4", 2), ("A4", 1)]
        + verse_a + [("C5", 1.5), ("B4", .5), ("A4", 1), ("G#4", 1.5), ("F#4", .5), ("G#4", 1), ("A4", 3), (None, 3)]
        + [("G5", 3), ("G5", 1.5), ("F#5", .5), ("E5", 1), ("D5", 2), ("B4", 1), ("G4", 1.5), ("A4", .5), ("B4", 1),
           ("C5", 2), ("A4", 1), ("A4", 1.5), ("G#4", .5), ("A4", 1), ("B4", 2), ("G#4", 1), ("E4", 3)]
        + [("G5", 3), ("G5", 1.5), ("F#5", .5), ("E5", 1), ("D5", 2), ("B4", 1), ("G4", 1.5), ("A4", .5), ("B4", 1),
           ("C5", 1.5), ("B4", .5), ("A4", 1), ("G#4", 1.5), ("F#4", .5), ("G#4", 1), ("A4", 3), (None, 3)]
    )
    Am, C, G, Em, E, F = (("A2", ["C4", "E4"]), ("C3", ["E3", "G3"]), ("G2", ["B3", "D4"]),
                          ("E2", ["G3", "B3"]), ("E2", ["G#3", "B3"]), ("F2", ["A3", "C4"]))
    harmony = [Am, C, G, Em, Am, Am, E, E, Am, C, G, Em, F, E, Am, Am,
               C, Em, G, Em, Am, Am, E, E, C, Em, G, Em, F, E, Am, Am]
    end = p.melody(0, tune, vel=72)
    for i, (bass, chord) in enumerate(harmony):
        chord_bar(p, 1 + i * 3, bass, chord, vel=44)
    assert end == 1 + len(harmony) * 3, end
    return p


PIECES = {
    "brahms_lullaby": brahms,
    "mozart_twinkle": mozart,
    "bach_prelude": bach,
    "pachelbel_canon": pachelbel,
    "greensleeves": greensleeves,
}

if __name__ == "__main__":
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    outs = [os.path.join(root, "KidClockApp", "Sounds"), os.path.join(root, "android", "app", "src", "main", "res", "raw")]
    for name, make in PIECES.items():
        piece = make()
        for out in outs:
            os.makedirs(out, exist_ok=True)
            piece.write(os.path.join(out, name + ".mid"))
        beats = max(s + d for s, d, *_ in piece.events)
        print(f"{name}.mid  {len(piece.events)} notes  {beats * 60 / piece.bpm:.0f} s")
