#!/usr/bin/env python3
"""Check ASIC/Basic model contact clipping against the original visible surface.

The hashes were captured from the pre-repair assets after excluding both faces
of every shared, fully opaque internal contact. A model unit square records
orientation, location, texture reference and exact UV coordinates at all four
corners (not just area); no hidden or overlapping quad may remain. This is a
geometry/UV test, not a substitute for in-client visual checks with Sodium.
"""
from collections import defaultdict
from fractions import Fraction
import hashlib
import json
from pathlib import Path

# Minecraft BlockElement face UV projection: normal axis/sign, U axis/sign,
# V axis/sign. Original models have unrotated elements and explicit UVs.
DIRECTIONS = {"north": (2,-1,0,-1,1,-1), "south": (2,1,0,1,1,-1),
              "west": (0,-1,2,1,1,-1), "east": (0,1,2,-1,1,-1),
              "up": (1,1,0,1,2,1), "down": (1,-1,0,1,2,-1)}


def face_uv(element, face, name, u, v):
    _, _, ua, us, va, vs = DIRECTIONS[name]
    lo, hi = element["from"], element["to"]
    fu = Fraction(u-lo[ua], hi[ua]-lo[ua])
    fv = Fraction(v-lo[va], hi[va]-lo[va])
    if us < 0: fu = 1-fu
    if vs < 0: fv = 1-fv
    u0, v0, u1, v1 = map(Fraction, face["uv"])
    return u0+(u1-u0)*fu, v0+(v1-v0)*fv


def exposed_signature(model):
    planes = defaultdict(list)
    for element in model["elements"]:
        assert not element.get("rotation")
        lo, hi = element["from"], element["to"]
        assert all(type(x) is int for x in lo+hi)
        for name, face in element["faces"].items():
            assert set(face) == {"texture", "uv"}
            ax, sign, ua, _, va, _ = DIRECTIONS[name]
            plane = (hi if sign > 0 else lo)[ax]
            assert hi[ua] > lo[ua] and hi[va] > lo[va]
            for u in range(lo[ua], hi[ua]):
                for v in range(lo[va], hi[va]):
                    uv = [str(x) for p in ((u,v),(u+1,v),(u,v+1),(u+1,v+1))
                          for x in face_uv(element, face, name, *p)]
                    planes[(ax,plane,u,v)].append((sign,face["texture"],uv))
    assert all(len(cell) == 1 for cell in planes.values()), "positive-area coplanar faces overlap"
    sig = sorted((list(key)+[cell[0][0]],list(cell[0][1:])) for key,cell in planes.items())
    return len(sig), hashlib.sha256(json.dumps(sig,separators=(",",":"),ensure_ascii=True).encode()).hexdigest()


EXPECTED = {'basic_mining_rig0.json': (2110, '8d9767158404d4c919c97209c6e1d8c0ac33c6ac1be2c0570e3e448208bbefa1'), 'basic_mining_rig1.json': (2110, '7e8e1dc11bc8e1c4c7e948ef3ae4a7ff19c77c267193596024f22ee7b0da355d'), 'basic_mining_rig2.json': (2110, '44d6b41aeb78c718aeebfd5366fd494c79182e84540dccbf00992b7685da350e'), 'asic_rock0.json': (1378, 'f8c88a721af7bed05e291b7ec2987742f88d8220309de89932e437e3f9632c83'), 'asic_rock1.json': (1378, '1a6abf028f8b24e33ef65175811f0fb08d921b0e0053e4fa135a369fd54f355e'), 'asic_rock2.json': (1378, 'd920f01d2bcbe355a5d8f30ec8179375d14802fa0c1b5b338ae93af65236d415')}

if __name__ == "__main__":
    models = Path(__file__).resolve().parents[1] / "src/main/resources/assets/crypto_economy/models/block"
    # Prevent CTM from subdividing every ordinary atlas face of these models.
    # The static socket is byte-identical; the original server socket retains CTM.
    assets = models.parent.parent
    textures = assets / "textures/block"
    original_socket = textures / "compat_power_socket.png"
    plain_socket = textures / "compat_power_socket_plain.png"
    assert original_socket.read_bytes() == plain_socket.read_bytes()
    assert not plain_socket.with_suffix(".png.mcmeta").exists()
    assert original_socket.with_suffix(".png.mcmeta").exists()
    for server_model in models.glob("server_mining_rig_lower_*.json"):
        assert json.loads(server_model.read_bytes())["textures"]["socket"] == "crypto_economy:block/compat_power_socket"
    total = 0
    for name, expected in EXPECTED.items():
        model = json.loads((models/name).read_bytes())
        assert model["textures"]["socket"] == "crypto_economy:block/compat_power_socket_plain"
        actual = exposed_signature(model)
        assert actual == expected, f"Exterior geometry or UV changed in {name}: {actual} != {expected}"
        total += actual[0]
        print(f"{name}: {actual[0]} original visible unit squares, zero overlapping faces")
    print(f"PASS: {total} visible unit squares, exact direction/position/texture/UV preservation")
