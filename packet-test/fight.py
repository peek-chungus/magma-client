"""Fights between two real players, for run.py --foe: the one being tested, and a second one with normal Minecraft."""
import math, random, struct, subprocess, threading, time


class Player:
    """Plays one of the two through their own mouse and keyboard. Where they are and look comes from their game's packets."""
    def __init__(self, name, rec, env):
        self.name, self.rec, self.env = name, rec, env
        self.seen, self.x, self.z, self.yaw = 0, 0, 0, 0

    def input(self, *args):
        subprocess.run(["xdotool", *map(str, args)], env=self.env, check=True)

    def update(self):
        with self.rec.lock: new = self.rec.events[self.seen:]
        self.seen += len(new)
        for e in new:
            if e.get("side") != "serverbound" or not e["name"].startswith("move_player"): continue
            raw = bytes.fromhex(e["data"])
            if "_pos" in e["name"]: self.x, _, self.z = struct.unpack_from(">ddd", raw)
            if "_rot" in e["name"]: self.yaw = struct.unpack_from(">f", raw, 24 if "_pos" in e["name"] else 0)[0]

    def fight(self, other, seconds, every=0, strafe=False, jump=0, flee=False, block=False, near=2.4):
        """Runs after the other one and clicks every so many seconds, or runs away, or holds a shield."""
        chance, start = random.Random(self.name), time.time()
        click, hop, turn, side, down = start + .3, start + .5, start + .4, None, set()
        if block: self.input("mousedown", 3)
        while (now := time.time()) < start + seconds:
            self.update()
            dx, dz = other.x - self.x, other.z - self.z
            far = math.hypot(dx, dz)
            off = (math.degrees(math.atan2(-dx, dz)) + 180 * flee - self.yaw + 180) % 360 - 180 if far > .3 else 0
            counts = max(-160, min(160, off / .15 * .6))   # one count of the mouse is 0.15 degrees
            hit, moves = every and now >= click, []
            if hit: click += every
            for k in range(4):
                moves += ["mousemove_relative", "--", round(counts * (k + 1) / 4) - round(counts * k / 4), 0]
                if hit and k in (0, 3): moves += ["mouseup" if k else "mousedown", 1]
                moves += ["sleep", .008]
            if strafe and now >= turn: side, turn = chance.choice("ad"), now + chance.uniform(.5, 1.2)
            want = {side} if side else set()
            if flee or far > near: want |= {"w"} if block else {"w", "ctrl"}
            elif far < near - 1: want.add("s")
            if jump and now >= hop: want.add("space"); hop += jump
            for key in down - want: moves += ["keyup", key]
            for key in want - down: moves += ["keydown", key]
            down = want
            self.input(*moves)
            time.sleep(max(0, now + .05 - time.time()))
        for key in down: self.input("keyup", key)
        if block: self.input("mouseup", 3)

    def shoot(self, other):
        self.input("key", 5); time.sleep(.3)
        for _ in range(4): self.input("mousedown", 3); time.sleep(1.2); self.input("mouseup", 3); time.sleep(.2)
        self.input("key", 1)

    def walk(self, other, keys):
        for key in keys: self.input("keydown", key, "sleep", 1.1, "keyup", key)


def fights(say, pair):
    """The fights by name. The pair is empty until the second player has joined."""
    def both(us, foe):
        threads = [threading.Thread(target=act, args=(pair[1 - i],), kwargs=how) for i, (act, how) in enumerate((us, foe))]
        for t in threads: t.start()
        for t in threads: t.join()
    def stand(gap, foe_yaw):
        for name, z, yaw in (("Tester", 0, 0), ("Foe", gap, foe_yaw)): say(f"tp {name} -40.5 -60 {z - 40.5} {yaw} 6")
        time.sleep(1)
    def fight(seconds, us, foe, gap=5, foe_yaw=180):
        stand(gap, foe_yaw)
        both((pair[0].fight, us | {"seconds": seconds}), (pair[1].fight, foe | {"seconds": seconds}))
    def equip():
        for c in ("attribute {} max_health base set 60", "effect give {} instant_health 1 10 true", "effect give {} regeneration infinite 10 true", "effect give {} saturation infinite 1 true",
                  "item replace entity {} hotbar.0 with iron_sword[unbreakable={{}}]", "item replace entity {} hotbar.4 with bow[unbreakable={{}}]", "give {} arrow 64"):
            for p in pair: say(c.format(p.name))
        for p in pair: p.input("key", 1)
        time.sleep(1)
    def shields(item): say(f"item replace entity Tester weapon.offhand with {item}"); say(f"item replace entity Foe weapon.offhand with {item}")
    hit = {"every": .64}   # as often as a sword is ready again
    return {
        "foe_trade": lambda: (equip(), fight(14, hit, {"every": .7})),
        "foe_strafe": lambda: fight(16, hit | {"strafe": True}, hit | {"strafe": True}),
        "foe_crits": lambda: fight(12, {"every": .7, "jump": .7, "strafe": True}, {"every": .7, "jump": .75}),
        "foe_fast": lambda: fight(10, {"every": .16, "strafe": True}, {"every": .16, "strafe": True}),
        "foe_chases": lambda: fight(8, {"flee": True}, hit, gap=-3, foe_yaw=0),
        "foe_flees": lambda: fight(8, hit, {"flee": True}, gap=3, foe_yaw=0),
        "foe_pushes": lambda: (stand(.3, 180), both((pair[0].walk, {"keys": "wsadws"}), (pair[1].walk, {"keys": "wsadws"}))),   # players push each other away
        "foe_inside": lambda: (stand(0, 0), time.sleep(3)),
        "foe_close": lambda: fight(8, hit | {"near": 0}, hit | {"near": 0, "strafe": True}),
        "foe_hits_shield": lambda: (shields("shield[unbreakable={}]"), fight(6, {"block": True}, hit, gap=3)),
        "foe_blocks": lambda: fight(6, hit, {"block": True}, gap=3),
        "foe_shoots": lambda: (shields("air"), stand(8, 180), both((pair[0].shoot, {}), (pair[1].shoot, {}))),
    }
