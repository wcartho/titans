#!/usr/bin/env python3
"""Convert the supplied SFM BT v49 model and corrective DMX to Titans' GLB.

Usage: python tools/convert_bt.py [source-directory] [output.glb]
Dependencies: numpy, scipy, Pillow and srctools.
Binary layouts: Valve Source SDK 2013 studio.h and optimized_model.h.
"""
import argparse
import io
import json
import struct
from collections import defaultdict
from pathlib import Path

import numpy as np
from PIL import ImageChops
from scipy.spatial.transform import Rotation
from srctools.dmx import Element
from srctools.vtf import VTF


VERTEX_FORMAT = np.dtype([
    ('weights', '<f4', 3), ('joints', 'u1', 3), ('count', 'u1'),
    ('pos', '<f4', 3), ('normal', '<f4', 3), ('uv', '<f4', 2),
])


def read(fmt, data, offset):
    return struct.unpack_from('<' + fmt, data, offset)


def name(data, offset):
    return data[offset:data.index(0, offset)].decode()


def transform(position, quaternion):
    matrix = np.eye(4)
    matrix[:3, :3] = Rotation.from_quat(quaternion).as_matrix()
    matrix[:3, 3] = position
    return matrix


def world(locals_, parents):
    globals_ = []
    for matrix, parent in zip(locals_, parents):
        globals_.append(matrix if parent < 0 else globals_[parent] @ matrix)
    return np.array(globals_)


def read_bones(root, mdl):
    with next(root.rglob('*.dmx')).open('rb') as file:
        data, _, _ = Element.parse(file)
    animation = next(data['animationList'].val_elem['animations'].iter_elem())
    channels = {}
    for channel in animation['channels'].iter_elem():
        layer = next(channel['log'].val_elem['layers'].iter_elem())
        value = next(layer['values'].iter_str(), None)
        if value is None:
            continue
        key = (channel['toElement'].val_elem.name, channel['toAttribute'].val_str)
        channels[key] = list(map(float, value.split()))

    count, offset = read('2i', mdl, 156)
    names, parents, bind, idle = [], [], [], []
    for index in range(count):
        bone = offset + index * 216
        name_offset, parent = read('2i', mdl, bone)
        bone_name = name(mdl, bone + name_offset)
        position = read('3f', mdl, bone + 32)
        rotation = read('4f', mdl, bone + 44)
        names.append(bone_name)
        parents.append(parent)
        bind.append(transform(position, rotation))
        idle.append(transform(channels[bone_name, 'position'], channels[bone_name, 'orientation']))
    return names, parents, np.array(bind), np.array(idle)


def triangle_groups(mdl, vtx, vertex_count):
    """Read LOD 0 of each body part, grouping by material and pilot visibility."""
    groups = defaultdict(list)
    parts, mdl_parts = read('2i', mdl, 232)
    assert (parts,) == read('i', vtx, 28)
    vtx_parts, = read('i', vtx, 32)
    for part in range(parts):
        mb = mdl_parts + part * 16
        vb = vtx_parts + part * 8
        part_name_off, model_count, _, mdl_models = read('4i', mdl, mb)
        part_name = name(mdl, mb + part_name_off)
        assert model_count == 1  # The supplied model has no bodygroup alternatives.
        model = mb + mdl_models
        mesh_count, mesh_start, _, model_vertex_start = read('4i', mdl, model + 72)
        v_model = vb + read('i', vtx, vb + 4)[0]
        lod = v_model + read('i', vtx, v_model + 4)[0]
        v_count, v_meshes = read('2i', vtx, lod)
        assert mesh_count == v_count
        for mesh_index in range(mesh_count):
            material, _, mesh_vertices, mesh_first = read('4i', mdl, model + mesh_start + mesh_index * 116)
            mesh = lod + v_meshes + mesh_index * 9
            count, offset = read('2i', vtx, mesh)
            for group in range(count):
                at = mesh + offset + group * 25
                verts, vert_offset, indices, index_offset, strips, strip_offset = read('6i', vtx, at)
                remap = np.ndarray(verts, '<u2', vtx, at + vert_offset + 4, (9,))
                strip_indices = np.frombuffer(vtx, '<u2', indices, at + index_offset)
                mapped = remap[strip_indices].astype(np.int32)
                assert np.all(mapped < mesh_vertices)
                mapped += model_vertex_start // VERTEX_FORMAT.itemsize + mesh_first
                assert np.all(mapped < vertex_count)
                for strip in range(strips):
                    size, first, _, _, _, flags = read('4ihB', vtx, at + strip_offset + strip * 27)
                    assert flags == 1 and size % 3 == 0
                    triangles = mapped[first:first + size].reshape(-1, 3)
                    # Closed front hatch overlaps the old first-person camera.
                    groups[part_name == 'Hatch', material].append(triangles[:, [0, 2, 1]])
    return {key: np.concatenate(parts) for key, parts in groups.items()}


