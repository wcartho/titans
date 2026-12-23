"""Reads one mesh object of bt7274-rig-v01.blend into NumPy arrays (positions in the object's armature space, Blender axes)."""
import struct
import numpy as np
from convert_xo16 import mat4


def read_mesh(f, name):
    _, ob = f.by_name[name]
    me = f.b.read_struct('Mesh', f.b.block_data(f.b.find(ob['data'])))
    nv, nl, npoly = me['totvert'], me['totloop'], me['totpoly']
    co = np.frombuffer(f.b.block_data(f.b.find(me['mvert'])), np.dtype([('co', '<f4', 3), ('no', '<i2', 3), ('f', 'u1'), ('b', 'u1')]), nv)
    M = mat4(ob['obmat'])
    pos = (np.c_[co['co'].astype(float), np.ones(nv)] @ M.T)[:, :3]
    nor = co['no'].astype(float) @ M[:3, :3].T
    nor /= np.maximum(np.linalg.norm(nor, axis=1, keepdims=True), 1e-9)
    ml = np.frombuffer(f.b.block_data(f.b.find(me['mloop'])), np.dtype([('v', '<i4'), ('e', '<i4')]), nl)['v']
    mp = np.frombuffer(f.b.block_data(f.b.find(me['mpoly'])), np.dtype([('ls', '<i4'), ('tl', '<i4'), ('mat', '<i2'), ('f', 'u1'), ('p', 'u1')]), npoly)
    uv = None
    layers = f.b.block_data(f.b.find(me['ldata']['layers']))
    for i in range(me['ldata']['totlayer']):
        lay = f.b.read_struct('CustomDataLayer', layers, i * 104)
        if lay['type'] == 16 and uv is None:
            uv = np.frombuffer(f.b.block_data(f.b.find(lay['data'])), np.dtype([('uv', '<f4', 2), ('f', '<i4')]), nl)['uv'].astype(float)
    groups = [g['name'] for _, g in f.lst(ob['defbase'], 'bDeformGroup')]
    weights = [{} for _ in range(nv)]
    if me['dvert']:
        dv = f.b.block_data(f.b.find(me['dvert']))
        for vi in range(nv):
            dw, tot = struct.unpack('<Qi', dv[vi * 16:vi * 16 + 12])
            if tot and dw:
                d = f.b.block_data(f.b.find(dw))
                for k in range(tot):
                    nr, w = struct.unpack('<if', d[k * 8:k * 8 + 8])
                    if nr < len(groups) and w > 0:
                        weights[vi][groups[nr]] = w
    return dict(pos=pos, nor=nor, loop=ml, poly=mp, uv=uv, weights=weights)
