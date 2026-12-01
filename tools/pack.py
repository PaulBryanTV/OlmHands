import json, gzip, base64, numpy as np
H = json.load(open('/home/claude/olmdata/hands.json')); Z = json.load(open('/home/claude/olmdata/zones.json'))
out = {}
for hand, mid in (('left', '32526'), ('right', '32516')):
    d = H[hand]; n = d['clawFaces']
    faces = np.stack([d['f1'], d['f2'], d['f3']], 1).astype(np.uint16)
    anims = []
    for a in d['anims']:
        fr = np.array(a['frames'], np.int16)
        anims.append({'name': a['name'], 'lengths': a['lengths'], 'frames': base64.b64encode(fr.tobytes()).decode()})
    rest = np.stack([d['vx'], d['vy'], d['vz']], 1).astype(np.int16)
    out[hand] = {'clawFaces': n, 'verts': len(d['vx']),
                 'faces': base64.b64encode(faces.tobytes()).decode(),
                 'col': base64.b64encode(np.array(d['col'], np.uint16).tobytes()).decode(),
                 'alpha': base64.b64encode(np.array(d['alpha'], np.uint8).tobytes()).decode(),
                 'zones': base64.b64encode(np.array(Z[mid], np.uint8).tobytes()).decode(),
                 'rest': base64.b64encode(rest.tobytes()).decode(), 'anims': anims}
raw = json.dumps(out).encode()
gz = gzip.compress(raw, 9)
open('/home/claude/olmdata/viewer_data.b64', 'w').write(base64.b64encode(gz).decode())
print(len(raw), len(gz))
