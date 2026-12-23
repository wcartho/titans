package com.titans.client;

import com.titans.engine.gltf.GltfModel;
import java.util.stream.IntStream;
import org.joml.Matrix4f;

/**
 * Bends a mesh onto its skeleton. The joint matrices are combined with the draw's own transform once per joint, vertices
 * that follow a single joint skip the blending, and big meshes are split across cores.
 */
final class Skinner {
    private static final int CHUNK = 2048;

    private Skinner() {}

    static void skin(GltfModel.Primitive mesh, Matrix4f transform, Matrix4f[] joints, float[] positions, float[] normals) {
        float[] m = new float[joints.length * 12];
        Matrix4f t = new Matrix4f();
        for (int j = 0; j < joints.length; j++) {
            transform.mul(joints[j], t);
            int o = j * 12;
            m[o] = t.m00(); m[o + 1] = t.m10(); m[o + 2] = t.m20(); m[o + 3] = t.m30();
            m[o + 4] = t.m01(); m[o + 5] = t.m11(); m[o + 6] = t.m21(); m[o + 7] = t.m31();
            m[o + 8] = t.m02(); m[o + 9] = t.m12(); m[o + 10] = t.m22(); m[o + 11] = t.m32();
        }
        int count = mesh.vertexCount();
        if (count <= CHUNK) {
            range(mesh, m, positions, normals, 0, count);
        } else {
            IntStream.range(0, (count + CHUNK - 1) / CHUNK).parallel()
                    .forEach(c -> range(mesh, m, positions, normals, c * CHUNK, Math.min(count, (c + 1) * CHUNK)));
        }
    }

    private static void range(GltfModel.Primitive mesh, float[] m, float[] positions, float[] normals, int from, int to) {
        float[] p = mesh.positions, n = mesh.normals, w = mesh.weights;
        float[] b = new float[12];
        for (int v = from; v < to; v++) {
            int i = v * 3, k = v * 4;
            float[] a;
            int o;
            if (w[k] > 0.999F) {
                a = m;
                o = mesh.joints[k] * 12;
            } else {
                a = b;
                o = 0;
                java.util.Arrays.fill(b, 0);
                for (int q = 0; q < 4; q++) {
                    float weight = w[k + q];
                    if (weight != 0) {
                        int s = mesh.joints[k + q] * 12;
                        for (int e = 0; e < 12; e++) {
                            b[e] += weight * m[s + e];
                        }
                    }
                }
            }
            float x = p[i], y = p[i + 1], z = p[i + 2];
            positions[i] = a[o] * x + a[o + 1] * y + a[o + 2] * z + a[o + 3];
            positions[i + 1] = a[o + 4] * x + a[o + 5] * y + a[o + 6] * z + a[o + 7];
            positions[i + 2] = a[o + 8] * x + a[o + 9] * y + a[o + 10] * z + a[o + 11];
            x = n[i];
            y = n[i + 1];
            z = n[i + 2];
            float nx = a[o] * x + a[o + 1] * y + a[o + 2] * z, ny = a[o + 4] * x + a[o + 5] * y + a[o + 6] * z, nz = a[o + 8] * x + a[o + 9] * y + a[o + 10] * z;
            float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            float scale = length > 1.0E-8F ? 1 / length : 0;
            normals[i] = nx * scale;
            normals[i + 1] = ny * scale;
            normals[i + 2] = nz * scale;
        }
    }

    // ------------------------------------------------------------------ what is worth sending

    private static Boolean irisPresent;
    private static java.lang.reflect.Method shaderPackInUse;
    private static Object irisApi;

    /** Shader packs draw shadows from the same geometry, so then the far side has to be there too. */
    static boolean shadersActive() {
        if (irisPresent == null) {
            irisPresent = false;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = api.getMethod("getInstance").invoke(null);
                shaderPackInUse = api.getMethod("isShaderPackInUse");
                irisPresent = true;
            } catch (ReflectiveOperationException | LinkageError none) {
                // no Iris
            }
        }
        if (!irisPresent) {
            return false;
        }
        try {
            return (Boolean) shaderPackInUse.invoke(irisApi);
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }

    /**
     * Copies the triangles that can be seen into {@code out} and returns how many indices that is. Positions are relative
     * to the camera: triangles turned away from it are dropped. Small ones are not: together they make up whole surfaces.
     */
    static int visible(int[] triangles, float[] p, float[] n, int[] out) {
        if (shadersActive()) {
            System.arraycopy(triangles, 0, out, 0, triangles.length);
            return triangles.length;
        }
        int chunks = Math.max(1, Math.min(16, triangles.length / 6144));
        int[] counts = new int[chunks];
        int size = (triangles.length / 3 + chunks - 1) / chunks * 3;
        IntStream range = IntStream.range(0, chunks);
        (chunks > 1 ? range.parallel() : range).forEach(c -> {
            int at = c * size;
            for (int t = c * size; t < Math.min(triangles.length, (c + 1) * size); t += 3) {
                int a = triangles[t] * 3, b = triangles[t + 1] * 3, d = triangles[t + 2] * 3;
                float ax = p[a], ay = p[a + 1], az = p[a + 2];
                float far = ax * ax + ay * ay + az * az;
                // the vertex normals decide, with some slack for smooth shading round the edge
                float slack = 0.22F * (float) Math.sqrt(far);
                if (n[a] * ax + n[a + 1] * ay + n[a + 2] * az > slack && n[b] * ax + n[b + 1] * ay + n[b + 2] * az > slack
                        && n[d] * ax + n[d + 1] * ay + n[d + 2] * az > slack) {
                    continue;
                }
                out[at++] = triangles[t];
                out[at++] = triangles[t + 1];
                out[at++] = triangles[t + 2];
            }
            counts[c] = at - c * size;
        });
        int total = counts[0];
        for (int c = 1; c < chunks; c++) {
            System.arraycopy(out, c * size, out, total, counts[c]);
            total += counts[c];
        }
        return total;
    }

    private static final int STRIDE = 36;
    private static final boolean LITTLE = java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN;

    /**
     * Sends {@code count} corners to the buffer. With the plain entity format they go straight into its memory, several
     * cores at once; anything else (outlines, shader packs' own formats) takes the ordinary way. With {@code quads} each
     * triangle's last corner is repeated, for the passes that are drawn as quads.
     */
    static void write(com.mojang.blaze3d.vertex.VertexConsumer consumer, int[] corners, int count, boolean quads,
                      float[] p, float[] uv, float[] n, int overlay, int light) {
        if (count == 0) {
            return;
        }
        int per = quads ? 4 : 3;
        int triangles = count / 3;
        if (consumer.getClass() != com.mojang.blaze3d.vertex.BufferBuilder.class) {
            slow(consumer, corners, triangles, per, p, uv, n, overlay, light);
            return;
        }
        com.mojang.blaze3d.vertex.BufferBuilder builder = (com.mojang.blaze3d.vertex.BufferBuilder) consumer;
        int added = triangles * per;
        if (!LITTLE || !builder.entityFormat || builder.vertexSize != STRIDE || !builder.building || builder.elementsToFill != 0
                || builder.primitiveTopology == com.mojang.renderpearl.api.pipeline.PrimitiveTopology.LINES
                || builder.vertices + added >= 16777215) {
            slow(consumer, corners, triangles, per, p, uv, n, overlay, light);
            return;
        }
        long start = builder.buffer.reserve(added * STRIDE);
        builder.vertices += added;
        builder.vertexPointer = start + (long) (added - 1) * STRIDE;
        int chunk = 2048;
        IntStream range = IntStream.range(0, (triangles + chunk - 1) / chunk);
        (triangles > chunk ? range.parallel() : range).forEach(c -> {
            int end = Math.min(triangles, (c + 1) * chunk);
            long at = start + (long) c * chunk * per * STRIDE;
            for (int t = c * chunk; t < end; t++) {
                for (int k = 0; k < per; k++, at += STRIDE) {
                    int v = corners[t * 3 + Math.min(k, 2)];
                    int i = v * 3;
                    org.lwjgl.system.MemoryUtil.memPutFloat(at, p[i]);
                    org.lwjgl.system.MemoryUtil.memPutFloat(at + 4, p[i + 1]);
                    org.lwjgl.system.MemoryUtil.memPutFloat(at + 8, p[i + 2]);
                    org.lwjgl.system.MemoryUtil.memPutInt(at + 12, -1);
                    org.lwjgl.system.MemoryUtil.memPutFloat(at + 16, uv[v * 2]);
                    org.lwjgl.system.MemoryUtil.memPutFloat(at + 20, uv[v * 2 + 1]);
                    org.lwjgl.system.MemoryUtil.memPutInt(at + 24, overlay);
                    org.lwjgl.system.MemoryUtil.memPutInt(at + 28, light);
                    org.lwjgl.system.MemoryUtil.memPutInt(at + 32,
                            unit(n[i]) | unit(n[i + 1]) << 8 | unit(n[i + 2]) << 16);
                }
            }
        });
    }

