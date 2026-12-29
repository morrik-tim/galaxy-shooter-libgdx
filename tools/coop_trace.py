"""Сводка парных CSV только для CoopTraceProbe (одни часы, уникальные команды)."""
import csv
import math
import sys
from collections import namedtuple
from pathlib import Path

Row = namedtuple("Row", "start end event slot tick command size")


def load(path):
    with Path(path).open(encoding="utf-8") as f:
        rows = csv.reader(f)
        next(rows)
        return [Row(int(a), int(b), event, *map(int, rest)) for a, b, event, *rest in rows]


def first(rows, event, key):
    result = {}
    for row in rows:
        if row.event == event and row.slot == 1:
            result.setdefault(getattr(row, key), row)
    return result


def percentile(values, p=95):
    data = sorted(values)
    if not data:
        raise ValueError("Нет выборки")
    return round(data[math.ceil(len(data)*p/100)-1], 3)


def report(host, guest):
    snapshots = {r.tick: r.end for r in host if r.event == "snapshot"}
    inputs = first(guest, "input", "command")
    sends = first(guest, "send", "command")
    received = first(host, "receive", "command")
    applied = {r.tick: r.command for r in host if r.event == "apply" and r.slot == 1}
    if len(inputs) != 720 or len(snapshots) != 721:
        raise ValueError("Нужна полная пара CSV из CoopTraceProbe")
    for label, rows in [("host",host), ("guest",guest)]:
        for event in ("read","send","draw"):
            stamps = [r.end for r in rows if r.event == event]
            gap = max(b-a for a,b in zip(stamps,stamps[1:]))
            print(f"{label} {event} max gap {gap/1e6:.2f} ms", file=sys.stderr)
    output = csv.writer(sys.stdout, lineterminator="\n")
    output.writerow("scene packets_hz bytes_max duplicates sent_not_seen tick_gap_max age_p95 age_max input_samples input_p50 input_p95 input_max to_host_p95 step_p95 snapshot_p95 host_draw_p95 guest_draw_p95 send_p95 read_wait_p95".split())
    for name, lo, hi in [("empty",2,92), ("wave",92,302), ("boss",302,512), ("stress",512,722)]:
        def select(rows, event):
            return [r for r in rows if r.event == event and lo <= r.tick < hi]

        def cost(rows, event):
            return percentile((r.end-r.start)/1e6 for r in select(rows, event))

        reads = select(guest, "read")
        draws = select(guest, "draw")
        age = [(r.end-snapshots[r.tick])/1e6 for r in draws]
        shown = first(draws, "draw", "tick")
        latency = {}
        for tick, row in shown.items():
            cmd = applied.get(tick)
            if cmd in inputs and cmd in received and cmd in sends:
                latency.setdefault(cmd, (row.end-inputs[cmd].start)/1e6)
        if not latency or min(age) < 0 or min(latency.values()) < 0:
            raise ValueError("Проверьте, относятся ли файлы к одному запуску")
        ticks = {r.tick for r in reads}
        sent = {r.tick for r in select(host, "send") if r.tick <= reads[-1].tick}
        output.writerow([name, round((len(reads)-1)*1e9/(reads[-1].end-reads[0].end), 1),
                         max(r.size for r in reads), len(reads)-len(ticks), len(sent-ticks),
                         max(b.tick-a.tick for a,b in zip(reads,reads[1:])),
                         percentile(age), percentile(age,100), len(latency),
                         percentile(latency.values(),50), percentile(latency.values()), percentile(latency.values(),100),
                         percentile((received[k].end-sends[k].start)/1e6 for k in latency),
                         cost(host,"step"), cost(host,"snapshot"), cost(host,"draw"), cost(guest,"draw"),
                         cost(host,"send"), cost(guest,"read")])


if __name__ == "__main__":
    report(load(sys.argv[1]), load(sys.argv[2]))
