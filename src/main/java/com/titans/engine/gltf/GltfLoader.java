package com.titans.engine.gltf;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.Function;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Loads glTF 2.0 (.glb, or .gltf with embedded data URIs / externally resolved buffers).
 * Supports triangle meshes with skinning (JOINTS_0/WEIGHTS_0), PBR metallic-roughness materials,
 * node hierarchies and TRS animation with LINEAR, STEP and CUBICSPLINE interpolation.
 * Sparse accessors, morph targets and non-triangle primitives are rejected loudly instead of silently misrendering.
 */
public final class GltfLoader {
    private static final int GLB_MAGIC = 0x46546C67;
    private static final int CHUNK_JSON = 0x4E4F534A;
    private static final int CHUNK_BIN = 0x004E4942;

    private final JsonObject root;
    private final List<ByteBuffer> buffers = new ArrayList<>();
    private final Function<String, byte[]> resolver;

    private GltfLoader(JsonObject root, byte[] glbBin, Function<String, byte[]> resolver) {
        this.root = root;
        this.resolver = resolver;
        JsonArray bufs = arr(root, "buffers");
        for (int i = 0; i < bufs.size(); i++) {
            JsonObject b = bufs.get(i).getAsJsonObject();
            byte[] data;
            if (!b.has("uri")) {
                if (glbBin == null) {
                    throw new IllegalArgumentException("buffer " + i + " has no uri and there is no GLB binary chunk");
                }
                data = glbBin;
            } else {
                data = readUri(b.get("uri").getAsString());
            }
            this.buffers.add(ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN));
        }
    }

    /** @param externalResolver loads relative URIs (e.g. "model.bin"); may be null if the asset is self-contained. */
    public static GltfModel load(byte[] bytes, Function<String, byte[]> externalResolver) throws IOException {
        try {
            return loadUnchecked(bytes, externalResolver);
        } catch (IOException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new IOException("Invalid glTF: " + e.getMessage(), e);
        }
    }

    private static GltfModel loadUnchecked(byte[] bytes, Function<String, byte[]> externalResolver) throws IOException {
        ByteBuffer bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        JsonObject json;
        byte[] bin = null;
        if (bytes.length >= 12 && bb.getInt(0) == GLB_MAGIC) {
            int version = bb.getInt(4);
            if (version != 2) {
                throw new IOException("Unsupported GLB version " + version);
            }
            int total = Math.min(bb.getInt(8), bytes.length);
            int pos = 12;
            String jsonText = null;
            while (pos + 8 <= total) {
                int len = bb.getInt(pos);
                int type = bb.getInt(pos + 4);
                pos += 8;
                if (len < 0 || pos + len > total) {
                    throw new IOException("Corrupt GLB chunk length");
                }
                if (type == CHUNK_JSON) {
                    jsonText = new String(bytes, pos, len, StandardCharsets.UTF_8);
                } else if (type == CHUNK_BIN && bin == null) {
                    bin = new byte[len];
                    System.arraycopy(bytes, pos, bin, 0, len);
                }
                pos += (len + 3) & ~3;
            }
            if (jsonText == null) {
                throw new IOException("GLB has no JSON chunk");
            }
            json = JsonParser.parseString(jsonText).getAsJsonObject();
        } else {
            json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        return new GltfLoader(json, bin, externalResolver).parse();
    }

    // ------------------------------------------------------------------ parsing

    private GltfModel parse() {
        GltfModel m = new GltfModel();
        this.parseImages(m);
        this.parseMaterials(m);
        this.parseMeshes(m);
        this.parseNodes(m);
        this.parseSkins(m);
        this.parseAnimations(m);
        return m;
    }

    private void parseImages(GltfModel m) {
        for (JsonElement e : arr(this.root, "images")) {
            JsonObject o = e.getAsJsonObject();
            GltfModel.Image img = new GltfModel.Image();
            img.name = str(o, "name", null);
            img.mimeType = str(o, "mimeType", null);
            if (o.has("uri")) {
                String uri = o.get("uri").getAsString();
                if (uri.startsWith("data:")) {
                    img.data = decodeDataUri(uri);
                } else {
                    img.uri = uri;
                }
            } else if (o.has("bufferView")) {
                img.data = this.bufferViewBytes(o.get("bufferView").getAsInt());
            }
            m.images.add(img);
        }
    }

    private void parseMaterials(GltfModel m) {
        JsonArray textures = arr(this.root, "textures");
        for (JsonElement e : arr(this.root, "materials")) {
            JsonObject o = e.getAsJsonObject();
            GltfModel.Material mat = new GltfModel.Material();
            mat.name = str(o, "name", null);
            if (o.has("pbrMetallicRoughness")) {
                JsonObject p = o.getAsJsonObject("pbrMetallicRoughness");
                floats(p, "baseColorFactor", mat.baseColor);
                mat.metallic = flt(p, "metallicFactor", 1.0F);
                mat.roughness = flt(p, "roughnessFactor", 1.0F);
                mat.baseColorImage = texImage(textures, p, "baseColorTexture");
                mat.metalRoughImage = texImage(textures, p, "metallicRoughnessTexture");
            }
            floats(o, "emissiveFactor", mat.emissive);
            mat.normalImage = texImage(textures, o, "normalTexture");
            if (o.has("normalTexture")) {
                mat.normalScale = flt(o.getAsJsonObject("normalTexture"), "scale", 1.0F);
            }
            mat.emissiveImage = texImage(textures, o, "emissiveTexture");
            mat.occlusionImage = texImage(textures, o, "occlusionTexture");
            if (o.has("occlusionTexture")) {
                mat.occlusionStrength = flt(o.getAsJsonObject("occlusionTexture"), "strength", 1.0F);
            }
            mat.alphaMode = str(o, "alphaMode", "OPAQUE");
            mat.alphaCutoff = flt(o, "alphaCutoff", 0.5F);
            mat.doubleSided = o.has("doubleSided") && o.get("doubleSided").getAsBoolean();
            m.materials.add(mat);
        }
    }

    private static int texImage(JsonArray textures, JsonObject parent, String key) {
        if (!parent.has(key)) {
            return -1;
        }
        int tex = parent.getAsJsonObject(key).get("index").getAsInt();
        JsonObject t = textures.get(tex).getAsJsonObject();
        return t.has("source") ? t.get("source").getAsInt() : -1;
    }

    private void parseMeshes(GltfModel m) {
        for (JsonElement e : arr(this.root, "meshes")) {
            JsonObject o = e.getAsJsonObject();
            GltfModel.Mesh mesh = new GltfModel.Mesh();
            mesh.name = str(o, "name", null);
            for (JsonElement pe : arr(o, "primitives")) {
                JsonObject p = pe.getAsJsonObject();
                if (p.has("targets")) {
                    throw new IllegalArgumentException("morph targets are not supported (mesh " + mesh.name + ")");
                }
                if (p.has("mode") && p.get("mode").getAsInt() != 4) {
                    throw new IllegalArgumentException("only triangle lists are supported (mesh " + mesh.name + ")");
                }
                JsonObject attrs = p.getAsJsonObject("attributes");
                GltfModel.Primitive prim = new GltfModel.Primitive();
                prim.positions = this.readFloats(attrs.get("POSITION").getAsInt(), 3);
                prim.normals = attrs.has("NORMAL") ? this.readFloats(attrs.get("NORMAL").getAsInt(), 3) : null;
                prim.tangents = attrs.has("TANGENT") ? this.readFloats(attrs.get("TANGENT").getAsInt(), 4) : null;
                prim.uv0 = attrs.has("TEXCOORD_0") ? this.readFloats(attrs.get("TEXCOORD_0").getAsInt(), 2) : null;
                if (attrs.has("JOINTS_0") && attrs.has("WEIGHTS_0")) {
                    prim.joints = this.readInts(attrs.get("JOINTS_0").getAsInt(), 4);
                    prim.weights = this.readFloats(attrs.get("WEIGHTS_0").getAsInt(), 4);
                    normaliseWeights(prim.weights);
                }
                int vertices = prim.positions.length / 3;
                if (p.has("indices")) {
                    prim.indices = this.readInts(p.get("indices").getAsInt(), 1);
                } else {
                    prim.indices = new int[vertices];
                    for (int i = 0; i < vertices; i++) {
                        prim.indices[i] = i;
                    }
                }
                for (int idx : prim.indices) {
                    if (idx < 0 || idx >= vertices) {
                        throw new IllegalArgumentException("index " + idx + " out of range in mesh " + mesh.name);
                    }
                }
                if (prim.indices.length % 3 != 0) {
                    throw new IllegalArgumentException("index count is not a multiple of 3 in mesh " + mesh.name);
                }
                prim.material = p.has("material") ? p.get("material").getAsInt() : -1;
                mesh.primitives.add(prim);
            }
            m.meshes.add(mesh);
        }
    }

    private static void normaliseWeights(float[] w) {
        for (int i = 0; i + 3 < w.length; i += 4) {
            float s = w[i] + w[i + 1] + w[i + 2] + w[i + 3];
            if (s > 1.0E-6F) {
                float inv = 1.0F / s;
                w[i] *= inv;
                w[i + 1] *= inv;
                w[i + 2] *= inv;
                w[i + 3] *= inv;
            } else {
                w[i] = 1.0F;
                w[i + 1] = w[i + 2] = w[i + 3] = 0.0F;
            }
        }
    }

    private void parseNodes(GltfModel m) {
        JsonArray nodes = arr(this.root, "nodes");
        for (int i = 0; i < nodes.size(); i++) {
            JsonObject o = nodes.get(i).getAsJsonObject();
            GltfModel.Node n = new GltfModel.Node();
            n.name = str(o, "name", "node" + i);
            n.mesh = o.has("mesh") ? o.get("mesh").getAsInt() : -1;
            n.skin = o.has("skin") ? o.get("skin").getAsInt() : -1;
            if (o.has("children")) {
                JsonArray c = o.getAsJsonArray("children");
                n.children = new int[c.size()];
                for (int k = 0; k < c.size(); k++) {
                    n.children[k] = c.get(k).getAsInt();
                }
            }
            if (o.has("matrix")) {
                float[] f = new float[16];
                floats(o, "matrix", f);
                Matrix4f mat = new Matrix4f().set(f);
                mat.getTranslation(n.translation);
                mat.getUnnormalizedRotation(n.rotation).normalize();
                mat.getScale(n.scale);
            } else {
                float[] t = {0, 0, 0}, r = {0, 0, 0, 1}, s = {1, 1, 1};
                floats(o, "translation", t);
                floats(o, "rotation", r);
                floats(o, "scale", s);
                n.translation.set(t);
                n.rotation.set(r[0], r[1], r[2], r[3]).normalize();
                n.scale.set(s);
            }
            m.nodes.add(n);
            m.nodeByName.putIfAbsent(n.name, i);
        }
        for (int i = 0; i < m.nodes.size(); i++) {
            for (int c : m.nodes.get(i).children) {
                m.nodes.get(c).parent = i;
            }
        }
        // Scene roots: the default scene's nodes, else every parentless node.
        JsonArray scenes = arr(this.root, "scenes");
        if (scenes.size() > 0) {
            int sceneIdx = this.root.has("scene") ? this.root.get("scene").getAsInt() : 0;
            for (JsonElement r : arr(scenes.get(sceneIdx).getAsJsonObject(), "nodes")) {
                m.rootNodes.add(r.getAsInt());
            }
        }
        if (m.rootNodes.isEmpty()) {
            for (int i = 0; i < m.nodes.size(); i++) {
                if (m.nodes.get(i).parent < 0) {
                    m.rootNodes.add(i);
                }
            }
        }
        // Parent-before-child order over every node (including ones outside the scene).
        int[] order = new int[m.nodes.size()];
        boolean[] seen = new boolean[m.nodes.size()];
        int count = 0;
        for (int i = 0; i < m.nodes.size(); i++) {
            if (m.nodes.get(i).parent >= 0) {
                continue;
            }
            java.util.ArrayDeque<Integer> stack = new java.util.ArrayDeque<>();
            stack.push(i);
            while (!stack.isEmpty()) {
                int n = stack.pop();
                if (seen[n]) {
                    throw new IllegalArgumentException("node graph has a cycle at " + m.nodes.get(n).name);
                }
                seen[n] = true;
                order[count++] = n;
                for (int c : m.nodes.get(n).children) {
                    stack.push(c);
                }
            }
        }
        if (count != m.nodes.size()) {
            throw new IllegalArgumentException("node graph has a cycle");
        }
        m.topoOrder = order;
    }

    private void parseSkins(GltfModel m) {
        for (JsonElement e : arr(this.root, "skins")) {
            JsonObject o = e.getAsJsonObject();
            GltfModel.Skin s = new GltfModel.Skin();
            s.name = str(o, "name", null);
            JsonArray j = o.getAsJsonArray("joints");
            s.joints = new int[j.size()];
            for (int i = 0; i < j.size(); i++) {
                s.joints[i] = j.get(i).getAsInt();
            }
            s.skeletonRoot = o.has("skeleton") ? o.get("skeleton").getAsInt() : -1;
            s.inverseBind = new Matrix4f[s.joints.length];
            if (o.has("inverseBindMatrices")) {
                float[] f = this.readFloats(o.get("inverseBindMatrices").getAsInt(), 16);
                for (int i = 0; i < s.joints.length; i++) {
                    s.inverseBind[i] = new Matrix4f().set(f, i * 16);
                }
            } else {
                for (int i = 0; i < s.joints.length; i++) {
                    s.inverseBind[i] = new Matrix4f();
                }
            }
            m.skins.add(s);
        }
    }

    private void parseAnimations(GltfModel m) {
        int idx = 0;
        for (JsonElement e : arr(this.root, "animations")) {
            JsonObject o = e.getAsJsonObject();
            GltfModel.Animation a = new GltfModel.Animation();
            a.name = str(o, "name", "animation" + idx++);
            JsonArray samplers = o.getAsJsonArray("samplers");
            for (JsonElement ce : o.getAsJsonArray("channels")) {
                JsonObject c = ce.getAsJsonObject();
                JsonObject target = c.getAsJsonObject("target");
                if (!target.has("node")) {
                    continue;
                }
                String path = target.get("path").getAsString();
                if (path.equals("weights")) {
                    throw new IllegalArgumentException("morph target animation is not supported (" + a.name + ")");
                }
                JsonObject s = samplers.get(c.get("sampler").getAsInt()).getAsJsonObject();
                GltfModel.Channel ch = new GltfModel.Channel();
                ch.node = target.get("node").getAsInt();
                ch.path = switch (path) {
                    case "translation" -> GltfModel.Path.TRANSLATION;
                    case "rotation" -> GltfModel.Path.ROTATION;
                    case "scale" -> GltfModel.Path.SCALE;
                    default -> throw new IllegalArgumentException("unknown animation path " + path);
                };
                ch.interpolation = GltfModel.Interpolation.valueOf(str(s, "interpolation", "LINEAR"));
                ch.times = this.readFloats(s.get("input").getAsInt(), 1);
                ch.values = this.readFloats(s.get("output").getAsInt(), ch.path == GltfModel.Path.ROTATION ? 4 : 3);
                int comps = ch.path == GltfModel.Path.ROTATION ? 4 : 3;
                int perKey = ch.interpolation == GltfModel.Interpolation.CUBICSPLINE ? 3 : 1;
                if (ch.values.length != ch.times.length * comps * perKey) {
                    throw new IllegalArgumentException("animation " + a.name + ": output size does not match input keys");
                }
                if (ch.times.length > 0) {
                    a.duration = Math.max(a.duration, ch.times[ch.times.length - 1]);
                }
                a.channels.add(ch);
            }
            m.animations.add(a);
            m.animationByName.putIfAbsent(a.name, a);
        }
    }

    // ------------------------------------------------------------------ accessors

    private float[] readFloats(int accessorIdx, int expectedComponents) {
        JsonObject acc = this.root.getAsJsonArray("accessors").get(accessorIdx).getAsJsonObject();
        if (acc.has("sparse")) {
            throw new IllegalArgumentException("sparse accessors are not supported");
        }
        int comps = components(acc.get("type").getAsString());
        if (comps != expectedComponents) {
            throw new IllegalArgumentException("accessor " + accessorIdx + " has " + comps + " components, expected " + expectedComponents);
        }
        int count = acc.get("count").getAsInt();
        int ctype = acc.get("componentType").getAsInt();
        boolean normalized = acc.has("normalized") && acc.get("normalized").getAsBoolean();
        float[] out = new float[count * comps];
        if (!acc.has("bufferView")) {
            return out; // all zeros per spec
        }
        int[] layout = this.layout(acc, comps, ctype);
        ByteBuffer buf = this.buffers.get(layout[0]);
        for (int i = 0; i < count; i++) {
            int base = layout[1] + i * layout[2];
            for (int c = 0; c < comps; c++) {
                out[i * comps + c] = readComponentAsFloat(buf, base + c * componentSize(ctype), ctype, normalized);
            }
        }
        return out;
    }

    private int[] readInts(int accessorIdx, int expectedComponents) {
        JsonObject acc = this.root.getAsJsonArray("accessors").get(accessorIdx).getAsJsonObject();
        if (acc.has("sparse")) {
            throw new IllegalArgumentException("sparse accessors are not supported");
        }
        int comps = components(acc.get("type").getAsString());
        if (comps != expectedComponents) {
            throw new IllegalArgumentException("accessor " + accessorIdx + " has " + comps + " components, expected " + expectedComponents);
        }
        int count = acc.get("count").getAsInt();
        int ctype = acc.get("componentType").getAsInt();
        int[] out = new int[count * comps];
        if (!acc.has("bufferView")) {
            return out;
        }
        int[] layout = this.layout(acc, comps, ctype);
        ByteBuffer buf = this.buffers.get(layout[0]);
        for (int i = 0; i < count; i++) {
            int base = layout[1] + i * layout[2];
            for (int c = 0; c < comps; c++) {
                out[i * comps + c] = readComponentAsInt(buf, base + c * componentSize(ctype), ctype);
            }
        }
        return out;
    }

    /** @return {bufferIndex, firstElementByteOffset, strideBytes} with bounds already validated. */
    private int[] layout(JsonObject acc, int comps, int ctype) {
        JsonObject view = this.root.getAsJsonArray("bufferViews").get(acc.get("bufferView").getAsInt()).getAsJsonObject();
        int bufIdx = view.get("buffer").getAsInt();
        int viewOffset = view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0;
        int accOffset = acc.has("byteOffset") ? acc.get("byteOffset").getAsInt() : 0;
        int elemSize = comps * componentSize(ctype);
        int stride = view.has("byteStride") ? view.get("byteStride").getAsInt() : elemSize;
        int count = acc.get("count").getAsInt();
        int first = viewOffset + accOffset;
        long end = (long) first + (count > 0 ? (long) (count - 1) * stride + elemSize : 0);
        if (bufIdx >= this.buffers.size() || first < 0 || end > this.buffers.get(bufIdx).capacity()) {
            throw new IllegalArgumentException("accessor reads outside its buffer");
        }
        return new int[]{bufIdx, first, stride};
    }

    private byte[] bufferViewBytes(int viewIdx) {
        JsonObject view = this.root.getAsJsonArray("bufferViews").get(viewIdx).getAsJsonObject();
        ByteBuffer buf = this.buffers.get(view.get("buffer").getAsInt());
        int off = view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0;
        int len = view.get("byteLength").getAsInt();
        if (off < 0 || len < 0 || off + len > buf.capacity()) {
            throw new IllegalArgumentException("bufferView outside buffer");
        }
        byte[] out = new byte[len];
        buf.get(off, out);
        return out;
    }

    private static float readComponentAsFloat(ByteBuffer b, int at, int ctype, boolean normalized) {
        return switch (ctype) {
            case 5126 -> b.getFloat(at);
            case 5120 -> normalized ? Math.max(b.get(at) / 127.0F, -1.0F) : b.get(at);
            case 5121 -> normalized ? (b.get(at) & 0xFF) / 255.0F : (b.get(at) & 0xFF);
            case 5122 -> normalized ? Math.max(b.getShort(at) / 32767.0F, -1.0F) : b.getShort(at);
            case 5123 -> normalized ? (b.getShort(at) & 0xFFFF) / 65535.0F : (b.getShort(at) & 0xFFFF);
            case 5125 -> (float) (b.getInt(at) & 0xFFFFFFFFL);
            default -> throw new IllegalArgumentException("unknown componentType " + ctype);
        };
    }

    private static int readComponentAsInt(ByteBuffer b, int at, int ctype) {
        return switch (ctype) {
            case 5120 -> b.get(at);
            case 5121 -> b.get(at) & 0xFF;
            case 5122 -> b.getShort(at);
            case 5123 -> b.getShort(at) & 0xFFFF;
            case 5125 -> b.getInt(at);
            case 5126 -> (int) b.getFloat(at);
            default -> throw new IllegalArgumentException("unknown componentType " + ctype);
        };
    }

    private static int componentSize(int ctype) {
        return switch (ctype) {
            case 5120, 5121 -> 1;
            case 5122, 5123 -> 2;
            case 5125, 5126 -> 4;
            default -> throw new IllegalArgumentException("unknown componentType " + ctype);
        };
    }

    private static int components(String type) {
        return switch (type) {
            case "SCALAR" -> 1;
            case "VEC2" -> 2;
            case "VEC3" -> 3;
            case "VEC4" -> 4;
            case "MAT2" -> 4;
            case "MAT3" -> 9;
            case "MAT4" -> 16;
            default -> throw new IllegalArgumentException("unknown accessor type " + type);
        };
    }

    // ------------------------------------------------------------------ small helpers

    private byte[] readUri(String uri) {
        if (uri.startsWith("data:")) {
            return decodeDataUri(uri);
        }
        if (this.resolver == null) {
            throw new IllegalArgumentException("external resource '" + uri + "' needs a resolver");
        }
        byte[] data = this.resolver.apply(uri);
        if (data == null) {
            throw new IllegalArgumentException("could not load external resource '" + uri + "'");
        }
        return data;
    }

    private static byte[] decodeDataUri(String uri) {
        int comma = uri.indexOf(',');
        if (comma < 0 || !uri.substring(0, comma).endsWith(";base64")) {
            throw new IllegalArgumentException("only base64 data URIs are supported");
        }
        return Base64.getDecoder().decode(uri.substring(comma + 1));
    }

    private static JsonArray arr(JsonObject o, String key) {
        return o.has(key) ? o.getAsJsonArray(key) : new JsonArray();
    }

    private static String str(JsonObject o, String key, String def) {
        return o.has(key) ? o.get(key).getAsString() : def;
    }

    private static float flt(JsonObject o, String key, float def) {
        return o.has(key) ? o.get(key).getAsFloat() : def;
    }

    private static void floats(JsonObject o, String key, float[] into) {
        if (!o.has(key)) {
            return;
        }
        JsonArray a = o.getAsJsonArray(key);
        for (int i = 0; i < into.length && i < a.size(); i++) {
            into[i] = a.get(i).getAsFloat();
        }
    }

    /** Convenience for tests and tools. */
    public static Vector3f vec3(float[] f, int index) {
        return new Vector3f(f[index * 3], f[index * 3 + 1], f[index * 3 + 2]);
    }

    public static Quaternionf quat(float[] f, int index) {
        return new Quaternionf(f[index * 4], f[index * 4 + 1], f[index * 4 + 2], f[index * 4 + 3]);
    }
}
