package com.zen.hoops;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;

/**
 * Simple geometry factory. Every mesh is a float array of interleaved
 * [x, y, z, nx, ny, nz] vertices, 6 floats per vertex.
 */
public final class ZenMeshLib {

    private ZenMeshLib() {
    }

    public static FloatBuffer toBuffer(float[] data) {
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length * 4);
        bb.order(ByteOrder.nativeOrder());
        FloatBuffer fb = bb.asFloatBuffer();
        fb.put(data);
        fb.position(0);
        return fb;
    }

    public static float[] plane(float w, float d) {
        float hw = w * 0.5f;
        float hd = d * 0.5f;
        ArrayList<Float> out = new ArrayList<Float>();
        quad(out,
                -hw, 0f, -hd,
                hw, 0f, -hd,
                hw, 0f, hd,
                -hw, 0f, hd,
                0f, 1f, 0f);
        return toArray(out);
    }

    public static float[] box(float w, float h, float d) {
        float x = w * 0.5f;
        float y = h * 0.5f;
        float z = d * 0.5f;
        ArrayList<Float> out = new ArrayList<Float>();
        quad(out, x, -y, -z, x, -y, z, x, y, z, x, y, -z, 1f, 0f, 0f);
        quad(out, -x, -y, z, -x, -y, -z, -x, y, -z, -x, y, z, -1f, 0f, 0f);
        quad(out, -x, y, -z, x, y, -z, x, y, z, -x, y, z, 0f, 1f, 0f);
        quad(out, -x, -y, z, x, -y, z, x, -y, -z, -x, -y, -z, 0f, -1f, 0f);
        quad(out, -x, -y, z, x, -y, z, x, y, z, -x, y, z, 0f, 0f, 1f);
        quad(out, x, -y, -z, -x, -y, -z, -x, y, -z, x, y, -z, 0f, 0f, -1f);
        return toArray(out);
    }

    public static float[] sphere(float r, int lat, int lon) {
        ArrayList<Float> out = new ArrayList<Float>();
        for (int i = 0; i < lat; i++) {
            double a0 = Math.PI * i / lat;
            double a1 = Math.PI * (i + 1) / lat;
            for (int j = 0; j < lon; j++) {
                double b0 = 2.0 * Math.PI * j / lon;
                double b1 = 2.0 * Math.PI * (j + 1) / lon;
                float[] p00 = sPoint(r, a0, b0);
                float[] p01 = sPoint(r, a0, b1);
                float[] p11 = sPoint(r, a1, b1);
                float[] p10 = sPoint(r, a1, b0);
                tri(out, p00, p01, p11);
                tri(out, p00, p11, p10);
            }
        }
        return toArray(out);
    }

    public static float[] torus(float bigR, float tubeR, int uSeg, int vSeg) {
        ArrayList<Float> out = new ArrayList<Float>();
        for (int i = 0; i < uSeg; i++) {
            double u0 = 2.0 * Math.PI * i / uSeg;
            double u1 = 2.0 * Math.PI * (i + 1) / uSeg;
            for (int j = 0; j < vSeg; j++) {
                double v0 = 2.0 * Math.PI * j / vSeg;
                double v1 = 2.0 * Math.PI * (j + 1) / vSeg;
                float[] p00 = tPoint(bigR, tubeR, u0, v0);
                float[] p10 = tPoint(bigR, tubeR, u1, v0);
                float[] p11 = tPoint(bigR, tubeR, u1, v1);
                float[] p01 = tPoint(bigR, tubeR, u0, v1);
                float[] n00 = tNormal(u0, v0);
                float[] n10 = tNormal(u1, v0);
                float[] n11 = tNormal(u1, v1);
                float[] n01 = tNormal(u0, v1);
                triN(out, p00, n00, p10, n10, p11, n11);
                triN(out, p00, n00, p11, n11, p01, n01);
            }
        }
        return toArray(out);
    }

    public static float[] offset(float[] src, float dx, float dy, float dz) {
        float[] out = new float[src.length];
        for (int i = 0; i < src.length; i += 6) {
            out[i] = src[i] + dx;
            out[i + 1] = src[i + 1] + dy;
            out[i + 2] = src[i + 2] + dz;
            out[i + 3] = src[i + 3];
            out[i + 4] = src[i + 4];
            out[i + 5] = src[i + 5];
        }
        return out;
    }

    public static float[] concat(float[] a, float[] b) {
        float[] out = new float[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static float[] sPoint(float r, double a, double b) {
        float x = (float) (r * Math.sin(a) * Math.cos(b));
        float y = (float) (r * Math.cos(a));
        float z = (float) (r * Math.sin(a) * Math.sin(b));
        return new float[]{x, y, z};
    }

    private static float[] tPoint(float bigR, float tubeR, double u, double v) {
        float x = (float) ((bigR + tubeR * Math.cos(v)) * Math.cos(u));
        float y = (float) ((bigR + tubeR * Math.cos(v)) * Math.sin(u));
        float z = (float) (tubeR * Math.sin(v));
        return new float[]{x, y, z};
    }

    private static float[] tNormal(double u, double v) {
        float x = (float) (Math.cos(v) * Math.cos(u));
        float y = (float) (Math.cos(v) * Math.sin(u));
        float z = (float) (Math.sin(v));
        return new float[]{x, y, z};
    }

    private static void quad(ArrayList<Float> out,
                             float ax, float ay, float az,
                             float bx, float by, float bz,
                             float cx, float cy, float cz,
                             float dx, float dy, float dz,
                             float nx, float ny, float nz) {
        tri(out, ax, ay, az, bx, by, bz, cx, cy, cz, nx, ny, nz);
        tri(out, ax, ay, az, cx, cy, cz, dx, dy, dz, nx, ny, nz);
    }

    private static void tri(ArrayList<Float> out,
                            float ax, float ay, float az,
                            float bx, float by, float bz,
                            float cx, float cy, float cz,
                            float nx, float ny, float nz) {
        push(out, ax, ay, az, nx, ny, nz);
        push(out, bx, by, bz, nx, ny, nz);
        push(out, cx, cy, cz, nx, ny, nz);
    }

    private static void tri(ArrayList<Float> out, float[] a, float[] b, float[] c) {
        push(out, a[0], a[1], a[2], a[0], a[1], a[2]);
        push(out, b[0], b[1], b[2], b[0], b[1], b[2]);
        push(out, c[0], c[1], c[2], c[0], c[1], c[2]);
    }

    private static void triN(ArrayList<Float> out,
                             float[] a, float[] na,
                             float[] b, float[] nb,
                             float[] c, float[] nc) {
        push(out, a[0], a[1], a[2], na[0], na[1], na[2]);
        push(out, b[0], b[1], b[2], nb[0], nb[1], nb[2]);
        push(out, c[0], c[1], c[2], nc[0], nc[1], nc[2]);
    }

    private static void push(ArrayList<Float> out,
                             float x, float y, float z,
                             float nx, float ny, float nz) {
        out.add(x);
        out.add(y);
        out.add(z);
        out.add(nx);
        out.add(ny);
        out.add(nz);
    }

    private static float[] toArray(ArrayList<Float> list) {
        float[] out = new float[list.size()];
        for (int i = 0; i < list.size(); i++) {
            out[i] = list.get(i);
        }
        return out;
    }
}