class Glb:
    def __init__(self):
        self.bin = bytearray()
        self.data = {key: [] for key in ['bufferViews', 'accessors', 'images', 'textures', 'materials']}
        self.data['asset'] = {'version': '2.0', 'generator': 'Titans SFM converter'}

    def view(self, payload):
        self.bin.extend(bytes(-len(self.bin) % 4))
        view = len(self.data['bufferViews'])
        self.data['bufferViews'].append({'buffer': 0, 'byteOffset': len(self.bin), 'byteLength': len(payload)})
        self.bin.extend(payload)
        return view

    def accessor(self, values, kind, dtype='<f4', bounds=False):
        values = np.ascontiguousarray(values, dtype=dtype)
        dimensions = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}
        types = {'<f4': 5126, 'u1': 5121, '<u2': 5123}
        values = values.reshape(-1, dimensions[kind])
        props = {'bufferView': self.view(values.tobytes()), 'componentType': types[dtype],
                 'count': len(values), 'type': kind}
        if bounds:
            props.update(min=values.min(0).tolist(), max=values.max(0).tolist())
        index = len(self.data['accessors'])
        self.data['accessors'].append(props)
        return index

    def image(self, filename, image, alpha=False):
        buffer = io.BytesIO()
        image.convert('RGBA' if alpha else 'RGB').save(buffer, format='PNG')
        index = len(self.data['images'])
        self.data['images'].append({'name': filename, 'mimeType': 'image/png', 'bufferView': self.view(buffer.getvalue())})
        self.data['textures'].append({'source': index})
        return {'index': index}

    def save(self, output):
        self.bin.extend(bytes(-len(self.bin) % 4))
        self.data['buffers'] = [{'byteLength': len(self.bin)}]
        json_ = json.dumps(self.data, separators=(',', ':')).encode()
        json_ += b' ' * (-len(json_) % 4)
        header = struct.pack('<4sII', b'glTF', 2, 28 + len(json_) + len(self.bin))
        output.parent.mkdir(parents=True, exist_ok=True)
        with output.open('wb') as file:
            file.write(header)
            file.write(struct.pack('<I4s', len(json_), b'JSON'))
            file.write(json_)
            file.write(struct.pack('<I4s', len(self.bin), b'BIN\0'))
            file.write(self.bin)


def write_materials(glb, root):
    source = {path.name.lower(): path for path in root.rglob('*.vtf')}
    specs = [
        ('armor', 'wp albedo', 1), ('optic', 'eye_albedo', 0),
        ('cockpit', 'cp albedo', 1), ('insignia', 'bt_decal', 0),
        ('markings', 'bt_decal_02', 0),
    ]
    for label, texture, mip in specs:
        with source[texture + '.vtf'].open('rb') as file:
            image = VTF.read(file).get(mipmap=mip).to_PIL()
        decal = label in {'insignia', 'markings'}
        material = {'name': label, 'pbrMetallicRoughness': {
            'baseColorTexture': glb.image(label, image, decal), 'metallicFactor': 0.0, 'roughnessFactor': 0.85}}
        if decal:
            material.update(alphaMode='BLEND', doubleSided=True)
        if label == 'optic':
            with source['eye_illum.vtf'].open('rb') as file:
                emissive = VTF.read(file).get().to_PIL().convert('RGBA')
            red, green, blue, _ = emissive.split()
            emissive.putalpha(ImageChops.lighter(ImageChops.lighter(red, green), blue))
            material.update(emissiveTexture=glb.image('optic_emissive', emissive, True), emissiveFactor=[1, 1, 1])
        glb.data['materials'].append(material)


def set_world_rotation(pose, globals_, parents, index, rotation):
    pose[index, :3, :3] = globals_[parents[index], :3, :3].T @ rotation


