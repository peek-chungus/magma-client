"""Records every packet between a Minecraft client and a local test server.

The server runs with compression and encryption off, so frames can be split
without touching them. Bytes are forwarded exactly as they arrived.
"""
import json, queue, random, socket, threading, time


# Deliberate mistakes, to prove that compare.py and the anticheat would notice real ones.
BREAKS = ("double-ticks", "late-attack", "no-tick-end", "late-targets")


def read_varint(buf, i):
    n = shift = 0
    while True:
        if i >= len(buf):
            return None, i
        b = buf[i]; i += 1
        n |= (b & 127) << shift
        if b < 128:
            return n, i
        shift += 7
        if shift > 35:
            raise ValueError("bad varint")


def stuck_times(seed):
    """When a bad connection lets nothing through: for 0.2 to 0.8 seconds, every 4 to 12 seconds."""
    chance, end, times = random.Random(seed), 0, []
    while end < 3600:
        start = end + chance.uniform(4, 12)
        end = start + chance.uniform(.2, .8)
        times.append((start, end))
    return times


def varint(n):
    out = b""
    while n > 127:
        out += bytes([n & 127 | 128])
        n >>= 7
    return out + bytes([n])


class Recorder:
    def __init__(self, listen, upstream, packets_json, fault=None, ping=0, wait=0, bad=False):
        self.fault, self.held, self.delay, self.wait, self.extra = fault, [], ping / 2000, wait, []
        self.stuck = {side: stuck_times(side) for side in ("serverbound", "clientbound")} if bad else {}
        table = json.load(open(packets_json))
        self.names = {
            (state, side): {p["protocol_id"]: n.split(":", 1)[1] for n, p in packets.items()}
            for state, sides in table.items() for side, packets in sides.items()}
        self.upstream, self.events, self.lock = upstream, [], threading.Lock()
        self.start = time.perf_counter()
        self.sock = socket.create_server(("127.0.0.1", listen))
        threading.Thread(target=self._accept, daemon=True).start()

    def mark(self, step):
        with self.lock:
            self.events.append({"t": time.perf_counter() - self.start, "mark": step})

    def count(self, name, side="serverbound"):
        with self.lock:
            return sum(e.get("name") == name and e.get("side") == side for e in self.events)

    def push(self, name, data):
        """Sends the player a packet as if it came from the server, together with the server's next one."""
        self.extra.append(varint(next(i for i, n in self.names["play", "clientbound"].items() if n == name)) + data)

    def _accept(self):
        while True:
            client, _ = self.sock.accept()
            time.sleep(self.wait)
            self.wait = 0
            server = socket.create_connection(("127.0.0.1", self.upstream))
            state = {"serverbound": "handshake", "clientbound": "login"}
            for a, b, side in ((client, server, "serverbound"), (server, client, "clientbound")):
                a.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
                threading.Thread(target=self._pump, args=(a, b, side, state), daemon=True).start()

    def _pump(self, src, dst, side, state):
        buf, reads = b"", 0
        faulty = self.fault and side == ("clientbound" if self.fault == "late-targets" else "serverbound")
        line = queue.Queue()
        threading.Thread(target=self._send, args=(line, src, dst), daemon=True).start()
        try:
            while data := src.recv(1 << 18):
                now = time.perf_counter() - self.start
                reads += 1
                buf += data
                i, changed = 0, b""
                while True:
                    size, j = read_varint(buf, i)
                    if size is None or j + size > len(buf):
                        break
                    frames = [buf[i:j + size]]
                    if faulty:
                        frames = self._break(frames[0], buf[j:j + size], state)
                        changed += b"".join(frames)
                    for f in frames:
                        self._packet(now, side, f[read_varint(f, 0)[1]:], reads, state)
                    i = j + size
                buf = buf[i:]
                data = changed if faulty else data
                while self.extra and side == "clientbound" and state[side] == "play" and not buf:
                    body = self.extra.pop(0)
                    self._packet(now, side, body, reads, state)
                    data += varint(len(body)) + body
                # After parsing, so state changes are seen first
                if self.delay: line.put((self._due(now, side), data))
                else: dst.sendall(data)
        except OSError:
            pass
        finally:
            self.mark(f"closed {side}")
            line.put((0, None))

    def _due(self, now, side):
        """When data arrives. On a bad connection, that is later by chance, and never while nothing gets through."""
        if not self.stuck: return now + self.delay
        due = now + self.delay * random.uniform(1, 2)
        return next((end for start, end in self.stuck[side] if start <= due < end), due)

    def _send(self, line, src, dst):
        """Passes data on when it is due, as if the server were that far away."""
        try:
            while (item := line.get())[1] is not None:
                time.sleep(max(0, item[0] - (time.perf_counter() - self.start)))
                dst.sendall(item[1])
        except OSError:
            pass
        for s in (src, dst):
            try: s.shutdown(socket.SHUT_RDWR)
            except OSError: pass

    def _break(self, frame, body, state):
        if self.fault == "late-targets":
            return self._late(frame, body, state)
        if state["serverbound"] != "play":
            return [frame]
        name = self.names["play", "serverbound"].get(read_varint(body, 0)[0], "")
        if self.fault == "double-ticks" and (name.startswith("move_player") or name == "client_tick_end"):
            return [frame, frame]
        if self.fault == "late-attack":
            if name in ("attack", "interact"):
                self.held.append(frame)
                return []
            if name == "client_tick_end":
                held, self.held = self.held, []
                return [frame, *held]
        if self.fault == "no-tick-end" and name == "client_tick_end":
            return []
        return [frame]

    def _late(self, frame, body, state):
        """The game sees others move half a second late, although its answers to the server's pings say that it is up to date."""
        now, name = time.perf_counter(), self.names["play", "clientbound"].get(read_varint(body, 0)[0], "")
        if state["clientbound"] == "play" and name in ("move_entity_pos", "move_entity_pos_rot", "move_entity_rot", "entity_position_sync", "teleport_entity"):
            self.held.append((now + .5, frame))
            return []
        due = [f for t, f in self.held if t <= now]
        self.held = [(t, f) for t, f in self.held if t > now]
        return [*due, frame]

    def _packet(self, now, side, body, reads, states):
        pid, k = read_varint(body, 0)
        state = states[side]
        name = self.names.get((state, side), {}).get(pid, f"unknown_{pid}")
        event = {"t": now, "side": side, "state": state, "name": name, "size": len(body), "read": reads}
        if side == "serverbound":
            event["data"] = body[k:].hex()
        with self.lock:
            self.events.append(event)
        if side == "serverbound":
            if state == "handshake":
                nxt = "status" if body[-1] == 1 else "login"
                states.update(serverbound=nxt, clientbound=nxt)
            elif name in ("login_acknowledged", "configuration_acknowledged"):
                states["serverbound"] = "configuration"
            elif name == "finish_configuration":
                states["serverbound"] = "play"
        elif name == "login_finished" or name == "start_configuration":
            states["clientbound"] = "configuration"
        elif name == "finish_configuration":
            states["clientbound"] = "play"

    def save(self, path, info):
        with self.lock, open(path, "w") as f:
            f.write(json.dumps(info) + "\n")
            for e in self.events:
                f.write(json.dumps(e) + "\n")
