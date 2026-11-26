#!/usr/bin/env python3
"""
Сервер-посредник «Иллюзии».

Сводит два телефона, которые не видят друг друга напрямую (разные сети, мобильный интернет, CGNAT),
и пересылает между ними байты. Переписка зашифрована на телефонах (ECDH + AES-256-GCM, подпись ключом
устройства), поэтому посредник её прочитать или подменить не может: он видит только, какие ID
соединяются и сколько байт передают.

Только стандартная библиотека Python 3.8+. Запуск: python relay.py  (порт — переменная PORT, по умолчанию 8080)
Проверка: откройте http://адрес:порт/ в браузере — должно быть «Illusion relay OK».

Протокол (WebSocket, путь /ws):
  телефон-«слушатель»:  {"t":"listen","id":ID}        -> {"t":"listening"};  позже  {"t":"incoming","token":T}
  звонящий:             {"t":"dial","to":ID,"from":ID} -> {"t":"ok"} или {"t":"err","e":"offline|timeout"}
  слушатель по incoming: новое соединение {"t":"accept","token":T} -> {"t":"ok"}
  после "ok" оба соединения склеены: двоичные сообщения идут насквозь.
"""
import asyncio, base64, hashlib, json, logging, os, secrets, struct, time

GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
MAX_MSG = 2 * 1024 * 1024          # телефоны режут поток на куски по 256 КБ
MAX_LISTENERS = 10000
PAIR_TIMEOUT = 20
log = logging.getLogger("relay")

listeners = {}                     # id -> WS
pending = {}                       # token -> (WS звонящего, Future)


class Closed(Exception):
    pass


class WS:
    def __init__(self, r, w):
        self.r, self.w = r, w
        self.closed = False
        self.lock = asyncio.Lock()

    async def send(self, opcode, data=b""):
        if self.closed:
            raise Closed()
        n = len(data)
        if n < 126:
            h = struct.pack("!BB", 0x80 | opcode, n)
        elif n < 65536:
            h = struct.pack("!BBH", 0x80 | opcode, 126, n)
        else:
            h = struct.pack("!BBQ", 0x80 | opcode, 127, n)
        async with self.lock:
            self.w.write(h + data)
            await self.w.drain()

    async def text(self, obj):
        await self.send(1, json.dumps(obj).encode())

    async def recv(self):
        """Следующее сообщение с данными: (opcode, bytes). Ping/pong/close обрабатываются здесь."""
        parts, op0 = [], None
        while True:
            b1, b2 = await self.r.readexactly(2)
            fin, op, masked, n = b1 & 0x80, b1 & 0x0F, b2 & 0x80, b2 & 0x7F
            if n == 126:
                n = struct.unpack("!H", await self.r.readexactly(2))[0]
            elif n == 127:
                n = struct.unpack("!Q", await self.r.readexactly(8))[0]
            if n > MAX_MSG:
                raise Closed("message too big")
            mask = await self.r.readexactly(4) if masked else None
            data = await self.r.readexactly(n) if n else b""
            if mask and n:
                k = (mask * (n // 4 + 1))[:n]
                data = (int.from_bytes(data, "big") ^ int.from_bytes(k, "big")).to_bytes(n, "big")
            if op == 8:                                   # close
                try:
                    await self.send(8, data[:2])
                except Exception:
                    pass
                raise Closed()
            if op == 9:                                   # ping -> pong
                await self.send(10, data)
                continue
            if op == 10:
                continue
            if op != 0:
                op0, parts = op, []
            parts.append(data)
            if sum(len(p) for p in parts) > MAX_MSG:
                raise Closed("message too big")
            if fin:
                return op0, b"".join(parts)

    def close(self):
        if not self.closed:
            self.closed = True
            try:
                self.w.close()
            except Exception:
                pass


async def handshake(r, w):
    raw = await asyncio.wait_for(r.readuntil(b"\r\n\r\n"), 15)
    lines = raw.decode("latin-1").split("\r\n")
    path = lines[0].split(" ")[1] if len(lines[0].split(" ")) > 1 else "/"
    hdr = {}
    for l in lines[1:]:
        if ":" in l:
            k, v = l.split(":", 1)
            hdr[k.strip().lower()] = v.strip()
    if "websocket" not in hdr.get("upgrade", "").lower() or not path.startswith("/ws"):
        body = b"Illusion relay OK\n"
        w.write(b"HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: "
                + str(len(body)).encode() + b"\r\nConnection: close\r\n\r\n" + body)
        await w.drain()
        return None
    acc = base64.b64encode(hashlib.sha1((hdr.get("sec-websocket-key", "") + GUID).encode()).digest())
    w.write(b"HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
            b"Sec-WebSocket-Accept: " + acc + b"\r\n\r\n")
    await w.drain()
    return WS(r, w)


def valid_id(s):
    return isinstance(s, str) and 8 <= len(s) <= 64 and all(c.isalnum() or c in "-_" for c in s)


async def pipe(src, dst):
    try:
        while True:
            op, data = await src.recv()
            if op == 2:
                await dst.send(2, data)
    except Exception:
        pass
    finally:
        src.close()
        dst.close()


async def on_listen(ws, m):
    pid = m.get("id")
    if not valid_id(pid) or (pid not in listeners and len(listeners) >= MAX_LISTENERS):
        await ws.text({"t": "err", "e": "bad id"})
        return
    old = listeners.get(pid)
    listeners[pid] = ws
    if old is not None and old is not ws:
        old.close()
    log.info("listen %s… (всего %d)", pid[:8], len(listeners))
    try:
        await ws.text({"t": "listening"})
        while True:
            await ws.recv()
    finally:
        if listeners.get(pid) is ws:
            del listeners[pid]


async def on_dial(ws, m):
    to = m.get("to")
    lst = listeners.get(to) if valid_id(to) else None
    if lst is None:
        await ws.text({"t": "err", "e": "offline"})
        return
    token = secrets.token_hex(16)
    fut = asyncio.get_running_loop().create_future()
    pending[token] = (ws, fut)
    try:
        await lst.text({"t": "incoming", "token": token})
        peer = await asyncio.wait_for(fut, PAIR_TIMEOUT)
    except Exception:
        await ws.text({"t": "err", "e": "timeout"})
        return
    finally:
        pending.pop(token, None)
    await pipe(ws, peer)


async def on_accept(ws, m):
    entry = pending.pop(m.get("token"), None)
    if entry is None:
        await ws.text({"t": "err", "e": "expired"})
        return
    caller, fut = entry
    if fut.done():
        return
    await caller.text({"t": "ok"})
    await ws.text({"t": "ok"})
    fut.set_result(ws)
    await pipe(ws, caller)


async def handle(r, w):
    ws = None
    try:
        ws = await handshake(r, w)
        if ws is None:
            return
        op, data = await asyncio.wait_for(ws.recv(), 20)
        m = json.loads(data.decode())
        t = m.get("t")
        if t == "listen":
            await on_listen(ws, m)
        elif t == "dial":
            await on_dial(ws, m)
        elif t == "accept":
            await on_accept(ws, m)
    except Exception as e:
        log.debug("conn: %r", e)
    finally:
        if ws is not None:
            ws.close()
        else:
            try:
                w.close()
            except Exception:
                pass


async def main():
    port = int(os.environ.get("PORT", "8080"))
    srv = await asyncio.start_server(handle, "0.0.0.0", port)
    log.info("Illusion relay на порту %d", port)
    async with srv:
        await srv.serve_forever()


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(message)s")
    asyncio.run(main())