def gait_frames(idle, names, parents):
    """Make an in-place walk cycle around the corrected SFM stance."""
    reference = world(idle, parents)
    for frame in range(17):
        phase = frame / 16
        pose = idle.copy()
        hip = names.index('def_c_hip')
        pose[hip, :3, 3] += reference[parents[hip], :3, :3].T @ [3 * np.sin(phase * 2 * np.pi), 0, 0]
        for side, offset in [('l', 0), ('r', 0.5)]:
            cycle = (phase + offset) % 1
            thigh, knee, ankle, shoulder = [names.index('def_' + side + '_' + bone)
                                           for bone in ('thigh', 'knee', 'ankle', 'shoulder')]
            current = world(pose, parents)
            a, b, c = current[[thigh, knee, ankle], :3, 3]
            # Stance moves back at constant speed. Swing comes forward on an arc.
            swing = max(0, 2 * cycle - 1)
            if cycle < 0.5:
                z = 16 - 64 * cycle
            else:
                z = -16 + 32 * (swing - np.sin(2 * np.pi * swing) / (2 * np.pi))
            lift = 13 * np.sin(np.pi * swing) ** 2
            target = reference[ankle, :3, 3] + [0, lift, z]
            delta = target - a
            direction = delta / np.linalg.norm(delta)
            upper, lower = np.linalg.norm(b - a), np.linalg.norm(c - b)
            distance = min(np.linalg.norm(delta), upper + lower - 0.05)
            bend = (b - a) - np.dot(b - a, direction) * direction
            bend /= np.linalg.norm(bend)
            along = (upper ** 2 - lower ** 2 + distance ** 2) / (2 * distance)
            knee_target = a + along * direction + np.sqrt(max(0, upper ** 2 - along ** 2)) * bend
            rotate, _ = Rotation.align_vectors([knee_target - a], [b - a])
            set_world_rotation(pose, current, parents, thigh, rotate.as_matrix() @ current[thigh, :3, :3])

            current = world(pose, parents)
            b, c = current[[knee, ankle], :3, 3]
            rotate, _ = Rotation.align_vectors([a + direction * distance - b], [c - b])
            set_world_rotation(pose, current, parents, knee, rotate.as_matrix() @ current[knee, :3, :3])
            current = world(pose, parents)
            set_world_rotation(pose, current, parents, ankle, reference[ankle, :3, :3])
            arm_swing = Rotation.from_euler('x', 0.11 * np.cos(2 * np.pi * cycle)).as_matrix()
            set_world_rotation(pose, current, parents, shoulder, arm_swing @ reference[shoulder, :3, :3])
        yield pose


def write_clip(glb, label, frames, nodes):
    times = glb.accessor(np.linspace(0, 1, len(frames)), 'SCALAR', bounds=True)
    animation = {'name': label, 'samplers': [], 'channels': []}
    for node in nodes:
        for path, values, kind in (
            ('translation', frames[:, node, :3, 3], 'VEC3'),
            ('rotation', Rotation.from_matrix(frames[:, node, :3, :3]).as_quat(), 'VEC4'),
        ):
            if path == 'rotation':
                for index in range(1, len(values)):
                    if np.dot(values[index - 1], values[index]) < 0:
                        values[index] *= -1
            sampler = len(animation['samplers'])
            animation['samplers'].append({'input': times, 'output': glb.accessor(values, kind)})
            animation['channels'].append({'sampler': sampler, 'target': {'node': int(node), 'path': path}})
    return animation


