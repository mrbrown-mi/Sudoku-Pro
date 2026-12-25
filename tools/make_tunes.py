#!/usr/bin/env python3
"""Generate bundled original tune/chime/sfx WAV assets for Sudoku Pro v1.6.

Replaces the fragile runtime AudioTrack synth stream (silent on device in v1.4/v1.5) with real loop files played by MediaPlayer on
STREAM_MUSIC. Same original note patterns as the old SoundFx.Synth.
22050 Hz mono 16-bit WAV, seamless loop via tail->head crossfade,
normalized to a clearly audible but gentle level.
"""
import math, os, struct, wave

SR = 22050
REST = -99
ROOT = os.path.join(os.path.dirname(__file__), "..", "assets")

# name: step, barSteps, roots, intervals, melody, timbre, noise, volume, decay, melodyOctave
TUNES = {
 "garden":   (.62,8,[48,45,41,43],[0,4,7,11],[12,REST,16,REST,19,REST,16,REST,14,REST,12,REST,9,REST,REST,REST],0,.004,.13,2.2,12),
 "bounce":   (.34,8,[48,43,45,41],[0,4,7],[12,16,19,16,21,19,16,14,12,16,19,24,21,19,16,REST],1,.002,.15,5.5,12),
 "dusk":     (.85,8,[45,41,43,40],[0,3,7,10],[12,REST,REST,15,REST,REST,19,REST,17,REST,REST,15,REST,12,REST,REST],0,.003,.13,1.8,12),
 "quest":    (.42,8,[45,48,43,47],[0,3,7],[12,15,19,15,24,19,15,19,17,15,14,12,14,15,REST,REST],1,.002,.14,4.5,12),
 "santur":   (.27,12,[50,46,48,45],[0,4,7],[12,16,19,24,19,16,21,19,16,14,16,19,12,16,19,24,19,16,14,12,9,12,14,REST],1,.001,.14,7.0,12),
 "musicbox": (.58,8,[48,45,41,43],[0,4,7],[12,REST,19,REST,16,REST,REST,21,REST,19,REST,16,REST,14,REST,REST],2,0,.15,2.6,24),
 "rain":     (.9,4,[45,43,41,43],[0,3,7],[19,REST,REST,REST,16,REST,REST,22,REST,REST,17,REST,REST,REST,14,REST],2,.55,.13,3.0,12),
 "arcade":   (.30,8,[48,45,41,43],[0,4,7],[12,19,16,19,24,19,16,19,21,19,16,14,12,14,16,REST],3,.001,.12,6.0,12),
 "cafe":     (.55,8,[46,43,41,44],[0,4,7,11],[14,REST,17,REST,19,REST,17,14,12,REST,14,REST,17,REST,REST,REST],0,.018,.13,2.4,12),
 "calm":     (.8,8,[48,45,41,43],[0,4,7,11],[19,REST,REST,16,REST,REST,14,REST,12,REST,REST,14,REST,REST,REST,REST],0,.003,.13,1.9,12),
}

def hz(midi): return 440.0 * 2 ** ((midi - 69) / 12.0)

