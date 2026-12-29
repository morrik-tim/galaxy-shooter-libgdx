"""Сводка одного запуска :lwjgl3:coopSquad на общих системных часах."""
import csv
import sys
from pathlib import Path
from PIL import Image, ImageChops
from coop_trace import load, percentile


def report(root):
    runs = {}
    for log in root.glob("p*.log"):
        folder = root / log.stem / "solo-reference" / "1280x720"
        for line in log.read_text(errors="replace").splitlines():
            if line.startswith("METRIC "):
                _, mode, slot, fps, cpu, heap, offset = line.split()
                slot = int(slot)
            elif line.startswith("Coop trace:"):
                trace = load(folder / line.split()[-1].replace(chr(92), "/"))
                image = folder / "coop" / f"{mode}-{slot}.png"
                with Image.open(image) as frame:
                    hud = frame.crop((0, 0, 1280, 70)).convert("RGB")
                runs[mode, slot] = (trace, int(offset), hud, fps, cpu, heap)
    output = csv.writer(sys.stdout, lineterminator="\n")
    output.writerow("mode slot fps cpu_percent heap_MiB age_p95_ms age_max_ms samples input_p95_ms hud_bright_p99_delta".split())
    for mode in ("EASY", "NORMAL", "HARDCORE"):
        host, clock, base, *_ = runs[mode, 0]
        stamps = {r.tick: r.end+clock for r in host if r.event=="snapshot"}
        for slot in range(4):
            rows, offset, hud, *metrics = runs[mode, slot]
            draws = [r for r in rows if r.event=="draw" and r.tick in stamps]
            ages = [(r.end+offset-stamps[r.tick])/1e6 for r in draws]
            applied = {r.tick:r.command for r in host if r.event=="apply" and r.slot==slot}
            inputs = {r.command:r.start for r in rows if r.event=="input"}
            latency = {}
            for r in draws:
                key = applied.get(r.tick)
                if key in inputs:
                    latency.setdefault(key, (r.end-inputs[key])/1e6)
            if (root/f"{mode}-{slot}.frame").read_bytes() != (root/f"{mode}-0.frame").read_bytes():
                raise ValueError(f"{mode} P{slot+1}: snapshot mismatch")
            # Звёзды за полупрозрачными карточками анимируются по местным часам.
            pixels = ImageChops.lighter(base,hud)
            diff = ImageChops.difference(base,hud)
            delta = percentile((max(diff.getpixel((x,y))) for y in range(70) for x in range(1280)
                               if max(pixels.getpixel((x,y)))>180),99)
            output.writerow([mode,slot+1,*metrics,percentile(ages),percentile(ages,100),
                             len(latency),percentile(latency.values()),delta])
            if delta>4 or len(latency)<10:
                raise ValueError(f"{mode} P{slot+1}: HUD or input samples")


if __name__=="__main__":
    report(Path(sys.argv[1]))
