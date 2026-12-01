"""Offline glove-zone generator for the two Olm claw models.
Writes one byte per claw face: 1 = covered by the glove, 0 = bare."""
import json, numpy as np
KEEP, BASE, PANEL, HIGHLIGHT, ACCENT, PALM, TRIM, CUFF, CUFF_TAB = range(9)
H = json.load(open('/home/claude/olmdata/hands.json'))

# Hand frames, read off the skeleton (rest pose, model units).
#   along:  coordinate that runs wrist -> fingertips (sign chosen so it increases)
#   across: coordinate across the knuckles
#   back:   coordinate pointing out of the back of the hand
SPEC = {
  32526: dict(hand='left', along=lambda v: -v[:, 2], across=lambda v: v[:, 0], back=lambda v: -v[:, 1],
              skip_groups={0, 1, 2, 3, 4},            # spell-effect rings and disc
              arm_end=20, strap_end=100, knuckles=255, sleeve_end=318,
              across_lo=0, across_hi=175,             # x range of the palm (thumb side is -x)
              thumb=lambda v: v[:, 0] < -15, thumb_bare=lambda v: v[:, 0] < -82),
  32516: dict(hand='right', along=lambda v: -v[:, 1], across=lambda v: -v[:, 0], back=lambda v: v[:, 2],
              skip_groups=set(),
              arm_end=-40, strap_end=40, knuckles=200, sleeve_end=262,
              across_lo=-125, across_hi=50,
              thumb=lambda v: v[:, 0] > 118, thumb_bare=lambda v: v[:, 0] > 205),
}

def pattern(r, s, back, sleeve):
    """r: 0 wrist .. 1 knuckles, s: -1..1 across. Mirrors the reference glove."""
    if not back:
        return TRIM if (abs(s) < 0.07 and 0.1 < r < 0.85) else PALM
    if sleeve:
        return BASE
    if 0.12 < r < 0.5 and abs(s + 0.1) < (r - 0.12) * 0.95:
        return ACCENT                     # white logo triangle
    d1 = r + 0.5 * s
    if 0.62 < d1 < 0.80: return PANEL
    if 0.80 <= d1 < 0.86 and s > -0.2: return ACCENT
    if 0.95 < d1 < 1.10: return HIGHLIGHT
    if s > 0.45 and -0.35 < r - 0.6 * s < 0.0: return PANEL
    if s < -0.6 and r > 0.25: return HIGHLIGHT
    return BASE

def build(model_id):
    sp = SPEC[model_id]; d = H[sp['hand']]
    n = d['clawFaces']
    V = np.stack([d['vx'], d['vy'], d['vz']], 1).astype(float)
    groups = json.load(open(f'/home/claude/olmdata/groups_{model_id}.json'))
    f = np.stack([d['f1'][:n], d['f2'][:n], d['f3'][:n]], 1)
    C = V[f].mean(1)                                  # face centroids
    al, ac, bk = sp['along'](C), sp['across'](C), sp['back'](C)
    # back/palm split relative to the local mid-thickness of each slice
    keep = np.array([groups[f[i, 0]] not in sp['skip_groups'] for i in range(n)])
    bins = np.clip(((al - al[keep].min()) / (np.ptp(al[keep]) + 1e-9) * 24).astype(int), 0, 23)
    mid = np.array([bk[keep & (bins == b)].mean() if np.any(keep & (bins == b)) else 0 for b in range(24)])
    is_back = bk >= mid[bins]
    thumb, thumb_bare = sp['thumb'](C), sp['thumb_bare'](C)
    # Fingers: decide per skeleton group (finger segment), then a face is glove
    # only if all three corners sit on covered segments. The glove then ends
    # exactly on a joint ring, giving a straight edge instead of a zigzag.
    garr = np.array(groups)
    covered = {}
    for g in set(groups):
        gc = V[:len(garr)][garr == g].mean(0, keepdims=True)
        if sp['thumb'](gc)[0] and sp['along'](gc)[0] > sp['strap_end']:
            covered[g] = not sp['thumb_bare'](gc)[0]
        else:
            covered[g] = sp['along'](gc)[0] <= sp['sleeve_end']
    zones = np.zeros(n, np.uint8)
    lo, hi = sp['across_lo'], sp['across_hi']
    for i in range(n):
        if groups[f[i, 0]] in sp['skip_groups']: continue
        a = al[i]
        if a < sp['arm_end']: continue                            # bare forearm
        if a > sp['strap_end'] and not all(covered[groups[v]] for v in f[i]): continue  # bare fingertips
        if thumb[i] and a > sp['strap_end']:
            zones[i] = BASE if is_back[i] else PALM
            continue
        if a < sp['strap_end']:
            if a > sp['strap_end'] - 10 or a < sp['arm_end'] + 8: zones[i] = TRIM
            elif is_back[i] and (ac[i] - lo) / (hi - lo) > 0.55: zones[i] = CUFF_TAB
            else: zones[i] = CUFF
            continue
        r = (a - sp['strap_end']) / (sp['knuckles'] - sp['strap_end'])
        s = (ac[i] - lo) / (hi - lo) * 2 - 1
        zones[i] = pattern(min(r, 1.2), s, is_back[i], a > sp['knuckles'])
    return zones

if __name__ == '__main__':
    out = {}
    for mid in SPEC:
        z = build(mid); out[mid] = (z > 0).astype(int).tolist()   # 1 = glove, 0 = bare
        print(mid, 'faces', len(z), 'counts', np.bincount(z, minlength=9).tolist())
    json.dump(out, open('/home/claude/olmdata/zones.json', 'w'))
