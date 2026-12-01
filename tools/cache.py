import struct, bz2, zlib, gzip, sys, os, json

class Cache:
    def __init__(self, d):
        self.dat = open(os.path.join(d, 'main_file_cache.dat2'), 'rb')
        self.d = d
        self.refs = {}
    def raw(self, index, archive):
        with open(os.path.join(self.d, f'main_file_cache.idx{index}'), 'rb') as f:
            f.seek(archive * 6); e = f.read(6)
        if len(e) < 6: return None
        size = int.from_bytes(e[0:3], 'big'); sector = int.from_bytes(e[3:6], 'big')
        if size == 0 or sector == 0: return None
        out = bytearray(); chunk = 0
        ext = archive > 0xFFFF
        while len(out) < size:
            self.dat.seek(sector * 520)
            if ext:
                h = self.dat.read(10); aid, ch, nxt, idx = struct.unpack('>IH', h[:6]) + (int.from_bytes(h[6:9],'big'), h[9])
                n = min(size - len(out), 510)
            else:
                h = self.dat.read(8); aid, ch = struct.unpack('>HH', h[:4]); nxt = int.from_bytes(h[4:7],'big'); idx = h[7]
                n = min(size - len(out), 512)
            assert aid == archive and ch == chunk and idx == index, (aid, archive, ch, chunk, idx, index)
            out += self.dat.read(n); sector = nxt; chunk += 1
        return bytes(out)
    @staticmethod
    def decompress(b):
        comp = b[0]; ln = struct.unpack('>I', b[1:5])[0]
        if comp == 0: return b[5:5+ln]
        dl = struct.unpack('>I', b[5:9])[0]; body = b[9:9+ln]
        if comp == 1: r = bz2.decompress(b'BZh1' + body)
        elif comp == 2: r = gzip.decompress(body)
        else: raise Exception('compression %d' % comp)
        assert len(r) == dl
        return r
    def ref(self, index):
        if index in self.refs: return self.refs[index]
        b = self.decompress(self.raw(255, index)); p = 0
        def u8():
            nonlocal p; v = b[p]; p += 1; return v
        def u16():
            nonlocal p; v = struct.unpack('>H', b[p:p+2])[0]; p += 2; return v
        def i32():
            nonlocal p; v = struct.unpack('>I', b[p:p+4])[0]; p += 4; return v
        def bigsmart():
            return i32() & 0x7FFFFFFF if b[p] & 0x80 else u16()
        fmt = u8()
        if fmt >= 6: i32()
        flags = u8()
        rd = bigsmart if fmt >= 7 else u16
        n = rd(); ids = []; last = 0
        for _ in range(n): last += rd(); ids.append(last)
        if flags & 1: [i32() for _ in ids]
        [i32() for _ in ids]
        if flags & 8: [i32() for _ in ids]
        if flags & 2: p += 64 * n
        if flags & 4: [(i32(), i32()) for _ in ids]
        [i32() for _ in ids]
        counts = [rd() for _ in ids]
        files = {}
        for a, c in zip(ids, counts):
            fl = []; last = 0
            for _ in range(c): last += rd(); fl.append(last)
            files[a] = fl
        self.refs[index] = files
        return files
    def files(self, index, archive):
        fids = self.ref(index).get(archive)
        if fids is None: return None
        data = self.decompress(self.raw(index, archive))
        if len(fids) == 1: return {fids[0]: data}
        chunks = data[-1]; p = len(data) - 1 - chunks * len(fids) * 4
        sizes = [[0]*len(fids) for _ in range(chunks)]
        for c in range(chunks):
            s = 0
            for f in range(len(fids)):
                s += struct.unpack('>i', data[p:p+4])[0]; p += 4; sizes[c][f] = s
        out = {f: bytearray() for f in fids}; q = 0
        for c in range(chunks):
            for i, f in enumerate(fids):
                out[f] += data[q:q+sizes[c][i]]; q += sizes[c][i]
        return {k: bytes(v) for k, v in out.items()}

def npc(b):
    p = 0; d = {'models': [], 'recolor': [], 'stand': -1}
    def u8():
        nonlocal p; v = b[p]; p += 1; return v
    def u16():
        nonlocal p; v = struct.unpack('>H', b[p:p+2])[0]; p += 2; return v
    def i32():
        nonlocal p; v = struct.unpack('>I', b[p:p+4])[0]; p += 4; return v
    def string():
        nonlocal p; e = b.index(0, p); s = b[p:e].decode('latin1'); p = e + 1; return s
    while True:
        op = u8()
        if op == 0: break
        if op == 1: d['models'] = [u16() for _ in range(u8())]
        elif op == 61: d['models'] = [i32() for _ in range(u8())]
        elif op == 60: [u16() for _ in range(u8())]
        elif op == 62: [i32() for _ in range(u8())]
        elif op == 2: d['name'] = string()
        elif op == 12: d['size'] = u8()
        elif op == 13: d['stand'] = u16()
        elif op in (14, 15, 16, 18, 74, 75, 76, 77, 78, 79, 95, 97, 98, 103, 114, 116, 124, 126, 146): u16()
        elif op in (17, 115, 117): [u16() for _ in range(4)]
        elif 30 <= op < 35: string()
        elif op == 40: d['recolor'] = [(u16(), u16()) for _ in range(u8())]
        elif op == 41: [(u16(), u16()) for _ in range(u8())]
        elif op in (42,): u16()
        elif op in (100, 101): u8()
        elif op in (93, 99, 107, 109, 111, 122, 123, 129, 130, 145, 147): pass
        elif op == 106:
            u16(); u16(); n = u8(); [u16() for _ in range(n + 1)]
        elif op == 118:
            u16(); u16(); u16(); n = u8(); [u16() for _ in range(n + 1)]
        elif op == 249:
            for _ in range(u8()):
                t = u8(); p += 3
                if t == 1: string()
                elif t == 2: p += 8
                else: p += 4
        else:
            d['stopped_at_op'] = op
            break
    return d

