package com.zen.hoops;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Handler;
import android.os.Looper;

import java.nio.FloatBuffer;
import java.util.ArrayList;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * ZEN HOOPS v0.1 renderer + game logic.
 * Constant-speed shot meter, ZEN green window (59.4% - 68.8%),
 * ballistic ball flight with rim / backboard / floor physics,
 * geometric swish detection.
 */
public class ZenRenderer implements GLSurfaceView.Renderer {

    public interface HudListener {
        void onResult(String text);
        void onScore(int score);
        void onMeter(float fill, boolean active, boolean hot);
    }

    // ----- tuning -----
    private static final float METER_DURATION = 1.45f;
    private static final float GREEN_START = 0.594f;
    private static final float GREEN_END = 0.688f;
    private static final float GREEN_HALF_SECS =
            (GREEN_END - GREEN_START) * 0.5f * METER_DURATION;
    private static final float GRAVITY = 9.81f;
    private static final float BALL_R = 0.121f;
    private static final float RIM_Y = 3.05f;
    private static final float RIM_R = 0.2286f;
    private static final float BOARD_FRONT_Z = -0.395f;
    private static final float BOARD_TOP_Y = 3.98f;
    private static final float BOARD_BOTTOM_Y = 2.92f;
    private static final float BOARD_HALF_W = 0.915f;
    private static final float HANDS_Y = 1.50f;
    private static final float HANDS_Z = 6.55f;
    private static final float PLAYER_Z = 6.85f;
    private static final float FLIGHT_TIME = 1.12f;

    private static final int PHASE_IDLE = 0;
    private static final int PHASE_METER = 1;
    private static final int PHASE_FLIGHT = 2;
    private static final int PHASE_RESET = 3;

    private static final String VS =
            "uniform mat4 uMvp;\n"
            + "uniform mat4 uModel;\n"
            + "uniform vec3 uLightDir;\n"
            + "attribute vec3 aPos;\n"
            + "attribute vec3 aNormal;\n"
            + "varying float vLight;\n"
            + "void main() {\n"
            + "  vec3 n = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);\n"
            + "  float diff = max(dot(n, uLightDir), 0.0);\n"
            + "  vLight = 0.40 + 0.60 * diff;\n"
            + "  gl_Position = uMvp * vec4(aPos, 1.0);\n"
            + "}\n";

    private static final String FS =
            "precision mediump float;\n"
            + "varying float vLight;\n"
            + "uniform vec4 uColor;\n"
            + "void main() {\n"
            + "  gl_FragColor = vec4(uColor.rgb * vLight, uColor.a);\n"
            + "}\n";

    private static class Mesh {
        FloatBuffer buf;
        int verts;
    }

    private int program;
    private int uMvp;
    private int uModel;
    private int uColor;
    private int uLight;
    private int aPos;
    private int aNormal;

    private Mesh floorMesh;
    private Mesh lineMesh;
    private Mesh legsMesh;
    private Mesh torsoMesh;
    private Mesh headMesh;
    private Mesh boardMesh;
    private Mesh poleMesh;
    private Mesh baseMesh;
    private Mesh linkMesh;
    private Mesh rimMesh;
    private Mesh netMesh;
    private Mesh ballMesh;

    private final float[] projM = new float[16];
    private final float[] viewM = new float[16];
    private final float[] vpM = new float[16];
    private final float[] modelM = new float[16];
    private final float[] mvpM = new float[16];

    // ----- game state -----
    private int phase = PHASE_IDLE;
    private float meterT;
    private int score;
    private boolean touchActive;
    private float lastQ;
    private int shotPts = 3;
    private boolean rimTouched;

    private final float[] ballP = new float[]{0f, HANDS_Y, HANDS_Z};
    private final float[] ballV = new float[]{0f, 0f, 0f};
    private float prevX;
    private float prevY = HANDS_Y;
    private float prevZ;
    private float ballSpin;
    private float lastSpeed;
    private float flightT;
    private int bounces;
    private boolean scoredThisShot;
    private float resetTimer = -1f;
    private long lastNs;

    private HudListener hud;
    private final Handler main = new Handler(Looper.getMainLooper());

    public void setHud(HudListener listener) {
        this.hud = listener;
    }

    // ----- input (called on the GL thread) -----
    public void onTouch(int action, float x, float y) {
        if (action == 0) { // ACTION_DOWN
            if (phase == PHASE_IDLE) {
                touchActive = true;
                phase = PHASE_METER;
                meterT = 0f;
                pushMeter(0f, true, false);
            }
        } else if (action == 1 || action == 3) { // ACTION_UP / ACTION_CANCEL
            if (touchActive && phase == PHASE_METER) {
                release();
            }
            touchActive = false;
        }
    }

