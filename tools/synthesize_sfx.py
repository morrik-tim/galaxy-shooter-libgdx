"""Синтезирует оригинальные моноэффекты Lab без внешних библиотек. Музыку не меняет."""
import math
import random
import struct
import wave
from pathlib import Path

OUT = Path(__file__).resolve().parents[1] / "assets/com/mrtGames/res/snd"
RATE = 44100
rng = random.Random(2389)


def tone(start, length, hz, end, gain, decay=4, noise=0, cutoff=3600, attack=.002):
    """Тон с экспоненциальным скольжением частоты и полосовым шумом."""
    phase = low = rumble = 0
    k = 1 - math.exp(-math.tau * cutoff / RATE)
    for i in range(round(length * RATE)):
        t = i / RATE
        u = t / length
        phase += math.tau * hz * (end/hz)**u / RATE
        low += k * (rng.uniform(-1, 1) - low)
        rumble += .009 * (low - rumble)
        env = min(1, t/attack, (length-t)/.008) * math.exp(-decay*u)
        value = (1-noise)*(math.sin(phase)+.12*math.sin(phase*2)) + noise*3*(low-rumble)
        buf[round(start*RATE)+i] += gain*env*value


def write(name):
    peak = max(map(abs, buf))
    samples = [round(24500*v/peak) for v in buf]
    while name != "engine" and samples and not samples[-1]:
        samples.pop()
    with wave.open(str(OUT / (name+".wav")), "wb") as w:
        w.setparams((1, 2, RATE, 0, "NONE", "NONE"))
        w.writeframes(struct.pack("<%dh" % len(samples), *samples))
    buf[:] = [0.] * len(buf)


buf = [0.] * (2*RATE)
# Панель управления и сигналы корабля используют одну пентатонику.
for name, notes, step, length in [
    ("hover", [880], 0, .045), ("click", [660, 988], .032, .083),
    ("back", [740, 494], .055, .12), ("launch", [330, 494, 660, 988], .067, .28),
    ("pause", [660, 440], .068, .18), ("resume", [440, 660], .055, .16),
    ("pickup", [988, 1319], .047, .13), ("powerup", [659, 831, 988, 1319], .052, .22),
    ("upgrade", [440, 659, 831, 988, 1319], .066, .38),
    ("wave", [330, 494, 740], .085, .27), ("boss", [147, 110, 147, 110], .14, .28),
    ("defeat", [494, 392, 330, 247, 165], .145, .51)]:
    for i, freq in enumerate(notes):
        at = i*step
        tone(at, length, freq*1.012, freq, .63, 3.8, attack=.004)
        tone(at, length*.6, freq*2.004, freq*2, .14, 5)
        tone(at, length, freq*.5, freq*.5, .28, 3)
    write(name)

# Тело выстрела, короткий плазменный импульс и затухающий резонанс.
tone(0,.19,207,48,.94,3.8,.08,1200)
tone(.002,.124,1190,161,.41,3.6)
tone(.006,.16,458,132,.3,4,.26,4300)
tone(0,.046,1,1,.29,5,1,6900)
tone(.028,.22,112,68,.38,4,.3,1100,.009)
write("fire")
tone(0,.115,600,115,.45,5,.65)
tone(.003,.17,254,96,.37,4,.21,1800)
tone(.009,.135,986,832,.11,4)
tone(0,.055,1850,1480,.13,5)
write("hit")
tone(0,.17,1750,700,.55,4)
tone(.01,.12,2450,1200,.21,5)
write("bounce")
tone(0,.27,760,410,.44,4)
tone(0,.29,1120,627,.32,4)
tone(0,.17,195,76,.7,5,.25)
write("armor")
# Металлический удар с низким гулом и вторичным дребезгом обшивки.
tone(0,.42,144,42,1,3.3,.14,840)
tone(0,.22,378,98,.64,4,.65,4200)
tone(.044,.52,84,53,.58,3.7,.26,550,.011)
for f in (326, 489, 774, 1320):
    tone(.012,.39,f,f*.86,.14,4.7)
tone(.078,.26,117,78,.48,5,.75,2200)
write("damage")
tone(0,.14,220,43,.75,4)
tone(.01,.46,165,930,.5,2,.75,1900,.055)
write("missile")
for name, scale in [("dead",1),("detonate",2.3)]:
    tone(0,.29*scale,146,34,.86,4,.25,800)
    tone(0,.33*scale,1,1,.7,5,1,2750)
    for i in range(5):
        tone(rng.uniform(.02,.14)*scale,.12*scale,130,38,.22,4,.8,1700)
    write(name)

# Двухсекундный цикл. Все частоты кратны 0,5 Гц, фазы на стыке совпадают.
layers = [(66,.39),(132,.22),(198,.075),(267,.05),(397,.03)]
for _ in range(140):
    f = rng.randrange(160,2800)*.5
    layers.append((f,.07/(1+(f/460)**2)))
for f, strength in layers:
    phase = rng.random()*math.tau
    step = math.tau*f/RATE
    for i in range(len(buf)):
        buf[i] += strength*math.sin(phase+step*i)
write("engine")


# Сигналы боя с боссом. Свой генератор шума для повторяемости независимо от остальных эффектов.
rng.seed(2508)
tone(0, .24, 380, 820, .7, decay=2)
write("telegraph")
for offset in (0, .13):
    tone(offset, .12, 590, 1120, .8, decay=2)
write("followup")
tone(0, .65, 92, 42, .8, decay=3, noise=.38, cutoff=820)
tone(.04, .46, 155, 345, .48, decay=2)
write("rage")
tone(0, .11, 2350, 990, .6, noise=.15)
tone(.01, .16, 970, 540, .55)
write("critical")
tone(0, .23, 340, 69, .9, noise=.45, cutoff=2100)
tone(.015, .35, 115, 36, .55)
write("boss_strike")
