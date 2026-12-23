package com.titans.engine.gltf;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Parsed glTF 2.0 asset: pure data, no Minecraft or GPU types, so it can be loaded and tested headlessly.
 * Coordinate convention is glTF's (right-handed, +Y up, +Z forward of the model, metres).
 */
public final class GltfModel {
    public final List<Node> nodes = new ArrayList<>();
    public final List<Integer> rootNodes = new ArrayList<>();
    public final List<Mesh> meshes = new ArrayList<>();
    public final List<Skin> skins = new ArrayList<>();
    public final List<Animation> animations = new ArrayList<>();
    public final List<Material> materials = new ArrayList<>();
    public final List<Image> images = new ArrayList<>();
    public final Map<String, Integer> nodeByName = new HashMap<>();
    public final Map<String, Animation> animationByName = new HashMap<>();

    /** Node indices ordered so that every parent comes before its children. */
    public int[] topoOrder;

    public static final class Node {
        public String name;
        public int parent = -1;
        public int[] children = new int[0];
        public int mesh = -1;
        public int skin = -1;
        public final Vector3f translation = new Vector3f();
        public final Quaternionf rotation = new Quaternionf();
        public final Vector3f scale = new Vector3f(1, 1, 1);
    }

    public static final class Mesh {
        public String name;
        public final List<Primitive> primitives = new ArrayList<>();
    }

    /** Triangle list. Per-vertex arrays are tightly packed: positions 3/vertex, normals 3, tangents 4, uv 2, joints 4, weights 4. */
    public static final class Primitive {
        public float[] positions;
        public float[] normals;   // may be null (renderer derives flat normals)
        public float[] tangents;  // may be null (renderer derives from uv)
        public float[] uv0;       // may be null
        public int[] joints;      // null for unskinned
        public float[] weights;   // null for unskinned, normalised to sum 1 on load
        public int[] indices;
        public int material = -1;

        public int vertexCount() {
            return this.positions.length / 3;
        }
    }

    public static final class Material {
        public String name;
        public final float[] baseColor = {1, 1, 1, 1};
        public float metallic = 1.0F;
        public float roughness = 1.0F;
        public final float[] emissive = {0, 0, 0};
        public float normalScale = 1.0F;
        public float occlusionStrength = 1.0F;
        public int baseColorImage = -1;
        public int metalRoughImage = -1;   // G = roughness, B = metallic
        public int normalImage = -1;
        public int emissiveImage = -1;
        public int occlusionImage = -1;    // R
        public String alphaMode = "OPAQUE";
        public float alphaCutoff = 0.5F;
        public boolean doubleSided;
    }

    /** Encoded image bytes (PNG/JPEG) embedded in the file, or a relative URI the caller resolves. */
    public static final class Image {
        public String name;
        public String uri;
        public byte[] data;
        public String mimeType;
    }

    public static final class Skin {
        public String name;
        public int[] joints;
        public Matrix4f[] inverseBind;
        public int skeletonRoot = -1;
    }

    public enum Path { TRANSLATION, ROTATION, SCALE }

    public enum Interpolation { LINEAR, STEP, CUBICSPLINE }

    public static final class Channel {
        public int node;
        public Path path;
        public Interpolation interpolation = Interpolation.LINEAR;
        public float[] times;
        /** 3 floats per key (translation/scale) or 4 (rotation xyzw). CUBICSPLINE stores in-tangent, value, out-tangent per key. */
        public float[] values;
    }

    public static final class Animation {
        public String name;
        public final List<Channel> channels = new ArrayList<>();
        public float duration;
    }
}