    private void release() {
        float fill = meterT / METER_DURATION;
        if (fill > 1f) {
            fill = 1f;
        }
        float center = (GREEN_START + GREEN_END) * 0.5f;
        float q = (fill - center) * METER_DURATION;
        lastQ = q;
        shoot(q);
    }

    private void shoot(float q) {
        float dist = (float) Math.sqrt(ballP[0] * ballP[0] + ballP[2] * ballP[2]);
        shotPts = dist >= 6.5f ? 3 : 2;
        float err;
        if (Math.abs(q) <= GREEN_HALF_SECS) {
            // Green window: ZEN rule - the shot is money, dead-center arc.
            err = (float) (Math.random() - 0.5) * 0.06f;
        } else {
            // Outside the window: punished. Early = short, late = long.
            float qn = q / 0.35f;
            if (qn > 1.4f) {
                qn = 1.4f;
            }
            if (qn < -1.4f) {
                qn = -1.4f;
            }
            err = -qn * 1.15f;
        }
        float tx = (float) (Math.random() - 0.5) * 0.05f;
        float ty = RIM_Y + 0.05f;
        float tz = 0.05f + err;
        ballV[0] = (tx - ballP[0]) / FLIGHT_TIME;
        ballV[1] = (ty - ballP[1] + 0.5f * GRAVITY * FLIGHT_TIME * FLIGHT_TIME) / FLIGHT_TIME;
        ballV[2] = (tz - ballP[2]) / FLIGHT_TIME;
        phase = PHASE_FLIGHT;
        flightT = 0f;
        bounces = 0;
        scoredThisShot = false;
        rimTouched = false;
        prevX = ballP[0];
        prevY = ballP[1];
        prevZ = ballP[2];
        pushResult(resultText(q, shotPts));
    }

    private String resultText(float q, int pts) {
        float aq = Math.abs(q);
        String late = q < 0f ? "EARLY" : "LATE";
        if (aq <= 0.025f) {
            return "PERFECT GREEN - SWISH +" + pts;
        }
        if (aq <= GREEN_HALF_SECS) {
            return "GREEN WINDOW - COUNT IT +" + pts;
        }
        if (aq <= 0.12f) {
            return "SLIGHTLY " + late + " - MISS";
        }
        if (aq <= 0.30f) {
            return late + " - MISS";
        }
        return "WAY " + late + " - MISS";
    }

    // ----- simulation -----
    private void update(float dt) {
        if (phase == PHASE_METER) {
            meterT += dt;
            float fill = meterT / METER_DURATION;
            if (fill >= 1f) {
                pushMeter(1f, false, false);
                release(); // held too long: automatic way-late release
            } else {
                boolean hot = fill >= GREEN_START && fill <= GREEN_END;
                pushMeter(fill, true, hot);
            }
        } else if (phase == PHASE_FLIGHT) {
            flightT += dt;
            stepBall(dt);
            if (checkFlightDone()) {
                phase = PHASE_RESET;
                resetTimer = scoredThisShot ? 0.55f : 0.7f;
            }
        } else if (phase == PHASE_RESET) {
            stepBall(dt);
            resetTimer -= dt;
            if (resetTimer <= 0f) {
                resetBall();
            }
        }
    }

    private void stepBall(float dt) {
        prevX = ballP[0];
        prevY = ballP[1];
        prevZ = ballP[2];
        ballV[1] -= GRAVITY * dt;
        ballP[0] += ballV[0] * dt;
        ballP[1] += ballV[1] * dt;
        ballP[2] += ballV[2] * dt;
        lastSpeed = (float) Math.sqrt(ballV[0] * ballV[0]
                + ballV[1] * ballV[1] + ballV[2] * ballV[2]);
        ballSpin += lastSpeed * dt * 2.2f;
        collideRim();
        collideBoard();
        collideFloor();
    }

    private boolean checkFlightDone() {
        boolean out = Math.abs(ballP[0]) > 15f || ballP[2] < -10f
                || ballP[2] > 25f || ballP[1] > 12f;
        if (out) {
            return true;
        }
        if (scoredThisShot) {
            return flightT > 1.5f;
        }
        return (bounces >= 2 && lastSpeed < 1.3f) || flightT > 3.6f;
    }

