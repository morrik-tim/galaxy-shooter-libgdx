"""Galaxy Shooter. TLS relay for private four-pilot rooms."""
import asyncio
import json
import sqlite3
import re
from contextlib import closing
import collections
import os
import secrets
import socket
import ssl
import struct
import time
import urllib.error
import urllib.request

rooms = {}
online = {}
pin_failures = {}
connections = collections.Counter()
attempts = {}
report_limits = {}
issue_inflight = set()
alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"


ABSENT = b"\xff\0\0\0\0"
IDLE = bytes(5)
FRAME_PERIOD = 1 / 30


class Room:
    def __init__(self):
        self.owner = None
        self.pin = b""
        self.allow_active = False
        self.friendly = False
        self.mode = 0
        self.public_id = secrets.token_hex(8)
        self.next_invite = 0.
        # Приглашения хранятся до завершения комнаты, чтобы ведущий видел
        # результат каждого приглашения, а не терял его после ответа гостя.
        self.invites = {}
        self.open = True
        self.pilots = [None] * 3
        self.seen = [0.] * 3
        # Отключившийся пилот удерживает слот, чтобы вернуться в тот же корабль.
        self.reserved_until = [0.] * 3
        self.blocked = [False] * 3
        self.identities = [None] * 3
        self.banned_ids = set()
        self.modern = False
        self.sessions = [0] * 3
        self.host_identity = None
        self.kicked = [False] * 3
        self.packet = bytes(4)
        self.changed = [asyncio.Event() for _ in range(4)]
        self.commands = collections.deque()

    def inputs(self):
        now = time.monotonic()
        if self.modern:
            self.expire(now)
            return b"".join(bytes([254, 0, 0, 0, 0]) if p is None else
                            struct.pack("!BHH", 255, max(0, min(300, int(self.reserved_until[i]-now)+1)), 0)
                            if p == ABSENT else p if now-self.seen[i] < .45 else IDLE
                            for i,p in enumerate(self.pilots))
        return b"".join(ABSENT if p is None or p == ABSENT else p if now-t < .45 else IDLE
                        for p, t in zip(self.pilots, self.seen))

    def expire(self, now=None):
        now = time.monotonic() if now is None else now
        for i,p in enumerate(self.pilots):
            if p == ABSENT and self.reserved_until[i] <= now:
                self.pilots[i] = None
                self.identities[i] = None
                self.reserved_until[i] = 0.

    def claim(self, identity):
        self.expire()
        if identity in self.banned_ids or identity == self.host_identity:
            return None
        if identity in self.identities:
            i = self.identities.index(identity)
            if self.pilots[i] != ABSENT:
                return None
            returning = True
        else:
            if None not in self.pilots:
                return None
            i = self.pilots.index(None)
            returning = False
        self.sessions[i] += 1
        self.identities[i] = identity
        self.kicked[i] = False
        self.reserved_until[i] = 0.
        self.pilot(i, IDLE)
        if not returning:
            marker = bytearray(self.inputs())
            marker[i*5:i*5+5] = bytes([253,0,0,0,0])
            self.commands.append(bytes(marker))
        return i+1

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

        # Короткий выстрел может целиком попасть между двумя отправками хосту.
        # При удержании огня передаём только свежий прицел.
        if special(old) or special(cmd) or (old[0] ^ cmd[0]) & 16:
            if len(self.commands) >= 128:
                if cmd is not None:
                    raise ConnectionError("Command backlog")
                self.commands.popleft()
            self.commands.append(self.inputs())
        self.changed[0].set()

    def disconnect(self, index):
        if 0 <= index < 3 and self.pilots[index] is not None:
            if self.kicked[index]:
                self.pilots[index] = None
                self.seen[index] = 0.
                self.reserved_until[index] = 0.
                return
            self.pilots[index] = ABSENT
            self.seen[index] = time.monotonic()
            self.reserved_until[index] = self.seen[index] + 300.
            self.changed[0].set()

    def kick(self, index, block=False):
        if not 0 <= index < 3:
            return
        if self.modern:
            if block and self.identities[index] is not None:
                self.banned_ids.add(self.identities[index])
            self.identities[index] = None
        self.blocked[index] = bool(block)
        self.kicked[index] = True
        self.pilots[index] = ABSENT
        self.seen[index] = time.monotonic()
        self.reserved_until[index] = 0.
        self.changed[0].set()
        self.changed[index+1].set()

    @property
    def frame(self):
        return memoryview(self.packet)[4:]

    def publish(self, frame):
        if len(frame) == 124 and frame[:4] == b"GSLB":
            # В roster-пакете второй параметр: bit 0 — friendly fire,
            # bit 1 — разрешить вход по коду в активный бой.
            flags = struct.unpack_from("!I", frame, 8)[0]
            self.allow_active = bool(flags & 2)
            self.friendly = bool(flags & 1)
            self.mode = struct.unpack_from("!I", frame, 12)[0]
        if frame != self.frame:
            # Заголовок и снимок одинаковы для всех гостей. Медленный сокет
            # сохраняет ссылку на свои байты, следующие отправки берут свежие.
            self.packet = struct.pack("!I", len(frame)) + frame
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
        # Снимаем флаг сразу после пробуждения. Если новый кадр придёт во
        # время ограничения скорости ниже, он оставит событие установленным
        # и не будет потерян до следующей итерации.
        event.clear()
        if slot:
            delay = deadline-time.monotonic()
            if delay > 0:
                await asyncio.sleep(delay)
        if not room.open:
            return
        if slot and room.kicked[slot-1]:
            return
        if slot:
            # Берём самый свежий снимок только после ожидания предыдущей записи.
            writer.write(room.packet)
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
    session = room.sessions[slot-1] if slot else 0
    # Разрешаем разобрать всплеск за 3 секунды, но ограничиваем постоянную нагрузку.
    credit = 96.
    previous = time.monotonic()
    while room.open:
        if slot and room.kicked[slot-1]:
            return
        if slot:
            cmd = await asyncio.wait_for(reader.readexactly(5), 5)
            if room.modern and room.sessions[slot-1] != session:
                return
            keys, x, y = struct.unpack("!BHH", cmd)
            if keys > 31 or x > 1280 or y > 600:
                return
            room.pilot(slot-1, cmd)
        else:
            size, = struct.unpack("!I", await asyncio.wait_for(reader.readexactly(4), 5))
            if size == 12:
                control = await asyncio.wait_for(reader.readexactly(size), 5)
                if control[:4] == b"GSKI":
                    index = control[4]
                    room.kick(index, bool(control[5]))
                    continue
                return
            if size and (size < 28 or size > 65536 or (size-28) % 6):
                return
            room.publish(await asyncio.wait_for(reader.readexactly(size), 5))
        now = time.monotonic()
        credit = min(96., credit + 50*(now-previous))-1
        previous = now
        if credit < 0:
            await asyncio.sleep(-credit/50)


