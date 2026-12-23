#!/usr/bin/env python3
"""Converts the XO-16 viewmodel in bt7274-rig-v01.blend into src/main/resources/assets/titans/models/xo16.glb.

Reads the Blender 2.93 file directly (no Blender needed): the XO16 armature, its five meshes with skin weights and UVs,
the reload action, and the baked albedo/emissive textures from the supplied texture archive.

Usage (from the project root):
  python tools/convert_xo16.py bt7274-rig-v01.blend <folder with the extracted textures/> src/main/resources/assets/titans/models/xo16.glb
Needs NumPy and Pillow.
"""
import io, json, math, struct, sys
import numpy as np
from PIL import Image
sys.path.insert(0, __file__.rsplit('/', 1)[0])
from blendread import Blend

Image.MAX_IMAGE_PIXELS = None
FPS = 30
# Blender is Z-up, glTF is Y-up: (x, y, z) -> (x, z, -y)
C = np.array([[1, 0, 0, 0], [0, 0, 1, 0], [0, -1, 0, 0], [0, 0, 0, 1]], float)
CINV = np.linalg.inv(C)

# role textures from the "Cores Apex Shader" graphs of the two XO-16 materials
MATERIALS = {
    'xo16_a2_titan': {'albedo': '0x8c8d7d6249e8f6b7', 'ao': '0x1acd50cda22b1573', 'cavity': '0xfbac9c4d102a1145',
                      'emission': '0xa6542ccdd89f6344'},
    'xo16_shorty_titan': {'albedo': '0x54ae785c8de2a15', 'ao': '0x94249d0a33672a0a', 'cavity': '0x7503e889c0695391',
                          'emission': None},
    'titan_close_range_advanced_optics': {'albedo': '0x80cdd8f57e7701f4', 'ao': '0x2f807226579f73f8',
                                          'cavity': '0x521537fcd8a79eff', 'emission': '0xfc62826edb28e613'},
    'xotbr16': {'albedo': '0x253dcf15df8c7e8c', 'ao': None, 'cavity': None, 'emission': None},
}


def mat4(v):
    # Blender stores float[4][4] as columns; the in-memory order is [col][row]
    return np.array(v, float).reshape(4, 4).T


class File:
    def __init__(self, path):
        self.b = Blend(path)
        self.objects = {}
        for blk in self.b.blocks_of('OB'):
            r = self.b.read_id(blk)
            r['_blk'] = blk
            self.objects[blk[2]] = r
        self.by_name = {r['id']['name'][2:]: (p, r) for p, r in self.objects.items()}

    def lst(self, lb, sname):
        out = []
        p = lb['first']
        size = self.b.layout[sname][1]
        while p:
            bl = self.b.find(p)
            if not bl or bl[1] < size:
                break
            r = self.b.read_struct(sname, self.b.block_data(bl))
            out.append((p, r))
            p = r['next']
        return out

    def listbase(self, blk, off):
        return self.b.read_struct('ListBase', self.b.block_data(blk), off)


def bones_of(f, arm_blk):
    arm = f.b.read_struct('bArmature', f.b.block_data(arm_blk))
    out = []

    def rec(parent_name, first):
        for p, bone in f.lst({'first': first}, 'Bone'):
            out.append({'name': bone['name'], 'parent': parent_name, 'arm_mat': mat4(bone['arm_mat'][:16]) if False else None,
                        'raw': bone, 'ptr': p})
            rec(bone['name'], bone['childbase']['first'])
    rec(None, arm['bonebase']['first'])
    return out


def bone_matrix(raw):
    # arm_mat is the 3x3 orientation (floats 212..220 as 4x4 incl. head translation)
    m = np.array(raw['arm_mat'], float).reshape(4, 4).T.copy()
    m[:3, 3] = raw['arm_head']
    return m