    private void collideRim() {
        if (prevY >= RIM_Y && ballP[1] < RIM_Y && ballV[1] < 0f) {
            float span = prevY - ballP[1];
            if (span < 1e-5f) {
                return;
            }
            float f = (prevY - RIM_Y) / span;
            float cx = prevX + (ballP[0] - prevX) * f;
            float cz = prevZ + (ballP[2] - prevZ) * f;
            float d = (float) Math.sqrt(cx * cx + cz * cz);
            if (!scoredThisShot && d < RIM_R - BALL_R * 0.55f) {
                scoredThisShot = true;
                score += shotPts;
                pushScore(score);
                pushResult(rimTouched
                        ? "RATTLED HOME +" + shotPts
                        : "SWISH! +" + shotPts);
            } else if (!scoredThisShot && d < RIM_R + BALL_R) {
                rimTouched = true;
                float nx = d > 1e-4f ? cx / d : 0f;
                float nz = d > 1e-4f ? cz / d : 1f;
                ballP[0] = nx * (RIM_R + BALL_R);
                ballP[2] = nz * (RIM_R + BALL_R);
                ballP[1] = RIM_Y + 0.01f;
                ballV[1] = Math.abs(ballV[1]) * 0.32f + 0.5f;
                ballV[0] = ballV[0] * 0.35f + nx * 1.5f;
                ballV[2] = ballV[2] * 0.35f + nz * 1.5f;
            }
        }
    }

    private void collideBoard() {
        if (ballP[2] - BALL_R < BOARD_FRONT_Z && ballV[2] < 0f
                && ballP[1] > BOARD_BOTTOM_Y && ballP[1] < BOARD_TOP_Y
                && Math.abs(ballP[0]) < BOARD_HALF_W) {
            ballP[2] = BOARD_FRONT_Z + BALL_R;
            ballV[2] = Math.abs(ballV[2]) * 0.52f;
            ballV[1] *= 0.9f;
            ballV[0] *= 0.9f;
        }
    }

    private void collideFloor() {
        if (ballP[1] < BALL_R && ballV[1] < 0f) {
            ballP[1] = BALL_R;
            ballV[1] = -ballV[1] * 0.55f;
            if (ballV[1] < 0.4f) {
                ballV[1] = 0f;
            }
            ballV[0] *= 0.80f;
            ballV[2] *= 0.80f;
            bounces++;
        }
    }

    private void resetBall() {
        ballP[0] = 0f;
        ballP[1] = HANDS_Y;
        ballP[2] = HANDS_Z;
        ballV[0] = 0f;
        ballV[1] = 0f;
        ballV[2] = 0f;
        prevX = 0f;
        prevY = HANDS_Y;
        prevZ = HANDS_Z;
        ballSpin = 0f;
        flightT = 0f;
        bounces = 0;
        scoredThisShot = false;
        rimTouched = false;
        phase = PHASE_IDLE;
        pushMeter(0f, false, false);
        pushResult("HOLD TO SHOOT - RELEASE IN THE GREEN");
    }

    // ----- HUD bridge (GL thread -> UI thread) -----
    private void pushResult(final String text) {
        main.post(new Runnable() {
            public void run() {
                if (hud != null) {
                    hud.onResult(text);
                }
            }
        });
    }

    private void pushScore(final int s) {
        main.post(new Runnable() {
            public void run() {
                if (hud != null) {
                    hud.onScore(s);
                }
            }
        });
    }

    private void pushMeter(final float fill, final boolean active, final boolean hot) {
        main.post(new Runnable() {
            public void run() {
                if (hud != null) {
                    hud.onMeter(fill, active, hot);
                }
            }
        });
    }

