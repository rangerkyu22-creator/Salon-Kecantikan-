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
                null};
        static final String[][] LABELS = {null, null, null, {"TANPA", "LENTIK"}, null,
                {"TIDAK", "PITA", "BUNGA", "MAHKOTA"}};
        static final String[] CAT_NAME = {"BLUSH", "MATA", "BIBIR", "BULU MATA", "RAMBUT", "AKSESORI"};
        static final String[] BANG_NAME = {"Belah tengah", "Poni lurus", "Poni samping"};
        static final int[] SKINS = {0xFFFFDBB4, 0xFFF1C27D, 0xFFE0AC69, 0xFFC68642, 0xFF9C6B3F};
        static final int[] HAIRS = {0xFF1B1210, 0xFF5B3A29, 0xFFE0B65A, 0xFFB3412B};
        static final int[] CLOTHS = {0xFF7E57C2, 0xFF26A69A, 0xFFFF7043, 0xFF42A5F5, 0xFFEC407A};
        static final int INK = 0xFF7A2C4A;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();
        RectF rf = new RectF();
        Random rnd = new Random();
        Btn[] pool = new Btn[64];
        int nb;
        Snd sClick, sFoam, sWater, sSnip, sSpark, sWin;
        ArrayList<float[]> foam = new ArrayList<>();
        ArrayList<Part> parts = new ArrayList<>();
        ArrayList<Spot> dirt = new ArrayList<>();

        float W, H, u, cx, headCy, rx, ry, tabsH, panelTop, hairMin, hairMax, hairBottom;
        float t, intro, toastT, tcx, tcy, sparkT;
        int phase, stage, tool, cat, skin, hairCol, origHair, clothCol, bangs, blush, shadow, lip, lashes, acc;
        boolean touching, washedDone, inited, bangsChanged;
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
            phase = PH_INTRO;
        }

        void release() {
            sClick.release(); sFoam.release(); sWater.release();
            sSnip.release(); sSpark.release(); sWin.release();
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

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            W = w; H = h;
            u = Math.min(W / 10f, H / 22f);
            cx = W / 2f;
            tabsH = 2.0f * u;
            panelTop = H - 7.6f * u;
            headCy = tabsH + (panelTop - tabsH) * 0.38f;
            rx = 2.0f * u; ry = 2.4f * u;
            hairMin = headCy + ry * 0.72f;
            hairMax = headCy + ry + 3.3f * u;
            if (!inited) { newCustomer(); inited = true; }
        }

        void newCustomer() {
            skin = SKINS[rnd.nextInt(SKINS.length)];
            hairCol = HAIRS[rnd.nextInt(HAIRS.length)];
            origHair = hairCol;
            clothCol = CLOTHS[rnd.nextInt(CLOTHS.length)];
            hairBottom = hairMax;
            bangs = 0; blush = 0; shadow = 0; lip = 0; lashes = 0; acc = 0;
            washedDone = false; bangsChanged = false;
            foam.clear(); parts.clear();
            makeDirt();
            stage = 0; tool = 0; cat = 0;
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

        boolean cutStar() { return hairBottom < hairMax - 0.3f * u || bangsChanged; }

        boolean makeStar() {
            return blush != 0 || shadow != 0 || lip != 0 || lashes != 0 || acc != 0 || hairCol != origHair;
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
            }
        }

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

        void updateParts(float dt) {
            for (Iterator<Part> it = parts.iterator(); it.hasNext(); ) {
                Part q = it.next();
                q.life -= dt;
                if (q.life <= 0 || q.y > H + u) { it.remove(); continue; }
                if (q.type != 2) q.vy += u * 14f * dt;
                q.x += q.vx * dt;
                q.y += q.vy * dt;
            }
        }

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
                if (phase == PH_SALON && y > tabsH && y < panelTop && (stage == 0 || stage == 1)) {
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
                case 50: if (stage < 3) stage++; break;
                case 60:
                    bangs = (bangs + 1) % 3;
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

        void applyPal(int i) {
            switch (cat) {
                case 0: blush = COLORS[0][i]; break;
                case 1: shadow = COLORS[1][i]; break;
                case 2: lip = COLORS[2][i]; break;
                case 3: lashes = i; break;
                case 4: hairCol = COLORS[4][i]; break;
                default: acc = i; break;
            }
            sSpark.play();
            sparkle(cx, headCy, 6);
        }

        boolean palSelected(int i) {
            switch (cat) {
                case 0: return blush == COLORS[0][i];
                case 1: return shadow == COLORS[1][i];
                case 2: return lip == COLORS[2][i];
                case 3: return lashes == i;
                case 4: return hairCol == COLORS[4][i];
                default: return acc == i;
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
                float dx = Math.abs(x - cx);
                if (dx < rx * 1.4f && y > headCy + ry * 0.45f && y < hairBottom) {
                    float newB = Math.max(hairMin, y);
                    if (newB < hairBottom - 0.05f * u) {
                        for (int i = 0; i < 14; i++) {
                            if (parts.size() < 300) clip(cx + rr(-1.2f, 1.2f) * rx, newB, hairCol);
                        }
                        hairBottom = newB;
                        for (Iterator<float[]> it = foam.iterator(); it.hasNext(); ) {
                            float[] f = it.next();
                            if (f[1] > hairBottom) it.remove();
                        }
                        if (now - lastSnd > 110) { sSnip.play(); lastSnd = now; }
                    }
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

        void capPath() {
            path.reset();
            rf.set(cx - rx * 1.22f, headCy - ry * 1.2f, cx + rx * 1.22f, headCy + ry * 0.7f);
            path.arcTo(rf, 180, 180);
            path.lineTo(cx + rx * 1.22f, headCy + ry * 0.1f);
            path.lineTo(cx + rx * 0.98f, headCy + ry * 0.1f);
            if (bangs == 0) {
                path.quadTo(cx + rx * 0.98f, headCy - ry * 0.85f, cx, headCy - ry * 0.68f);
                path.quadTo(cx - rx * 0.98f, headCy - ry * 0.85f, cx - rx * 0.98f, headCy + ry * 0.1f);
            } else if (bangs == 1) {
                path.lineTo(cx + rx * 0.98f, headCy - ry * 0.34f);
                path.quadTo(cx, headCy - ry * 0.24f, cx - rx * 0.98f, headCy - ry * 0.34f);
                path.lineTo(cx - rx * 0.98f, headCy + ry * 0.1f);
            } else {
                path.quadTo(cx + rx * 0.98f, headCy - ry * 0.8f, cx + rx * 0.3f, headCy - ry * 0.75f);
                path.quadTo(cx - rx * 0.5f, headCy - ry * 0.55f, cx - rx * 0.98f, headCy);
                path.lineTo(cx - rx * 0.98f, headCy + ry * 0.1f);
            }
            path.lineTo(cx - rx * 1.22f, headCy + ry * 0.1f);
            path.close();
        }

        void drawCharacter(Canvas c, boolean showDirt) {
            int[] dc = dirtCounts();
            float df = showDirt ? dc[0] / (float) Math.max(1, dirt.size()) : 0f;
            int hc = mix(hairCol, 0xFF6A5A48, 0.55f * df);
            int hdark = mix(hc, 0xFF000000, 0.22f);
            int hlite = mix(hc, 0xFFFFFFFF, 0.35f);
            int skinSh = mix(skin, 0xFF000000, 0.08f);
            float hb = hairBottom;
            p.setStyle(Paint.Style.FILL);
            p.setStrokeCap(Paint.Cap.ROUND);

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
            float cy0 = headCy + ry + 1.0f * u;
            p.setColor(clothCol);
            rf.set(cx - 3.7f * u, cy0, cx + 3.7f * u, panelTop + 2f * u);
            c.drawRoundRect(rf, 1.4f * u, 1.4f * u, p);
            p.setColor(skinSh);
            path.reset();
            path.moveTo(cx - 0.6f * u, cy0 - 0.2f * u);
            path.lineTo(cx + 0.6f * u, cy0 - 0.2f * u);
            path.lineTo(cx + 0.9f * u, cy0);
            path.quadTo(cx, cy0 + 1.5f * u, cx - 0.9f * u, cy0);
            path.close();
            c.drawPath(path, p);

            // rambut samping depan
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
            float ey = headCy + ry * 0.08f;
            for (int k = -1; k <= 1; k += 2) {
                float ex = cx + k * rx * 0.42f;
                p.setStyle(Paint.Style.FILL);
                if (shadow != 0) {
                    p.setColor(shadow);
                    p.setAlpha(190);
                    rf.set(ex - 0.5f * u, ey - 0.7f * u, ex + 0.5f * u, ey);
                    c.drawOval(rf, p);
                }
                p.setColor(0xFFFFFFFF);
                rf.set(ex - 0.34f * u, ey - 0.34f * u, ex + 0.34f * u, ey + 0.34f * u);
                c.drawOval(rf, p);
                p.setColor(0xFF5B3A29);
                c.drawCircle(ex, ey, 0.25f * u, p);
                p.setColor(0xFF1B1210);
                c.drawCircle(ex, ey, 0.13f * u, p);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(ex + 0.08f * u, ey - 0.09f * u, 0.06f * u, p);

                p.setStyle(Paint.Style.STROKE);
                p.setColor(0xFF2B1A12);
                p.setStrokeWidth(lashes == 1 ? 0.1f * u : 0.05f * u);
                rf.set(ex - 0.34f * u, ey - 0.34f * u, ex + 0.34f * u, ey + 0.34f * u);
                c.drawArc(rf, 195, 150, false, p);
                if (lashes == 1) {
                    p.setStrokeWidth(0.06f * u);
                    c.drawLine(ex + k * 0.33f * u, ey - 0.1f * u, ex + k * 0.55f * u, ey - 0.25f * u, p);
                    c.drawLine(ex + k * 0.22f * u, ey - 0.26f * u, ex + k * 0.4f * u, ey - 0.45f * u, p);
                    c.drawLine(ex, ey - 0.34f * u, ex + k * 0.04f * u, ey - 0.55f * u, p);
                }
                p.setStrokeWidth(0.09f * u);
                p.setColor(0xFF3B2A20);
                path.reset();
                path.moveTo(ex - 0.4f * u, ey - 0.62f * u);
                path.quadTo(ex, ey - 0.85f * u, ex + 0.4f * u, ey - 0.62f * u);
                c.drawPath(path, p);
            }

            // hidung
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(0.06f * u);
            p.setColor(mix(skin, 0xFF000000, 0.25f));
            rf.set(cx - 0.16f * u, headCy + ry * 0.36f, cx + 0.16f * u, headCy + ry * 0.52f);
            c.drawArc(rf, 20, 140, false, p);

            // blush
            p.setStyle(Paint.Style.FILL);
            if (blush != 0) {
                p.setColor(blush);
                p.setAlpha(140);
                c.drawCircle(cx - rx * 0.62f, headCy + ry * 0.42f, 0.5f * u, p);
                c.drawCircle(cx + rx * 0.62f, headCy + ry * 0.42f, 0.5f * u, p);
            }

            // bibir
            float my = headCy + ry * 0.66f;
            path.reset();
            path.moveTo(cx - 0.5f * u, my);
            path.quadTo(cx, my + 0.6f * u, cx + 0.5f * u, my);
            path.quadTo(cx, my + 0.05f * u, cx - 0.5f * u, my);
            path.close();
            p.setColor(lip != 0 ? lip : 0xFFE58E92);
            c.drawPath(path, p);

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
            if (bangs == 1) {
                for (int i = 1; i < 7; i++) {
                    float x = cx - rx * 0.98f + i * rx * 1.96f / 7f;
                    c.drawLine(x, headCy - ry * 0.95f, x, headCy - ry * 0.28f, p);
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

            // aksesori
            if (acc == 1) {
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
            } else if (acc == 2) {
                float fx = cx - rx * 0.7f, fy = headCy - ry * 0.9f;
                p.setColor(0xFFFF9EC4);
                for (int i = 0; i < 5; i++) {
                    double a = i * Math.PI * 2.0 / 5.0;
                    c.drawCircle(fx + (float) Math.cos(a) * 0.38f * u, fy + (float) Math.sin(a) * 0.38f * u, 0.3f * u, p);
                }
                p.setColor(0xFFFFEB3B);
                c.drawCircle(fx, fy, 0.25f * u, p);
            } else if (acc == 3) {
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
                } else {
                    float f = q.life / q.max;
                    starShape(c, q.x, q.y, q.size * (0.4f + 0.6f * f), 0.3f, q.color, q.life * 3f);
                }
            }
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
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(0.05f * u);
                p.setColor(0xFFEC407A);
                for (float x = cx - rx * 1.4f; x < cx + rx * 1.4f; x += 0.5f * u) {
                    c.drawLine(x, tcy, x + 0.25f * u, tcy, p);
                }
                p.setStrokeWidth(0.1f * u);
                p.setColor(0xFFB0BEC5);
                c.drawLine(tcx - 0.45f * u, tcy - 1.2f * u, tcx + 0.2f * u, tcy - 0.1f * u, p);
                c.drawLine(tcx + 0.45f * u, tcy - 1.2f * u, tcx - 0.2f * u, tcy - 0.1f * u, p);
                p.setColor(0xFFEC407A);
                c.drawCircle(tcx - 0.5f * u, tcy - 1.35f * u, 0.2f * u, p);
                c.drawCircle(tcx + 0.5f * u, tcy - 1.35f * u, 0.2f * u, p);
            }
            p.setStyle(Paint.Style.FILL);
        }

        // ---------- layar ----------
        @Override
        protected void onDraw(Canvas c) {
            long now = System.nanoTime();
            float dt = last == 0 ? 0.016f : Math.min(0.033f, (now - last) / 1e9f);
            last = now;
            t += dt;
            nb = 0;
            if (toastT > 0) toastT -= dt;
            updateParts(dt);
            if (phase == PH_INTRO) drawIntro(c, dt);
            else if (phase == PH_TITLE) drawTitle(c);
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

        void drawIntro(Canvas c, float dt) {
            intro += dt;
            float total = 2.8f;
            if (intro >= total) { phase = PH_TITLE; return; }
            float a = 1f;
            if (intro < 0.7f) a = intro / 0.7f;
            else if (intro > total - 0.5f) a = (total - intro) / 0.5f;
            int al = (int) (255 * Math.max(0f, Math.min(1f, a)));
            c.drawColor(0xFF0B0F1E);
            starShape(c, W / 2f, H * 0.36f, u * 1.4f, 0.3f, (al << 24) | 0x00EC407A, intro * 3f);
            p.setTextSize(u * 1.1f);
            p.setFakeBoldText(true);
            float w1 = p.measureText("KAZZ ");
            float w2 = p.measureText("PROJECT");
            p.setFakeBoldText(false);
            float x0 = W / 2f - (w1 + w2) / 2f;
            float yy = H * 0.55f;
            txt(c, "KAZZ ", x0, yy, u * 1.1f, (al << 24) | 0x00EC407A, Paint.Align.LEFT, true);
            txt(c, "PROJECT", x0 + w1, yy, u * 1.1f, (al << 24) | 0x00FFFFFF, Paint.Align.LEFT, true);
            txt(c, "presents  -  Salon Cantik", W / 2f, yy + u * 1.1f, u * 0.5f, (al << 24) | 0x00AAAAAA, Paint.Align.CENTER, false);
        }

        void drawTitle(Canvas c) {
            drawWall(c);
            drawCharacter(c, false);
            txt(c, "SALON CANTIK", W / 2f, tabsH + 1.1f * u, 1.1f * u, 0xFFEC407A, Paint.Align.CENTER, true);
            txt(c, "by KAZZ PROJECT", W / 2f, tabsH + 1.9f * u, 0.45f * u, INK, Paint.Align.CENTER, false);
            drawPanel(c);
            btn(c, "MULAI", 1, W / 2f - 3f * u, panelTop + 2.0f * u, 6f * u, 1.9f * u, 0xFFEC407A, false);
            txt(c, "Keramas, potong rambut, dan makeup!", W / 2f, panelTop + 5.0f * u, 0.5f * u, INK, Paint.Align.CENTER, false);
        }

        void bubble(Canvas c, String s) {
            p.setTextSize(0.48f * u);
            p.setFakeBoldText(true);
            float tw = p.measureText(s) + 1.2f * u;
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
            txt(c, s, W / 2f, by + 0.66f * u, 0.48f * u, INK, Paint.Align.CENTER, true);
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
            btn(c, "LANJUT >", 50, W - u - 4.2f * u, panelTop + 5.9f * u, 4.2f * u, 1.3f * u, 0xFFEC407A, false);
        }

        void drawSalon(Canvas c, float dt) {
            drawWall(c);
            drawCharacter(c, true);
            String msg;
            if (stage == 0) msg = washedDone ? "Wah, rambutku bersih & wangi!" : "Rambutku kotor, tolong dicuci!";
            else if (stage == 1) msg = "Aku mau potong rambut dong!";
            else if (stage == 2) msg = "Dandani aku biar cantik ya!";
            else {
                int s = stars();
                msg = s == 0 ? "Ayo dandani dulu ya!" : s == 1 ? "Lumayan cantik!" : s == 2 ? "Cantik banget!" : "Sempurna! Super cantik!";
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
            txt(c, h, W / 2f, y0 + 5.55f * u, 0.45f * u, 0xFF9C4A6B, Paint.Align.CENTER, false);
            nextBtn(c);
        }

        void panel1(Canvas c) {
            float y0 = panelTop;
            txt(c, "Potong rambut sesukamu!", W / 2f, y0 + 1.0f * u, 0.55f * u, INK, Paint.Align.CENTER, true);
            float bw = (W - 3f * u) / 2f;
            btn(c, "GAYA PONI", 60, u, y0 + 1.4f * u, bw, 1.7f * u, 0xFF26A69A, false);
            btn(c, "SAMBUNG", 61, 2f * u + bw, y0 + 1.4f * u, bw, 1.7f * u, 0xFFFF8A65, false);
            float f = (hairBottom - hairMin) / (hairMax - hairMin);
            String len = f < 0.34f ? "Pendek" : (f < 0.67f ? "Sedang" : "Panjang");
            txt(c, "Panjang rambut: " + len, u, y0 + 3.75f * u, 0.5f * u, INK, Paint.Align.LEFT, true);
            txt(c, "Poni: " + BANG_NAME[bangs], u, y0 + 4.45f * u, 0.5f * u, INK, Paint.Align.LEFT, true);
            txt(c, "Geser jari di rambut untuk menggunting", W / 2f, y0 + 5.55f * u, 0.45f * u, 0xFF9C4A6B, Paint.Align.CENTER, false);
            nextBtn(c);
        }

        void panel2(Canvas c) {
            float y0 = panelTop;
            float cw = (W - 1.0f * u - 0.4f * u) / 3f;
            for (int i = 0; i < 6; i++) {
                int r = i / 3, col = i % 3;
                btn(c, CAT_NAME[i], 100 + i, 0.5f * u + col * (cw + 0.2f * u), y0 + 0.3f * u + r * 1.4f * u,
                        cw, 1.2f * u, cat == i ? 0xFFEC407A : 0xFFF48FB1, cat == i);
            }
            drawPalette(c, y0 + 3.3f * u);
            txt(c, "Pilih warna, lihat hasilnya di cermin!", W / 2f, y0 + 5.55f * u, 0.45f * u, 0xFF9C4A6B, Paint.Align.CENTER, false);
            nextBtn(c);
        }

        void drawPalette(Canvas c, float y) {
            boolean isColor = COLORS[cat] != null;
            int n = isColor ? COLORS[cat].length : LABELS[cat].length;
            float gap = 0.2f * u;
            float avail = W - 1.0f * u;
            float iw = (avail - gap * (n - 1)) / n;
            float maxw = isColor ? 1.5f * u : 4.5f * u;
            if (iw > maxw) iw = maxw;
            float ih = 1.3f * u;
            float total = n * iw + (n - 1) * gap;
            float x0 = (W - total) / 2f;
            for (int i = 0; i < n; i++) {
                float x = x0 + i * (iw + gap);
                boolean sel = palSelected(i);
                if (isColor) {
                    int col = COLORS[cat][i];
                    reg(200 + i, x, y, iw, ih);
                    rf.set(x, y, x + iw, y + ih);
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(col == 0 ? 0xFFEEEEEE : col);
                    c.drawRoundRect(rf, iw * 0.3f, iw * 0.3f, p);
                    if (col == 0) {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(u * 0.08f);
                        p.setColor(0xFFE53935);
                        c.drawLine(x + iw * 0.2f, y + ih * 0.8f, x + iw * 0.8f, y + ih * 0.2f, p);
                    }
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(sel ? u * 0.14f : u * 0.04f);
                    p.setColor(sel ? INK : 0x33000000);
                    c.drawRoundRect(rf, iw * 0.3f, iw * 0.3f, p);
                    p.setStyle(Paint.Style.FILL);
                } else {
                    btn(c, LABELS[cat][i], 200 + i, x, y, iw, ih, sel ? 0xFFEC407A : 0xFFF48FB1, sel);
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