def seq_frames(b):
    p = 0
    while True:
        op = b[p]; p += 1
        if op == 1:
            n = struct.unpack('>H', b[p:p+2])[0]; p += 2
            lens = list(struct.unpack('>%dH' % n, b[p:p+2*n])); p += 2*n
            lo = struct.unpack('>%dH' % n, b[p:p+2*n]); p += 2*n
            hi = struct.unpack('>%dH' % n, b[p:p+2*n])
            return lens, [l + (h << 16) for l, h in zip(lo, hi)]
        elif op in (2, 6, 7): p += 2
        elif op in (5, 8, 9, 10, 11): p += 1
        elif op == 3: p += 1 + b[p]
        elif op == 4: pass
        else: return None

if __name__ == '__main__':
    c = Cache(sys.argv[1]); out = sys.argv[2]
    npcs = c.files(2, 9)
    meta = {'npcs': {}, 'seqs': {}}
    for i in range(7550, 7558):
        meta['npcs'][i] = npc(npcs[i])
    seqs = c.files(2, 12)
    want = list(range(7349, 7371)) + [7469]
    models = set(); framesets = set()
    for s in want:
        if s not in seqs: continue
        r = seq_frames(seqs[s])
        if r is None: print('no frames for', s); continue
        lens, fids = r
        meta['seqs'][s] = {'lengths': lens, 'frames': fids}
        framesets.update(f >> 16 for f in fids)
    for n in meta['npcs'].values(): models.update(n['models'])
    os.makedirs(out + '/models', exist_ok=True); os.makedirs(out + '/frames', exist_ok=True); os.makedirs(out + '/framemaps', exist_ok=True)
    for m in models:
        open(f'{out}/models/{m}', 'wb').write(c.decompress(c.raw(7, m)))
    fms = set()
    for fs in framesets:
        fl = c.files(0, fs)
        for f, data in fl.items():
            open(f'{out}/frames/{fs}_{f}', 'wb').write(data)
            fms.add(struct.unpack('>H', data[:2])[0])
    for fm in fms:
        open(f'{out}/framemaps/{fm}', 'wb').write(c.decompress(c.raw(1, fm)))
    json.dump(meta, open(out + '/meta.json', 'w'), indent=1)
    print(json.dumps(meta['npcs'], indent=0)[:1500]); print('seqs', {k: len(v['frames']) for k, v in meta['seqs'].items()}); print('framesets', framesets, 'framemaps', fms)

def obj(b):
    p = 0; d = {'models': [], 'recolor': [], 'anim': -1}
    def u8():
        nonlocal p; v = b[p]; p += 1; return v
    def u16():
        nonlocal p; v = struct.unpack('>H', b[p:p+2])[0]; p += 2; return v
    def i32():
        nonlocal p; v = struct.unpack('>I', b[p:p+4])[0]; p += 4; return v
    def string():
        nonlocal p; e = b.index(0, p); s = b[p:e].decode('latin1'); p = e + 1; return s
    while True:
        op = u8()
        if op == 0: break
        if op == 1: d['models'] = [(u16(), u8()) for _ in range(u8())]
        elif op == 5: d['models'] = [(u16(), 10) for _ in range(u8())]
        elif op == 6: d['models'] = [(i32(), u8()) for _ in range(u8())]
        elif op == 7: d['models'] = [(i32(), 10) for _ in range(u8())]
        elif op == 2: d['name'] = string()
        elif op in (14, 15, 19, 28, 29, 39, 75): u8()
        elif op in (17, 18, 21, 22, 23, 27, 62, 64, 73, 74, 89, 90, 94): pass
        elif op == 24: d['anim'] = u16()
        elif op in (61, 65, 66, 67, 68, 70, 71, 72, 82): u16()
        elif op == 69: u8()
        elif 30 <= op < 35: string()
        elif op == 40: d['recolor'] = [(u16(), u16()) for _ in range(u8())]
        elif op == 41: [(u16(), u16()) for _ in range(u8())]
        elif op == 42: u16()
        else:
            d['stopped_at_op'] = op; break
    return d