def listing(room):
    if room.owner is None or None not in room.pilots:
        return None
    active = len(room.frame) >= 280 and room.frame[:4] != b"GSLB"
    if len(room.frame) == 124 and room.frame[:4] == b"GSLB":
        _, friendly, mode = struct.unpack_from("!III", room.frame, 4)
        room.mode = mode
        wave = 0
    elif active and room.allow_active:
        friendly = int(room.friendly)
        mode = room.mode
        wave = struct.unpack_from("!I", room.frame, 4)[0]
    else:
        return None
    if mode > 2:
        return None
    name = room.frame[28:52].tobytes().decode("utf-16-be", "replace").strip()
    return dict(id=room.public_id, name=name, mode=mode, ff=bool(friendly & 1),
                locked=bool(room.pin), allow=bool(room.allow_active), active=active,
                wave=wave, count=4-room.pilots.count(None))


async def directory(reader, writer, owner, ip, modern=False):
    # Идентификатор для списка не даёт прав ведущего и не раскрывает код комнаты.
    uid = secrets.token_hex(8)
    user = online[uid] = dict(invite=None, ready=False, name="", cooldown=0., modern=modern)
    try:
        while True:
            line = await asyncio.wait_for(reader.readline(), 12)
            if not line or len(line) > 256:
                return
            name, page, action, target, pin = line.decode().rstrip("\n").split("\t")
            now = time.monotonic()
            user.update(name=name[:12], ready=page in ("menu", "home", "rooms"))
            available = {r.public_id: (key, r, info) for key, r in rooms.items()
                         if r.modern == modern and (info := listing(r))}
            reply = dict(rows=[], status="")
            if page in ("rooms", "hiddenRooms"):
                reply["rows"] = [v[2] for v in available.values()]
            if page == "people":
                # Для ведущего добавляем состояние приглашения. Это состояние
                # не влияет на доступность игрока и остаётся видимым до конца
                # комнаты: idle, pending, accepted или declined.
                host_room = next((r for _, r, _ in available.values() if r.owner == owner), None)
                reply["rows"] = [dict(id=k, name=p["name"],
                                      state=(host_room.invites.get(k, {}).get("state", "idle")
                                             if host_room else "idle"))
                                 for k,p in online.items() if p["ready"] and k != uid and p["modern"] == modern]
            pending = user["invite"]
            if pending and (pending[1] <= now or pending[0] not in available or not user["ready"]):
                expired_room = available.get(pending[0])
                if expired_room:
                    expired_room[1].invites[uid] = {"state": "expired", "name": user["name"]}
                user["invite"] = pending = None
            if action == "invite":
                peer = online.get(target)
                room = next((r for _,r,_ in available.values() if r.owner == owner), None)
                if not room or not peer or peer["modern"] != modern or not peer["ready"] or peer["invite"] or peer["cooldown"] > now or room.next_invite > now:
                    reply["status"] = "busy"
                else:
                    peer["invite"] = (room.public_id, now+30, secrets.token_hex(8))
                    room.invites[target] = {"state": "pending", "name": peer["name"]}
                    peer["cooldown"] = now+10
                    room.next_invite = now+1
                    reply["status"] = "sent"
            elif action in ("accept", "decline"):
                if pending and pending[2] == target:
                    invited_room = available.get(pending[0])
                    if invited_room:
                        state = "accepted" if action == "accept" else "declined"
                        invited_room[1].invites[uid] = {"state": state, "name": user["name"]}
                    if action == "accept" and invited_room:
                        if invited_room[2]["count"] >= 4:
                            reply["status"] = "full"
                            invited_room[1].invites[uid] = {"state": "expired", "name": user["name"]}
                        else:
                            reply["code"] = invited_room[0].decode()
                    elif action == "accept":
                        reply["status"] = "gone"
                    user["invite"] = None
                elif action == "accept":
                    reply["status"] = "gone"
            elif action == "join":
                if target not in available:
                    reply["status"] = "gone"
                else:
                    key, room, _ = available[target]
                    failures = [t for t in pin_failures.get(ip, []) if now-t < 60]
                    if room.pin and len(failures) >= 5:
                        reply["status"] = "limited"
                    elif room.pin and not secrets.compare_digest(room.pin, pin.encode()):
                        pin_failures[ip] = failures + [now]
                        reply["status"] = "badpin"
                    else:
                        reply["code"] = key.decode()
            if user["invite"]:
                rid, _, token = user["invite"]
                reply["invite"] = dict(available[rid][2], token=token)
            writer.write(json.dumps(reply, ensure_ascii=False).encode()+b"\n")
            await asyncio.wait_for(writer.drain(), 5)
            await asyncio.sleep(.2)
    finally:
        online.pop(uid, None)


