#!/usr/bin/env python3
"""Converts the Titan sword of bt7274-rig-v01.blend into models/sword.glb.

Sword space: origin at the guard, +Y toward the tip, metres of the converted Titan (the .blend is 1/0.9538 larger).
Usage: python tools/convert_sword.py bt7274-rig-v01.blend <folder with textures/> src/main/resources/assets/titans/models/sword.glb
"""
import io, json, struct, sys
import numpy as np
from PIL import Image
sys.path.insert(0, __file__.rsplit('/', 1)[0])
from convert_xo16 import File
from blendmesh import read_mesh

SCALE = 0.9538
ALBEDO, AO, CAVITY, SPECULAR = '0x7670cd2f77dfea19', '0x416be81fbe18306', '0xe3c245cf70bd95fd', '0x5a89dec74b914489'


def main(blend, tex, out):
    m = read_mesh(File(blend), 'w_titan_sword_lod0')
    turn = np.array([1, -1, -1.0])
    pos, nor = m['pos'] * turn * SCALE, m['nor'] * turn
    tris = [(p['ls'], p['ls'] + k, p['ls'] + k + 1) for p in m['poly'] for k in range(1, p['tl'] - 1)]
    loops, index = np.unique(np.array(tris).ravel(), return_inverse=True)
    v = m['loop'][loops]
    uv = m['uv'][loops].copy()
    uv[:, 1] = 1 - uv[:, 1]

    def load(name):
        return np.asarray(Image.open(f'{tex}/textures/{name}.png').convert('RGB').resize((1024, 1024), Image.LANCZOS), float) / 255
    # the game has no metal shading: bake the polish of the edge into the colour
    base = load(ALBEDO) * (0.55 + 0.45 * load(AO)[..., :1]) * (0.7 + 0.3 * load(CAVITY)[..., :1]) + 0.55 * load(SPECULAR) * load(AO)[..., :1]
    png = io.BytesIO()
    Image.fromarray((np.clip(base, 0, 1) * 255).astype(np.uint8)).save(png, 'PNG', optimize=True)
    blob, views, accessors = bytearray(), [], []

    def view(data):
        while len(blob) % 4:
            blob.append(0)
        views.append({'buffer': 0, 'byteOffset': len(blob), 'byteLength': len(data)})
        blob.extend(data)
        return len(views) - 1

    def acc(a, ctype, kind, bounds=False):
        a = np.ascontiguousarray(a)
        d = {'bufferView': view(a.tobytes()), 'componentType': ctype, 'count': len(a), 'type': kind}
        if bounds:
            d['min'], d['max'] = a.min(0).tolist(), a.max(0).tolist()
        accessors.append(d)
        return len(accessors) - 1
    n = len(loops)
    prim = {'attributes': {'POSITION': acc(pos[v].astype('<f4'), 5126, 'VEC3', True), 'NORMAL': acc(nor[v].astype('<f4'), 5126, 'VEC3'),
                           'TEXCOORD_0': acc(uv.astype('<f4'), 5126, 'VEC2'), 'JOINTS_0': acc(np.zeros((n, 4), '<u2'), 5123, 'VEC4'),
                           'WEIGHTS_0': acc(np.tile(np.array([1, 0, 0, 0], '<f4'), (n, 1)), 5126, 'VEC4')},
            'indices': acc(index.astype('<u4'), 5125, 'SCALAR'), 'material': 0}
    gltf = {'asset': {'version': '2.0', 'generator': 'titans convert_sword.py'}, 'scene': 0, 'scenes': [{'nodes': [0, 1]}],
            'nodes': [{'name': 'sword_root'}, {'name': 'sword', 'mesh': 0, 'skin': 0}], 'meshes': [{'name': 'sword', 'primitives': [prim]}],
            'skins': [{'joints': [0], 'inverseBindMatrices': acc(np.eye(4, dtype='<f4').reshape(1, 16), 5126, 'MAT4')}],
            'materials': [{'name': 'sword', 'pbrMetallicRoughness': {'baseColorTexture': {'index': 0}, 'metallicFactor': 0.0, 'roughnessFactor': 0.5}}],
            'textures': [{'source': 0}], 'images': [{'bufferView': view(png.getvalue()), 'mimeType': 'image/png'}],
            'accessors': accessors, 'bufferViews': views, 'buffers': [{'byteLength': 0}]}
    while len(blob) % 4:
        blob.append(0)
    gltf['buffers'][0]['byteLength'] = len(blob)
    js = json.dumps(gltf, separators=(',', ':')).encode()
    js += b' ' * (-len(js) % 4)
    open(out, 'wb').write(struct.pack('<III', 0x46546C67, 2, 28 + len(js) + len(blob)) + struct.pack('<II', len(js), 0x4E4F534A) + js
                          + struct.pack('<II', len(blob), 0x004E4942) + bytes(blob))
    print('sword', len(index) // 3, 'triangles', pos.min(0).round(2), pos.max(0).round(2))


if __name__ == '__main__':
    main(*sys.argv[1:4])