    // ----- GL lifecycle -----
    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.03f, 0.05f, 0.09f, 1.0f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);

        int vs = compileShader(GLES20.GL_VERTEX_SHADER, VS);
        int fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FS);
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, vs);
        GLES20.glAttachShader(program, fs);
        GLES20.glLinkProgram(program);
        int[] linked = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0);
        if (linked[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(program);
            throw new RuntimeException("ZEN shader link failed: " + log);
        }
        uMvp = GLES20.glGetUniformLocation(program, "uMvp");
        uModel = GLES20.glGetUniformLocation(program, "uModel");
        uColor = GLES20.glGetUniformLocation(program, "uColor");
        uLight = GLES20.glGetUniformLocation(program, "uLightDir");
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aNormal = GLES20.glGetAttribLocation(program, "aNormal");
        if (aPos >= 0) {
            GLES20.glEnableVertexAttribArray(aPos);
        }
        if (aNormal >= 0) {
            GLES20.glEnableVertexAttribArray(aNormal);
        }

        buildMeshes();
        lastNs = 0L;
        resetBall();
    }

    private int compileShader(int type, String src) {
        int sh = GLES20.glCreateShader(type);
        GLES20.glShaderSource(sh, src);
        GLES20.glCompileShader(sh);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(sh, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(sh);
            throw new RuntimeException("ZEN shader compile failed: " + log);
        }
        return sh;
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        float ratio = height > 0 ? (float) width / (float) height : 1.7f;
        Matrix.perspectiveM(projM, 0, 55f, ratio, 0.1f, 120f);
        Matrix.setLookAtM(viewM, 0,
                0f, 2.30f, 9.40f,
                0f, 2.55f, -0.30f,
                0f, 1f, 0f);
        Matrix.multiplyMM(vpM, 0, projM, 0, viewM, 0);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = lastNs == 0L ? 0.016f : (now - lastNs) * 1e-9f;
        lastNs = now;
        if (dt > 0.05f) {
            dt = 0.05f;
        }
        update(dt);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glUseProgram(program);
        GLES20.glUniform3f(uLight, 0.346f, 0.890f, 0.297f);
        drawScene();
    }

    private void drawScene() {
        drawMesh(floorMesh, 0.66f, 0.47f, 0.30f, 0f, 0f, 10f, 0f, 0f, 1f);
        drawMesh(lineMesh, 0.93f, 0.93f, 0.93f, 0f, 0f, 0f, 0f, 0f, 1f);
        drawMesh(legsMesh, 0.12f, 0.12f, 0.14f, 0f, 0f, PLAYER_Z, 0f, 0f, 1f);
        drawMesh(torsoMesh, 0.00f, 0.72f, 0.38f, 0f, 0f, PLAYER_Z, 0f, 0f, 1f);
        drawMesh(headMesh, 0.80f, 0.60f, 0.46f, 0f, 0f, PLAYER_Z, 0f, 0f, 1f);
        drawMesh(poleMesh, 0.42f, 0.44f, 0.48f, 0f, 1.99f, -0.78f, 0f, 0f, 1f);
        drawMesh(baseMesh, 0.35f, 0.37f, 0.40f, 0f, 0.06f, -0.78f, 0f, 0f, 1f);
        drawMesh(boardMesh, 0.92f, 0.93f, 0.95f, 0f, 3.45f, -0.42f, 0f, 0f, 1f);
        drawMesh(linkMesh, 0.75f, 0.38f, 0.10f, 0f, 3.02f, -0.19f, 0f, 0f, 1f);
        drawMesh(rimMesh, 0.85f, 0.36f, 0.10f, 0f, RIM_Y, 0f, 0f, 90f, 1f);
        drawMesh(netMesh, 0.90f, 0.92f, 0.95f, 0f, 2.74f, 0f, 0f, 90f, 1f);
        drawMesh(ballMesh, 0.93f, 0.45f, 0.12f,
                ballP[0], ballP[1], ballP[2], 0f, ballSpin, BALL_R);
    }

    private void drawMesh(Mesh m, float r, float g, float b,
                          float px, float py, float pz,
                          float ryDeg, float rxDeg, float scale) {
        if (m == null || m.buf == null) {
            return;
        }
        Matrix.setIdentityM(modelM, 0);
        Matrix.translateM(modelM, 0, px, py, pz);
        if (ryDeg != 0f) {
            Matrix.rotateM(modelM, 0, ryDeg, 0f, 1f, 0f);
        }
        if (rxDeg != 0f) {
            Matrix.rotateM(modelM, 0, rxDeg, 1f, 0f, 0f);
        }
        if (scale != 1f) {
            Matrix.scaleM(modelM, 0, scale, scale, scale);
        }
        Matrix.multiplyMM(mvpM, 0, vpM, 0, modelM, 0);
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvpM, 0);
        GLES20.glUniformMatrix4fv(uModel, 1, false, modelM, 0);
        GLES20.glUniform4f(uColor, r, g, b, 1f);
        m.buf.position(0);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 24, m.buf);
        m.buf.position(3);
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 24, m.buf);
        m.buf.position(0);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, m.verts);
    }

    private void buildMeshes() {
        floorMesh = meshFrom(ZenMeshLib.plane(16f, 30f));
        lineMesh = meshFrom(buildCourtLines());

        float[] legs = ZenMeshLib.offset(ZenMeshLib.box(0.17f, 0.80f, 0.17f),
                -0.12f, 0.40f, 0f);
        legs = ZenMeshLib.concat(legs,
                ZenMeshLib.offset(ZenMeshLib.box(0.17f, 0.80f, 0.17f), 0.12f, 0.40f, 0f));
        legsMesh = meshFrom(legs);
        torsoMesh = meshFrom(ZenMeshLib.offset(ZenMeshLib.box(0.44f, 0.64f, 0.26f),
                0f, 1.12f, 0f));
        headMesh = meshFrom(ZenMeshLib.offset(ZenMeshLib.sphere(0.145f, 10, 14),
                0f, 1.60f, 0f));
        boardMesh = meshFrom(ZenMeshLib.box(1.83f, 1.06f, 0.05f));
        poleMesh = meshFrom(ZenMeshLib.box(0.14f, 3.98f, 0.14f));
        baseMesh = meshFrom(ZenMeshLib.box(0.70f, 0.12f, 0.70f));
        linkMesh = meshFrom(ZenMeshLib.box(0.12f, 0.10f, 0.40f));
        rimMesh = meshFrom(ZenMeshLib.torus(0.22f, 0.021f, 40, 12));
        netMesh = meshFrom(ZenMeshLib.torus(0.16f, 0.013f, 28, 8));
        ballMesh = meshFrom(ZenMeshLib.sphere(1f, 14, 18));
    }

    private Mesh meshFrom(float[] data) {
        Mesh m = new Mesh();
        m.buf = ZenMeshLib.toBuffer(data);
        m.verts = data.length / 6;
        return m;
    }

    // ----- court markings (thin flat quads just above the floor) -----
    private float[] buildCourtLines() {
        ArrayList<Float> out = new ArrayList<Float>();
        float y = 0.03f;
        float lw = 0.06f;

        lineSeg(out, -7.62f, -1.6f, 7.62f, -1.6f, y, lw);   // baseline
        lineSeg(out, -7.62f, -1.6f, -7.62f, 24f, y, lw);    // sideline left
        lineSeg(out, 7.62f, -1.6f, 7.62f, 24f, y, lw);      // sideline right
        lineSeg(out, -2.44f, -1.6f, -2.44f, 4.20f, y, lw);  // key left
        lineSeg(out, 2.44f, -1.6f, 2.44f, 4.20f, y, lw);    // key right
        lineSeg(out, -2.44f, 4.20f, 2.44f, 4.20f, y, lw);   // free throw line
        lineSeg(out, -2.44f, -1.6f, 2.44f, -1.6f, y, lw);   // key baseline edge

        circle(out, 0f, 4.20f, 1.80f, y, lw, 26);           // free throw circle

        // three point arc, radius 6.75 around the rim
        double phi0 = -Math.PI / 2 * 0.96;
        double phi1 = Math.PI / 2 * 0.96;
        int steps = 44;
        float px = (float) (6.75 * Math.sin(phi0));
        float pz = (float) (6.75 * Math.cos(phi0));
        for (int k = 1; k <= steps; k++) {
            double phi = phi0 + (phi1 - phi0) * k / steps;
            float nx = (float) (6.75 * Math.sin(phi));
            float nz = (float) (6.75 * Math.cos(phi));
            lineSeg(out, px, pz, nx, nz, y, lw);
            px = nx;
            pz = nz;
        }

        float[] arr = new float[out.size()];
        for (int i = 0; i < arr.length; i++) {
            arr[i] = out.get(i);
        }
        return arr;
    }

    private void lineSeg(ArrayList<Float> out,
                         float x1, float z1, float x2, float z2,
                         float y, float w) {
        float dx = x2 - x1;
        float dz = z2 - z1;
        float len = (float) Math.sqrt(dx * dx + dz * dz);
        if (len < 1e-5f) {
            return;
        }
        float ox = -dz / len * w * 0.5f;
        float oz = dx / len * w * 0.5f;
        float[] p = new float[]{
                x1 + ox, y, z1 + oz, 0f, 1f, 0f,
                x1 - ox, y, z1 - oz, 0f, 1f, 0f,
                x2 - ox, y, z2 - oz, 0f, 1f, 0f,
                x1 + ox, y, z1 + oz, 0f, 1f, 0f,
                x2 - ox, y, z2 - oz, 0f, 1f, 0f,
                x2 + ox, y, z2 + oz, 0f, 1f, 0f,
        };
        for (int i = 0; i < p.length; i++) {
            out.add(p[i]);
        }
    }

    private void circle(ArrayList<Float> out,
                        float cx, float cz, float r,
                        float y, float w, int steps) {
        float px = cx + r;
        float pz = cz;
        for (int k = 1; k <= steps; k++) {
            double a = 2.0 * Math.PI * k / steps;
            float nx = cx + r * (float) Math.cos(a);
            float nz = cz + r * (float) Math.sin(a);
            lineSeg(out, px, pz, nx, nz, y, w);
            px = nx;
            pz = nz;
        }
    }
}