def scores(request):
    # База доступна только службе, работа с диском вынесена из цикла комнат.
    command, channel, mode, size, owner, *data = request.split("\t")
    if (channel not in ("lab", "stable") or mode not in ("EASY", "NORMAL", "HARDCORE")
            or size not in ("1","2","3","4") or not re.fullmatch("[0-9a-f]{32}", owner)):
        raise ValueError()
    scope = (channel, mode, int(size))
    path = os.path.join(os.environ["STATE_DIRECTORY"], "scores.db")
    with closing(sqlite3.connect(path, timeout=3)) as db, db:
        db.execute("""CREATE TABLE IF NOT EXISTS runs (
            run TEXT PRIMARY KEY, channel TEXT, mode TEXT, size INTEGER,
            owner TEXT, pilot TEXT, score INTEGER, wave INTEGER)""")
        db.execute("""CREATE INDEX IF NOT EXISTS leaderboard
            ON runs(channel, mode, size, score DESC, wave DESC)""")
        if command == "put":
            run, points, wave, pilot = data
            if (not re.fullmatch("[0-9a-f]{32}", run) or not 0 <= int(points) <= 2147483647
                    or not 1 <= int(wave) <= 2147483647 or not pilot.strip()
                    or not re.fullmatch(r"[a-zA-Zа-яА-ЯёЁ0-9_. -]{1,12}", pilot)):
                raise ValueError()
            db.execute("INSERT OR IGNORE INTO runs VALUES (?,?,?,?,?,?,?,?)",
                       (run, *scope, owner, pilot, int(points), int(wave)))
            return {"ack": run}
        if command != "top" or len(data)>1 or (data and not re.fullmatch("[0-9a-f]{32}",data[0])):
            raise ValueError()
        legacy = data[0] if data else owner
        rows = db.execute("""SELECT pilot,score,wave,owner IN (?,?) FROM runs
            WHERE channel=? AND mode=? AND size=?
            ORDER BY score DESC, wave DESC, rowid LIMIT 10""", (owner, legacy, *scope))
        return {"rows":[dict(name=n, score=s, wave=w, mine=bool(m)) for n,s,w,m in rows]}


