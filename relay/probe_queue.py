"""Локальная проверка чтения накопленных команд и кадров через GS01 без доступа к VPS."""
import asyncio
import struct
import time
import relay


def shared_packet():
    room = relay.Room()
    room.owner = b"12345678"
    room.pin = b"0123"
    lobby = bytearray(124)
    struct.pack_into("!4sIII", lobby, 0, b"GSLB", 0, 1, 2)
    lobby[28:52] = "Ведущий".ljust(12).encode("utf-16-be")
    room.publish(bytes(lobby))
    packet = room.packet
    assert packet == struct.pack("!I", len(lobby)) + lobby
    listing = relay.listing(room)
    assert listing["name"] == "Ведущий" and listing["mode"] == 2 and listing["locked"]
    room.publish(bytes(lobby))
    assert room.packet is packet
    room.publish(bytes(28))
    assert room.packet is not packet and packet[4:] == lobby and relay.listing(room) is None


async def burst(slot):
    room = relay.Room()
    reader = asyncio.StreamReader()
    count = 60
    for i in range(1, count+1):
        packet = struct.pack("!BHH", 0, i, 0) if slot else struct.pack("!II", 868, i) + bytes(864)
        reader.feed_data(packet)
    reader.feed_eof()
    start = time.perf_counter()
    try:
        await relay.receive(room, slot, reader)
    except asyncio.IncompleteReadError:
        pass
    elapsed = time.perf_counter() - start
    last = struct.unpack("!BHH", room.pilots[0])[1] if slot else struct.unpack_from("!I", room.frame)[0]
    assert last == count and elapsed < .5, (last, elapsed)
    print(f"{slot=} {count=} {elapsed=:.3f}s")


async def slow_guest(port):
    writers = []

    async def connect(code):
        r, w = await asyncio.open_connection("127.0.0.1", port, limit=16384)
        writers.append(w)
        w.write(b"GS01" + code)
        hello = await r.readexactly(9)
        assert hello[0] == len(writers)-1
        return r, w, hello[1:]

    async def read_until(reader, target):
        seen = []
        while not seen or seen[-1] != target:
            size, = struct.unpack("!I", await reader.readexactly(4))
            frame = await reader.readexactly(size)
            if frame:
                seen.append(struct.unpack_from("!I", frame)[0])
        return seen

    try:
        host, sender, code = await connect(bytes(8))
        slow, _, _ = await connect(code)
        fast, controls, _ = await connect(code)
        # Не читаем первый клиент две секунды. Второй должен получать кадры независимо.
        reading = asyncio.create_task(read_until(fast, 60))
        start = time.perf_counter()
        for i in range(1, 61):
            sender.write(struct.pack("!II", 60004, i) + bytes(60000))
            await sender.drain()
            await asyncio.sleep(max(0, start+i/30-time.perf_counter()))
        timely = await asyncio.wait_for(reading, .5)
        assert len(timely) >= 30, timely
        assert all(b>=a for a,b in zip(timely,timely[1:]))
        resume = time.perf_counter()
        delayed = await asyncio.wait_for(read_until(slow, 60), .5)
        assert delayed[-1]==60 and all(b>=a for a,b in zip(delayed,delayed[1:]))
        print(f"fast={len(timely)} slow={len(delayed)} resume={time.perf_counter()-resume:.3f}s")

        # Один пакет TCP с импульсом, отпусканием и голосом текущего раунда.
        actions = [(16,15,10), (0,16,10), (0,638,10), (0,15,10), (2,1280,9)]
        controls.write(b"".join(struct.pack("!BHH", *item) for item in actions))
        while actions:
            packet = await asyncio.wait_for(host.readexactly(15), .5)
            if struct.unpack_from("!BHH",packet,5) == actions[0]:
                actions.pop(0)
    finally:
        for writer in writers:
            writer.close()
        await asyncio.gather(*(w.wait_closed() for w in writers), return_exceptions=True)


async def silence(port):
    # Гость не посылает FIN и не снимает кнопку огня. Хост продолжает играть.
    host, sender = await asyncio.open_connection("127.0.0.1", port)
    sender.write(b"GS01"+bytes(8))
    code = (await host.readexactly(9))[1:]
    writers = [sender]

    async def join():
        reader, writer = await asyncio.open_connection("127.0.0.1", port)
        writers.append(writer)
        writer.write(b"GS01"+code)
        assert await reader.readexactly(9) == b"\x01"+code
        return reader, writer

    async def until(cmd):
        while (await host.readexactly(15))[:5] != cmd:
            pass

    async def heartbeat():
        while True:
            sender.write(bytes(4))
            await sender.drain()
            await asyncio.sleep(.2)

    task = asyncio.create_task(heartbeat())
    try:
        guest, controls = await join()
        fire = struct.pack("!BHH", 16, 10, 10)
        controls.write(fire)
        await until(fire)
        start = time.monotonic()
        await asyncio.wait_for(until(relay.IDLE), 1.2)
        idle = time.monotonic()-start
        await asyncio.wait_for(until(relay.ABSENT), 6)
        # Сервер сам завершил соединение. До EOF могли прийти пустые снимки.
        packets = await asyncio.wait_for(guest.read(), 1)
        assert guest.at_eof() and len(packets)%4 == 0 and not any(packets)
        client, replacement = await join()
        await until(relay.IDLE)
        move = struct.pack("!BHH", 2, 20, 20)
        replacement.write(move)
        await until(move)
        print(f"silent guest idle={idle:.3f}s rejoined={time.monotonic()-start:.3f}s")
        # Теперь молчит ведущий. Гость по-прежнему отправляет управление.
        task.cancel()
        await asyncio.gather(task, return_exceptions=True)
        start = time.monotonic()
        while not client.at_eof():
            replacement.write(move)
            await replacement.drain()
            try:
                await asyncio.wait_for(client.read(4), .2)
            except asyncio.TimeoutError:
                pass
        assert code not in relay.rooms
        print(f"silent host closed={time.monotonic()-start:.3f}s")
    finally:
        task.cancel()
        await asyncio.gather(task, return_exceptions=True)
        for writer in writers:
            writer.close()
        await asyncio.gather(*(w.wait_closed() for w in writers), return_exceptions=True)


async def main():
    import sys
    if "--serve" in sys.argv:
        async with await asyncio.start_server(relay.session, "127.0.0.1", 0) as server:
            print(server.sockets[0].getsockname()[1], flush=True)
            await server.serve_forever()
    else:
        shared_packet()
        await asyncio.gather(burst(0), burst(1))
        async with await asyncio.start_server(relay.session, "127.0.0.1", 0) as server:
            await asyncio.wait_for(slow_guest(server.sockets[0].getsockname()[1]), 5)
            await asyncio.wait_for(silence(server.sockets[0].getsockname()[1]), 15)


if __name__ == "__main__":
    asyncio.run(main())
