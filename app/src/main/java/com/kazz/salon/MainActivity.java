package com.kazz.salon;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;

public class MainActivity extends Activity {
    GameView gv;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        gv = new GameView(this);
        setContentView(gv);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (gv != null) gv.release();
    }

    @Override
    public void onBackPressed() {
        if (gv == null || !gv.back()) super.onBackPressed();
    }

    static class Snd {
        static final int RATE = 22050;
        AudioTrack t;

        Snd(float f0, float f1, float dur, float vol, float noise) {
            try {
                int n = (int) (RATE * dur);
                short[] d = new short[n];
                Random r = new Random();
                double ph = 0;
                for (int i = 0; i < n; i++) {
                    float k = i / (float) n;
                    float f = f0 + (f1 - f0) * k;
                    ph += 2 * Math.PI * f / RATE;
                    double s = Math.sin(ph) * (1 - noise) + (r.nextFloat() * 2 - 1) * noise;
                    double env = (1 - k) * Math.min(1f, i / 200f);
                    d[i] = (short) (s * env * vol * 32000);
                }
                t = new AudioTrack(AudioManager.STREAM_MUSIC, RATE,
                        AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                        n * 2, AudioTrack.MODE_STATIC);
                t.write(d, 0, n);
            } catch (Exception e) { t = null; }
        }

        void play() {
            try {
                if (t == null) return;
                t.stop();
                t.reloadStaticData();
                t.play();
            } catch (Exception e) { }
        }

        void release() {
            try { if (t != null) t.release(); } catch (Exception e) { }
        }
    }

    static class Part {
        float x, y, vx, vy, life, max, size;
        int type, color;
    }

    static class Spot {
        float nx, ny, r;
        boolean alive = true;
        Spot(float a, float b, float c) { nx = a; ny = b; r = c; }
    }

    static class Dot {
        float x, y, r;
        int col;
        Dot(float a, float b, float c, int d) { x = a; y = b; r = c; col = d; }
    }

    static class Btn {
        float x, y, w, h;
        int id;
    }

    static class GameView extends View {
        static final int PH_INTRO = 0, PH_TITLE = 1, PH_SALON = 2;
        static final int[][] COLORS = {
                {0, 0xFFFF9EB5, 0xFFFF6B81, 0xFFFFA07A, 0xFFE66767, 0xFFD291BC},
                {0, 0xFF9B5DE5, 0xFF00BBF9, 0xFFF15BB5, 0xFF00D4B1, 0xFFFFD60A},
                {0, 0xFFE63946, 0xFFFF6B9D, 0xFFC9184A, 0xFFFF8FAB, 0xFF9D0208},
                null,
                {0xFF1B1210, 0xFF5B3A29, 0xFFE0B65A, 0xFFB3412B, 0xFFEC6FA8, 0xFF8E5BD6, 0xFF3E8EDE},
                null,
                {0xFFEC407A, 0xFF7E57C2, 0xFF26A69A, 0xFF42A5F5, 0xFFFF7043, 0xFFFFC107},
                {0, 0xFFFFFFFF, 0xFFFF80AB, 0xFF80D8FF, 0xFFB388FF, 0xFFFFD54F, 0xFF69F0AE}};
        static final String[][] LABELS = {null, null, null, {"TANPA", "LENTIK"}, null,
                {"TIDAK", "PITA", "BUNGA", "MAHKOTA", "KACAMATA", "TOPI", "KALUNG"}, null, null};
        static final String[] CAT_NAME = {"BLUSH", "MATA", "BIBIR", "BULU MATA", "RAMBUT", "AKSESORI", "BAJU", "BEDAK"};
        static final String[] BANG_NAME = {"Belah tengah", "Poni lurus", "Poni samping", "Jambul"};
        static final int[] OUT_TYPE = {1, 0, 2, 3, 4, 1};
        static final int[] SKINS = {0xFFFFDBB4, 0xFFF1C27D, 0xFFE0AC69, 0xFFC68642, 0xFF9C6B3F};
        static final int[] HAIRS = {0xFF1B1210, 0xFF5B3A29, 0xFFE0B65A, 0xFFB3412B};
        static final int[] PET = {0xFFFF80AB, 0xFFFFA6C9, 0xFFFFCCE0, 0xFFFFB38A, 0xFFFFE082};
        static final int INK = 0xFF7A2C4A;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();
        RectF rf = new RectF();
        Random rnd = new Random();
        Btn[] pool = new Btn[80];
        int nb;
        Snd sClick, sFoam, sWater, sSnip, sSpark, sWin, sBuzz, sPuff;
        ArrayList<float[]> foam = new ArrayList<>();
        ArrayList<Part> parts = new ArrayList<>();
        ArrayList<Spot> dirt = new ArrayList<>();
        ArrayList<Spot> beard = new ArrayList<>();
        ArrayList<Dot> powder = new ArrayList<>();
        float[][] petals = new float[42][8];

        float W, H, u, cx, headCy, rx, ry, tabsH, panelTop;
        float hairMin, hairMaxGirl, hairMaxBoy, hairMax, hairBottom;
        float t, intro, toastT, tcx, tcy, sparkT, lookX, lookY, blinkT = 2f, reactT, snipT;
        int phase, stage, tool, cutTool, cat, gender, skin, hairCol, origHair, clothType, clothCol;
        int bangs, blush, shadow, lip, lashes, accMask, powderCol, mood, reactMood;
        boolean touching, washedDone, inited, bangsChanged, hasBeard, blink;
        String toastMsg = "";
        long last, lastSnd;

        GameView(Context c) {
            super(c);
            sClick = new Snd(500, 560, 0.05f, 0.3f, 0f);
            sFoam = new Snd(700, 900, 0.06f, 0.2f, 0.6f);
            sWater = new Snd(300, 200, 0.12f, 0.25f, 0.9f);
            sSnip = new Snd(1400, 900, 0.07f, 0.35f, 0.5f);
            sSpark = new Snd(800, 1700, 0.18f, 0.3f, 0f);
            sWin = new Snd(500, 1300, 0.4f, 0.4f, 0f);
            sBuzz = new Snd(130, 170, 0.12f, 0.25f, 0.55f);
            sPuff = new Snd(900, 300, 0.1f, 0.2f, 0.8f);
            phase = PH_INTRO;
        }

        void release() {
            sClick.release(); sFoam.release(); sWater.release(); sSnip.release();
            sSpark.release(); sWin.release(); sBuzz.release(); sPuff.release();
        }

        float rr(float a, float b) { return a + rnd.nextFloat() * (b - a); }

        static int mix(int a, int b, float f) {
            int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
            int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
            int r = (int) (ar + (br - ar) * f);
            int g = (int) (ag + (bg - ag) * f);
            int bl = (int) (ab + (bb - ab) * f);
            return 0xFF000000 | (r << 16) | (g << 8) | bl;
        }

        void toast(String s) { toastMsg = s; toastT = 1.8f; }

        boolean back() {
            if (phase == PH_SALON) { phase = PH_TITLE; return true; }
            return false;
        }

        int fixType(int ty) { return (gender == 1 && ty == 1) ? 0 : ty; }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            W = w; H = h;
            u = Math.min(W / 10f, H / 22f);
            cx = W / 2f;
            tabsH = 2.0f * u;
            panelTop = H - 8.2f * u;
            headCy = tabsH + (panelTop - tabsH) * 0.42f;
            rx = 2.0f * u; ry = 2.4f * u;
            hairMin = headCy + ry * 0.72f;
            hairMaxGirl = headCy + ry + 3.3f * u;
            hairMaxBoy = headCy + ry * 1.05f;
            initPetals();
            if (!inited) { newCustomer(); inited = true; }
        }

        void newCustomer() {
            gender = rnd.nextInt(2);
            skin = SKINS[rnd.nextInt(SKINS.length)];
            hairCol = HAIRS[rnd.nextInt(HAIRS.length)];
            origHair = hairCol;
            int o = rnd.nextInt(6);
            clothCol = COLORS[6][o];
            clothType = fixType(OUT_TYPE[o]);
            hairMax = gender == 1 ? hairMaxBoy : hairMaxGirl;
            hairBottom = hairMax;
            bangs = gender == 1 ? 3 : 0;
            blush = 0; shadow = 0; lip = 0; lashes = 0; accMask = 0; powderCol = 0xFFFFFFFF;
            washedDone = false; bangsChanged = false;
            foam.clear(); parts.clear(); powder.clear();
            makeDirt();
            makeBeard();
            stage = 0; tool = 0; cutTool = 0; cat = 0; mood = 0; reactT = 0f;
        }

        void makeDirt() {
            dirt.clear();
            for (int i = 0; i < 14; i++) dirt.add(new Spot(rr(-0.4f, 0.4f), rr(-1.1f, -0.78f), rr(0.13f, 0.2f)));
            for (int i = 0; i < 8; i++) {
                float s = rnd.nextBoolean() ? 1f : -1f;
                dirt.add(new Spot(s * rr(0.5f, 0.8f), rr(-0.9f, -0.75f), rr(0.13f, 0.2f)));
            }
            for (int i = 0; i < 14; i++) {
                float s = rnd.nextBoolean() ? 1f : -1f;
                dirt.add(new Spot(s * rr(1.05f, 1.17f), rr(-0.2f, 0.9f), rr(0.12f, 0.18f)));
            }
            for (int i = 0; i < 14; i++) {
                float s = rnd.nextBoolean() ? 1f : -1f;
                dirt.add(new Spot(s * rr(0.72f, 1.15f), rr(1.05f, 2.25f), rr(0.13f, 0.2f)));
            }
        }

        void makeBeard() {
            beard.clear();
            hasBeard = false;
            if (gender != 1 || rnd.nextInt(5) == 0) return;
            hasBeard = true;
            int tries = 0;
            while (beard.size() < 70 && tries < 800) {
                tries++;
                float nx = rr(-0.85f, 0.85f), ny = rr(0.28f, 0.98f);
                if (nx * nx + ny * ny > 0.86f) continue;
                if (Math.abs(nx) < 0.22f && ny > 0.58f && ny < 0.76f) continue;
                if (ny < 0.5f && Math.abs(nx) > 0.38f) continue;
                if (ny < 0.55f && Math.abs(nx) < 0.2f) continue;
                beard.add(new Spot(nx, ny, 0.06f));
            }
        }

        int beardAlive() {
            int n = 0;
            for (int i = 0; i < beard.size(); i++) if (beard.get(i).alive) n++;
            return n;
        }

        int[] dirtCounts() {
            int a = 0, tt = 0;
            for (int i = 0; i < dirt.size(); i++) {
                Spot s = dirt.get(i);
                float y = headCy + s.ny * ry;
                if (y < hairBottom - 0.15f * u) {
                    tt++;
                    if (s.alive) a++;
                }
            }
            return new int[]{a, tt};
        }

        boolean cutStar() {
            return hairBottom < hairMax - 0.3f * u || bangsChanged || (hasBeard && beardAlive() == 0);
        }

        boolean makeStar() {
            return blush != 0 || shadow != 0 || lip != 0 || lashes != 0 || accMask != 0
                    || hairCol != origHair || powder.size() > 0;
        }

        int stars() {
            int s = 0;
            if (washedDone) s++;
            if (cutStar()) s++;
            if (makeStar()) s++;
            return s;
        }

        boolean inHair(float x, float y) {
            if (y > hairBottom || y < headCy - ry * 1.25f) return false;
            if (Math.abs(x - cx) > rx * 1.3f) return false;
            float fx = (x - cx) / rx, fy = (y - headCy) / ry;
            if (fx * fx + fy * fy < 0.92f && y > headCy - ry * 0.5f) return false;
            if (y > headCy + ry * 0.9f && Math.abs(x - cx) < rx * 0.55f) return false;
            return true;
        }

        void checkWashed() {
            int[] d = dirtCounts();
            if (!washedDone && d[0] == 0 && foam.isEmpty()) {
                washedDone = true;
                sparkle(cx, headCy, 14);
                sWin.play();
                toast("Rambut bersih dan wangi!");
                reactMood = 4; reactT = 1.2f;
            }
        }

        // ---------- partikel ----------
        void sparkle(float x, float y, int n) {
            for (int i = 0; i < n; i++) {
                if (parts.size() > 300) return;
                Part q = new Part();
                q.type = 2;
                q.x = x + rr(-1.2f, 1.2f) * u;
                q.y = y + rr(-1.2f, 1.2f) * u;
                q.vx = rr(-0.5f, 0.5f) * u;
                q.vy = rr(-1.5f, -0.3f) * u;
                q.max = rr(0.6f, 1.2f);
                q.life = q.max;
                q.size = rr(0.2f, 0.45f) * u;
                q.color = rnd.nextBoolean() ? 0xFFFFC107 : 0xFFFF80AB;
                parts.add(q);
            }
        }

        void drop(float x, float y) {
            Part q = new Part();
            q.type = 0;
            q.x = x + rr(-0.6f, 0.6f) * u;
            q.y = y;
            q.vx = rr(-0.5f, 0.5f) * u;
            q.vy = rr(2f, 5f) * u;
            q.max = 0.9f; q.life = 0.9f;
            q.size = 0.1f * u;
            q.color = 0xFF64B5F6;
            parts.add(q);
        }

        void clip(float x, float y, int col) {
            Part q = new Part();
            q.type = 1;
            q.x = x; q.y = y;
            q.vx = rr(-1f, 1f) * u;
            q.vy = rr(-1f, 1f) * u;
            q.max = 1.2f; q.life = 1.2f;
            q.color = col;
            parts.add(q);
        }

        void puff(float x, float y) {
            Part q = new Part();
            q.type = 3;
            q.x = x + rr(-0.5f, 0.5f) * u;
            q.y = y + rr(-0.5f, 0.5f) * u;
            q.vx = rr(-0.6f, 0.6f) * u;
            q.vy = rr(-0.6f, 0.2f) * u;
            q.max = 0.6f; q.life = 0.6f;
            q.size = 0.3f * u;
            q.color = powderCol;
            parts.add(q);
        }

        void updateParts(float dt) {
            for (Iterator<Part> it = parts.iterator(); it.hasNext(); ) {
                Part q = it.next();
                q.life -= dt;
                if (q.life <= 0 || q.y > H + u) { it.remove(); continue; }
                if (q.type == 0 || q.type == 1) q.vy += u * 14f * dt;
                q.x += q.vx * dt;
                q.y += q.vy * dt;
            }
        }

        void initPetals() {
            for (int i = 0; i < petals.length; i++) {
                float[] q = petals[i];
                q[0] = rnd.nextFloat() * W;
                q[1] = rr(-0.9f, 0.1f) * H;
                q[2] = rr(0.1f, 0.2f) * H;
                q[3] = rnd.nextFloat() * 6.28f;
                q[4] = rr(0.28f, 0.55f) * u;
                q[5] = rnd.nextFloat() * 360f;
                q[6] = rr(-90f, 90f);
                q[7] = rnd.nextInt(5);
            }
        }

        void updatePetals(float dt) {
            for (int i = 0; i < petals.length; i++) {
                float[] q = petals[i];
                q[1] += q[2] * dt;
                q[5] += q[6] * dt;
                if (q[1] > H + u) {
                    q[1] = -u * rr(0.5f, 3f);
                    q[0] = rnd.nextFloat() * W;
                }
            }
        }

        void drawPetals(Canvas c, int al) {
            for (int i = 0; i < petals.length; i++) {
                float[] q = petals[i];
                if (q[1] < -u || q[1] > H + u) continue;
                float x = q[0] + (float) Math.sin(t * 1.6f + q[3]) * 0.7f * u;
                float s = q[4];
                int col = PET[(int) q[7]];
                p.setStyle(Paint.Style.FILL);
                if (i % 2 == 0) {
                    c.save();
                    c.translate(x, q[1]);
                    c.rotate(q[5]);
                    p.setColor(col);
                    p.setAlpha(al);
                    rf.set(-s * 0.5f, -s * 0.9f, s * 0.5f, s * 0.9f);
                    c.drawOval(rf, p);
                    p.setColor(0xFFFFFFFF);
                    p.setAlpha(al / 2);
                    rf.set(-s * 0.15f, -s * 0.7f, s * 0.15f, s * 0.4f);
                    c.drawOval(rf, p);
                    c.restore();
                } else {
                    for (int k = 0; k < 5; k++) {
                        double a = k * Math.PI * 2.0 / 5.0 + q[5] * Math.PI / 180.0;
                        p.setColor(col);
                        p.setAlpha(al);
                        c.drawCircle(x + (float) Math.cos(a) * s * 0.55f, q[1] + (float) Math.sin(a) * s * 0.55f, s * 0.42f, p);
                    }
                    p.setColor(0xFFFFD54F);
                    p.setAlpha(al);
                    c.drawCircle(x, q[1], s * 0.32f, p);
                }
            }
            p.setAlpha(255);
        }

        // ---------- sentuhan ----------
        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            float x = e.getX(), y = e.getY();
            if (a == MotionEvent.ACTION_DOWN) {
                touching = false;
                if (phase == PH_INTRO) {
                    if (intro > 1f) phase = PH_TITLE;
                    return true;
                }
                if (hitBtn(x, y)) return true;
                if (phase == PH_SALON && y > tabsH && y < panelTop
                        && (stage == 0 || stage == 1 || (stage == 2 && cat == 7))) {
                    touching = true;
                    tcx = x; tcy = y;
                    work(x, y);
                }
            } else if (a == MotionEvent.ACTION_MOVE) {
                if (touching) {
                    float dxm = x - tcx, dym = y - tcy;
                    float d = (float) Math.sqrt(dxm * dxm + dym * dym);
                    int n = Math.max(1, (int) (d / (0.7f * u)));
                    for (int i = 1; i <= n; i++) work(tcx + dxm * i / n, tcy + dym * i / n);
                    tcx = x; tcy = y;
                }
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                touching = false;
            }
            return true;
        }

        boolean hitBtn(float x, float y) {
            for (int i = nb - 1; i >= 0; i--) {
                Btn b = pool[i];
                if (x >= b.x && x <= b.x + b.w && y >= b.y && y <= b.y + b.h) {
                    sClick.play();
                    onButton(b.id);
                    return true;
                }
            }
            return false;
        }

        void onButton(int id) {
            if (id >= 200 && id < 300) { applyPal(id - 200); return; }
            if (id >= 100 && id < 110) { cat = id - 100; return; }
            if (id >= 10 && id < 14) { stage = id - 10; return; }
            switch (id) {
                case 1: phase = PH_SALON; stage = 0; break;
                case 40: tool = 0; break;
                case 41: tool = 1; break;
                case 44: cutTool = 0; break;
                case 45: cutTool = 1; break;
                case 50: if (stage < 3) stage++; break;
                case 60:
                    bangs = (bangs + 1) % 4;
                    bangsChanged = true;
                    sparkle(cx, headCy - ry, 4);
                    sSnip.play();
                    break;
                case 61:
                    hairBottom = hairMax;
                    toast("Rambut dipanjangkan lagi");
                    break;
                case 70:
                    newCustomer();
                    toast("Pelanggan baru datang!");
                    break;
                case 71: stage = 0; break;
                default: break;
            }
        }

        void toggleAcc(int i) {
            if (i == 0) { accMask = 0; return; }
            int bit = 1 << (i - 1);
            accMask ^= bit;
            if ((accMask & bit) != 0) {
                if (bit == 4) accMask &= ~16;
                if (bit == 16) accMask &= ~4;
            }
        }

        void applyPal(int i) {
            switch (cat) {
                case 0: blush = COLORS[0][i]; break;
                case 1: shadow = COLORS[1][i]; break;
                case 2: lip = COLORS[2][i]; break;
                case 3: lashes = i; break;
                case 4: hairCol = COLORS[4][i]; break;
                case 5: toggleAcc(i); break;
                case 6:
                    clothCol = COLORS[6][i];clothType = fixType(OUT_TYPE[i]);
                    break;
                default:
                    if (COLORS[7][i] == 0) {
                        powder.clear();
                        toast("Bedak dibersihkan");
                    } else {
                        powderCol = COLORS[7][i];
                        toast("Gosok rambutnya pakai bedak!");
                    }
                    break;
            }
            sSpark.play();
            sparkle(cx, headCy, 6);
            reactMood = 4; reactT = 0.9f;
        }

        boolean palSelected(int i) {
            switch (cat) {
                case 0: return blush == COLORS[0][i];
                case 1: return shadow == COLORS[1][i];
                case 2: return lip == COLORS[2][i];
                case 3: return lashes == i;
                case 4: return hairCol == COLORS[4][i];
                case 5: return i == 0 ? accMask == 0 : (accMask & (1 << (i - 1))) != 0;
                case 6: return clothCol == COLORS[6][i];
                default: return powderCol == COLORS[7][i];
            }
        }

        void work(float x, float y) {
            if (y < tabsH || y > panelTop) return;
            long now = System.currentTimeMillis();
            if (stage == 0) {
                if (!inHair(x, y)) return;
                if (tool == 0) {
                    float rad = 1.3f * u;
                    for (int i = 0; i < dirt.size(); i++) {
                        Spot s = dirt.get(i);
                        if (!s.alive) continue;
                        float sx = cx + s.nx * rx, sy = headCy + s.ny * ry;
                        if (sy > hairBottom - 0.15f * u) continue;
                        float dx = sx - x, dy = sy - y;
                        if (dx * dx + dy * dy < rad * rad) s.alive = false;
                    }
                    for (int i = 0; i < 2; i++) {
                        if (foam.size() < 180) {
                            foam.add(new float[]{x + rr(-0.7f, 0.7f) * u, y + rr(-0.7f, 0.7f) * u, rr(0.25f, 0.5f) * u});
                        }
                    }
                    if (now - lastSnd > 170) { sFoam.play(); lastSnd = now; }
                } else {
                    float rad = 1.4f * u;
                    for (Iterator<float[]> it = foam.iterator(); it.hasNext(); ) {
                        float[] f = it.next();
                        float dx = f[0] - x, dy = f[1] - y;
                        if (dx * dx + dy * dy < rad * rad) it.remove();
                    }
                    for (int i = 0; i < 3; i++) {
                        if (parts.size() < 300) drop(x, y - 0.2f * u);
                    }
                    if (now - lastSnd > 150) { sWater.play(); lastSnd = now; }
                }
                checkWashed();
            } else if (stage == 1) {
                float dxa = Math.abs(x - cx);
                float minDx = cutTool == 0 ? rx * 0.55f : rx * 0.85f;
                if (dxa > minDx && dxa < rx * 1.5f && y > headCy + ry * 0.3f && y < hairBottom) {
                    float newB = Math.max(hairMin, y);
                    if (newB < hairBottom - 0.05f * u) {
                        for (int i = 0; i < 10; i++) {
                            if (parts.size() < 300) clip(cx + rr(-1.2f, 1.2f) * rx, newB, hairCol);
                        }
                        hairBottom = newB;
                        for (Iterator<float[]> it = foam.iterator(); it.hasNext(); ) {
                            float[] f = it.next();
                            if (f[1] > hairBottom) it.remove();
                        }
                        if (now - lastSnd > 110) {
                            (cutTool == 0 ? sSnip : sBuzz).play();
                            lastSnd = now;
                        }
                    }
                }
                if (cutTool == 1 && hasBeard) {
                    boolean any = false;
                    float rad = 0.9f * u;
                    for (int i = 0; i < beard.size(); i++) {
                        Spot s = beard.get(i);
                        if (!s.alive) continue;
                        float sx = cx + s.nx * rx, sy = headCy + s.ny * ry;
                        float dx = sx - x, dy = sy - y;
                        if (dx * dx + dy * dy < rad * rad) { s.alive = false; any = true; }
                    }
                    if (any) {
                        if (parts.size() < 300) clip(x, y, 0xFF3A2A1E);
                        if (now - lastSnd > 110) { sBuzz.play(); lastSnd = now; }
                        if (beardAlive() == 0) {
                            sparkle(cx, headCy + ry * 0.6f, 10);
                            sWin.play();
                            toast("Jenggot sudah bersih!");
                            reactMood = 4; reactT = 1.2f;
                        }
                    }
                }
            } else if (stage == 2 && cat == 7) {
                if (inHair(x, y)) {
                    for (int i = 0; i < 3; i++) {
                        float dx = x + rr(-0.8f, 0.8f) * u, dy = y + rr(-0.8f, 0.8f) * u;
                        if (powder.size() < 500 && inHair(dx, dy)) {
                            powder.add(new Dot(dx, dy, rr(0.07f, 0.18f) * u, powderCol));
                        }
                    }
                    if (parts.size() < 300) puff(x, y);
                    if (now - lastSnd > 140) { sPuff.play(); lastSnd = now; }
                }
            }
        }

        // ---------- gambar dasar ----------
        void txt(Canvas c, String s, float x, float y, float size, int col, Paint.Align al, boolean bold) {
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(size);
            p.setColor(col);
            p.setTextAlign(al);
            p.setFakeBoldText(bold);
            c.drawText(s, x, y, p);
            p.setFakeBoldText(false);
        }

        void reg(int id, float x, float y, float w, float h) {
            Btn b = pool[nb];
            if (b == null) { b = new Btn(); pool[nb] = b; }
            nb++;
            b.x = x; b.y = y; b.w = w; b.h = h; b.id = id;
        }

        void btn(Canvas c, String label, int id, float x, float y, float w, float h, int fill, boolean sel) {
            reg(id, x, y, w, h);
            rf.set(x, y, x + w, y + h);
            p.setStyle(Paint.Style.FILL);
            p.setColor(fill);
            c.drawRoundRect(rf, h * 0.3f, h * 0.3f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(sel ? u * 0.12f : u * 0.04f);
            p.setColor(sel ? INK : 0x66FFFFFF);
            c.drawRoundRect(rf, h * 0.3f, h * 0.3f, p);
            float sz = h * 0.42f;
            p.setTextSize(sz);
            p.setFakeBoldText(true);
            float tw = p.measureText(label);
            p.setFakeBoldText(false);
            if (tw > w * 0.88f) sz = sz * w * 0.88f / tw;
            txt(c, label, x + w / 2f, y + h / 2f + sz * 0.36f, sz, 0xFFFFFFFF, Paint.Align.CENTER, true);
        }

        void starShape(Canvas c, float sx, float sy, float r, float inner, int col, float ang) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            path.reset();
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4.0 + ang;
                float rad = (i % 2 == 0) ? r : r * inner;
                float x = sx + (float) Math.cos(a) * rad;
                float y = sy + (float) Math.sin(a) * rad;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            c.drawPath(path, p);
        }

        void star5(Canvas c, float sx, float sy, float r, int col) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(col);
            path.reset();
            for (int i = 0; i < 10; i++) {
                double a = -Math.PI / 2.0 + i * Math.PI / 5.0;
                float rad = (i % 2 == 0) ? r : r * 0.45f;
                float x = sx + (float) Math.cos(a) * rad;
                float y = sy + (float) Math.sin(a) * rad;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            c.drawPath(path, p);
        }

        void drawWall(Canvas c) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFE0EB);
            c.drawRect(0, 0, W, H, p);
            p.setColor(0xFFFFCFE0);
            for (int i = 0; i < 12; i++) {
                for (int j = 0; j < 6; j++) {
                    float xx = (j * 2f + (i % 2)) * u + 0.8f * u;
                    float yy = i * u * 2f + u;
                    c.drawCircle(xx, yy, 0.18f * u, p);
                }
            }
            rf.set(u * 0.5f, tabsH + 0.2f * u, W - u * 0.5f, panelTop + 0.5f * u);
            p.setColor(0xFFFFF8FB);
            c.drawRoundRect(rf, u * 1.2f, u * 1.2f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * 0.18f);
            p.setColor(0xFFE8A9C0);
            c.drawRoundRect(rf, u * 1.2f, u * 1.2f, p);
            p.setStyle(Paint.Style.FILL);
        }

        void drawPanel(Canvas c) {
            rf.set(0, panelTop, W, H + u);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            c.drawRoundRect(rf, u * 0.8f, u * 0.8f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * 0.1f);
            p.setColor(0xFFFFB3CC);
            c.drawRoundRect(rf, u * 0.8f, u * 0.8f, p);
            p.setStyle(Paint.Style.FILL);
        }

        float capTop(float x) {
            float f = Math.min(0.98f, Math.abs((x - cx) / (rx * 1.22f)));
            return headCy - ry * 0.25f - ry * 0.95f * (float) Math.sqrt(1f - f * f);
        }

        void capPath() {
            path.reset();
            rf.set(cx - rx * 1.22f, headCy - ry * 1.2f, cx + rx * 1.22f, headCy + ry * 0.7f);
            path.arcTo(rf, 180, 180);
            path.lineTo(cx + rx * 1.22f, headCy + ry * 0.1f);
            path.lineTo(cx + rx * 0.98f, headCy + ry * 0.1f);
            if (bangs == 0) {
                path.quadTo(cx + rx * 0.98f, headCy - ry * 0.85f, cx, headCy - ry * 0.68f);
                path.quadTo(cx - rx * 0.98f, headCy - ry * 0.85f, cx - rx * 0.98f, headCy + ry * 0.1f);
            } else if (bangs == 1 || bangs == 3) {
                float fy = bangs == 1 ? 0.34f : 0.52f;
                path.lineTo(cx + rx * 0.98f, headCy - ry * fy);
                path.quadTo(cx, headCy - ry * (fy - 0.1f), cx - rx * 0.98f, headCy - ry * fy);
                path.lineTo(cx - rx * 0.98f, headCy + ry * 0.1f);
            } else {
                path.quadTo(cx + rx * 0.98f, headCy - ry * 0.8f, cx + rx * 0.3f, headCy - ry * 0.75f);
                path.quadTo(cx - rx * 0.5f, headCy - ry * 0.55f, cx - rx * 0.98f, headCy);
                path.lineTo(cx - rx * 0.98f, headCy + ry * 0.1f);
            }
            path.lineTo(cx - rx * 1.22f, headCy + ry * 0.1f);
            path.close();
        }

        // ---------- baju ----------
        void clothFront(Canvas c, float cy0, int skinSh) {
            int c1 = clothCol;
            int c2 = mix(clothCol, 0xFFFFFFFF, 0.45f);
            int c3 = mix(clothCol, 0xFF000000, 0.25f);
            float bot = panelTop + 2f * u;
            p.setStyle(Paint.Style.FILL);
            if (clothType == 1) {
                p.setColor(skinSh);
                rf.set(cx - 3.6f * u, cy0 - 0.1f * u, cx + 3.6f * u, cy0 + 2.2f * u);
                c.drawRoundRect(rf, 1.2f * u, 1.2f * u, p);
                p.setColor(c1);
                rf.set(cx - 3.4f * u, cy0 + 1.0f * u, cx + 3.4f * u, bot);
                c.drawRoundRect(rf, 0.9f * u, 0.9f * u, p);
                p.setColor(c2);
                c.drawRect(cx - 3.4f * u, cy0 + 1.0f * u, cx + 3.4f * u, cy0 + 1.25f * u, p);
                p.setColor(c1);
                c.drawRect(cx - 2.2f * u, cy0 - 0.2f * u, cx - 1.6f * u, cy0 + 1.2f * u, p);
                c.drawRect(cx + 1.6f * u, cy0 - 0.2f * u, cx + 2.2f * u, cy0 + 1.2f * u, p);
                p.setColor(c3);
                float by = cy0 + 2.0f * u;
                path.reset();
                path.moveTo(cx, by);
                path.lineTo(cx - 0.8f * u, by - 0.45f * u);
                path.lineTo(cx - 0.8f * u, by + 0.45f * u);
                path.close();
                c.drawPath(path, p);
                path.reset();
                path.moveTo(cx, by);
                path.lineTo(cx + 0.8f * u, by - 0.45f * u);
                path.lineTo(cx + 0.8f * u, by + 0.45f * u);
                path.close();
                c.drawPath(path, p);
                c.drawCircle(cx, by, 0.22f * u, p);
            } else if (clothType == 2) {
                p.setColor(c1);
                rf.set(cx - 3.7f * u, cy0, cx + 3.7f * u, bot);
                c.drawRoundRect(rf, 1.4f * u, 1.4f * u, p);
                p.setColor(skinSh);
                path.reset();
                path.moveTo(cx - 0.9f * u, cy0 - 0.25f * u);
                path.lineTo(cx + 0.9f * u, cy0 - 0.25f * u);
                path.lineTo(cx, cy0 + 1.2f * u);
                path.close();
                c.drawPath(path, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.08f * u);
                p.setColor(c2);
                c.drawLine(cx - 0.35f * u, cy0 + 0.7f * u, cx - 0.45f * u, cy0 + 2.0f * u, p);
                c.drawLine(cx + 0.35f * u, cy0 + 0.7f * u, cx + 0.45f * u, cy0 + 2.0f * u, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(c3);
                rf.set(cx - 1.8f * u, cy0 + 2.3f * u, cx + 1.8f * u, cy0 + 3.5f * u);
                c.drawRoundRect(rf, 0.3f * u, 0.3f * u, p);
            } else if (clothType == 3) {
                p.setColor(c1);
                rf.set(cx - 3.7f * u, cy0, cx + 3.7f * u, bot);
                c.drawRoundRect(rf, 1.4f * u, 1.4f * u, p);
                p.setColor(skinSh);
                path.reset();
                path.moveTo(cx - 0.9f * u, cy0 - 0.3f * u);
                path.lineTo(cx + 0.9f * u, cy0 - 0.3f * u);
                path.lineTo(cx, cy0 + 1.3f * u);
                path.close();
                c.drawPath(path, p);
                p.setColor(0xFFFFFFFF);
                path.reset();
                path.moveTo(cx - 1.7f * u, cy0 - 0.1f * u);
                path.lineTo(cx - 0.85f * u, cy0 - 0.35f * u);
                path.lineTo(cx - 0.05f * u, cy0 + 1.35f * u);
                path.close();
                c.drawPath(path, p);
                path.reset();
                path.moveTo(cx + 1.7f * u, cy0 - 0.1f * u);
                path.lineTo(cx + 0.85f * u, cy0 - 0.35f * u);
                path.lineTo(cx + 0.05f * u, cy0 + 1.35f * u);
                path.close();
                c.drawPath(path, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.05f * u);
                p.setColor(c3);
                c.drawLine(cx, cy0 + 1.35f * u, cx, bot, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFFFFF);
                for (int i = 0; i < 3; i++) c.drawCircle(cx + 0.25f * u, cy0 + (2.0f + i * 0.7f) * u, 0.09f * u, p);
            } else if (clothType == 4) {
                p.setColor(c1);
                rf.set(cx - 3.7f * u, cy0, cx + 3.7f * u, bot);
                c.drawRoundRect(rf, 1.4f * u, 1.4f * u, p);
                p.setColor(c2);
                for (int i = 0; i < 3; i++) {
                    c.drawRect(cx - 3.6f * u, cy0 + (1.2f + i * 1.0f) * u, cx + 3.6f * u, cy0 + (1.6f + i * 1.0f) * u, p);
                }
                p.setColor(skinSh);
                rf.set(cx - 0.9f * u, cy0 - 0.5f * u, cx + 0.9f * u, cy0 + 0.8f * u);
                c.drawOval(rf, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.18f * u);
                p.setColor(c3);
                c.drawArc(rf, 0, 180, false, p);
                p.setStyle(Paint.Style.FILL);
            } else {
                p.setColor(c1);
                rf.set(cx - 3.7f * u, cy0, cx + 3.7f * u, bot);
                c.drawRoundRect(rf, 1.4f * u, 1.4f * u, p);
                p.setColor(skinSh);
                rf.set(cx - 1.0f * u, cy0 - 0.55f * u, cx + 1.0f * u, cy0 + 0.9f * u);
                c.drawOval(rf, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.14f * u);
                p.setColor(c3);
                c.drawArc(rf, 0, 180, false, p);
                p.setStyle(Paint.Style.FILL);
                starShape(c, cx, cy0 + 2.2f * u, 0.55f * u, 0.45f, c2, 0f);
            }
            p.setStyle(Paint.Style.FILL);
        }

        // ---------- wajah ----------
        int eyeStyle(int k) {
            switch (mood) {
                case 1: return 2;
                case 2: return 3;
                case 3: return 1;
                case 4: return k > 0 ? 2 : 0;
                case 5: return 3;
                default: return blink ? 3 : 0;
            }
        }

        void drawLashes(Canvas c, float ex, float ey, int k, float er) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.06f * u);
            p.setColor(0xFF2B1A12);
            c.drawLine(ex + k * er * 0.97f, ey - 0.1f * u, ex + k * 0.55f * u, ey - 0.25f * u, p);
            c.drawLine(ex + k * er * 0.65f, ey - 0.26f * u, ex + k * 0.4f * u, ey - 0.45f * u, p);
            c.drawLine(ex, ey - er, ex + k * 0.04f * u, ey - 0.55f * u, p);
        }

        void drawEye(Canvas c, float ex, float ey, int k, int style) {
            p.setStyle(Paint.Style.FILL);
            if (shadow != 0) {
                p.setColor(shadow);
                p.setAlpha(190);
                rf.set(ex - 0.5f * u, ey - 0.7f * u, ex + 0.5f * u, ey);
                c.drawOval(rf, p);
            }
            if (style == 0 || style == 1) {
                float er = style == 1 ? 0.42f * u : 0.34f * u;
                float ir = style == 1 ? 0.25f * u : 0.22f * u;
                float lim = er - ir - 0.01f * u;
                p.setColor(0xFFFFFFFF);
                rf.set(ex - er, ey - er, ex + er, ey + er);
                c.drawOval(rf, p);
                float mx = lookX * lim, my = lookY * lim;
                p.setColor(0xFF5B3A29);
                c.drawCircle(ex + mx, ey + my, ir, p);
                p.setColor(0xFF1B1210);
                c.drawCircle(ex + mx, ey + my, ir * 0.55f, p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(ex + mx + 0.07f * u, ey + my - 0.08f * u, 0.06f * u, p);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xFF2B1A12);
                p.setStrokeWidth(lashes == 1 ? 0.1f * u : 0.05f * u);
                rf.set(ex - er, ey - er, ex + er, ey + er);
                c.drawArc(rf, 195, 150, false, p);
                if (lashes == 1) drawLashes(c, ex, ey, k, er);
            } else if (style == 2) {
                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xFF2B1A12);
                p.setStrokeWidth(0.09f * u);
                rf.set(ex - 0.34f * u, ey - 0.3f * u, ex + 0.34f * u, ey + 0.38f * u);
                c.drawArc(rf, 200, 140, false, p);
                if (lashes == 1) drawLashes(c, ex, ey, k, 0.34f * u);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xFF2B1A12);
                p.setStrokeWidth(0.1f * u);
                c.drawLine(ex - 0.34f * u, ey, ex + 0.34f * u, ey + 0.02f * u, p);
                if (lashes == 1) drawLashes(c, ex, ey, k, 0.34f * u);
            }
            p.setStyle(Paint.Style.FILL);
        }

        void drawMouth(Canvas c) {
            float my = headCy + ry * 0.66f;
            int lc = lip != 0 ? lip : (gender == 1 ? 0xFFC9777D : 0xFFE58E92);
            p.setStyle(Paint.Style.FILL);
            if (mood == 2 || mood == 3 || mood == 5) {float a = mood == 3 ? 0.17f : (mood == 2 ? 0.26f : 0.4f);
                float b = mood == 3 ? 0.2f : (mood == 2 ? 0.3f : 0.5f);
                float mc = my + 0.15f * u;
                p.setColor(lc);
                rf.set(cx - (a + 0.09f) * u, mc - (b + 0.09f) * u, cx + (a + 0.09f) * u, mc + (b + 0.09f) * u);
                c.drawOval(rf, p);
                p.setColor(0xFF7A1F2E);
                rf.set(cx - a * u, mc - b * u, cx + a * u, mc + b * u);
                c.drawOval(rf, p);
                if (mood == 5) {
                    p.setColor(0xFFE57373);
                    rf.set(cx - a * 0.6f * u, mc + b * 0.2f * u, cx + a * 0.6f * u, mc + b * 0.95f * u);
                    c.drawOval(rf, p);
                }
            } else if (mood == 4) {
                path.reset();
                path.moveTo(cx - 0.62f * u, my - 0.03f * u);
                path.quadTo(cx, my + 1.0f * u, cx + 0.62f * u, my - 0.03f * u);
                path.close();
                p.setColor(0xFF7A1F2E);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.09f * u);
                p.setColor(lc);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
            } else {
                float w = mood == 1 ? 0.56f : 0.5f;
                float dp = mood == 1 ? 0.8f : 0.6f;
                path.reset();
                path.moveTo(cx - w * u, my);
                path.quadTo(cx, my + dp * u, cx + w * u, my);
                path.quadTo(cx, my + 0.05f * u, cx - w * u, my);
                path.close();
                p.setColor(lc);
                c.drawPath(path, p);
            }
        }

        void drawCharacter(Canvas c, boolean showDirt) {
            int[] dc = dirtCounts();
            float df = (showDirt && dc[1] > 0) ? dc[0] / (float) dc[1] : 0f;
            int hc = mix(hairCol, 0xFF6A5A48, 0.55f * df);
            int hdark = mix(hc, 0xFF000000, 0.22f);
            int hlite = mix(hc, 0xFFFFFFFF, 0.35f);
            int skinSh = mix(skin, 0xFF000000, 0.08f);
            float hb = hairBottom;
            float cy0 = headCy + ry + 1.0f * u;
            float ey = headCy + ry * 0.08f;
            p.setStyle(Paint.Style.FILL);
            p.setStrokeCap(Paint.Cap.ROUND);

            if (clothType == 2) {
                p.setColor(mix(clothCol, 0xFF000000, 0.25f));
                rf.set(cx - 2.0f * u, headCy + ry - 1.0f * u, cx + 2.0f * u, headCy + ry + 1.8f * u);
                c.drawOval(rf, p);
            }

            // rambut belakang
            p.setColor(hdark);
            rf.set(cx - rx * 1.22f, headCy - ry * 1.2f, cx + rx * 1.22f, headCy + ry * 0.7f);
            c.drawOval(rf, p);
            rf.set(cx - rx * 1.22f, headCy, cx + rx * 1.22f, hb);
            c.drawRoundRect(rf, u * 0.6f, u * 0.6f, p);

            // leher
            p.setColor(skinSh);
            rf.set(cx - 0.6f * u, headCy + ry - 0.5f * u, cx + 0.6f * u, headCy + ry + 1.6f * u);
            c.drawRect(rf, p);

            // baju
            clothFront(c, cy0, skinSh);

            // rambut samping depan
            p.setStyle(Paint.Style.FILL);
            p.setColor(hc);
            rf.set(cx - rx * 1.22f, headCy + ry * 0.1f, cx - rx * 0.62f, hb);
            c.drawRoundRect(rf, u * 0.5f, u * 0.5f, p);
            rf.set(cx + rx * 0.62f, headCy + ry * 0.1f, cx + rx * 1.22f, hb);
            c.drawRoundRect(rf, u * 0.5f, u * 0.5f, p);

            // wajah
            p.setColor(skin);
            rf.set(cx - rx, headCy - ry, cx + rx, headCy + ry);
            c.drawOval(rf, p);

            // mata dan alis
            float browDy = mood == 3 ? -0.18f * u : (mood == 2 ? 0.05f * u : 0f);
            for (int k = -1; k <= 1; k += 2) {
                float ex = cx + k * rx * 0.42f;
                drawEye(c, ex, ey, k, eyeStyle(k));
                p.setStyle(Paint.Style.STROKE);
                p.setColor(gender == 1 ? 0xFF2A1A10 : 0xFF3B2A20);
                p.setStrokeWidth(gender == 1 ? 0.14f * u : 0.09f * u);
                path.reset();
                path.moveTo(ex - 0.4f * u, ey - 0.62f * u + browDy);
                path.quadTo(ex, ey - 0.85f * u + browDy, ex + 0.4f * u, ey - 0.62f * u + browDy);
                c.drawPath(path, p);
            }

            // hidung
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.06f * u);
            p.setColor(mix(skin, 0xFF000000, 0.25f));
            rf.set(cx - 0.16f * u, headCy + ry * 0.36f, cx + 0.16f * u, headCy + ry * 0.52f);
            c.drawArc(rf, 20, 140, false, p);
            p.setStyle(Paint.Style.FILL);

            // jenggot tipis
            if (hasBeard) {
                p.setColor(mix(origHair, 0xFF000000, 0.35f));
                p.setAlpha(170);
                for (int i = 0; i < beard.size(); i++) {
                    Spot s = beard.get(i);
                    if (!s.alive) continue;
                    c.drawCircle(cx + s.nx * rx, headCy + s.ny * ry, 0.07f * u, p);
                }
                p.setAlpha(255);
            }

            // blush
            if (blush != 0) {
                p.setColor(blush);
                p.setAlpha(140);
                c.drawCircle(cx - rx * 0.62f, headCy + ry * 0.42f, 0.5f * u, p);
                c.drawCircle(cx + rx * 0.62f, headCy + ry * 0.42f, 0.5f * u, p);
                p.setAlpha(255);
            }

            drawMouth(c);

            // rambut atas / poni
            capPath();
            p.setStyle(Paint.Style.FILL);
            p.setColor(hc);
            c.drawPath(path, p);
            c.save();
            c.clipPath(path);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.04f * u);
            p.setColor(hdark);
            if (bangs == 1 || bangs == 3) {
                for (int i = 1; i < 7; i++) {
                    float x = cx - rx * 0.98f + i * rx * 1.96f / 7f;
                    c.drawLine(x, headCy - ry * 0.95f, x, headCy - ry * 0.3f, p);
                }
            } else if (bangs == 2) {
                for (int i = 1; i < 6; i++) {
                    float x = cx - rx * 0.9f + i * rx * 0.4f;
                    c.drawLine(x + rx * 0.3f, headCy - ry * 1.05f, x - rx * 0.5f, headCy - ry * 0.2f, p);
                }
            } else {
                c.drawLine(cx, headCy - ry * 1.1f, cx, headCy - ry * 0.68f, p);
            }
            c.restore();

            // jambul
            if (bangs == 3) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(hc);
                for (int i = -2; i <= 2; i++) {
                    float bx = cx + i * rx * 0.4f;
                    float ct = capTop(bx);
                    float tip = ct - u * (0.95f - 0.15f * Math.abs(i));
                    path.reset();
                    path.moveTo(bx - rx * 0.24f, capTop(bx - rx * 0.24f) + 0.5f * u);
                    path.lineTo(bx + i * rx * 0.05f, tip);
                    path.lineTo(bx + rx * 0.24f, capTop(bx + rx * 0.24f) + 0.5f * u);
                    path.close();
                    c.drawPath(path, p);
                }
            }

            // kilau rambut bersih
            if (df < 0.02f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.12f * u);
                p.setColor(hlite);
                rf.set(cx - rx * 0.9f, headCy - ry * 1.1f, cx + rx * 0.3f, headCy - ry * 0.5f);
                c.drawArc(rf, 200, 60, false, p);
                if (hb - (headCy + ry * 0.9f) > 0.8f * u) {
                    c.drawLine(cx - rx * 1.0f, headCy + ry * 0.8f, cx - rx * 1.0f, hb - 0.4f * u, p);
                    c.drawLine(cx + rx * 1.0f, headCy + ry * 0.8f, cx + rx * 1.0f, hb - 0.4f * u, p);
                }
            }
            p.setStyle(Paint.Style.FILL);

            // bedak rambut
            for (int i = 0; i < powder.size(); i++) {
                Dot d = powder.get(i);
                if (d.y > hb) continue;
                p.setColor(d.col);
                p.setAlpha(150);
                c.drawCircle(d.x, d.y, d.r, p);
            }
            p.setAlpha(255);

            // noda kotor dan busa
            if (showDirt) {
                for (int i = 0; i < dirt.size(); i++) {
                    Spot s = dirt.get(i);
                    if (!s.alive) continue;
                    float sx = cx + s.nx * rx, sy = headCy + s.ny * ry;
                    if (sy > hb - 0.15f * u) continue;
                    p.setColor(0xCC5B4636);
                    c.drawCircle(sx, sy, s.r * u, p);
                    p.setColor(0x884A3828);
                    c.drawCircle(sx + 0.03f * u, sy + 0.03f * u, s.r * u * 0.55f, p);
                }
                for (int i = 0; i < foam.size(); i++) {
                    float[] f = foam.get(i);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFFFFFFFF);
                    c.drawCircle(f[0], f[1], f[2], p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(0.03f * u);
                    p.setColor(0xFFBFDFF5);
                    c.drawCircle(f[0], f[1], f[2], p);
                }
                p.setStyle(Paint.Style.FILL);
            }

            drawAccessories(c, cy0, ey);
        }

        void drawAccessories(Canvas c, float cy0, float ey) {
            p.setStyle(Paint.Style.FILL);
            if ((accMask & 1) != 0) {
                float bx = cx + rx * 0.72f, by = headCy - ry * 0.95f;
                p.setColor(0xFFFF4D8D);
                path.reset();
                path.moveTo(bx, by);
                path.lineTo(bx - 0.9f * u, by - 0.5f * u);
                path.lineTo(bx - 0.9f * u, by + 0.5f * u);
                path.close();
                c.drawPath(path, p);
                path.reset();
                path.moveTo(bx, by);
                path.lineTo(bx + 0.9f * u, by - 0.5f * u);
                path.lineTo(bx + 0.9f * u, by + 0.5f * u);
                path.close();
                c.drawPath(path, p);
                p.setColor(0xFFD81B60);
                c.drawCircle(bx, by, 0.28f * u, p);
            }
            if ((accMask & 2) != 0) {
                float fx = cx - rx * 0.7f, fy = headCy - ry * 0.9f;
                p.setColor(0xFFFF9EC4);
                for (int i = 0; i < 5; i++) {
                    double a = i * Math.PI * 2.0 / 5.0;
                    c.drawCircle(fx + (float) Math.cos(a) * 0.38f * u, fy + (float) Math.sin(a) * 0.38f * u, 0.3f * u, p);
                }
                p.setColor(0xFFFFEB3B);
                c.drawCircle(fx, fy, 0.25f * u, p);
            }
            if ((accMask & 4) != 0) {
                float ky = headCy - ry * 1.0f;
                path.reset();
                path.moveTo(cx - 1.0f * u, ky);
                path.lineTo(cx - 1.0f * u, ky - 0.9f * u);
                path.lineTo(cx - 0.5f * u, ky - 0.45f * u);
                path.lineTo(cx, ky - 1.0f * u);
                path.lineTo(cx + 0.5f * u, ky - 0.45f * u);
                path.lineTo(cx + 1.0f * u, ky - 0.9f * u);
                path.lineTo(cx + 1.0f * u, ky);
                path.close();
                p.setColor(0xFFFFC107);
                c.drawPath(path, p);
                p.setColor(0xFFE53935);
                c.drawCircle(cx, ky - 0.3f * u, 0.15f * u, p);
                p.setColor(0xFF42A5F5);
                c.drawCircle(cx - 0.6f * u, ky - 0.3f * u, 0.12f * u, p);
                c.drawCircle(cx + 0.6f * u, ky - 0.3f * u, 0.12f * u, p);
            }
            if ((accMask & 16) != 0) {
                int hat = mix(clothCol, 0xFF000000, 0.1f);
                p.setColor(hat);
                rf.set(cx - rx * 1.15f, headCy - ry * 1.45f, cx + rx * 1.15f, headCy + ry * 0.65f);
                c.drawArc(rf, 180, 180, true, p);
                p.setColor(mix(hat, 0xFF000000, 0.25f));
                rf.set(cx - rx * 1.3f, headCy - ry * 0.46f, cx + rx * 1.3f, headCy - ry * 0.3f);
                c.drawRoundRect(rf, 0.1f * u, 0.1f * u, p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(cx, headCy - ry * 1.4f, 0.14f * u, p);
            }
            if ((accMask & 8) != 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0x3390CAF9);
                for (int k = -1; k <= 1; k += 2) c.drawCircle(cx + k * rx * 0.42f, ey, 0.55f * u, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.09f * u);
                p.setColor(0xFF263238);
                for (int k = -1; k <= 1; k += 2) c.drawCircle(cx + k * rx * 0.42f, ey, 0.55f * u, p);
                c.drawLine(cx - rx * 0.42f + 0.55f * u, ey, cx + rx * 0.42f - 0.55f * u, ey, p);
                c.drawLine(cx - rx * 0.42f - 0.55f * u, ey, cx - rx * 0.98f, ey - 0.1f * u, p);
                c.drawLine(cx + rx * 0.42f + 0.55f * u, ey, cx + rx * 0.98f, ey - 0.1f * u, p);
                p.setStyle(Paint.Style.FILL);
            }
            if ((accMask & 32) != 0) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFC107);
                for (int i = 0; i <= 8; i++) {
                    float th = (float) (Math.PI * (0.12 + 0.76 * i / 8.0));
                    c.drawCircle(cx + (float) Math.cos(th) * 1.25f * u, cy0 - 0.3f * u + (float) Math.sin(th) * 1.55f * u, 0.1f * u, p);
                }
                p.setColor(0xFFFFC107);
                c.drawCircle(cx, cy0 + 1.25f * u, 0.27f * u, p);
                p.setColor(0xFFE91E63);
                c.drawCircle(cx, cy0 + 1.25f * u, 0.18f * u, p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        void drawParts(Canvas c) {
            for (int i = 0; i < parts.size(); i++) {
                Part q = parts.get(i);
                if (q.type == 0) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(q.color);
                    c.drawCircle(q.x, q.y, q.size, p);
                } else if (q.type == 1) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(q.color);
                    c.save();
                    c.rotate(q.life * 400f, q.x, q.y);
                    c.drawRect(q.x - 0.2f * u, q.y - 0.05f * u, q.x + 0.2f * u, q.y + 0.05f * u, p);
                    c.restore();
                } else if (q.type == 3) {
                    float f = q.life / q.max;
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(q.color);
                    p.setAlpha((int) (140 * f));
                    c.drawCircle(q.x, q.y, q.size * (1.6f - f), p);
                    p.setAlpha(255);
                } else {
                    float f = q.life / q.max;
                    starShape(c, q.x, q.y, q.size * (0.4f + 0.6f * f), 0.3f, q.color, q.life * 3f);
                }
            }
        }

        // ---------- alat ----------
        void scissors(Canvas c, float x, float y, float size, float open) {
            c.save();
            c.translate(x, y);
            p.setStrokeCap(Paint.Cap.ROUND);
            for (int k = -1; k <= 1; k += 2) {
                c.save();
                c.rotate(k * open);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(size * 0.15f);
                p.setColor(0xFFB0BEC5);
                c.drawLine(0, 0, size, 0, p);
                p.setStrokeWidth(size * 0.05f);
                p.setColor(0xFFFFFFFF);
                c.drawLine(size * 0.1f, -size * 0.03f, size * 0.95f, -size * 0.03f, p);
                p.setStrokeWidth(size * 0.12f);
                p.setColor(0xFFEC407A);
                c.drawLine(0, 0, -size * 0.4f, 0, p);
                p.setStrokeWidth(size * 0.09f);
                c.drawCircle(-size * 0.58f, 0, size * 0.17f, p);
                c.restore();
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF78909C);
            c.drawCircle(0, 0, size * 0.07f, p);
            c.restore();
        }

        void drawCursor(Canvas c) {
            if (!touching || phase != PH_SALON) return;
            if (stage == 0) {
                if (tool == 0) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFF8E5BD6);
                    rf.set(tcx - 0.35f * u, tcy - 1.5f * u, tcx + 0.35f * u, tcy - 0.3f * u);
                    c.drawRoundRect(rf, 0.15f * u, 0.15f * u, p);
                    p.setColor(0xFFFFFFFF);
                    c.drawRect(tcx - 0.2f * u, tcy - 1.8f * u, tcx + 0.2f * u, tcy - 1.5f * u, p);
                    p.setColor(0xFFF8BBD0);
                    c.drawRect(tcx - 0.35f * u, tcy - 1.1f * u, tcx + 0.35f * u, tcy - 0.7f * u, p);
                } else {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFF90A4AE);
                    c.drawCircle(tcx, tcy - 1.6f * u, 0.5f * u, p);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(0.07f * u);
                    p.setColor(0xFF64B5F6);
                    for (int i = -2; i <= 2; i++) {
                        c.drawLine(tcx + i * 0.2f * u, tcy - 1.0f * u, tcx + i * 0.28f * u, tcy - 0.3f * u, p);
                    }
                }
            } else if (stage == 1) {
                if (cutTool == 0) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(0.05f * u);
                    p.setColor(0xFFEC407A);
                    for (float x = cx - rx * 1.5f; x < cx + rx * 1.5f; x += 0.5f * u) {
                        c.drawLine(x, tcy, x + 0.25f * u, tcy, p);
                    }
                    float open = 8f + 16f * (0.5f + 0.5f * (float) Math.sin(t * 20f));
                    scissors(c, tcx - 1.3f * u, tcy - 0.8f * u, 2.2f * u, open);
                } else {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(0xFF42A5F5);
                    rf.set(tcx - 0.45f * u, tcy - 2.3f * u, tcx + 0.45f * u, tcy - 0.9f * u);
                    c.drawRoundRect(rf, 0.2f * u, 0.2f * u, p);
                    p.setColor(0xFFECEFF1);
                    rf.set(tcx - 0.6f * u, tcy - 1.05f * u, tcx + 0.6f * u, tcy - 0.45f * u);
                    c.drawRoundRect(rf, 0.12f * u, 0.12f * u, p);
                    p.setColor(0xFF90A4AE);
                    for (int i = -2; i <= 2; i++) {
                        c.drawRect(tcx + i * 0.22f * u - 0.04f * u, tcy - 0.5f * u, tcx + i * 0.22f * u + 0.04f * u, tcy - 0.3f * u, p);
                    }
                    p.setColor(0xFFFFFFFF);
                    c.drawCircle(tcx, tcy - 1.9f * u, 0.12f * u, p);
                }
            } else if (stage == 2 && cat == 7) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.12f * u);
                p.setColor(0xFFB0846B);
                c.drawLine(tcx, tcy - 0.5f * u, tcx, tcy - 1.1f * u, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(powderCol);
                c.drawCircle(tcx, tcy - 1.3f * u, 0.7f * u, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.05f * u);
                p.setColor(0xFF9E9E9E);
                c.drawCircle(tcx, tcy - 1.3f * u, 0.7f * u, p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        // ---------- layar ----------
        void updateFace(float dt) {
            blinkT -= dt;
            if (blinkT < -0.14f) blinkT = 2f + rnd.nextFloat() * 2.5f;
            blink = blinkT < 0f;
            if (reactT > 0f) reactT -= dt;

            float tx, ty;
            if (touching && phase == PH_SALON) {
                float dx = tcx - cx, dy = tcy - (headCy + ry * 0.08f);
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                float k = Math.min(1f, d / (2.5f * u));
                if (d > 1f) { tx = dx / d * k; ty = dy / d * k; } else { tx = 0f; ty= 0f; }
            } else {
                tx = (float) Math.sin(t * 0.7f) * 0.3f;
                ty = (float) Math.cos(t * 0.5f) * 0.15f;
            }
            float s = Math.min(1f, dt * 12f);
            lookX += (tx - lookX) * s;
            lookY += (ty - lookY) * s;

            if (phase != PH_SALON) { mood = 0; return; }
            if (touching) {
                if (stage == 0) mood = (tool == 0) ? 1 : 2;
                else if (stage == 1) mood = 3;
                else if (stage == 2 && cat == 7) mood = 5;
                else mood = 0;
            } else if (reactT > 0f) mood = reactMood;
            else if (stage == 3) mood = stars() >= 2 ? 4 : 1;
            else mood = 0;
        }

        @Override
        protected void onDraw(Canvas c) {
            long now = System.nanoTime();
            float dt = last == 0 ? 0.016f : Math.min(0.033f, (now - last) / 1e9f);
            last = now;
            t += dt;
            nb = 0;
            if (toastT > 0) toastT -= dt;
            updateParts(dt);
            updateFace(dt);
            if (phase == PH_INTRO) drawIntro(c, dt);
            else if (phase == PH_TITLE) drawTitle(c, dt);
            else drawSalon(c, dt);
            if (toastT > 0 && phase != PH_INTRO) {
                p.setTextSize(u * 0.5f);
                p.setFakeBoldText(true);
                float tw = p.measureText(toastMsg) + u * 1.2f;
                p.setFakeBoldText(false);
                rf.set(W / 2f - tw / 2f, panelTop - 1.6f * u, W / 2f + tw / 2f, panelTop - 0.5f * u);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xDD000000);
                c.drawRoundRect(rf, u * 0.3f, u * 0.3f, p);
                txt(c, toastMsg, W / 2f, panelTop - 0.85f * u, u * 0.5f, 0xFFFFFFFF, Paint.Align.CENTER, true);
            }
            postInvalidateOnAnimation();
        }

        void logoText(Canvas c, float x0, float ty, float size, float w1, int al) {
            p.setStyle(Paint.Style.FILL);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(size);
            p.setFakeBoldText(true);
            p.setColor(0xFFEC407A);
            p.setAlpha(al);
            c.drawText("KAZZ ", x0, ty, p);
            p.setColor(0xFF5A1E5E);
            p.setAlpha(al);
            c.drawText("PROJECT", x0 + w1, ty, p);
            p.setFakeBoldText(false);
            p.setAlpha(255);
        }

        void drawIntro(Canvas c, float dt) {
            intro += dt;
            float total = 5.4f;
            if (intro >= total) { phase = PH_TITLE; return; }
            updatePetals(dt);

            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFE3EE);
            c.drawRect(0, 0, W, H, p);
            p.setColor(0xFFFFD0E2);
            for (int i = 0; i < 9; i++) {
                for (int j = 0; j < 5; j++) {
                    c.drawCircle((j * 2f + (i % 2)) * u + 0.9f * u, i * 2.6f * u + u, 0.22f * u, p);
                }
            }
            rf.set(u * 0.6f, u * 0.6f, W - u * 0.6f, H - u * 0.6f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(u * 0.16f);
            p.setColor(0xFFE8A9C0);
            c.drawRoundRect(rf, u * 1.2f, u * 1.2f, p);
            p.setStyle(Paint.Style.FILL);

            float fade = 1f;
            if (intro < 0.7f) fade = intro / 0.7f;
            else if (intro > total - 0.7f) fade = (total - intro) / 0.7f;
            int al = (int) (255 * Math.max(0f, Math.min(1f, fade)));

            p.setFakeBoldText(true);
            p.setTextSize(100f);
            float tw0 = p.measureText("KAZZ PROJECT");
            float size = 100f * (W * 0.86f) / tw0;
            p.setTextSize(size);
            float w1 = p.measureText("KAZZ ");
            float tw = p.measureText("KAZZ PROJECT");
            p.setFakeBoldText(false);
            float x0 = (W - tw) / 2f;
            float ty = H * 0.46f;
            float midY = ty - size * 0.36f;

            float prog = Math.max(0f, Math.min(1f, (intro - 1.0f) / 2.4f));
            float ease = prog * prog * (3f - 2f * prog);
            float gapAmt = 0.45f * u * ease + 0.5f * u * Math.max(0f, Math.min(1f, (intro - 3.4f) / 1.6f));
            float S = 2.6f * u;
            float pivotX = x0 - 0.8f * u + (tw + 1.6f * u) * prog - 0.6f * S;
            float sx = pivotX + 0.55f * S;

            if (prog <= 0f) {
                logoText(c, x0, ty, size, w1, al);
            } else {
                c.save();
                c.clipRect(sx, 0, W, H);
                logoText(c, x0, ty, size, w1, al);
                c.restore();
                c.save();
                c.translate(0, -gapAmt);
                c.clipRect(0, 0, sx, midY);
                logoText(c, x0, ty, size, w1, al);
                c.restore();
                c.save();
                c.translate(0, gapAmt);
                c.clipRect(0, midY, sx, H);
                logoText(c, x0, ty, size, w1, al);
                c.restore();
            }

            if (prog < 1f) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.05f * u);
                p.setColor(0xFFEC407A);
                p.setAlpha(al);
                float startX = Math.max(sx, x0 - 0.5f * u);
                for (float x = startX; x < x0 + tw + 0.5f * u; x += 0.5f * u) {
                    c.drawLine(x, midY, x + 0.25f * u, midY, p);
                }
                p.setAlpha(255);
                p.setStyle(Paint.Style.FILL);
            }

            if (intro > 0.5f && intro < 3.7f) {
                float open = (prog > 0f && prog < 1f)
                        ? 6f + 16f * (0.5f + 0.5f * (float) Math.sin(intro * 22f))
                        : 6f + 4f * (float) Math.sin(intro * 5f);
                scissors(c, pivotX, midY, S, open);
            }
            if (prog > 0f && prog < 1f) {
                snipT -= dt;
                if (snipT <= 0f) { snipT = 0.26f; sSnip.play(); }
                if (rnd.nextInt(3) == 0) sparkle(sx, midY, 1);
            }

            if (intro > 3.3f) {
                float a2 = Math.min(1f, (intro - 3.3f) / 0.6f) * Math.max(0f, Math.min(1f, fade));
                int a2i = (int) (255 * a2);
                txt(c, "presents  -  Salon Cantik", W / 2f, ty + gapAmt + size * 0.85f, u * 0.55f,
                        (a2i << 24) | 0x00AA5577, Paint.Align.CENTER, true);
            }

            drawParts(c);
            drawPetals(c, al);
        }

        void drawTitle(Canvas c, float dt) {
            updatePetals(dt);
            drawWall(c);
            drawCharacter(c, false);
            drawPetals(c, 190);
            txt(c, "SALON CANTIK", W / 2f, tabsH + 1.1f * u, 1.1f * u, 0xFFEC407A, Paint.Align.CENTER, true);
            txt(c, "by KAZZ PROJECT", W / 2f, tabsH + 1.9f * u, 0.45f * u, INK, Paint.Align.CENTER, false);
            drawPanel(c);
            btn(c, "MULAI", 1, W / 2f - 3f * u, panelTop + 2.0f * u, 6f * u, 1.9f * u, 0xFFEC407A, false);
            txt(c, "Keramas, potong, cukur & makeup!", W / 2f, panelTop + 5.0f * u, 0.5f * u, INK, Paint.Align.CENTER, false);
        }

        void bubble(Canvas c, String s) {
            float fs = 0.48f * u;
            p.setTextSize(fs);
            p.setFakeBoldText(true);
            float tw = p.measureText(s) + 1.2f * u;
            if (tw > W - 0.8f * u) {
                fs = fs * (W - 0.8f * u) / tw;
                p.setTextSize(fs);
                tw = p.measureText(s) + 1.2f * u;
            }
            p.setFakeBoldText(false);
            float by = tabsH + 0.2f * u;
            rf.set(W / 2f - tw / 2f, by, W / 2f + tw / 2f, by + 0.95f * u);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            c.drawRoundRect(rf, 0.45f * u, 0.45f * u, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.06f * u);
            p.setColor(0xFFEC407A);
            c.drawRoundRect(rf, 0.45f * u, 0.45f * u, p);
            txt(c, s, W / 2f, by + 0.66f * u, fs, INK, Paint.Align.CENTER, true);
        }

        void drawTabs(Canvas c) {
            String[] n = {"KERAMAS", "POTONG", "MAKEUP", "HASIL"};
            float tw = W / 4f;
            for (int i = 0; i < 4; i++) {
                boolean s = stage == i;
                btn(c, n[i], 10 + i, i * tw + 0.08f * u, 0.4f * u, tw - 0.16f * u, 1.4f * u,
                        s ? 0xFFEC407A : 0xFFF48FB1, s);
            }
        }

        void nextBtn(Canvas c) {
            btn(c, "LANJUT >", 50, W - u - 4.2f * u, panelTop + 6.4f * u, 4.2f * u, 1.3f * u, 0xFFEC407A, false);
        }

        void drawSalon(Canvas c, float dt) {
            drawWall(c);
            drawCharacter(c, true);
            String msg;
            if (touching && mood == 2) msg = "Brr... airnya dingin!";
            else if (touching && mood == 1) msg = "Hmm... enak banget dipijat~";
            else if (touching && stage == 1) msg = cutTool == 0 ? "Aduh, hati-hati ya!" : "Gelii... hihi!";
            else if (touching && mood == 5) msg = "Hachuu! Bedaknya banyak!";
            else if (stage == 0) msg = washedDone ? "Wah, rambutku bersih & wangi!" : "Rambutku kotor, tolong dicuci!";
            else if (stage == 1) msg = gender == 1 ? "Rapikan rambut & jenggotku!" : "Aku mau potong rambut dong!";
            else if (stage == 2) msg = gender == 1 ? "Dandani aku biar keren ya!" : "Dandani aku biar cantik ya!";
            else {
                int s = stars();
                msg = s == 0 ? "Ayo dandani dulu ya!" : s == 1 ? "Lumayan!"
                        : s == 2 ? (gender == 1 ? "Keren banget!" : "Cantik banget!") : "Sempurna! Terima kasih!";
            }
            bubble(c, msg);
            if (stage == 3) {
                sparkT -= dt;
                if (sparkT <= 0) {
                    sparkT = 0.12f;
                    sparkle(cx + rr(-2.8f, 2.8f) * u, headCy + rr(-3f, 3.5f) * u, 1);
                }
            }
            drawParts(c);
            drawCursor(c);
            drawTabs(c);
            drawPanel(c);
            if (stage == 0) panel0(c);
            else if (stage == 1) panel1(c);
            else if (stage == 2) panel2(c);
            else panel3(c);
        }

        void panel0(Canvas c) {
            float y0 = panelTop;
            txt(c, "Cuci rambutnya sampai bersih!", W / 2f, y0 + 1.0f * u, 0.55f * u, INK, Paint.Align.CENTER, true);
            float bw = (W - 3f * u) / 2f;
            btn(c, "SAMPO", 40, u, y0 + 1.4f * u, bw, 1.7f * u, 0xFF8E5BD6, tool == 0);
            btn(c, "AIR", 41, 2f * u + bw, y0 + 1.4f * u, bw, 1.7f * u, 0xFF3E8EDE, tool == 1);
            int[] d = dirtCounts();
            float cl = d[1] == 0 ? 1f : 1f - d[0] / (float) d[1];
            int pct = (int) (cl * 100f + 0.5f);
            txt(c, "Kebersihan: " + pct + "%", u, y0 + 3.9f * u, 0.5f * u, INK, Paint.Align.LEFT, true);
            rf.set(u, y0 + 4.15f * u, W - u, y0 + 4.65f * u);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFE0EB);
            c.drawRoundRect(rf, u * 0.25f, u * 0.25f, p);
            if (cl > 0.01f) {
                rf.set(u, y0 + 4.15f * u, u + (W - 2f * u) * cl, y0 + 4.65f * u);
                p.setColor(cl >= 1f ? 0xFF43A047 : 0xFFEC407A);
                c.drawRoundRect(rf, u * 0.25f, u * 0.25f, p);
            }
            String h;
            if (cl >= 1f && !foam.isEmpty()) h = "Bilas busanya pakai AIR!";
            else if (tool == 0) h = "Gosok rambut pakai SAMPO sampai berbusa";
            else h = "Gosok rambut pakai AIR untuk membilas";
            txt(c, h, W / 2f, y0 + 5.7f * u, 0.45f * u, 0xFF9C4A6B, Paint.Align.CENTER, false);
            nextBtn(c);
        }

        void panel1(Canvas c) {
            float y0 = panelTop;
            float bw = (W - 3f * u) / 2f;
            btn(c, "GUNTING", 44, u, y0 + 0.35f * u, bw, 1.4f * u, 0xFFEC407A, cutTool == 0);
            btn(c, "ALAT CUKUR", 45, 2f * u + bw, y0 + 0.35f * u, bw, 1.4f * u, 0xFF42A5F5, cutTool == 1);
            btn(c, "GAYA RAMBUT", 60, u, y0 + 1.95f * u, bw, 1.4f * u, 0xFF26A69A, false);
            btn(c, "SAMBUNG", 61, 2f * u + bw, y0 + 1.95f * u, bw, 1.4f * u, 0xFFFF8A65, false);
            float f = (hairBottom - hairMin) / (hairMax - hairMin);
            String len = f < 0.34f ? "Pendek" : (f < 0.67f ? "Sedang" : "Panjang");
            txt(c, "Panjang rambut: " + len, u, y0 + 4.0f * u, 0.5f * u, INK, Paint.Align.LEFT, true);
            txt(c, "Gaya: " + BANG_NAME[bangs], u, y0 + 4.65f * u, 0.5f * u, INK, Paint.Align.LEFT, true);
            if (gender == 1) {
                String jb = !hasBeard ? "tidak ada" : (beardAlive() == 0 ? "bersih" : "masih ada");
                txt(c, "Jenggot: " + jb, u, y0 + 5.3f * u, 0.5f * u, INK, Paint.Align.LEFT, true);
            }
            String h;
            if (cutTool == 0) h = "Geser jari di sisi rambut untuk menggunting";
            else if (gender == 1 && hasBeard) h = "Gosok alat cukur di dagu dan kumis";
            else h = "Gosok di sisi rambut untuk mencukur";
            txt(c, h, W / 2f, y0 + 5.95f * u, 0.45f * u, 0xFF9C4A6B, Paint.Align.CENTER, false);
            nextBtn(c);
        }

        void panel2(Canvas c) {
            float y0 = panelTop;
            float cw = (W - 1.0f * u - 0.6f * u) / 4f;
            for (int i = 0; i < 8; i++) {
                int r = i / 4, col = i % 4;
                btn(c, CAT_NAME[i], 100 + i, 0.5f * u + col * (cw + 0.2f * u), y0 + 0.25f * u + r * 1.3f * u,
                        cw, 1.15f * u, cat == i ? 0xFFEC407A : 0xFFF48FB1, cat == i);
            }
            drawPalette(c, y0 + 2.95f * u);
            String h = cat == 7 ? "Pilih warna bedak, lalu gosok rambutnya" : "Pilih, lihat hasilnya di cermin!";
            txt(c, h, W / 2f, y0 + 5.95f * u, 0.45f * u, 0xFF9C4A6B, Paint.Align.CENTER, false);
            nextBtn(c);
        }

        void drawPalette(Canvas c, float y) {
            boolean isColor = COLORS[cat] != null;
            int n = isColor ? COLORS[cat].length : LABELS[cat].length;
            float gap = 0.2f * u;
            float avail = W - 1.0f * u;
            int perRow = isColor ? n : Math.min(n, 4);
            float iw = (avail - gap * (perRow - 1)) / perRow;
            float maxw = isColor ? 1.5f * u : 4.5f * u;
            if (iw > maxw) iw = maxw;
            float ih = isColor ? 1.25f * u : 1.15f * u;
            for (int i = 0; i < n; i++) {
                int r = i / perRow, k = i % perRow;
                int inRow = Math.min(perRow, n - r * perRow);
                float total = inRow * iw + (inRow - 1) * gap;
                float x = (W - total) / 2f + k * (iw + gap);
                float yy = y + r * (ih + 0.15f * u);
                boolean sel = palSelected(i);
                if (isColor) {
                    int col = COLORS[cat][i];
                    reg(200 + i, x, yy, iw, ih);
                    rf.set(x, yy, x + iw, yy + ih);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(col == 0 ? 0xFFEEEEEE : col);
                    c.drawRoundRect(rf, iw * 0.3f, iw * 0.3f, p);
                    if (col == 0) {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(u * 0.08f);
                        p.setColor(0xFFE53935);
                        c.drawLine(x + iw * 0.2f, yy + ih * 0.8f, x + iw * 0.8f, yy + ih * 0.2f, p);
                    }
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(sel ? u * 0.14f : u * 0.04f);
                    p.setColor(sel ? INK : 0x33000000);
                    c.drawRoundRect(rf, iw * 0.3f, iw * 0.3f, p);
                    p.setStyle(Paint.Style.FILL);
                } else {
                    btn(c, LABELS[cat][i], 200 + i, x, yy, iw, ih, sel ? 0xFFEC407A : 0xFFF48FB1, sel);
                }
            }
        }

        void panel3(Canvas c) {
            float y0 = panelTop;
            int s = stars();
            for (int i = 0; i < 3; i++) {
                star5(c, W / 2f + (i - 1) * 1.6f * u, y0 + 1.3f * u, 0.7f * u, i < s ? 0xFFFFC107 : 0xFFDDDDDD);
            }
            String[] names = {"Keramas", "Potong", "Makeup"};
            boolean[] ok = {washedDone, cutStar(), makeStar()};
            for (int i = 0; i < 3; i++) {
                float bx = u + i * (W - 2f * u) / 3f;
                p.setStyle(Paint.Style.FILL);
                p.setColor(ok[i] ? 0xFF43A047 : 0xFFBDBDBD);
                c.drawCircle(bx + 0.25f * u, y0 + 2.95f * u, 0.22f * u, p);
                txt(c, names[i], bx + 0.65f * u, y0 + 3.1f * u, 0.45f * u, INK, Paint.Align.LEFT, true);
            }
            btn(c, "PELANGGAN BARU", 70, u, y0 + 4.2f * u, W - 2f * u, 1.5f * u, 0xFFEC407A, false);
            btn(c, "EDIT LAGI", 71, u, y0 + 5.95f * u, W - 2f * u, 1.3f * u, 0xFF8E5BD6, false);
        }
    }
                                                 }
         
          
