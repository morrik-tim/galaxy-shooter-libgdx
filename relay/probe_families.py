"""Проверка изоляции каталогов, приглашений и прямых кодов Stable/Lab."""
import asyncio
import json
import struct
import uuid
import relay


async def check(port):
    writers = []
    async def connect(magic, tail):
        r, w = await asyncio.open_connection('127.0.0.1', port)
        writers.append(w)
        w.write(magic + tail)
        await w.drain()
        return r, w
    async def room(modern, code=bytes(8)):
        r, w = await connect(b'GS02' if modern else b'GS01', code + (str(uuid.uuid4()).encode() if modern else b''))
        slot = (await r.readexactly(1))[0]
        return slot, await r.readexactly(8) if slot < 4 else b''
    async def menu(modern, owner, page, action='', target=''):
        r,w = await connect(b'GSD2' if modern else b'GSDB', owner)
        w.write(f'probe\t{page}\t{action}\t{target}\t\n'.encode())
        await w.drain()
        result=json.loads(await r.readline())
        if page!='home':
            w.close()
            await w.wait_closed()
            await asyncio.sleep(.22)
        return result
    try:
        codes=[]
        for modern in (False, True):
            slot,code=await room(modern)
            assert slot == 0
            codes.append(code)
            obj=relay.rooms[code]
            obj.owner=bytes([int(modern)])*8
            frame=bytearray(124)
            frame[:4]=b'GSLB'
            obj.packet=struct.pack('!I',len(frame))+frame
            assert (await room(modern,code))[0]==1
            assert (await room(not modern,code))[0]==254
        for modern in (False, True):
            owner=bytes([int(modern)])*8
            own=relay.rooms[codes[int(modern)]]
            other=relay.rooms[codes[int(not modern)]]
            response=await menu(modern,owner,'rooms')
            assert [r['id'] for r in response['rows']]==[own.public_id]
            assert (await menu(modern,owner,'rooms','join',other.public_id))['status']=='gone'
            await menu(not modern,b'visitor!','home')
            foreign=next(k for k,v in relay.online.items() if v['modern'] != modern and v['ready'])
            assert (await menu(modern,owner,'people','invite',foreign))['status']=='busy'
            people=await menu(modern,owner,'people')
            assert foreign not in [p['id'] for p in people['rows']]
    finally:
        for w in writers: w.close()
        await asyncio.gather(*(w.wait_closed() for w in writers),return_exceptions=True)


async def main():
    async with await asyncio.start_server(relay.session,'127.0.0.1',0) as server:
        await asyncio.wait_for(check(server.sockets[0].getsockname()[1]),10)
    print('Stable/Lab create, join, directory, direct code and invitation isolation passed')

if __name__=='__main__': asyncio.run(main())