def render(name, seconds):
    step, bar_steps, roots, intervals, melody, timbre, noise, vol, decay, octv = TUNES[name]
    n = int(seconds * SR)
    out = [0.0] * n
    noise_state = 0.0
    rng = 0x9E3779B97F4A7C15
    bar_dur = step * bar_steps
    for i in range(n):
        t = i / SR
        bar = int(t / bar_dur)
        root = roots[bar % len(roots)]
        bar_phase = (t % bar_dur) / bar_dur
        swell = .62 + .38 * math.sin(2 * math.pi * bar_phase - math.pi / 2)
        v = 0.0
        pad_gain = .18 if name == "rain" else .5
        for k, iv in enumerate(intervals):
            f = hz(root + iv)
            v += pad_gain * (math.sin(2*math.pi*f*t + math.sin(t*.22 + k*1.3)*.35)
                             + .18 * math.sin(4*math.pi*f*t)) / len(intervals)
        v *= swell
        half = bar_dur / 2
        bass_phase = (t % half) / half
        v += .22 * math.sin(2*math.pi*hz(root-12)*t) * math.exp(-bass_phase*3.2)
        step_idx = int(t / step)
        step_phase = (t % step) / step
        note = melody[step_idx % len(melody)]
        if note != REST:
            f = hz(root + octv + note - 12)
            env = min(1, step_phase*24) * math.exp(-step_phase*decay)
            if timbre == 1:   tone = math.sin(2*math.pi*f*t) + .45*math.sin(4*math.pi*f*t) + .18*math.sin(6*math.pi*f*t)
            elif timbre == 2: tone = math.sin(2*math.pi*f*t) + .28*math.sin(6*math.pi*f*t) + .08*math.sin(10*math.pi*f*t)
            elif timbre == 3: tone = math.sin(2*math.pi*f*t) + .20*math.sin(6*math.pi*f*t) - .06*math.sin(10*math.pi*f*t)
            else:             tone = math.sin(2*math.pi*f*t) + .16*math.sin(4*math.pi*f*t)
            v += .62 * env * tone
        if name == "garden":
            cyc = t % 3.9
            if cyc < .24:
                cf = 2500 + 700 * math.sin(math.pi*cyc/.24)
                v += .10 * math.sin(2*math.pi*cf*t) * math.sin(math.pi*cyc/.24)
        if noise > 0:
            rng ^= (rng << 13) & 0xFFFFFFFFFFFFFFFF; rng ^= rng >> 7; rng ^= (rng << 17) & 0xFFFFFFFFFFFFFFFF
            rng &= 0xFFFFFFFFFFFFFFFF
            white = ((rng >> 40) & 0xFFFFFF) / 8388608.0 - 1.0
            noise_state += .07 * (white - noise_state)
            bed = (noise_state*1.5 + white*.10) if name == "rain" else noise_state
            v += noise * bed * (.8 + .2*math.sin(t*.5))
        o = v * vol * 3.0
        out[i] = o / (1 + abs(o))
    return out

def normalize(samples, target_rms=0.10, peak_cap=0.55):
    rms = math.sqrt(sum(s*s for s in samples) / max(1, len(samples)))
    peak = max(abs(s) for s in samples) or 1.0
    gain = min(target_rms / rms if rms else 1.0, peak_cap / peak)
    return [s * gain for s in samples]

def write_wav(path, samples):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    frames = b"".join(struct.pack("<h", max(-32767, min(32767, int(s * 32767)))) for s in samples)
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(frames)
    rms = math.sqrt(sum(s*s for s in samples) / len(samples))
    peak = max(abs(s) for s in samples)
    print(f"{os.path.basename(path):14s} {len(samples)/SR:6.2f}s RMS {rms:.4f} peak {peak:.3f} {os.path.getsize(path)} bytes")

def main():
    xf = int(0.4 * SR)
    for name, cfg in TUNES.items():
        step, bar_steps = cfg[0], cfg[1]
        loop = step * bar_steps * 4          # 4 bars = full root cycle
        n_loop = int(round(loop * SR))
        raw = render(name, (n_loop + xf) / SR + 0.01)
        body, tail = raw[:n_loop], raw[n_loop:n_loop+xf]
        for i in range(xf):                   # crossfade tail into head: seamless
            a = i / xf
            body[i] = body[i] * a + tail[i] * (1 - a)
        write_wav(os.path.join(ROOT, "tunes", name + ".wav"), normalize(body))
    # soft confirmation chime (proves audio path on tune tap)
    chime = []
    for f, d in [(784, .14), (1047, .30)]:
        for i in range(int(d * SR)):
            t = i / SR
            env = math.sin(math.pi * i / (d * SR)) ** 1.5
            chime.append((math.sin(2*math.pi*f*t) + .3*math.sin(4*math.pi*f*t)) * env * .5)
    write_wav(os.path.join(ROOT, "tunes", "chime.wav"), normalize(chime, 0.12, 0.6))
    # game sfx (same patterns as before, bundled instead of AudioTrack)
    sfx = {"place": [(660,.07),(880,.09)], "wrong": [(220,.12),(185,.16)],
           "complete": [(523,.09),(659,.09),(784,.14)], "win": [(523,.12),(659,.12),(784,.12),(1047,.28)],
           "coin": [(988,.06),(1319,.12)], "hint": [(740,.08),(988,.12)],
           "erase": [(440,.06),(330,.07)], "tap": [(587,.05)]}
    for name, notes in sfx.items():
        buf = []
        for f, d in notes:
            ln = int(d * SR)
            for i in range(ln):
                env = math.sin(math.pi * i / ln) ** 2
                buf.append((math.sin(2*math.pi*f*i/SR)*.55 + math.sin(4*math.pi*f*i/SR)*.16) * env)
        write_wav(os.path.join(ROOT, "sfx", name + ".wav"), normalize(buf, 0.16, 0.65))

if __name__ == "__main__":
    main()
