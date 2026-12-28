"""Galaxy Shooter. TLS relay for private four-pilot rooms."""
import asyncio
import collections
import os
import secrets
import ssl
import struct
import time

rooms = {}
connections = collections.Counter()
attempts = {}
alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"


class Room:
    def __init__(self):
        self.open = True
        self.pilots = [None] * 3
        self.frame = b""


async def transmit(room, slot, writer):
    while room.open:
        if slot == 0:
            writer.write(b"".join(p or b"\xff\0\0\0\0" for p in room.pilots))
        else:
            writer.write(struct.pack("!I", len(room.frame)) + room.frame)
        await asyncio.wait_for(writer.drain(), 5)
        await asyncio.sleep(.033)


async def receive(room, slot, reader):
    while room.open:
        if slot:
            cmd = await asyncio.wait_for(reader.readexactly(5), 5)
            keys, x, y = struct.unpack("!BHH", cmd)
            if keys > 31 or x > 1280 or y > 600:
                return
            room.pilots[slot-1] = cmd
        else:
            size, = struct.unpack("!I", await asyncio.wait_for(reader.readexactly(4), 5))
            if size and (size < 28 or size > 65536 or (size-28) % 6):
                return
            room.frame = await asyncio.wait_for(reader.readexactly(size), 5)
        await asyncio.sleep(.020)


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
            room.pilots[slot-1] = bytes(5)
        writer.write(bytes([slot]) + code)
        tasks = [asyncio.create_task(transmit(room, slot, writer)),
                 asyncio.create_task(receive(room, slot, reader))]
        await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
    except (OSError, asyncio.IncompleteReadError, TimeoutError):
        pass
    finally:
        if room is not None:
            if slot:
                room.pilots[slot-1] = None
            else:
                room.open = False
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
