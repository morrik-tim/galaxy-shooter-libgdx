"""Короткий TLS smoke на VPS: собственные тестовые комнаты, без рейтинга."""
import socket
import ssl
import pathlib
import uuid
import threading
import struct

context=ssl.create_default_context(cafile='core/src/services/src/main/resources/galaxy-relay.pem')
sockets=[]
done=threading.Event()
def heartbeat(sock):
    frame=b'GSLB'+bytes(120)
    while not done.wait(.4):
        try: sock.sendall(struct.pack('!I',len(frame))+frame)
        except OSError: return
def open_room(modern,code=bytes(8),identity=None):
    sock=context.wrap_socket(socket.create_connection(('217.196.103.47',443),timeout=6),server_hostname='217.196.103.47')
    sockets.append(sock)
    sock.sendall((b'GS02' if modern else b'GS01')+code+((identity or str(uuid.uuid4())).encode() if modern else b''))
    response=sock.recv(1)
    code=b''
    if response and response[0]<4:
        while len(code)<8: code+=sock.recv(8-len(code))
    return sock,response,code
try:
    for modern in (False,True):
        host,slot,code=open_room(modern)
        assert slot==b'\0'
        threading.Thread(target=heartbeat,args=(host,),daemon=True).start()
        identity=str(uuid.uuid4())
        guest,slot,_=open_room(modern,code,identity)
        assert slot==b'\1'
        _,slot,_=open_room(not modern,code)
        assert slot==b'\xfe'
        guest.close()
        if modern:
            import time
            time.sleep(.5)
            _,slot,_=open_room(True,code,identity)
            assert slot==b'\1'
    print('VPS TLS: Stable/Stable and Lab/Lab create/join, cross-family rejection, Lab reconnect passed')
finally:
    done.set()
    for sock in sockets: sock.close()