def decompose(m):
    t = m[:3, 3].copy()
    sx = np.linalg.norm(m[:3, 0]); sy = np.linalg.norm(m[:3, 1]); sz = np.linalg.norm(m[:3, 2])
    r = m[:3, :3] / np.array([sx or 1, sy or 1, sz or 1])
    if np.linalg.det(r) < 0:
        r[:, 0] *= -1; sx = -sx
    q = mat_to_quat(r)
    return t, q, np.array([sx, sy, sz])


def mat_to_quat(r):
    tr = r[0, 0] + r[1, 1] + r[2, 2]
    if tr > 0:
        s = math.sqrt(tr + 1) * 2
        q = [(r[2, 1] - r[1, 2]) / s, (r[0, 2] - r[2, 0]) / s, (r[1, 0] - r[0, 1]) / s, 0.25 * s]
    elif r[0, 0] > r[1, 1] and r[0, 0] > r[2, 2]:
        s = math.sqrt(1 + r[0, 0] - r[1, 1] - r[2, 2]) * 2
        q = [0.25 * s, (r[0, 1] + r[1, 0]) / s, (r[0, 2] + r[2, 0]) / s, (r[2, 1] - r[1, 2]) / s]
    elif r[1, 1] > r[2, 2]:
        s = math.sqrt(1 + r[1, 1] - r[0, 0] - r[2, 2]) * 2
        q = [(r[0, 1] + r[1, 0]) / s, 0.25 * s, (r[1, 2] + r[2, 1]) / s, (r[0, 2] - r[2, 0]) / s]
    else:
        s = math.sqrt(1 + r[2, 2] - r[0, 0] - r[1, 1]) * 2
        q = [(r[0, 2] + r[2, 0]) / s, (r[1, 2] + r[2, 1]) / s, 0.25 * s, (r[1, 0] - r[0, 1]) / s]
    q = np.array(q)
    return q / np.linalg.norm(q)


def quat_to_mat(w, x, y, z):
    n = math.sqrt(w * w + x * x + y * y + z * z) or 1
    w, x, y, z = w / n, x / n, y / n, z / n
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def euler_to_mat(e, order=1):
    cx, sx = math.cos(e[0]), math.sin(e[0]); cy, sy = math.cos(e[1]), math.sin(e[1]); cz, sz = math.cos(e[2]), math.sin(e[2])
    rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]); ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return rz @ ry @ rx  # XYZ order: X applied first


def eval_fcurve(f, n, bezt, frame):
    ks = [struct.unpack('<9f', bezt[i * 72:i * 72 + 36]) for i in range(n)]
    ipo = [bezt[i * 72 + 48] for i in range(n)]
    if frame <= ks[0][3]:
        return ks[0][4]
    if frame >= ks[-1][3]:
        return ks[-1][4]
    for i in range(n - 1):
        a, b = ks[i], ks[i + 1]
        if a[3] <= frame <= b[3]:
            if ipo[i] == 0:
                return a[4]
            if ipo[i] == 1:
                t = (frame - a[3]) / ((b[3] - a[3]) or 1)
                return a[4] + (b[4] - a[4]) * t
            # bezier: solve x(t) = frame
            x0, x1, x2, x3 = a[3], a[6], b[0], b[3]
            y0, y1, y2, y3 = a[4], a[7], b[1], b[4]
            lo, hi = 0.0, 1.0
            for _ in range(24):
                t = (lo + hi) / 2
                u = 1 - t
                x = u ** 3 * x0 + 3 * u * u * t * x1 + 3 * u * t * t * x2 + t ** 3 * x3
                if x < frame:
                    lo = t
                else:
                    hi = t
            t = (lo + hi) / 2
            u = 1 - t
            return u ** 3 * y0 + 3 * u * u * t * y1 + 3 * u * t * t * y2 + t ** 3 * y3
    return ks[-1][4]


def read_action(f, name):
    blk = None
    for bl in f.b.blocks_of('AC'):
        if f.b.read_id(bl)['id']['name'][2:] == name:
            blk = bl
    fcs = f.lst(f.listbase(blk, 176), 'FCurve')
    curves = {}
    for p, fc in fcs:
        n = fc['totvert']
        bz = f.b.find(fc['bezt'])
        data = f.b.block_data(bz)[:n * 72]
        path = f.b.d[f.b.find(fc['rna_path'])[5]:].split(b'\0')[0].decode() if fc['rna_path'] else ''
        curves[(path, fc['array_index'])] = (n, data)
    return curves


