"""Sintetizza da zero tutti i suoni della mod e li salva in OGG.

Uso: python tools/suoni.py   (servono numpy e soundfile; in alternativa la sola libsndfile in .strumenti)
"""
import ctypes
import json
from pathlib import Path

import numpy as np

RATE = 44_100
ROOT = Path(__file__).resolve().parent.parent
OUTPUT = ROOT / "src/main/resources/assets/legacyheroes/sounds"
INDEX = ROOT / "src/main/resources/assets/legacyheroes/sounds.json"
random = np.random.default_rng(85)


# ------------------------------------------------------------ Strumenti

def time(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def sweep(points, seconds, shape=np.sin):
    """Un oscillatore la cui frequenza passa per i punti (istante, hertz)."""
    t = time(seconds)
    instants, values = zip(*points)
    frequency = np.exp(np.interp(t, instants, np.log(values)))
    return shape(2.0 * np.pi * np.cumsum(frequency) / RATE)


def saw(phase):
    return 2.0 * ((phase / (2.0 * np.pi)) % 1.0) - 1.0


def band_noise(seconds, low, high, slope=1.0):
    """Rumore in una banda. È costruito nello spettro, quindi si ripete senza stacchi."""
    count = int(seconds * RATE)
    frequencies = np.fft.rfftfreq(count, 1.0 / RATE)
    spectrum = random.normal(size=frequencies.size) + 1j * random.normal(size=frequencies.size)
    safe = np.maximum(frequencies, 1.0)
    shape = 1.0 / (1.0 + (low / safe) ** 4) / (1.0 + (safe / high) ** 4) * (safe / low) ** -(slope - 1.0)
    signal = np.fft.irfft(spectrum * shape, count)
    return signal / np.max(np.abs(signal))


def envelope(seconds, *points):
    instants, values = zip(*points)
    return np.interp(time(seconds), instants, values)


def decay(seconds, half_life, attack=0.003):
    t = time(seconds)
    return np.minimum(1.0, t / attack) * 0.5 ** (t / half_life)


def filtered(signal, low, high):
    spectrum = np.fft.rfft(signal)
    frequencies = np.maximum(np.fft.rfftfreq(signal.size, 1.0 / RATE), 1.0)
    return np.fft.irfft(spectrum / (1.0 + (low / frequencies) ** 4) / (1.0 + (frequencies / high) ** 4), signal.size)


def echo(signal, seconds, tail=0.8, amount=0.35):
    """Una coda di riverbero fatta di rumore che svanisce."""
    impulse = band_noise(tail, 200, 5_000) * decay(tail, tail / 6.0)
    size = signal.size + impulse.size
    wet = np.fft.irfft(np.fft.rfft(signal, size) * np.fft.rfft(impulse, size), size)
    dry = np.pad(signal, (0, impulse.size))
    mixed = dry + amount * wet / (np.max(np.abs(wet)) + 1e-9) * np.max(np.abs(signal))
    return mixed[:int(seconds * RATE)]


def place(target, signal, second):
    start = int(second * RATE)
    end = min(target.size, start + signal.size)
    if end > start:
        target[start:end] += signal[:end - start]
    return target


def warm(signal, drive=1.6):
    return np.tanh(signal * drive) / np.tanh(drive)


# ------------------------------------------------------------ Iron Man

def thruster():
    seconds = 4.0
    t = time(seconds)
    rumble = band_noise(seconds, 45, 260, 1.4)
    jet = band_noise(seconds, 500, 2_400, 1.3)
    hiss = band_noise(seconds, 3_000, 9_000)
    # Frequenze multiple di un quarto di hertz: alla fine del ciclo l'onda è di nuovo al punto di partenza
    whine = sum(np.sin(2 * np.pi * f * t + 0.6 * np.sin(2 * np.pi * 5.5 * t)) / n for n, f in enumerate((742.0, 1_113.5, 1_484.25), 1))
    flutter = 1.0 + 0.16 * np.sin(2 * np.pi * 11.0 * t) + 0.10 * np.sin(2 * np.pi * 17.25 * t)
    return warm(0.95 * rumble * flutter + 0.48 * jet * flutter + 0.13 * hiss + 0.10 * whine)


def thruster_inside():
    seconds = 4.0
    t = time(seconds)
    rumble = band_noise(seconds, 38, 170, 1.6)
    body = band_noise(seconds, 160, 520, 1.5)
    hum = np.sin(2 * np.pi * 61.0 * t) + 0.5 * np.sin(2 * np.pi * 122.0 * t) + 0.25 * np.sin(2 * np.pi * 183.0 * t)
    return warm(0.9 * rumble + 0.3 * body + 0.22 * hum, 1.3)


def repulsor():
    seconds = 0.9
    signal = np.zeros(int(seconds * RATE))
    place(signal, 0.30 * sweep([(0, 900), (0.09, 2_900)], 0.09) * envelope(0.09, (0, 0), (0.08, 1), (0.09, 0.2)), 0.0)
    blast = 0.55 * sweep([(0, 1_900), (0.06, 620), (0.5, 130)], 0.6) * decay(0.6, 0.075)
    blast += 0.25 * sweep([(0, 3_100), (0.08, 900), (0.5, 210)], 0.6, saw) * decay(0.6, 0.045)
    blast += 0.65 * band_noise(0.6, 300, 4_500, 1.2) * decay(0.6, 0.06)
    blast += 0.7 * sweep([(0, 150), (0.2, 48)], 0.6) * decay(0.6, 0.10)
    place(signal, blast, 0.075)
    return echo(warm(signal), seconds, 0.5, 0.22)


def charge():
    seconds = 1.7
    tone = sweep([(0, 260), (1.2, 1_450), (1.7, 1_620)], seconds)
    upper = sweep([(0, 392), (1.2, 2_190), (1.7, 2_440)], seconds)
    shimmer = 1.0 + 0.35 * np.sin(2 * np.pi * np.cumsum(np.interp(time(seconds), (0, 1.7), (9, 34))) / RATE)
    air = band_noise(seconds, 1_800, 7_500) * envelope(seconds, (0, 0), (1.2, 0.35), (1.7, 0.2))
    return warm((0.45 * tone + 0.25 * upper) * shimmer * envelope(seconds, (0, 0), (0.15, 0.5), (1.3, 1), (1.7, 0)) + air)


def suit_online():
    seconds = 1.8
    signal = np.zeros(int(seconds * RATE))
    place(signal, 0.8 * sweep([(0, 34), (0.5, 88)], 1.0) * envelope(1.0, (0, 0), (0.35, 1), (1.0, 0)), 0.0)
    place(signal, 0.35 * sweep([(0, 210), (0.7, 1_180)], 0.8) * envelope(0.8, (0, 0), (0.6, 1), (0.8, 0)), 0.0)
    for index, note in enumerate((587.3, 880.0, 1_174.7)):
        chime = (np.sin(2 * np.pi * note * time(0.8)) + 0.3 * np.sin(4 * np.pi * note * time(0.8))) * decay(0.8, 0.13)
        place(signal, 0.42 * chime, 0.72 + index * 0.10)
    return echo(warm(signal), seconds, 0.9, 0.3)


def nanites():
    """Migliaia di scaglie che si agganciano: grani metallici sempre più fitti."""
    seconds = 2.2
    signal = 0.16 * band_noise(seconds, 2_600, 8_500) * envelope(seconds, (0, 0), (0.4, 1), (1.7, 0.8), (2.2, 0))
    for _ in range(620):
        when = seconds * 0.92 * random.beta(1.6, 1.5)
        length = random.uniform(0.012, 0.05)
        pitch = random.uniform(1_900, 7_200)
        grain = np.sin(2 * np.pi * pitch * time(length)) * decay(length, length / 5.0, 0.001)
        place(signal, random.uniform(0.06, 0.24) * grain, when)
    signal += 0.22 * sweep([(0, 170), (1.8, 520), (2.2, 560)], seconds, saw) * envelope(seconds, (0, 0), (0.5, 0.5), (1.8, 0.7), (2.2, 0)) \
        * (0.6 + 0.4 * np.sin(2 * np.pi * 27 * time(seconds)))
    return echo(warm(filtered(signal, 180, 9_000)), seconds, 0.5, 0.2)


def servo():
    seconds = 0.55
    motor = sweep([(0, 190), (0.12, 640), (0.38, 610), (0.5, 230)], seconds, saw)
    motor += 0.5 * sweep([(0, 570), (0.12, 1_930), (0.38, 1_840), (0.5, 700)], seconds)
    signal = 0.35 * filtered(motor, 250, 3_600) * envelope(seconds, (0, 0), (0.05, 1), (0.40, 0.9), (0.5, 0), (0.55, 0))
    clank = sum(np.sin(2 * np.pi * f * time(0.16)) for f in (1_310, 2_140, 3_470)) * decay(0.16, 0.022, 0.001)
    place(signal, 0.26 * clank, 0.39)
    return warm(signal)


def unibeam():
    """Il raggio dal petto: uno strappo, poi un fascio pieno che vibra e si spegne."""
    seconds = 3.6
    t = time(seconds)
    body = envelope(seconds, (0, 0), (0.05, 1), (0.5, 0.85), (2.7, 0.75), (3.6, 0))
    drone = sum(saw(2 * np.pi * f * t + 0.4 * np.sin(2 * np.pi * 6.0 * t)) / n for n, f in enumerate((73.4, 110.6, 147.2, 221.0), 1))
    ring = sum(np.sin(2 * np.pi * f * t + 1.5 * np.sin(2 * np.pi * 23.0 * t)) for f in (587.0, 883.0, 1_178.0)) / 3
    signal = (0.42 * filtered(drone, 60, 2_200) + 0.5 * band_noise(seconds, 260, 3_600, 1.3) + 0.24 * ring) * body
    signal *= 0.82 + 0.18 * np.sin(2 * np.pi * 31.0 * t)
    signal += 1.1 * sweep([(0, 190), (0.25, 52), (3.6, 40)], seconds) * decay(seconds, 0.5)
    signal += 0.8 * band_noise(seconds, 400, 7_000) * decay(seconds, 0.05, 0.001)
    return echo(warm(signal, 2.2), seconds, 0.9, 0.25)


# ------------------------------------------------------------ Spider-Man e Doctor Strange

def web():
    seconds = 0.5
    zip_noise = band_noise(seconds, 1_400, 7_800) * envelope(seconds, (0, 0), (0.012, 1), (0.09, 0.45), (0.3, 0.12), (0.5, 0))
    whip = 0.4 * sweep([(0, 3_600), (0.06, 1_300), (0.3, 420)], seconds) * decay(seconds, 0.05)
    thwip = 0.5 * band_noise(seconds, 500, 1_900) * decay(seconds, 0.025)
    return warm(0.75 * zip_noise + whip + thwip)


def magic():
    seconds = 1.5
    t = time(seconds)
    signal = np.zeros(t.size)
    for note, delay in ((220.0, 0.0), (330.0, 0.05), (440.0, 0.10), (659.3, 0.15), (987.8, 0.20)):
        tone = sum(np.sin(2 * np.pi * note * ratio * time(1.2)) / (1 + 2 * n) for n, ratio in enumerate((1.0, 2.01, 3.98)))
        place(signal, 0.17 * tone * decay(1.2, 0.22, 0.03), delay)
    signal += 0.30 * band_noise(seconds, 900, 6_500) * envelope(seconds, (0, 0), (0.08, 1), (0.35, 0.3), (1.5, 0)) * (0.55 + 0.45 * np.sin(2 * np.pi * 19 * t))
    signal += 0.35 * sweep([(0, 70), (0.25, 160), (1.4, 60)], seconds) * decay(seconds, 0.25, 0.04)
    return echo(warm(signal), seconds, 1.0, 0.4)


def sparks(seconds, count):
    signal = np.zeros(int(seconds * RATE))
    for _ in range(count):
        length = random.uniform(0.004, 0.02)
        place(signal, random.uniform(0.1, 0.5) * band_noise(length, 2_500, 9_000) * decay(length, length / 4.0, 0.0005),
              random.uniform(0.0, seconds - length))
    return signal


def portal():
    seconds = 2.2
    spin = 0.6 * band_noise(seconds, 400, 3_800, 1.2) * envelope(seconds, (0, 0), (0.7, 1), (1.4, 0.6), (2.2, 0))
    rate = np.interp(time(seconds), (0, 1.0, 2.2), (4, 15, 12))
    spin *= 0.55 + 0.45 * np.sin(2 * np.pi * np.cumsum(rate) / RATE)
    deep = 0.4 * sweep([(0, 55), (0.9, 118), (2.2, 92)], seconds) * envelope(seconds, (0, 0), (0.8, 1), (2.2, 0))
    crackle = sparks(seconds, 260) * envelope(seconds, (0, 0.4), (0.8, 1), (2.2, 0))
    return echo(warm(spin + deep + 0.8 * crackle), seconds, 0.8, 0.25)


def portal_hum():
    seconds = 3.0
    t = time(seconds)
    spin = 0.55 * band_noise(seconds, 350, 3_000, 1.3) * (0.6 + 0.4 * np.sin(2 * np.pi * 12 * t))
    deep = 0.35 * np.sin(2 * np.pi * 92 * t) + 0.15 * np.sin(2 * np.pi * 138 * t)
    return warm(spin + deep + 0.5 * sparks(seconds, 240), 1.2)


def time_stone():
    """Rintocchi che rallentano fino a fermarsi, sopra un accordo che va all'indietro."""
    seconds = 3.4
    t = time(seconds)
    signal = np.zeros(t.size)
    swell = sum(np.sin(2 * np.pi * f * t + 0.8 * np.sin(2 * np.pi * 0.7 * t)) for f in (196.0, 293.7, 440.0, 587.3)) / 4
    signal += 0.45 * swell * envelope(seconds, (0, 0), (1.5, 1), (1.62, 0.2), (3.4, 0))
    signal += 0.25 * band_noise(seconds, 1_200, 6_000) * envelope(seconds, (0, 0), (1.5, 1), (1.56, 0), (3.4, 0))
    moment, gap = 0.1, 0.11
    while moment < 3.0:
        tick = sum(np.sin(2 * np.pi * f * time(0.25)) for f in (2_380, 3_870, 5_120)) * decay(0.25, 0.03, 0.001)
        place(signal, 0.14 * tick, moment)
        moment += gap
        gap *= 1.17
    place(signal, 0.8 * sweep([(0, 95), (0.6, 38)], 1.4) * decay(1.4, 0.25), 1.55)
    return echo(warm(signal), seconds, 1.4, 0.45)


# ------------------------------------------------------------ Hulk

def throat(seconds, pitch, volume, roughness=0.5):
    """Una voce: impulsi di gola irregolari attraverso le risonanze della bocca spalancata."""
    t = time(seconds)
    instants, values = zip(*pitch)
    wobble = np.interp(t, np.linspace(0, seconds, int(seconds * 38) + 2), random.normal(size=int(seconds * 38) + 2))
    frequency = np.interp(t, instants, values) * (1.0 + 0.055 * wobble)
    source = saw(2 * np.pi * np.cumsum(frequency) / RATE)
    sub = np.sign(np.sin(np.pi * np.cumsum(frequency) / RATE))
    growl = 1.0 - roughness * (0.5 + 0.5 * np.sin(2 * np.pi * np.cumsum(np.interp(t, (0, seconds), (31, 24))) / RATE))
    air = band_noise(seconds, 350, 3_400, 1.4)
    voice = (source + 0.6 * sub) * growl + 0.8 * air * growl
    mouth = sum(gain * filtered(voice, center * 0.78, center * 1.28) for center, gain in ((330, 1.0), (690, 1.0), (1_150, 0.6), (2_500, 0.28)))
    chest = 0.7 * filtered(voice, 45, 180)
    return (mouth + chest) * envelope(seconds, *volume)


def hulk_roar():
    seconds = 2.6
    voice = throat(seconds, [(0, 78), (0.35, 128), (1.4, 118), (2.3, 66)], [(0, 0), (0.09, 0.8), (0.4, 1), (1.6, 0.9), (2.2, 0.2), (2.6, 0)], 0.6)
    return echo(warm(voice, 3.0), seconds, 1.4, 0.4)


def hulk_transform():
    """Battito che accelera, ossa e stoffa che cedono, poi il ringhio che sale."""
    seconds = 3.4
    signal = np.zeros(int(seconds * RATE))
    moment = 0.05
    gap = 0.62
    while moment < 2.3:
        for offset, strength in ((0.0, 1.0), (0.14, 0.65)):
            place(signal, 0.8 * strength * sweep([(0, 92), (0.12, 38)], 0.24) * decay(0.24, 0.045), moment + offset * gap / 0.62)
        moment += gap
        gap = max(0.2, gap * 0.80)
    for _ in range(26):
        length = random.uniform(0.03, 0.09)
        crack = band_noise(length, 500, 4_800) * decay(length, length / 6.0, 0.0008)
        place(signal, random.uniform(0.15, 0.5) * crack, random.uniform(0.7, 2.7))
    for when in (1.0, 1.55, 2.05):
        tear = band_noise(0.3, 1_200, 6_500) * envelope(0.3, (0, 0), (0.03, 1), (0.25, 0.5), (0.3, 0)) * (0.5 + 0.5 * np.sign(np.sin(2 * np.pi * 55 * time(0.3))))
        place(signal, 0.25 * tear, when)
    signal += 0.6 * throat(seconds, [(0, 52), (1.6, 66), (2.9, 98), (3.4, 90)], [(0, 0), (0.6, 0.25), (1.9, 0.6), (2.9, 1), (3.4, 0)], 0.7)
    return echo(warm(signal, 2.2), seconds, 0.8, 0.25)


def hulk_clap():
    seconds = 2.0
    signal = 0.9 * band_noise(seconds, 180, 5_200, 1.3) * decay(seconds, 0.05, 0.001)
    signal += 1.0 * sweep([(0, 125), (0.4, 31)], seconds) * decay(seconds, 0.22)
    place(signal, 0.5 * band_noise(1.6, 60, 700, 1.5) * envelope(1.6, (0, 0), (0.15, 1), (1.6, 0)), 0.05)
    return echo(warm(signal, 2.4), seconds, 1.4, 0.45)


def heavy_hit():
    seconds = 0.9
    signal = 1.0 * sweep([(0, 170), (0.12, 58), (0.6, 34)], seconds) * decay(seconds, 0.11)
    signal += 0.7 * band_noise(seconds, 120, 2_600, 1.4) * decay(seconds, 0.035, 0.001)
    for _ in range(14):
        length = random.uniform(0.02, 0.06)
        place(signal, random.uniform(0.05, 0.2) * band_noise(length, 400, 3_200) * decay(length, length / 5), random.uniform(0.06, 0.5))
    return echo(warm(signal, 2.0), seconds, 0.6, 0.25)


SOUNDS = {
    "thruster": thruster, "thruster_inside": thruster_inside, "repulsor": repulsor, "charge": charge,
    "suit_online": suit_online, "nanites": nanites, "servo": servo, "web": web, "magic": magic, "portal": portal,
    "portal_hum": portal_hum, "time": time_stone, "hulk_transform": hulk_transform, "hulk_roar": hulk_roar,
    # I nuovi vanno in fondo: il generatore casuale è uno solo e gli altri suoni restano identici
    "hulk_clap": hulk_clap, "heavy_hit": heavy_hit, "unibeam": unibeam,
}


# ------------------------------------------------------------ Salvataggio

class SoundInfo(ctypes.Structure):
    _fields_ = [("frames", ctypes.c_int64), ("samplerate", ctypes.c_int), ("channels", ctypes.c_int),
                ("format", ctypes.c_int), ("sections", ctypes.c_int), ("seekable", ctypes.c_int)]


def save(path, signal):
    signal = (0.89 * signal / np.max(np.abs(signal))).astype(np.float32)
    try:
        import soundfile
        soundfile.write(path, signal, RATE, format="OGG", subtype="VORBIS")
        return
    except ImportError:
        library = ctypes.CDLL(str(ROOT / ".strumenti/libsndfile.dll"))
    library.sf_wchar_open.restype = ctypes.c_void_p
    library.sf_wchar_open.argtypes = [ctypes.c_wchar_p, ctypes.c_int, ctypes.POINTER(SoundInfo)]
    library.sf_writef_float.restype = ctypes.c_int64
    library.sf_writef_float.argtypes = [ctypes.c_void_p, ctypes.POINTER(ctypes.c_float), ctypes.c_int64]
    library.sf_close.argtypes = [ctypes.c_void_p]
    info = SoundInfo(0, RATE, 1, 0x200000 | 0x0060, 0, 0)
    file = library.sf_wchar_open(str(path), 0x20, ctypes.byref(info))
    if not file:
        raise RuntimeError(f"Non riesco a scrivere {path}")
    for start in range(0, signal.size, 4_096):
        # A blocchi: l'encoder Vorbis usa la pila e un'unica scrittura enorme la esaurirebbe
        block = np.ascontiguousarray(signal[start:start + 4_096])
        library.sf_writef_float(file, block.ctypes.data_as(ctypes.POINTER(ctypes.c_float)), block.size)
    library.sf_close(file)


def main():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    index = {}
    for name, build in SOUNDS.items():
        signal = build()
        save(OUTPUT / f"{name}.ogg", signal)
        index[name] = {"subtitle": f"subtitles.legacyheroes.{name}", "sounds": [f"legacyheroes:{name}"]}
        print(f"{name}: {signal.size / RATE:.1f} s, {(OUTPUT / f'{name}.ogg').stat().st_size // 1024} kB")
    INDEX.write_text(json.dumps(index, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