    private static int unit(float c) {
        return (int) (Math.clamp(c, -1.0F, 1.0F) * 127.0F) & 0xFF;
    }

    private static void slow(com.mojang.blaze3d.vertex.VertexConsumer consumer, int[] corners, int triangles, int per,
                             float[] p, float[] uv, float[] n, int overlay, int light) {
        for (int t = 0; t < triangles; t++) {
            for (int k = 0; k < per; k++) {
                int v = corners[t * 3 + Math.min(k, 2)];
                int i = v * 3;
                consumer.addVertex(p[i], p[i + 1], p[i + 2], -1, uv[v * 2], uv[v * 2 + 1], overlay, light, n[i], n[i + 1], n[i + 2]);
            }
        }
    }

    /** The triangles of a mesh that touch a lit part of its glow texture. */
    static int[] glowing(GltfModel.Primitive mesh, byte[] png) {
        java.awt.image.BufferedImage image;
        try {
            image = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
        } catch (java.io.IOException e) {
            return mesh.indices;
        }
        if (image == null) {
            return mesh.indices;
        }
        int w = image.getWidth(), h = image.getHeight();
        int cells = 64;
        boolean[] lit = new boolean[cells * cells];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = image.getRGB(x, y);
                if ((c >>> 24) > 10 && ((c >> 16 & 255) > 14 || (c >> 8 & 255) > 14 || (c & 255) > 14)) {
                    lit[y * cells / h * cells + x * cells / w] = true;
                }
            }
        }
        int[] out = new int[mesh.indices.length];
        int count = 0;
        for (int t = 0; t + 2 < mesh.indices.length; t += 3) {
            float u0 = 9, u1 = -9, v0 = 9, v1 = -9;
            for (int k = 0; k < 3; k++) {
                float u = mesh.uv0[mesh.indices[t + k] * 2], v = mesh.uv0[mesh.indices[t + k] * 2 + 1];
                u0 = Math.min(u0, u);
                u1 = Math.max(u1, u);
                v0 = Math.min(v0, v);
                v1 = Math.max(v1, v);
            }
            boolean any = false;
            for (int y = (int) Math.floor(v0 * cells); y <= (int) Math.floor(v1 * cells) && !any; y++) {
                for (int x = (int) Math.floor(u0 * cells); x <= (int) Math.floor(u1 * cells) && !any; x++) {
                    any = lit[Math.floorMod(y, cells) * cells + Math.floorMod(x, cells)];
                }
            }
            if (any) {
                System.arraycopy(mesh.indices, t, out, count, 3);
                count += 3;
            }
        }
        return java.util.Arrays.copyOf(out, count);
    }
}