def parse_path(path):
    # pose.bones["name"].location
    if not path.startswith('pose.bones["'):
        return None
    rest = path[len('pose.bones["'):]
    if '"].' not in rest:
        return None  # custom property curves
    name, prop = rest.split('"].', 1)
    return name, prop


def split_discs(pos, polys, joints, weights, wheel, spare, axis):
    """The inner feed wheel bone carries two sprocket discs and the feed arm beside them. Only the discs turn with the belt,
    so they go to a joint of their own: def_c_base, which moves nothing else."""
    weld, up = {}, {}
    of = [weld.setdefault(tuple(np.round(p, 3)), len(weld)) for p in pos]

    def find(a):
        while up.setdefault(a, a) != a:
            a = up[a]
        return a

    for poly in polys:
        for v in poly[1:]:
            up[find(of[v])] = find(of[poly[0]])
    mine = [v for v in range(len(pos)) if joints[v, 0] == wheel and weights[v, 0] > 0.5]
    reach = {}
    for v in mine:
        r = find(of[v])
        reach[r] = max(reach.get(r, 0), math.hypot(pos[v][0] - axis[0], pos[v][1] - axis[1]))
    moved = [v for v in mine if reach[find(of[v])] < 0.07]
    for v in moved:
        joints[v] = (spare, 0, 0, 0)
        weights[v] = (1, 0, 0, 0)
    if moved:
        print('sprocket discs:', len(moved), 'verts of', len(mine))


