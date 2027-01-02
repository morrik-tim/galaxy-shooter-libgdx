"""Изолированная проверка GS02: ID, резерв, кик, бан и истечение времени."""
import asyncio
import struct
import uuid
import relay


def state_checks():
    room = relay.Room()
    room.modern = True
    a, b, c, d = [str(uuid.uuid4()) for _ in range(4)]
    assert room.claim(a) == 1 and room.claim(b) == 2
    room.disconnect(0)
    room.disconnect(1)
    assert room.claim(c) == 3  # Чужие резервы не выдаются новичку.
    assert room.claim(b) == 2 and room.claim(a) == 1
    assert room.claim(a) is None  # Два клиента с одним ID.
    room.kick(0, True)
    room.disconnect(0)
    assert room.claim(a) is None and room.claim(d) == 1
    room.kick(1, False)
    room.disconnect(1)
    assert room.claim(b) == 2
    room.disconnect(1)
    deadline = room.reserved_until[1]
    room.expire(deadline-1)
    assert room.pilots[1] == relay.ABSENT
    room.expire(deadline+1)
    assert room.pilots[1] is None and room.identities[1] is None
    assert room.inputs()[5] == 254


async def network_checks(port):
    writers = []
    async def join(code, identity):
        r,w = await asyncio.open_connection("127.0.0.1",port)
        writers.append(w)
        w.write(b"GS02"+code+identity.encode())
        slot = (await r.readexactly(1))[0]
        return r,w,slot,await r.readexactly(8) if slot<4 else b""
    try:
        a,b = str(uuid.uuid4()),str(uuid.uuid4())
        host,hw,_,code = await join(bytes(8),str(uuid.uuid4()))
        _,aw,slot,_ = await join(code,a)
        assert slot==1
        _,bw,slot,_ = await join(code,b)
        assert slot==2
        aw.close(); bw.close()
        await aw.wait_closed(); await bw.wait_closed()
        for _ in range(100):
            if relay.rooms[code].pilots[:2] == [relay.ABSENT]*2: break
            await asyncio.sleep(.01)
        _,_,slot,_ = await join(code,b)
        assert slot==2
        ar,_,slot,_ = await join(code,a)
        assert slot==1
        _,_,slot,_ = await join(code,a)
        assert slot==255
        hw.write(struct.pack("!I",12)+b"GSKI"+bytes([0,1])+bytes(6))
        await hw.drain()
        for _ in range(100):
            if a in relay.rooms[code].banned_ids: break
            await asyncio.sleep(.01)
        while True:
            length=struct.unpack("!i",await asyncio.wait_for(ar.readexactly(4),1))[0]
            if length<0:
                assert length == -3
                break
            await ar.readexactly(length)
        _,_,slot,_ = await join(code,a)
        assert slot==255
    finally:
        for w in writers: w.close()
        await asyncio.gather(*(w.wait_closed() for w in writers),return_exceptions=True)


async def main():
    state_checks()
    async with await asyncio.start_server(relay.session,"127.0.0.1",0) as server:
        await asyncio.wait_for(network_checks(server.sockets[0].getsockname()[1]),4)
    print("GS02 identity, reverse rejoin, duplicate ID, kick, ban and expiry passed")


if __name__ == "__main__": asyncio.run(main())
