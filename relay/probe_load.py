"""Локальная нагрузка GS01. Клиенты в отдельном процессе, без TLS и доступа к VPS."""
import asyncio
import os
import struct
import subprocess
import sys
import time
from pathlib import Path

import relay


SIZE = 6208  # Вместе с заголовком 6212 байт, как в тяжёлой сцене профиля хоста.
FRAMES = 150


async def match(port, index):
    writers = []

    async def connect(code):
        reader, writer = await asyncio.open_connection("127.0.0.1", port)
        writers.append(writer)
        writer.write(b"GS01" + code)
        slot, token = struct.unpack("!B8s", await reader.readexactly(9))
        assert slot == len(writers)-1
        return reader, token

    async def guest(reader):
        last = count = repeats = 0
        while last < FRAMES:
            size, = struct.unpack("!I", await reader.readexactly(4))
            if not size:
                continue
            assert size == SIZE
            frame = await reader.readexactly(size)
            room, seq = struct.unpack_from("!II", frame)
            assert room == index and 0 < seq <= FRAMES and last <= seq
            if seq == last:
                repeats += 1
            last = seq
            count += 1
        return count, repeats

    async def send():
        start = time.perf_counter()
        for seq in range(1, FRAMES+1):
            writers[0].write(struct.pack("!III", SIZE, index, seq) + bytes(SIZE-8))
            for writer in writers[1:]:
                writer.write(struct.pack("!BHH", 0, seq, 0))
            await asyncio.sleep(max(0, start+seq/30-time.perf_counter()))

    try:
        host, code = await connect(bytes(8))
        guests = [(await connect(code))[0] for _ in range(3)]
        # Читаем команды, пока пользователи получают снимки.
        commands = asyncio.create_task(host.read())
        _, *counts = await asyncio.gather(send(), *(guest(reader) for reader in guests))
        writers[0].close()
        data = await commands
        assert data and len(data) % 15 == 0
        return counts, len(data)
    finally:
        for writer in writers:
            writer.close()
        await asyncio.gather(*(w.wait_closed() for w in writers), return_exceptions=True)


async def clients(port, rooms):
    start = time.perf_counter()
    results = await asyncio.gather(*(match(port, i) for i in range(rooms)))
    elapsed = time.perf_counter()-start
    packets = [pair for group, _ in results for pair in group]
    counts = [n-repeats for n, repeats in packets]
    outgoing = sum(n for n, _ in packets)*(SIZE+4) + sum(size for _, size in results)
    print(f"rooms={rooms} received={min(counts)}..{max(counts)}/{FRAMES} "
          f"repeats={sum(r for _, r in packets)} seconds={elapsed:.3f} "
          f"out_Mbps={outgoing*8/elapsed/1e6:.3f}", flush=True)


def peak_mib():
    if sys.platform == "win32":
        value = subprocess.check_output(["powershell.exe", "-NoProfile", "-Command",
                                         f"(Get-Process -Id {os.getpid()}).PeakWorkingSet64"])
        return int(value)/2**20
    import resource
    return resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / (2**20 if sys.platform == "darwin" else 1024)


async def measure(rooms):
    async with await asyncio.start_server(relay.session, "127.0.0.1", 0) as server:
        port = server.sockets[0].getsockname()[1]
        child = await asyncio.create_subprocess_exec(sys.executable, "-B", str(Path(__file__).resolve()),
                                                     str(rooms), str(port))
        start, cpu = time.perf_counter(), time.process_time()
        try:
            if await asyncio.wait_for(child.wait(), 15):
                raise RuntimeError("Ошибка локальных клиентов")
        finally:
            if child.returncode is None:
                child.kill()
                await child.wait()
        for _ in range(100):
            if not relay.rooms and not relay.connections:
                break
            await asyncio.sleep(.01)
        assert not relay.rooms and not relay.connections
        usage = 100*(time.process_time()-cpu)/(time.perf_counter()-start)
        print(f"relay_cpu_pct={usage:.2f} peak_MiB={peak_mib():.2f}")


if __name__ == "__main__":
    count = int(sys.argv[1]) if len(sys.argv)>1 else 3
    if not 1 <= count <= 3:
        sys.exit("Допустимо от одной до трёх комнат с одного IP")
    asyncio.run(clients(int(sys.argv[2]), count) if len(sys.argv)>2 else measure(count))
