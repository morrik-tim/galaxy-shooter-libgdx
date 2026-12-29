"""Galaxy Shooter. TLS relay for private four-pilot rooms."""
import asyncio
import collections
import os
import secrets
import socket
import ssl
import struct
import time

rooms = {}
connections = collections.Counter()
attempts = {}
alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"


ABSENT = b"\xff\0\0\0\0"
IDLE = bytes(5)
FRAME_PERIOD = 1 / 30


class Room:
    def __init__(self):
        self.open = True
        self.pilots = [None] * 3
        self.seen = [0.] * 3
        self.frame = b""
        self.changed = [asyncio.Event() for _ in range(4)]
        self.commands = collections.deque()

    def inputs(self):
        now = time.monotonic()
        return b"".join(ABSENT if p is None else p if now-t < .45 else IDLE
                        for p, t in zip(self.pilots, self.seen))

    def pilot(self, index, cmd):
        old = self.pilots[index]
        self.seen[index] = time.monotonic()
        self.pilots[index] = cmd
        if old == cmd:
            self.changed[0].set()
            return
        # GS01: последние две позиции каждой половины X — переключатель и ракета.
        # Сохраняем также отпускание, буквы имени, голос и смену состава.
        def special(packet):
            if packet is None:
                return True
            x = int.from_bytes(packet[1:3], "big")
            return x >= 1279 or x % 639 >= 637

        if special(old) or special(cmd):
            if len(self.commands) >= 128:
                if cmd is not None:
                    raise ConnectionError("Command backlog")
                self.commands.popleft()
            self.commands.append(self.inputs())
        self.changed[0].set()

    def publish(self, frame):
        if frame != self.frame:
            self.frame = frame
            for event in self.changed[1:]:
                event.set()


async def transmit(room, slot, writer):
    event = room.changed[slot]
    event.set()
    last = None
    deadline = 0.
    while room.open:
        try:
            await asyncio.wait_for(event.wait(), 1 if slot else .15)
        except asyncio.TimeoutError:
            pass
        if slot:
            delay = deadline-time.monotonic()
            if delay > 0:
                await asyncio.sleep(delay)
        event.clear()
        if not room.open:
            return
        if slot:
            # Берём самый свежий снимок только после ожидания предыдущей записи.
            frame = room.frame
            writer.write(struct.pack("!I", len(frame)) + frame)
            deadline = time.monotonic()+FRAME_PERIOD
        else:
            while room.commands:
                last = room.commands.popleft()
                writer.write(last)
                deadline = time.monotonic()+.15
            current = room.inputs()
            if current != last or time.monotonic() >= deadline:
                writer.write(current)
                last = current
                deadline = time.monotonic()+.15
        await asyncio.wait_for(writer.drain(), 5)


async def receive(room, slot, reader):
    # Разрешаем разобрать всплеск за 3 секунды, но ограничиваем постоянную нагрузку.
    credit = 96.
    previous = time.monotonic()
    while room.open:
        if slot:
            cmd = await asyncio.wait_for(reader.readexactly(5), 5)
            keys, x, y = struct.unpack("!BHH", cmd)
            if keys > 31 or x > 1280 or y > 600:
                return
            room.pilot(slot-1, cmd)
        else:
            size, = struct.unpack("!I", await asyncio.wait_for(reader.readexactly(4), 5))
            if size and (size < 28 or size > 65536 or (size-28) % 6):
                return
            room.publish(await asyncio.wait_for(reader.readexactly(size), 5))
        now = time.monotonic()
        credit = min(96., credit + 50*(now-previous))-1
        previous = now
        if credit < 0:
            await asyncio.sleep(-credit/50)


async def session(reader, writer):
    ip = writer.get_extra_info("peername")[0]
    now = time.monotonic()
    if len(attempts) >= 4096:
        for key in list(attempts):
            if now - attempts[key][0] >= 60:
                del attempts[key]
    start, count = attempts.get(ip, (now, 0))
    if now - start >= 60:
        start, count = now, 0
    if len(attempts) >= 4096 or count >= 24 or connections[ip] >= 12 or connections.total() >= 128:
        writer.close()
        return
    attempts[ip] = start, count + 1
    connections[ip] += 1
    room = None
    tasks = []
    try:
        hello = await asyncio.wait_for(reader.readexactly(12), 6)
        if hello[:4] != b"GS01":
            return
        code = hello[4:]
        if code == bytes(8):
            if len(rooms) >= 32:
                writer.write(b"\xff")
                return
            while code == bytes(8) or code in rooms:
                code = "".join(secrets.choice(alphabet) for _ in range(8)).encode()
            slot = 0
            rooms[code] = room = Room()
        else:
            target = rooms.get(code)
            if target is None or None not in target.pilots:
                writer.write(b"\xff")
                return
            slot = target.pilots.index(None) + 1
            room = target
            room.pilot(slot-1, IDLE)
        # Ограничиваем данные, уже переданные в TCP, пока клиент не читает.
        writer.get_extra_info("socket").setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 65536)
        writer.transport.set_write_buffer_limits(high=32768, low=8192)
        writer.write(bytes([slot]) + code)
        tasks = [asyncio.create_task(transmit(room, slot, writer)),
                 asyncio.create_task(receive(room, slot, reader))]
        await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
    except (OSError, asyncio.IncompleteReadError, TimeoutError):
        pass
    finally:
        if room is not None:
            if slot:
                room.pilot(slot-1, None)
            else:
                room.open = False
                for event in room.changed:
                    event.set()
                rooms.pop(code, None)
        for task in tasks:
            task.cancel()
        writer.close()
        connections[ip] -= 1
        if not connections[ip]:
            del connections[ip]
        await asyncio.gather(*tasks, return_exceptions=True)


async def main():
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version = ssl.TLSVersion.TLSv1_2
    context.load_cert_chain("relay.pem", os.environ["CREDENTIALS_DIRECTORY"] + "/key")
    server = await asyncio.start_server(session, "0.0.0.0", 443, ssl=context,
                                        ssl_handshake_timeout=5, limit=65536)
    async with server:
        await server.serve_forever()


if __name__ == "__main__":
    asyncio.run(main())