def build(blend_path, tex_dir, out_path):
    f = File(blend_path)
    arm_ptr, arm_obj = f.by_name['XO16']
    arm_blk = f.b.find(arm_obj['data'])
    bones = bones_of(f, arm_blk)
    index = {bn['name']: i for i, bn in enumerate(bones)}
    A = [bone_matrix(bn['raw']) for bn in bones]  # armature space rest, Blender axes
    arm_world = mat4(arm_obj['obmat'])
    print(len(bones), 'bones:', [bn['name'] for bn in bones])

    # The ammo belt is solved by a Spline IK constraint that Blender stores only as a result: the saved pose matrices.
    # Re-express them in the gun's rest frame, relative to the magazine the belt hangs from.
    pose_obj = f.b.find(arm_obj['pose'])
    pose_data = f.b.read_struct('bPose', f.b.block_data(pose_obj))
    saved = {}
    for p, pc in f.lst(pose_data['chanbase'], 'bPoseChannel'):
        saved[pc['name']] = np.array(pc['pose_mat'], float).reshape(4, 4).T
    to_scene = saved['def_c_magazine'] @ np.linalg.inv(A[index['def_c_magazine']])
    belt_pose = {}
    belt_rel = {}
    for k in range(1, 7):
        name = f'def_c_belt_{k}'
        belt_pose[name] = np.linalg.inv(to_scene) @ saved[name]
        belt_rel[name] = np.linalg.inv(A[index['def_c_magazine']]) @ belt_pose[name]
    print('belt placement (gun space):', {k: v[:3, 3].round(3).tolist() for k, v in belt_pose.items()})

    # local rest matrices
    L = []
    for i, bn in enumerate(bones):
        pa = A[index[bn['parent']]] if bn['parent'] else np.eye(4)
        L.append(np.linalg.inv(pa) @ A[i])
    # pose channel rotation modes
    pose = f.b.find(arm_obj['pose'])
    chans = {}
    pr = f.b.read_struct('bPose', f.b.block_data(pose))
    for p, pc in f.lst(pr['chanbase'], 'bPoseChannel'):
        chans[pc['name']] = pc

    # ---------------- meshes
    nodes = []
    meshes = []
    materials = []
    images = []
    textures = []
    mat_index = {}
    buffer = bytearray()
    views = []
    accessors = []

    def add_view(data, target=None):
        while len(buffer) % 4:
            buffer.append(0)
        views.append({'buffer': 0, 'byteOffset': len(buffer), 'byteLength': len(data), **({'target': target} if target else {})})
        buffer.extend(data)
        return len(views) - 1

    def add_acc(arr, ctype, atype, target=None, minmax=False):
        arr = np.ascontiguousarray(arr)
        v = add_view(arr.tobytes(), target)
        a = {'bufferView': v, 'componentType': ctype, 'count': len(arr), 'type': atype}
        if minmax:
            a['min'] = arr.min(0).tolist(); a['max'] = arr.max(0).tolist()
        accessors.append(a)
        return len(accessors) - 1

    def image_index(img, glow=False):
        buf = io.BytesIO()
        if glow:
            rgb = np.asarray(img.convert('RGB'))
            alpha = rgb.max(axis=2)
            img = Image.fromarray(np.dstack([rgb, alpha]).astype(np.uint8), 'RGBA')
            img.save(buf, 'PNG', optimize=True)
        else:
            img.convert('RGB').save(buf, 'PNG', optimize=True)  # the client decodes embedded images with NativeImage (PNG only)
        v = add_view(buf.getvalue())
        images.append({'bufferView': v, 'mimeType': 'image/png'})
        textures.append({'source': len(images) - 1})
        return len(textures) - 1

    def load_tex(name, size=1024):
        return Image.open(f'{tex_dir}/textures/{name}.png').convert('RGB').resize((size, size), Image.LANCZOS)

    def material(mname):
        if mname in mat_index:
            return mat_index[mname]
        spec = MATERIALS[mname]
        size = 2048 if mname == 'xo16_shorty_titan' else 1024
        alb = np.asarray(load_tex(spec['albedo'], size), float) / 255
        ao = np.asarray(load_tex(spec['ao'], size), float) / 255 if spec['ao'] else np.ones_like(alb)
        cav = np.asarray(load_tex(spec['cavity'], size), float) / 255 if spec['cavity'] else np.ones_like(alb)
        base = alb * (0.55 + 0.45 * ao[:, :, :1]) * (0.7 + 0.3 * cav[:, :, :1])
        m = {'name': mname, 'pbrMetallicRoughness': {
            'baseColorTexture': {'index': image_index(Image.fromarray((np.clip(base, 0, 1) * 255).astype(np.uint8)))},
            'metallicFactor': 0.0, 'roughnessFactor': 0.8}, 'doubleSided': True}
        if spec['emission']:
            m['emissiveTexture'] = {'index': image_index(load_tex(spec['emission'], 512), glow=True)}
            m['emissiveFactor'] = [1, 1, 1]
        materials.append(m)
        mat_index[mname] = len(materials) - 1
        return mat_index[mname]

    # skin joints: nodes 0..n-1 are bones
    for i, bn in enumerate(bones):
        local = L[i]
        if bn['name'] in belt_pose:
            local = belt_pose[bn['name']]  # parentless: the evaluated placement along the belt path
        t, q, s = decompose(C @ local @ CINV)
        nodes.append({'name': bn['name'], 'translation': t.tolist(), 'rotation': q.tolist(), 'scale': s.tolist(), 'children': []})
    roots = []
    for i, bn in enumerate(bones):
        if bn['parent']:
            nodes[index[bn['parent']]]['children'].append(i)
        else:
            roots.append(i)
    for n in nodes:
        if not n['children']:
            del n['children']
    skin_ibm = np.array([np.linalg.inv(C @ A[i] @ CINV).T for i in range(len(bones))], np.float32)  # column-major

    mesh_nodes = []
    names = ['atpov_xo16shorty_v_xo16shorty', 'atpov_xo16shorty_v_xo16shorty_part1', 'atpov_xo16shorty_v_xo16shorty_attachment1',
             'atpov_xo16shorty_v_xo16shorty_magazine', 'atpov_xo16shorty_v_xo16shorty_round06']
    for oname in names:
        optr, ob = f.by_name[oname]
        mblk = f.b.find(ob['data'])
        me = f.b.read_struct('Mesh', f.b.block_data(mblk))
        nv, nl, npoly = me['totvert'], me['totloop'], me['totpoly']
        mv = f.b.block_data(f.b.find(me['mvert']))
        co = np.frombuffer(mv, dtype=np.dtype([('co', '<f4', 3), ('no', '<i2', 3), ('flag', 'u1'), ('bw', 'u1')]), count=nv)
        pos = co['co'].astype(float)
        nor = co['no'].astype(float) / 32767.0
        ml = np.frombuffer(f.b.block_data(f.b.find(me['mloop'])), dtype=np.dtype([('v', '<i4'), ('e', '<i4')]), count=nl)
        mp = np.frombuffer(f.b.block_data(f.b.find(me['mpoly'])), dtype=np.dtype([('ls', '<i4'), ('tl', '<i4'), ('mat', '<i2'), ('flag', 'u1'), ('pad', 'u1')]), count=npoly)
        # uv layer
        uv = None
        ld = me['ldata']
        layers = f.b.block_data(f.b.find(ld['layers']))
        for i in range(ld['totlayer']):
            lay = f.b.read_struct('CustomDataLayer', layers, i * 104)
            if lay['type'] == 16 and uv is None:
                uvb = f.b.block_data(f.b.find(lay['data']))
                uv = np.frombuffer(uvb, dtype=np.dtype([('uv', '<f4', 2), ('flag', '<i4')]), count=nl)['uv'].astype(float)
        # weights
        groups = [g['name'] for _, g in f.lst(ob['defbase'], 'bDeformGroup')]
        joints = np.zeros((nv, 4), np.uint16)
        weights = np.zeros((nv, 4), np.float32)
        if me['dvert']:
            dv = f.b.block_data(f.b.find(me['dvert']))
            for vi in range(nv):
                dw, tot = struct.unpack('<Qi', dv[vi * 16:vi * 16 + 12])
                ws = []
                if tot and dw:
                    d = f.b.block_data(f.b.find(dw))
                    for k in range(tot):
                        nr, w = struct.unpack('<if', d[k * 8:k * 8 + 8])
                        if nr < len(groups) and groups[nr] in index and w > 0:
                            ws.append((w, index[groups[nr]]))
                ws.sort(reverse=True)
                ws = ws[:4]
                s = sum(w for w, _ in ws) or 1
                for k, (w, j) in enumerate(ws):
                    joints[vi, k] = j; weights[vi, k] = w / s
        # object space -> armature space
        M = np.linalg.inv(arm_world) @ mat4(ob['obmat'])
        pos_a = (np.c_[pos, np.ones(nv)] @ M.T)[:, :3]
        nor_a = nor @ M[:3, :3].T
        pos_g = (np.c_[pos_a, np.ones(nv)] @ C.T)[:, :3]
        nor_g = nor_a @ C[:3, :3].T
        nor_g /= np.maximum(np.linalg.norm(nor_g, axis=1, keepdims=True), 1e-9)
        split_discs(pos_g, [ml['v'][mp['ls'][k]:mp['ls'][k] + mp['tl'][k]] for k in range(npoly)], joints, weights,
                    index['def_c_wheel_inner'], index['def_c_base'], (C @ A[index['def_c_wheel_inner']] @ CINV)[:3, 3])
        # material slots
        slots = []
        if me['mat']:
            mb = f.b.block_data(f.b.find(me['mat']))
            for k in range(me['totcol']):
                mptr, = struct.unpack('<Q', mb[k * 8:k * 8 + 8])
                slots.append(f.b.read_id(f.b.find(mptr))['id']['name'][2:])
        prims = []
        by_mat = {}
        for pi in range(npoly):
            ls, tl, mi = int(mp['ls'][pi]), int(mp['tl'][pi]), int(mp['mat'][pi])
            for k in range(1, tl - 1):
                by_mat.setdefault(mi, []).append((ls, ls + k, ls + k + 1))
        for mi, tris in by_mat.items():
            tris = np.array(tris)
            loops = np.unique(tris)
            remap = {int(l): i for i, l in enumerate(loops)}
            vi = ml['v'][loops]
            P = pos_g[vi].astype(np.float32)
            N = nor_g[vi].astype(np.float32)
            T = uv[loops].astype(np.float32) if uv is not None else np.zeros((len(loops), 2), np.float32)
            T[:, 1] = 1 - T[:, 1]
            idx = np.vectorize(remap.get)(tris).astype(np.uint32)  # the axis change is a rotation: Blender's outward winding stays outward
            pa = {'POSITION': add_acc(P, 5126, 'VEC3', 34962, True), 'NORMAL': add_acc(N, 5126, 'VEC3', 34962),
                  'TEXCOORD_0': add_acc(T, 5126, 'VEC2', 34962),
                  'JOINTS_0': add_acc(joints[vi], 5123, 'VEC4', 34962), 'WEIGHTS_0': add_acc(weights[vi], 5126, 'VEC4', 34962)}
            prims.append({'attributes': pa, 'indices': add_acc(idx.reshape(-1), 5125, 'SCALAR', 34963), 'material': material(slots[mi] if mi < len(slots) else slots[0])})
        meshes.append({'name': oname.replace('atpov_xo16shorty_v_xo16shorty', 'xo16'), 'primitives': prims})
        nodes.append({'name': oname.replace('atpov_xo16shorty_v_xo16shorty', 'xo16'), 'mesh': len(meshes) - 1, 'skin': 0})
        mesh_nodes.append(len(nodes) - 1)
        print(oname, nv, 'verts', sum(len(v) for v in by_mat.values()), 'tris', slots)

    ibm = add_acc(skin_ibm.reshape(-1, 16), 5126, 'MAT4')
    skin = {'joints': list(range(len(bones))), 'inverseBindMatrices': ibm, 'skeleton': roots[0]}

    # ---------------- animation
    # The rig drives the deform bones ("def_*") with Copy Transforms constraints from control bones. This evaluates just
    # that: forward kinematics for animated bones, rest pose for the rest, then the constraint copies for deform bones.
    animations = []
    copy_target = {}
    for p, pc in f.lst(pr['chanbase'], 'bPoseChannel'):
        for cp, c in f.lst(pc['constraints'], 'bConstraint'):
            if c['type'] == 23 and c['enforce'] > 0:
                d = f.b.read_struct('bTransLikeConstraint', f.b.block_data(f.b.find(c['data'])))
                tar = f.b.find(d['tar'])
                if tar and f.b.read_id(tar)['id']['name'][2:] == 'XO16' and d['subtarget'] in index and pc['name'].startswith('def_'):
                    copy_target[pc['name']] = d['subtarget']
    deform = [bn['name'] for bn in bones if bn['name'].startswith('def_')]
    for aname in ('xo16-reload-demo.pass0', 'xo16-reload-demo.pass1'):
        curves = read_action(f, aname)
        per_bone = {}
        for (path, idx), (n, data) in curves.items():
            pp = parse_path(path)
            if pp and pp[0] in index:
                per_bone.setdefault(pp[0], {}).setdefault(pp[1], {})[idx] = (n, data)
        frames = [struct.unpack('<f', data[i * 72 + 12:i * 72 + 16])[0] for (_, _), (n, data) in curves.items() for i in range(n)]
        f0, f1 = int(min(frames)), int(max(frames))
        animated = set(per_bone)
        print(aname, 'frames', f0, f1, 'animated controls', sorted(animated))

        def channel(bname, fr):
            props = per_bone.get(bname)
            ch = np.eye(4)
            if not props:
                return ch
            loc = [eval_fcurve(f, *props['location'][a], fr) if 'location' in props and a in props['location'] else 0.0 for a in range(3)]
            scl = [eval_fcurve(f, *props['scale'][a], fr) if 'scale' in props and a in props['scale'] else 1.0 for a in range(3)]
            if 'rotation_quaternion' in props:
                q = [eval_fcurve(f, *props['rotation_quaternion'][a], fr) if a in props['rotation_quaternion'] else (1.0 if a == 0 else 0.0) for a in range(4)]
                rm = quat_to_mat(*q)
            elif 'rotation_euler' in props:
                e = [eval_fcurve(f, *props['rotation_euler'][a], fr) if a in props['rotation_euler'] else 0.0 for a in range(3)]
                rm = euler_to_mat(e)
            else:
                rm = np.eye(3)
            ch[:3, :3] = rm @ np.diag(scl)
            ch[:3, 3] = loc
            return ch

        def world_of(bname, fr, memo):
            if bname in memo:
                return memo[bname]
            i = index[bname]
            parent = bones[i]['parent']
            pw = world_of(parent, fr, memo) if parent else np.eye(4)
            # a bone with no animation anywhere above it stays exactly at rest
            w = pw @ L[i] @ channel(bname, fr)
            memo[bname] = w
            return w

        times = np.array([(fr - f0) / FPS for fr in range(f0, f1 + 1)], np.float32)
        ta = add_acc(times, 5126, 'SCALAR', None, True)
        tracks = {n: ([], [], []) for n in deform}
        for fr in range(f0, f1 + 1):
            memo = {}
            dworld = {}
            for dname in deform:
                tgt = copy_target.get(dname)
                dworld[dname] = world_of(tgt, fr, memo) if tgt else None
            for name, rel in belt_rel.items():
                dworld[name] = dworld['def_c_magazine'] @ rel
            for dname in deform:
                i = index[dname]
                parent = bones[i]['parent']
                if parent in dworld and dworld[parent] is not None:
                    pw = dworld[parent]
                elif parent:
                    pw = A[index[parent]]  # a non-deform parent stays at rest
                else:
                    pw = np.eye(4)
                w = dworld[dname] if dworld[dname] is not None else (pw @ L[i])
                local = C @ (np.linalg.inv(pw) @ w) @ CINV
                t, q, sc = decompose(local)
                tracks[dname][0].append(t); tracks[dname][1].append(q); tracks[dname][2].append(sc)
        channels, samplers = [], []
        for dname, (T, R, S) in tracks.items():
            R = np.array(R, np.float32)
            for k in range(1, len(R)):
                if np.dot(R[k], R[k - 1]) < 0:
                    R[k] = -R[k]
            for path, arr, atype in (('translation', np.array(T, np.float32), 'VEC3'), ('rotation', R, 'VEC4'), ('scale', np.array(S, np.float32), 'VEC3')):
                samplers.append({'input': ta, 'output': add_acc(arr, 5126, atype), 'interpolation': 'LINEAR'})
                channels.append({'sampler': len(samplers) - 1, 'target': {'node': index[dname], 'path': path}})
        animations.append({'name': aname.replace('xo16-reload-demo.', 'reload_'), 'channels': channels, 'samplers': samplers})

    scene_nodes = roots + mesh_nodes
    gltf = {'asset': {'version': '2.0', 'generator': 'titans convert_xo16.py'}, 'scene': 0, 'scenes': [{'nodes': scene_nodes}],
            'nodes': nodes, 'meshes': meshes, 'skins': [skin], 'materials': materials, 'textures': textures, 'images': images,
            'accessors': accessors, 'bufferViews': views, 'buffers': [{'byteLength': len(buffer)}], 'animations': animations}
    js = json.dumps(gltf, separators=(',', ':')).encode()
    js += b' ' * (-len(js) % 4)
    buf = bytes(buffer) + b'\0' * (-len(buffer) % 4)
    out = struct.pack('<III', 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(buf)) + struct.pack('<II', len(js), 0x4E4F534A) + js + struct.pack('<II', len(buf), 0x004E4942) + buf
    open(out_path, 'wb').write(out)
    print('wrote', out_path, len(out) // 1024, 'KB')


if __name__ == '__main__':
    build(*sys.argv[1:4])
