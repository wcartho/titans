package com.titans.engine.gltf;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Minimal GLB 2.0 writer for generated assets (the procedural stand-in titan, test fixtures).
 * It owns the binary buffer and the bufferViews/accessors arrays; the caller builds nodes, meshes, skins and animations
 * as JSON and passes them to {@link #finish}.
 */
public final class GlbWriter {
    private ByteBuffer bin = ByteBuffer.allocate(1 << 16).order(ByteOrder.LITTLE_ENDIAN);
    private final JsonArray views = new JsonArray();
    private final JsonArray accessors = new JsonArray();

    private void ensure(int extra) {
        if (this.bin.remaining() < extra) {
            ByteBuffer n = ByteBuffer.allocate(Math.max(this.bin.capacity() * 2, this.bin.position() + extra)).order(ByteOrder.LITTLE_ENDIAN);
            this.bin.flip();
            n.put(this.bin);
            this.bin = n;
        }
    }

    private int addView(byte[] data) {
        this.ensure(data.length + 4);
        int start = this.bin.position();
        this.bin.put(data);
        while (this.bin.position() % 4 != 0) {
            this.bin.put((byte) 0);
        }
        JsonObject v = new JsonObject();
        v.addProperty("buffer", 0);
        v.addProperty("byteOffset", start);
        v.addProperty("byteLength", data.length);
        this.views.add(v);
        return this.views.size() - 1;
    }

    private int addAccessor(int view, int componentType, int count, String type) {
        JsonObject a = new JsonObject();
        a.addProperty("bufferView", view);
        a.addProperty("componentType", componentType);
        a.addProperty("count", count);
        a.addProperty("type", type);
        this.accessors.add(a);
        return this.accessors.size() - 1;
    }

    /** @param type SCALAR, VEC2, VEC3, VEC4 or MAT4 */
    public int floats(float[] data, String type) {
        int comps = switch (type) {
            case "SCALAR" -> 1;
            case "VEC2" -> 2;
            case "VEC3" -> 3;
            case "VEC4" -> 4;
            case "MAT4" -> 16;
            default -> throw new IllegalArgumentException(type);
        };
        ByteBuffer b = ByteBuffer.allocate(data.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float f : data) {
            b.putFloat(f);
        }
        return this.addAccessor(this.addView(b.array()), 5126, data.length / comps, type);
    }

    /** Unsigned 16-bit values (joint indices as VEC4, or triangle indices as SCALAR). */
    public int ushorts(int[] data, String type) {
        ByteBuffer b = ByteBuffer.allocate(data.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int v : data) {
            if (v < 0 || v > 0xFFFF) {
                throw new IllegalArgumentException("value does not fit in uint16: " + v);
            }
            b.putShort((short) v);
        }
        int comps = type.equals("VEC4") ? 4 : 1;
        return this.addAccessor(this.addView(b.array()), 5123, data.length / comps, type);
    }

    public byte[] finish(JsonObject root) {
        JsonObject asset = new JsonObject();
        asset.addProperty("version", "2.0");
        asset.addProperty("generator", "titans GlbWriter");
        root.add("asset", asset);
        JsonArray buffers = new JsonArray();
        JsonObject b0 = new JsonObject();
        b0.addProperty("byteLength", this.bin.position());
        buffers.add(b0);
        root.add("buffers", buffers);
        root.add("bufferViews", this.views);
        root.add("accessors", this.accessors);

        byte[] json = root.toString().getBytes(StandardCharsets.UTF_8);
        int jsonPad = (4 - json.length % 4) % 4;
        byte[] binBytes = new byte[this.bin.position()];
        this.bin.flip();
        this.bin.get(binBytes);
        int binPad = (4 - binBytes.length % 4) % 4;
        ByteBuffer out = ByteBuffer.allocate(12 + 8 + json.length + jsonPad + 8 + binBytes.length + binPad).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(0x46546C67).putInt(2).putInt(out.capacity());
        out.putInt(json.length + jsonPad).putInt(0x4E4F534A).put(json);
        for (int i = 0; i < jsonPad; i++) {
            out.put((byte) 0x20);
        }
        out.putInt(binBytes.length + binPad).putInt(0x004E4942).put(binBytes);
        return out.array();
    }
}