def _github_token():
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    if token:
        return token
    directory = os.environ.get("CREDENTIALS_DIRECTORY", "")
    if directory:
        try:
            with open(os.path.join(directory, "github_token"), encoding="ascii") as stream:
                return stream.read().strip()
        except OSError:
            pass
    return ""


def publish_crash_issue(report):
    token = _github_token()
    repository = os.environ.get("GITHUB_REPOSITORY", "morrik-tim/galaxy-shooter-libgdx")
    if not token or not re.fullmatch(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+", repository):
        return ""
    title = "[auto-crash] {} {} · {}".format(report["version"], report["kind"], report["os"])
    body = "\n".join((
        "Автоматический отчёт Galaxy Shooter. Полные сохранения и пользовательские файлы не отправлялись.",
        "",
        "- Канал: `{channel}`",
        "- Версия: `{version}`",
        "- ОС: `{os}` / `{arch}`",
        "- Java: `{java}`",
        "- Исключение: `{kind}`",
        "- Место: `{site}`",
        "- Событий: `{hits}`",
        "- Последний отчёт (UTC): `{last_seen}`",
    )).format(**report)
    data = json.dumps({"title": title, "body": body}).encode("utf-8")
    request = urllib.request.Request(
        "https://api.github.com/repos/{}/issues".format(repository), data=data,
        headers={"Accept":"application/vnd.github+json", "Authorization":"Bearer "+token,
                 "User-Agent":"Galaxy-Shooter-Relay", "X-GitHub-Api-Version":"2022-11-28"})
    try:
        with urllib.request.urlopen(request, timeout=5) as response:
            result=json.loads(response.read().decode("utf-8"))
            return result.get("html_url", "")
    except (OSError, ValueError, urllib.error.HTTPError):
        return ""


def delete_crash(report):
    """Удаляет диагностические данные после успешной передачи в GitHub."""
    path = os.path.join(os.environ["STATE_DIRECTORY"], "crashes.db")
    with closing(sqlite3.connect(path, timeout=2)) as db, db:
        db.execute("DELETE FROM reports WHERE channel=? AND version=? AND kind=? AND site=?",
                   (report["channel"], report["version"], report["kind"], report["site"]))
        # received содержит только короткие одноразовые идентификаторы.
        # Когда очередь пуста, очищаем и их, чтобы на VPS не оставалось
        # диагностических следов обработанных событий.
        if db.execute("SELECT 1 FROM reports LIMIT 1").fetchone() is None:
            db.execute("DELETE FROM received")


def record_crash(packet):
    # Не принимаем от клиента произвольный текст, вложения, пути или данные профиля.
    fields=packet.split("\t")
    if len(fields)==5:
        event, channel, version, kind, site = fields
        os_name=arch=java="unknown"
    elif len(fields)==8:
        event, channel, version, kind, site, os_name, arch, java = fields
    else:
        raise ValueError()
    if not (re.fullmatch("[a-f0-9]{32}", event) and channel in ("stable", "lab")
            and re.fullmatch(r"[0-9]{1,4}(?:\.[0-9]{1,4}){2}", version)
            and re.fullmatch(r"[A-Za-z0-9_$]{1,80}", kind)
            and re.fullmatch(r"com\.mrtgames\.[A-Za-z0-9_$.]{1,150}:[0-9]{1,7}", site)
            and re.fullmatch(r"[A-Za-z0-9_.-]{1,48}", os_name)
            and re.fullmatch(r"[A-Za-z0-9_.-]{1,24}", arch)
            and re.fullmatch(r"[A-Za-z0-9_.-]{1,24}", java)):
        raise ValueError()
    path = os.path.join(os.environ["STATE_DIRECTORY"], "crashes.db")
    with closing(sqlite3.connect(path, timeout=2)) as db, db:
        db.execute("BEGIN IMMEDIATE")
        db.execute("""CREATE TABLE IF NOT EXISTS reports (
            id INTEGER PRIMARY KEY, channel TEXT, version TEXT, kind TEXT, site TEXT,
            hits INTEGER, last_seen INTEGER, issue_url TEXT DEFAULT '',
            UNIQUE(channel,version,kind,site))""")
        columns={row[1] for row in db.execute("PRAGMA table_info(reports)")}
        if "issue_url" not in columns:
            db.execute("ALTER TABLE reports ADD COLUMN issue_url TEXT DEFAULT ''")
        db.execute("CREATE TABLE IF NOT EXISTS received (event TEXT UNIQUE)")
        if not db.execute("INSERT OR IGNORE INTO received VALUES (?)", (event,)).rowcount:
            return event, None
        db.execute("DELETE FROM received WHERE rowid <= last_insert_rowid()-16384")
        db.execute("""INSERT INTO reports(channel,version,kind,site,hits,last_seen,issue_url)
            VALUES (?,?,?,?,1,?,'') ON CONFLICT(channel,version,kind,site)
            DO UPDATE SET hits=hits+1,last_seen=excluded.last_seen""",
                   (channel, version, kind, site, int(time.time())))
        row=db.execute("""SELECT hits,last_seen,issue_url FROM reports
                        WHERE channel=? AND version=? AND kind=? AND site=?""",
                       (channel,version,kind,site)).fetchone()
        db.execute("""DELETE FROM reports WHERE id IN
            (SELECT id FROM reports ORDER BY last_seen DESC,id DESC LIMIT -1 OFFSET 1024)""")
    report={"event":event,"channel":channel,"version":version,"kind":kind,"site":site,
            "os":os_name,"arch":arch,"java":java,"hits":row[0],
            "last_seen":time.strftime("%Y-%m-%d %H:%M:%S",time.gmtime(row[1]))}
    return event, (report if not row[2] else None)


async def publish_crash(report):
    key=(report["channel"],report["version"],report["kind"],report["site"])
    if key in issue_inflight:
        return
    issue_inflight.add(key)
    try:
        url=await asyncio.to_thread(publish_crash_issue,report)
        if url:
            await asyncio.to_thread(delete_crash,report)
    finally:
        issue_inflight.discard(key)


async def session(reader, writer):
    ip = writer.get_extra_info("peername")[0]
    now = time.monotonic()
    if len(attempts) >= 4096:
        for key in list(attempts):
            if now - attempts[key][0] >= 60:
                del attempts[key]
                pin_failures.pop(key, None)
                report_limits.pop(key, None)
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
        if hello == b"GSC100000000":
            if "STATE_DIRECTORY" not in os.environ or now < report_limits.get(ip, 0):
                return
            report_limits[ip] = now + 10
            line = await asyncio.wait_for(reader.readline(), 5)
            if not line.endswith(b"\n") or len(line) > 512:
                return
            try:
                event, report = await asyncio.to_thread(record_crash, line[:-1].decode("ascii"))
            except sqlite3.Error:
                return
            if report:
                asyncio.create_task(publish_crash(report))
            writer.write(event.encode("ascii")+b"\n")
            await asyncio.wait_for(writer.drain(), 5)
            return
        if hello == b"GSS100000000":
            line = await asyncio.wait_for(reader.readline(), 5)
            if not line.endswith(b"\n") or len(line) > 512 or "STATE_DIRECTORY" not in os.environ:
                return
            try:
                result = await asyncio.to_thread(scores, line[:-1].decode())
            except sqlite3.Error:
                return
            writer.write(json.dumps(result).encode()+b"\n")
            await asyncio.wait_for(writer.drain(), 5)
            return
        if hello[:4] in (b"GSDB", b"GSD2"):
            await directory(reader, writer, hello[4:], ip, hello[:4] == b"GSD2")
            return
        modern = hello[:4] in (b"GS02", b"GSH2")
        listed = hello[:4] in (b"GSH1", b"GSH2")
        if not listed and hello[:4] not in (b"GS01", b"GS02"):
            return
        code = bytes(8) if listed else hello[4:]
        if listed:
            pin = await asyncio.wait_for(reader.readexactly(4), 5)
            if pin != b"----" and not pin.isdigit():
                return
        identity = None
        if modern:
            identity = (await asyncio.wait_for(reader.readexactly(36), 5)).decode("ascii")
            if not re.fullmatch(r"[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", identity):
                return
        if code == bytes(8):
            if len(rooms) >= 32:
                writer.write(b"\xff")
                return
            while code == bytes(8) or code in rooms:
                code = "".join(secrets.choice(alphabet) for _ in range(8)).encode()
            slot = 0
            rooms[code] = room = Room()
            room.modern = modern
            room.host_identity = identity
            if listed:
                room.owner = hello[4:]
                room.pin = b"" if pin == b"----" else pin
        else:
            target = rooms.get(code)
            if target is not None and target.modern != modern:
                writer.write(b"\xfe")
                return
            if target is None:
                writer.write(b"\xff")
                return
            now = time.monotonic()
            if modern:
                target.expire(now)
            for i,p in enumerate(target.pilots):
                if p == ABSENT and target.reserved_until[i] <= now:
                    target.pilots[i] = None
            reserved_active = any(p == ABSENT and target.reserved_until[i] > now
                                  and (not modern or target.identities[i] == identity)
                                  for i,p in enumerate(target.pilots))
            # Прямой код может использоваться для входа в уже идущий бой:
            # хостовый кадр больше не является GSLB-картой лобби. Каталог
            # при этом по-прежнему не показывает активный бой, пока для него
            # не будет отдельного объявления/переключателя.
            active_frame = (len(target.frame) >= 4 and target.frame[:4] != b"GSLB")
            if active_frame and len(target.frame)>128 and target.frame[128]&127 == 3 and not reserved_active:
                writer.write(b"\xff")
                return
            if active_frame and not target.allow_active and not reserved_active:
                writer.write(b"\xff")
                return
            if target.owner is not None and not listing(target) and not reserved_active \
                    and not (active_frame and target.allow_active):
                writer.write(b"\xff")
                return
            if modern:
                claimed = target.claim(identity)
                if claimed is None:
                    writer.write(b"\xff")
                    return
                slot = claimed
                room = target
                session = room.sessions[slot-1]
            else:
                # Сначала возвращаем зарезервированный слот, затем выдаём свободный.
                reserved = [i for i,p in enumerate(target.pilots)
                            if p == ABSENT and target.reserved_until[i] > now and not target.blocked[i]]
                if reserved:
                    slot = reserved[0] + 1
                else:
                    free = next((i for i,p in enumerate(target.pilots)
                                 if p is None and not target.blocked[i]), None)
                    if free is None:
                        writer.write(b"\xff")
                        return
                    slot = free + 1
                room = target
                room.reserved_until[slot-1] = 0.
                room.kicked[slot-1] = False
                room.pilot(slot-1, IDLE)
        # Ограничиваем данные, уже переданные в TCP, пока клиент не читает.
        tcp_socket = writer.get_extra_info("socket")
        # Не задерживаем короткие управляющие пакеты (прицел, выстрел,
        # готовность) из-за алгоритма Nagle. Большие снимки это не ускоряет,
        # но уменьшает хвост задержки для команд.
        tcp_socket.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
        tcp_socket.setsockopt(socket.SOL_SOCKET, socket.SO_SNDBUF, 65536)
        writer.transport.set_write_buffer_limits(high=32768, low=8192)
        writer.write(bytes([slot]) + code)
        session = room.sessions[slot-1] if slot else 0
        tasks = [asyncio.create_task(transmit(room, slot, writer)),
                 asyncio.create_task(receive(room, slot, reader))]
        await asyncio.wait(tasks, return_when=asyncio.FIRST_COMPLETED)
    except (OSError, asyncio.IncompleteReadError, TimeoutError, ValueError):
        pass
    finally:
        if room is not None:
            if slot:
                if not room.modern or room.sessions[slot-1] == session:
                    room.disconnect(slot-1)
            else:
                room.open = False
                for event in room.changed:
                    event.set()
                rooms.pop(code, None)
        for task in tasks:
            task.cancel()
        await asyncio.gather(*tasks, return_exceptions=True)
        # Отдельная причина завершения для новых клиентов. Старые клиенты
        # безопасно закроют соединение при отрицательной длине кадра.
        if room is not None and slot and room.modern and room.sessions[slot-1] == session:
            reason = (-3 if room.blocked[slot-1] else -2) if room.kicked[slot-1] else (-4 if not room.open else 0)
            if reason:
                try:
                    writer.write(struct.pack("!i", reason))
                    await asyncio.wait_for(writer.drain(), 1)
                except (OSError, TimeoutError):
                    pass
        writer.close()
        connections[ip] -= 1
        if not connections[ip]:
            del connections[ip]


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