def convert(root, output):
    mdl = next(root.rglob('*.mdl')).read_bytes()
    vvd = next(root.rglob('*.vvd')).read_bytes()
    vtx = next(root.rglob('*.dx90.vtx')).read_bytes()
    assert read('4sII', mdl, 0)[:2] == (b'IDST', 49)
    assert read('4sII', vvd, 0)[:2] == (b'IDSV', 4)
    assert read('i', vtx, 0) == (7,)
    assert read('I', mdl, 8) == read('I', vvd, 8) == read('I', vtx, 16)
    assert read('i', vvd, 48) == (0,)  # No vertex-order fixups in this model.
    vertices = np.frombuffer(vvd, VERTEX_FORMAT, read('i', vvd, 16)[0], read('i', vvd, 56)[0])
    groups = triangle_groups(mdl, vtx, len(vertices))
    names, parents, bind, idle = read_bones(root, mdl)

    # Source bind data is Z-up. The SFM DMX was exported with a Y-up root.
    y_up = np.eye(4)
    y_up[:3, :3] = Rotation.from_euler('x', -90, degrees=True).as_matrix()
    bind[0] = y_up @ bind[0]
    for side, direction in [('l', -1), ('r', 1)]:
        shoulder = names.index('def_' + side + '_shoulder')
        current = world(idle, parents)
        lowered = Rotation.from_euler('z', direction * 71, degrees=True).as_matrix()
        set_world_rotation(idle, current, parents, shoulder, lowered @ current[shoulder, :3, :3])

    positions = vertices['pos'] @ y_up[:3, :3].T
    normals = vertices['normal'] @ y_up[:3, :3].T
    joints = vertices['joints'].copy()
    weights = vertices['weights'].copy()
    weights[np.arange(3) >= vertices['count'][:, None]] = 0
    assert np.allclose(weights.sum(axis=1), 1, atol=1e-4)
    joints[weights == 0] = 0
    skin = world(idle, parents) @ np.linalg.inv(world(bind, parents))
    homogeneous = np.column_stack([positions, np.ones(len(vertices))])
    posed = np.einsum('vkij,vj,vk->vi', skin[joints], homogeneous, weights)[:, :3]
    ground, top = posed[:, 1].min(), posed[:, 1].max()
    scale = 8 / (top - ground)
    positions *= scale
    bind[:, :3, 3] *= scale
    walk = np.array(list(gait_frames(idle, names, parents)))
    for frames in (idle[None], walk):
        frames[:, :, :3, 3] *= scale
        frames[:, 0, 1, 3] -= ground * scale

    glb = Glb()
    write_materials(glb, root)
    nodes = []
    for idx, (bone, matrix) in enumerate(zip(names, bind)):
        node = {'name': bone, 'translation': matrix[:3, 3].tolist(),
                'rotation': Rotation.from_matrix(matrix[:3, :3]).as_quat().tolist()}
        children = [child for child, parent in enumerate(parents) if parent == idx]
        if children:
            node['children'] = children
        nodes.append(node)
    used_joints = np.unique(joints)
    remapped_joints = np.searchsorted(used_joints, joints)
    inverse_bind = np.linalg.inv(world(bind, parents))[used_joints].transpose(0, 2, 1)
    glb.data['skins'] = [{'skeleton': 0, 'joints': used_joints.tolist(),
                          'inverseBindMatrices': glb.accessor(inverse_bind, 'MAT4')}]
    glb.data['meshes'] = []
    scene = [0]
    for hatch in (False, True):
        mesh_name = 'hatch' if hatch else 'exterior'
        scene.append(len(nodes))
        nodes.append({'name': mesh_name, 'mesh': len(glb.data['meshes']), 'skin': 0})
        primitives = []
        glb.data['meshes'].append({'name': mesh_name, 'primitives': primitives})
        for (is_hatch, source_material), triangles in sorted(groups.items()):
            if is_hatch != hatch:
                continue
            idx, indices = np.unique(triangles.ravel(), return_inverse=True)
            primitives.append({'attributes': {
                'POSITION': glb.accessor(positions[idx], 'VEC3', bounds=True),
                'NORMAL': glb.accessor(normals[idx], 'VEC3'),
                'TEXCOORD_0': glb.accessor(vertices['uv'][idx], 'VEC2'),
                'JOINTS_0': glb.accessor(np.pad(remapped_joints[idx], ((0, 0), (0, 1))), 'VEC4', 'u1'),
                'WEIGHTS_0': glb.accessor(np.pad(weights[idx], ((0, 0), (0, 1))), 'VEC4'),
            }, 'indices': glb.accessor(indices, 'SCALAR', '<u2', bounds=True),
                'material': [0, 1, 0, 2, 2, 3, 2, 4][source_material]})
    glb.data.update(nodes=nodes, scenes=[{'nodes': scene}], scene=0, animations=[
        write_clip(glb, 'idle', idle[None], range(len(names))),
        write_clip(glb, 'walk_f', walk, np.where(np.any(abs(walk - idle) > 1e-6, axis=(0, 2, 3)))[0]),
    ])
    glb.save(output)
    print(f'{output}: {len(vertices):,} source vertices, {sum(map(len, groups.values())):,} triangles, '
          f'{len(names)} bones ({len(used_joints)} weighted), {output.stat().st_size / 2**20:.1f} MiB')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path, default=Path('titan'), nargs='?')
    parser.add_argument('output', type=Path, default=Path('src/main/resources/assets/titans/models/titan.glb'), nargs='?')
    args = parser.parse_args()
    convert(args.source, args.output)
