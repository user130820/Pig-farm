package com.pigfarm.game;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;

import java.util.Random;

public class MainActivity extends Activity {
    private GameView gv;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        gv = new GameView(this);
        setContentView(gv);
    }

    @Override protected void onResume() { super.onResume(); gv.resume(); }
    @Override protected void onPause() { super.onPause(); gv.pause(); }

    static final class Pig {
        boolean on;
        float x, y, tx, ty, size, hp, eatT, wT, ox, flash, bob;
        int face = 1;
    }

    static final class GameView extends View {
        static final float W = 900f, H = 1100f, TX = 300f, TY = 330f, SX = 700f, SY = 585f, TMAX = 20f;
        static final float[][] WALLS = {
            {74, 94, 526, 106}, {74, 94, 86, 526}, {514, 94, 526, 526},
            {74, 514, 240, 526}, {360, 514, 526, 526}, {620, 550, 780, 620}};
        static final int[] MAXLV = {8, 8, 2, 5, 8};
        static final int[] BASE = {40, 30, 90, 60, 50};
        static final float[] GR = {1.6f, 1.5f, 2.2f, 1.7f, 1.8f};
        static final String[] NAMES = {"Speed", "Bag size", "Cleaver", "Pen size", "Meat price"};
        static final float[] BX = {40, 860, 600, 770, 860, 40, 520, 650, 820, 60, 300, 560, 850};
        static final float[] BY = {50, 50, 120, 240, 430, 640, 700, 880, 810, 1050, 1050, 1050, 1050};
        static final int[] CCOL = {0xFFE05A9D, 0xFF8E5BD6, 0xFF2FB5A5, 0xFFF08A24, 0xFF5B8DEF};
        static final String[] NUM = {"0", "1", "2", "3"};

        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        final Path path = new Path();
        final Random rnd = new Random();
        final SharedPreferences sp;
        final Pig[] pigs = new Pig[16];
        final float[] pg = new float[6];
        final int[] lv = new int[5];
        final float[] mx = new float[40], my = new float[40], mt = new float[40];
        final boolean[] mon = new boolean[40];
        final int[] cNeed = new int[3], cTot = new int[3], cCol = new int[3];
        final float[] cPat = new float[3], cMax = new float[3], cx = new float[3], cy = new float[3];
        final float[] ftx = new float[8], fty = new float[8], ftt = new float[8];
        final String[] fts = new String[8];
        final int[] ftc = new int[8];
        final int[] kid = new int[24];
        final float[] ky = new float[24];

        boolean running, shop;
        long last;
        int sw, sh;
        float u = 1f, scale = 1f, vw, vh, camX, camY;
        float px = 400f, py = 650f, swing, atkCd, bob, feedT, giveT, spawnT, custT, trFood;
        int pfx = 1, coins, corn, meat, cn;
        float jx, jy, joyAx, joyAy, joyCx, joyCy;
        int joyId = -1;
        int shownCoins = -1, bagKey = -1;
        String coinStr = "0", cornStr = "", meatStr = "";

        GameView(Context ctx) {
            super(ctx);
            sp = ctx.getSharedPreferences("pf", Context.MODE_PRIVATE);
            coins = sp.getInt("coins", 0);
            for (int i = 0; i < 5; i++) lv[i] = Math.min(MAXLV[i], sp.getInt("lv" + i, 0));
            p.setTypeface(Typeface.DEFAULT_BOLD);
            for (int i = 0; i < pigs.length; i++) pigs[i] = new Pig();
            for (int i = 0; i < 6; i++) pg[i] = 1f;
            spawnPig(1f, false);
            spawnPig(0.5f, false);
            spawnPig(0.5f, false);
            addCust();
        }

        void resume() { running = true; last = System.nanoTime(); invalidate(); }

        void pause() {
            running = false;
            SharedPreferences.Editor e = sp.edit();
            e.putInt("coins", coins);
            for (int i = 0; i < 5; i++) e.putInt("lv" + i, lv[i]);
            e.apply();
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            sw = w; sh = h; u = w / 1080f;
            scale = Math.max(w / 620f, h / H);
            vw = w / scale; vh = h / scale;
        }

        // ---------- helpers ----------
        static float clamp(float v, float lo, float hi) { return v < lo ? lo : (v > hi ? hi : v); }
        static boolean near(float ax, float ay, float bx, float by, float d) {
            float x = ax - bx, y = ay - by;
            return x * x + y * y < d * d;
        }
        static float patchX(int i) { return 135f + (i % 3) * 120f; }
        static float patchY(int i) { return 770f + (i / 3) * 100f; }
        float spd() { return 190f + 28f * lv[0]; }
        int cap() { return 6 + 4 * lv[1]; }
        int dmg() { return 1 + lv[2]; }
        int maxPigs() { return 4 + 2 * lv[3]; }
        int price() { return 12 + 3 * lv[4]; }
        int cost(int i) { return (int) (BASE[i] * Math.pow(GR[i], lv[i])); }

        boolean hit(float x, float y) {
            for (float[] w : WALLS)
                if (x > w[0] - 12 && x < w[2] + 12 && y > w[1] - 12 && y < w[3] + 12) return true;
            return false;
        }

        void pop(float x, float y, String s, int col) {
            for (int i = 0; i < 8; i++) if (ftt[i] <= 0) { ftx[i] = x; fty[i] = y; ftt[i] = 1.1f; fts[i] = s; ftc[i] = col; return; }
        }

        void spawnPig(float size, boolean gate) {
            for (Pig g : pigs) {
                if (g.on) continue;
                g.on = true;
                g.x = gate ? 270f + rnd.nextFloat() * 60f : 150f + rnd.nextFloat() * 300f;
                g.y = gate ? 495f : 150f + rnd.nextFloat() * 300f;
                g.tx = g.x; g.ty = g.y;
                g.size = size; g.hp = 3f; g.eatT = 0; g.wT = 0; g.flash = 0;
                g.ox = -40f + rnd.nextFloat() * 80f;
                return;
            }
        }

        void dropMeat(float x, float y) {
            for (int k = 0; k < 2; k++) {
                int s = 0;
                for (int i = 0; i < 40; i++) if (!mon[i]) { s = i; break; }
                mon[s] = true; mt[s] = 0;
                mx[s] = x + (k == 0 ? -12f : 12f); my[s] = y + rnd.nextFloat() * 10f;
            }
        }

        void addCust() {
            int i = cn++;
            cNeed[i] = cTot[i] = 1 + rnd.nextInt(3);
            cPat[i] = cMax[i] = 25f + 12f * cNeed[i];
            cx[i] = W + 30f; cy[i] = 520f;
            cCol[i] = CCOL[rnd.nextInt(CCOL.length)];
        }

        void removeCust(int i) {
            for (int j = i; j < cn - 1; j++) {
                cNeed[j] = cNeed[j + 1]; cTot[j] = cTot[j + 1]; cCol[j] = cCol[j + 1];
                cPat[j] = cPat[j + 1]; cMax[j] = cMax[j + 1]; cx[j] = cx[j + 1]; cy[j] = cy[j + 1];
            }
            cn--;
        }

        // ---------- update ----------
        void update(float dt) {
            float m = (float) Math.sqrt(jx * jx + jy * jy);
            if (m > 0.05f) {
                float s = spd() * dt;
                float nx = px + jx * s, ny = py + jy * s;
                if (!hit(nx, py)) px = nx;
                if (!hit(px, ny)) py = ny;
                px = clamp(px, 14, W - 14);
                py = clamp(py, 14, H - 14);
                if (Math.abs(jx) > 0.15f) pfx = jx > 0 ? 1 : -1;
                bob += dt * 12f;
            } else bob = 0;

            for (int i = 0; i < 6; i++) {
                if (pg[i] < 1f) pg[i] = Math.min(1f, pg[i] + dt / 9f);
                else if (corn < cap() && near(px, py, patchX(i), patchY(i), 58f)) {
                    pg[i] = 0; corn++;
                    pop(patchX(i), patchY(i) - 30f, "+1", 0xFFFFE066);
                }
            }

            if (corn > 0 && trFood < TMAX && near(px, py, TX, TY, 95f)) {
                feedT += dt;
                if (feedT >= 0.12f) { feedT = 0; corn--; trFood += 1f; }
            } else feedT = 0;

            int alive = 0;
            for (Pig g : pigs) if (g.on) { alive++; updatePig(g, dt); }
            spawnT += dt;
            if (alive < maxPigs() && spawnT >= 6f) { spawnT = 0; spawnPig(0.45f, true); }

            atkCd -= dt;
            if (swing > 0) swing -= dt;
            if (atkCd <= 0) {
                Pig t = null;
                float best = 80f * 80f;
                for (Pig g : pigs) {
                    if (!g.on || g.size < 1f) continue;
                    float x = g.x - px, y = g.y - py, d = x * x + y * y;
                    if (d < best) { best = d; t = g; }
                }
                if (t != null) {
                    atkCd = 0.45f; swing = 0.2f;
                    t.hp -= dmg(); t.flash = 0.15f;
                    float x = t.x - px, y = t.y - py, d = (float) Math.sqrt(x * x + y * y) + 0.01f;
                    t.x += x / d * 8f; t.y += y / d * 8f;
                    pfx = x > 0 ? 1 : -1;
                    if (t.hp <= 0) { t.on = false; dropMeat(t.x, t.y); pop(t.x, t.y - 40f, "CUT!", 0xFFFF6B6B); }
                }
            }

            for (int i = 0; i < 40; i++) {
                if (!mon[i]) continue;
                mt[i] += dt;
                if (meat < cap() && mt[i] > 0.25f && near(px, py, mx[i], my[i], 70f)) { mon[i] = false; meat++; }
            }

            if (cn < 3) { custT += dt; if (custT >= 4f) { custT = 0; addCust(); } } else custT = 0;
            for (int i = cn - 1; i >= 0; i--) {
                cPat[i] -= dt;
                if (cPat[i] <= 0) { pop(cx[i], cy[i] - 110f, "Angry!", 0xFFFF6B6B); removeCust(i); }
            }
            float k = Math.min(1f, dt * 6f);
            for (int i = 0; i < cn; i++) { cx[i] += (700f + i * 65f - cx[i]) * k; cy[i] += (520f - cy[i]) * k; }

            if (meat > 0 && cn > 0 && near(px, py, SX, SY, 115f)) {
                giveT += dt;
                if (giveT >= 0.12f) {
                    giveT = 0; meat--; cNeed[0]--;
                    if (cNeed[0] <= 0) {
                        int pay = Math.round(cTot[0] * price() * (1f + 0.5f * cPat[0] / cMax[0]));
                        coins += pay;
                        pop(cx[0], cy[0] - 110f, "+" + pay, 0xFFFFD43B);
                        removeCust(0);
                    }
                }
            } else giveT = 0;

            for (int i = 0; i < 8; i++) if (ftt[i] > 0) { ftt[i] -= dt; fty[i] -= 30f * dt; }
        }

        void updatePig(Pig g, float dt) {
            if (g.flash > 0) g.flash -= dt;
            boolean hungry = g.size < 1f && trFood >= 1f;
            if (hungry) { g.tx = TX + g.ox; g.ty = TY + 30f; }
            else {
                g.wT -= dt;
                if (g.wT <= 0) {
                    g.wT = 1.5f + rnd.nextFloat() * 2.5f;
                    g.tx = 105f + rnd.nextFloat() * 390f;
                    g.ty = 125f + rnd.nextFloat() * 370f;
                }
            }
            float dx = g.tx - g.x, dy = g.ty - g.y, d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > 6f) {
                float s = (hungry ? 55f : 32f) * dt;
                g.x += dx / d * s; g.y += dy / d * s;
                if (Math.abs(dx) > 3f) g.face = dx > 0 ? 1 : -1;
                g.bob += dt * 8f;
            } else if (hungry) {
                g.eatT += dt;
                if (g.eatT >= 0.9f) { g.eatT = 0; trFood -= 1f; g.size = Math.min(1f, g.size + 0.2f); }
            }
        }

        // ---------- input ----------
        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked(), idx = e.getActionIndex();
            switch (a) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN: {
                    float x = e.getX(idx), y = e.getY(idx);
                    if (shop) { shopTap(x, y); break; }
                    float bx = sw - 110 * u, by = sh - 130 * u;
                    if (near(x, y, bx, by, 90 * u)) { shop = true; joyId = -1; jx = jy = 0; break; }
                    if (joyId == -1) { joyId = e.getPointerId(idx); joyAx = joyCx = x; joyAy = joyCy = y; jx = jy = 0; }
                    break;
                }
                case MotionEvent.ACTION_MOVE:
                    if (joyId != -1) {
                        int i = e.findPointerIndex(joyId);
                        if (i >= 0) {
                            float R = 110 * u;
                            float dx = e.getX(i) - joyAx, dy = e.getY(i) - joyAy;
                            float d = (float) Math.sqrt(dx * dx + dy * dy);
                            if (d > R) { dx = dx / d * R; dy = dy / d * R; }
                            jx = dx / R; jy = dy / R;
                            joyCx = joyAx + dx; joyCy = joyAy + dy;
                        }
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (a == MotionEvent.ACTION_CANCEL || e.getPointerId(idx) == joyId) { joyId = -1; jx = jy = 0; }
                    break;
            }
            return true;
        }

        void shopTap(float x, float y) {
            float pt = (sh - 1140 * u) / 2f;
            if (x < 60 * u || x > 1020 * u || y < pt || y > pt + 1140 * u || y > pt + 980 * u) { shop = false; return; }
            for (int i = 0; i < 5; i++) {
                float t = pt + 120 * u + i * 170 * u;
                if (y >= t && y <= t + 150 * u && x >= 700 * u && x <= 990 * u) {
                    if (lv[i] < MAXLV[i]) {
                        int c = cost(i);
                        if (coins >= c) { coins -= c; lv[i]++; }
                    }
                    return;
                }
            }
        }

        // ---------- render ----------
        @Override protected void onDraw(Canvas c) {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - last) / 1e9f);
            last = now;
            if (sw > 0) {
                if (!shop) update(dt);
                camX = clamp(px, vw / 2f, W - vw / 2f);
                camY = clamp(py, vh / 2f, H - vh / 2f);
                c.drawColor(0xFF5FA85A);
                c.save();
                c.translate(sw / 2f - camX * scale, sh / 2f - camY * scale);
                c.scale(scale, scale);
                drawWorld(c);
                c.restore();
                hud(c);
                if (shop) drawShop(c);
            }
            if (running) postInvalidateOnAnimation();
        }

        void rect(Canvas c, float l, float t, float rr, float b, int col) { p.setColor(col); r.set(l, t, rr, b); c.drawRect(r, p); }
        void rrect(Canvas c, float l, float t, float rr, float b, float rad, int col) { p.setColor(col); r.set(l, t, rr, b); c.drawRoundRect(r, rad, rad, p); }
        void oval(Canvas c, float x, float y, float rx, float ry, int col) { p.setColor(col); r.set(x - rx, y - ry, x + rx, y + ry); c.drawOval(r, p); }
        void circ(Canvas c, float x, float y, float rad, int col) { p.setColor(col); c.drawCircle(x, y, rad, p); }
        void shadow(Canvas c, float x, float y, float rx) { oval(c, x, y, rx, rx * 0.4f, 0x33000000); }
        void text(Canvas c, String s, float x, float y, float size, int col, Paint.Align al) {
            p.setTextSize(size); p.setColor(col); p.setTextAlign(al); c.drawText(s, x, y, p);
        }

        void hfence(Canvas c, float x1, float x2, float y) {
            for (float x = x1; x <= x2 + 0.1f; x += 40f) rect(c, x - 4, y - 22, x + 4, y + 4, 0xFF7A4B22);
            rect(c, x1, y - 17, x2, y - 11, 0xFFC48B52);
            rect(c, x1, y - 8, x2, y - 2, 0xFFB07A44);
        }

        void vfence(Canvas c, float x, float y1, float y2) {
            for (float y = y1; y <= y2 + 0.1f; y += 35f) rect(c, x - 4, y - 22, x + 4, y + 4, 0xFF7A4B22);
            rect(c, x - 3, y1 - 17, x + 3, y2 - 2, 0xFFC48B52);
        }

        void drawWorld(Canvas c) {
            rect(c, 0, 0, W, H, 0xFF86CF6E);
            for (int i = 0; i < 40; i++) oval(c, (i * 137) % 900, (i * 263) % 1100, 40, 16, 0x223A8F3A);
            for (int i = 0; i < BX.length; i++) {
                float x = BX[i], y = BY[i];
                oval(c, x, y + 4, 34, 11, 0x33000000);
                circ(c, x, y - 16, 22, 0xFF4FA050);
                circ(c, x - 16, y - 8, 15, 0xFF47934A);
                circ(c, x + 16, y - 8, 15, 0xFF5BB05A);
            }
            // pen floor
            rrect(c, 80, 100, 520, 520, 14, 0xFFD9B57C);
            for (int i = 0; i < 12; i++) oval(c, 120 + (i * 83) % 360, 140 + (i * 151) % 340, 22, 8, 0x22A57C3E);
            // field
            rrect(c, 70, 715, 440, 925, 16, 0xFF8E6039);
            for (int i = 0; i < 6; i++) {
                float x = patchX(i), y = patchY(i), g = pg[i];
                rrect(c, x - 50, y - 40, x + 50, y + 40, 10, 0xFF6E4527);
                p.setStrokeWidth(5f);
                for (int k = 0; k < 6; k++) {
                    float sx = x - 35 + (k % 3) * 35, sy = y - 14 + (k / 3) * 30;
                    p.setColor(0xFF4C9A2A);
                    c.drawLine(sx, sy, sx, sy - 6 - g * 26, p);
                    if (g >= 1f) circ(c, sx, sy - 34, 6, 0xFFFFD43B);
                    else circ(c, sx, sy - 8 - g * 26, 3.5f, 0xFF6CC24A);
                }
            }
            // trough
            rrect(c, TX - 52, TY - 18, TX + 52, TY + 14, 7, 0xFF6B4423);
            rrect(c, TX - 46, TY - 12, TX + 46, TY + 8, 5, 0xFF4A2E17);
            float fw = 92f * trFood / TMAX;
            if (fw > 2f) rrect(c, TX - 46, TY - 12, TX - 46 + fw, TY + 8, 5, 0xFFFFD43B);
            // stall
            oval(c, 700, 626, 95, 12, 0x33000000);
            rect(c, 620, 572, 780, 620, 0xFFF2F2F2);
            for (int k = 0; k < 8; k += 2) rect(c, 620 + k * 20, 572, 640 + k * 20, 620, 0xFFE04B3A);
            rect(c, 612, 550, 788, 574, 0xFFC98B4E);
            rect(c, 612, 550, 788, 556, 0xFFE0A869);
            // ground meat
            for (int i = 0; i < 40; i++) {
                if (!mon[i]) continue;
                float off = Math.max(0f, 14f * (float) Math.sin(Math.min(mt[i] * 6f, 3.14f)));
                oval(c, mx[i], my[i], 9, 4, 0x33000000);
                rrect(c, mx[i] - 8, my[i] - 10 - off, mx[i] + 8, my[i] - 2 - off, 3, 0xFFD6455A);
                rect(c, mx[i] - 6, my[i] - 9 - off, mx[i] + 6, my[i] - 7 - off, 0xFFF28B9B);
            }
            hfence(c, 80, 520, 100);
            vfence(c, 80, 100, 520);
            vfence(c, 520, 100, 520);

            int n = 0;
            for (int i = 0; i < pigs.length; i++) if (pigs[i].on) { kid[n] = i; ky[n] = pigs[i].y; n++; }
            for (int i = 0; i < cn; i++) { kid[n] = 100 + i; ky[n] = cy[i]; n++; }
            kid[n] = 200; ky[n] = py; n++;
            for (int i = 1; i < n; i++) {
                int id = kid[i]; float key = ky[i]; int j = i - 1;
                while (j >= 0 && ky[j] > key) { kid[j + 1] = kid[j]; ky[j + 1] = ky[j]; j--; }
                kid[j + 1] = id; ky[j + 1] = key;
            }
            for (int i = 0; i < n; i++) {
                int id = kid[i];
                if (id == 200) drawPlayer(c);
                else if (id >= 100) drawCust(c, id - 100);
                else drawPig(c, pigs[id]);
            }

            hfence(c, 80, 240, 520);
            hfence(c, 360, 520, 520);
            rect(c, 235, 490, 245, 524, 0xFF5E3A18);
            rect(c, 355, 490, 365, 524, 0xFF5E3A18);

            p.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < 8; i++) {
                if (ftt[i] <= 0) continue;
                int al = (int) (255 * Math.min(1f, ftt[i] * 2f));
                text(c, fts[i], ftx[i], fty[i], 24f, (ftc[i] & 0xFFFFFF) | (al << 24), Paint.Align.CENTER);
            }
        }

        void drawPig(Canvas c, Pig g) {
            float s = 0.72f + 0.5f * g.size, x = g.x, y = g.y;
            int f = g.face;
            float bb = (float) Math.sin(g.bob) * 1.5f;
            shadow(c, x, y + 2, 26 * s);
            int body = g.flash > 0 ? 0xFFFFFFFF : 0xFFF7A8B8;
            rect(c, x - 15 * s, y - 8 * s, x - 9 * s, y + 2, 0xFFE58A9D);
            rect(c, x + 9 * s, y - 8 * s, x + 15 * s, y + 2, 0xFFE58A9D);
            oval(c, x, y - 16 * s + bb, 24 * s, 16 * s, body);
            oval(c, x, y - 8 * s + bb, 20 * s, 7 * s, 0x22C2556B);
            circ(c, x - f * 24 * s, y - 18 * s + bb, 3 * s, 0xFFE58A9D);
            float hx = x + f * 20 * s, hy = y - 18 * s + bb;
            circ(c, hx, hy, 11 * s, body);
            oval(c, hx - f * 3 * s, hy - 10 * s, 4 * s, 5 * s, 0xFFE58A9D);
            oval(c, hx + f * 8 * s, hy + 3 * s, 6 * s, 5 * s, 0xFFFFC4CF);
            circ(c, hx + f * 9 * s, hy + 3 * s, 1.3f * s, 0xFFB56576);
            circ(c, hx + f * 2 * s, hy - 4 * s, 1.8f * s, 0xFF222222);
            float top = y - 48 * s;
            if (g.size >= 1f) {
                float a = (float) Math.sin(System.nanoTime() / 1.5e8) * 3f;
                path.reset();
                path.moveTo(x - 8, top - 8 + a); path.lineTo(x + 8, top - 8 + a); path.lineTo(x, top + 6 + a); path.close();
                p.setColor(0xFFFFD23F); c.drawPath(path, p);
            } else {
                float fr = clamp((g.size - 0.45f) / 0.55f, 0f, 1f);
                rrect(c, x - 17, top, x + 17, top + 5, 2.5f, 0x99000000);
                if (fr > 0.05f) rrect(c, x - 17, top, x - 17 + 34 * fr, top + 5, 2.5f, 0xFF7CE05A);
            }
            if (g.hp < 3f) {
                rrect(c, x - 17, top - 8, x + 17, top - 3, 2.5f, 0x99000000);
                rrect(c, x - 17, top - 8, x - 17 + 34 * Math.max(0f, g.hp) / 3f, top - 3, 2.5f, 0xFFE53935);
            }
        }

        void drawPlayer(Canvas c) {
            float x = px, y = py, b = (float) Math.abs(Math.sin(bob)) * 3f, lg = (float) Math.sin(bob) * 4f;
            shadow(c, x, y + 2, 17);
            rect(c, x - 8, y - 14, x - 2, y + lg * 0.4f, 0xFF2B4A9A);
            rect(c, x + 2, y - 14, x + 8, y - lg * 0.4f, 0xFF2B4A9A);
            rrect(c, x - 11, y - 37 - b, x + 11, y - 12 - b, 6, 0xFF3E7BE0);
            rect(c, x - 11, y - 22 - b, x + 11, y - 19 - b, 0xFF2B4A9A);
            circ(c, x, y - 47 - b, 10, 0xFFFFD1A6);
            oval(c, x, y - 54 - b, 13, 5, 0xFFD93B3B);
            rrect(c, x - 8, y - 63 - b, x + 8, y - 54 - b, 4, 0xFFD93B3B);
            circ(c, x + pfx * 4, y - 47 - b, 1.6f, 0xFF222222);
            // stack on back
            int n = Math.min(meat + corn, 12);
            float sx = x - pfx * 22;
            for (int i = 0; i < n; i++) {
                int col = i < meat ? 0xFFD6455A : 0xFFF2C94C;
                rrect(c, sx - 8, y - 22 - b - i * 6, sx + 8, y - 17 - b - i * 6, 2, col);
            }
            // cleaver
            float hx = x + pfx * 12, hy = y - 26 - b, tx, ty;
            if (swing > 0) {
                float a = -1.0f + 2.0f * (1f - swing / 0.2f);
                tx = hx + pfx * (float) Math.cos(a) * 32f; ty = hy + (float) Math.sin(a) * 32f;
            } else { tx = hx + pfx * 10f; ty = hy + 22f; }
            p.setStrokeWidth(5f); p.setColor(0xFF6B4423);
            c.drawLine(hx, hy, hx + (tx - hx) * 0.4f, hy + (ty - hy) * 0.4f, p);
            p.setStrokeWidth(8f); p.setColor(0xFFC9D1D6);
            c.drawLine(hx + (tx - hx) * 0.4f, hy + (ty - hy) * 0.4f, tx, ty, p);
            circ(c, hx, hy, 4, 0xFFFFD1A6);
        }

        void drawCust(Canvas c, int i) {
            float x = cx[i], y = cy[i];
            shadow(c, x, y + 2, 14);
            rect(c, x - 7, y - 14, x + 7, y, 0xFF3B3B4F);
            rrect(c, x - 10, y - 34, x + 10, y - 10, 6, cCol[i]);
            circ(c, x, y - 44, 10, 0xFFFFD1A6);
            oval(c, x, y - 51, 10, 6, 0xFF5A3A22);
            circ(c, x - 3.5f, y - 44, 1.4f, 0xFF222222);
            circ(c, x + 3.5f, y - 44, 1.4f, 0xFF222222);
            rrect(c, x - 30, y - 106, x + 30, y - 72, 10, 0xFFFFFFFF);
            path.reset();
            path.moveTo(x - 6, y - 73); path.lineTo(x + 6, y - 73); path.lineTo(x, y - 64); path.close();
            p.setColor(0xFFFFFFFF); c.drawPath(path, p);
            rrect(c, x - 24, y - 96, x - 6, y - 84, 4, 0xFFD6455A);
            text(c, NUM[cNeed[i]], x + 14, y - 82, 26f, 0xFF3A2A1A, Paint.Align.CENTER);
            float fr = clamp(cPat[i] / cMax[i], 0f, 1f);
            rrect(c, x - 30, y - 68 + 0, x + 30, y - 62, 3, 0x99000000);
            rrect(c, x - 30, y - 68, x - 30 + 60 * fr, y - 62, 3, fr > 0.5f ? 0xFF66BB6A : (fr > 0.25f ? 0xFFFFA726 : 0xFFE53935));
        }

        String hint() {
            if (meat > 0 && cn > 0) return "Take meat to the stall";
            for (Pig g : pigs) if (g.on && g.size >= 1f) return "Walk close to a fat pig to cut it";
            if (corn > 0 && trFood < TMAX) return "Pour corn into the trough";
            if (corn < cap()) return "Grab ripe corn from the field";
            return "Wait for pigs to grow";
        }

        void hud(Canvas c) {
            if (coins != shownCoins) { shownCoins = coins; coinStr = String.valueOf(coins); }
            int key = (corn * 100 + meat) * 100 + cap();
            if (key != bagKey) { bagKey = key; cornStr = corn + "/" + cap(); meatStr = meat + "/" + cap(); }
            rrect(c, 30 * u, 70 * u, 360 * u, 160 * u, 45 * u, 0x99000000);
            circ(c, 78 * u, 115 * u, 28 * u, 0xFFFFC107);
            circ(c, 78 * u, 115 * u, 18 * u, 0xFFFFE082);
            text(c, coinStr, 125 * u, 133 * u, 52 * u, 0xFFFFFFFF, Paint.Align.LEFT);
            rrect(c, 30 * u, 175 * u, 360 * u, 255 * u, 40 * u, 0x99000000);
            rrect(c, 55 * u, 197 * u, 95 * u, 233 * u, 8 * u, 0xFFF2C94C);
            text(c, cornStr, 125 * u, 233 * u, 44 * u, 0xFFFFFFFF, Paint.Align.LEFT);
            rrect(c, 30 * u, 270 * u, 360 * u, 350 * u, 40 * u, 0x99000000);
            rrect(c, 55 * u, 292 * u, 95 * u, 328 * u, 8 * u, 0xFFD6455A);
            text(c, meatStr, 125 * u, 328 * u, 44 * u, 0xFFFFFFFF, Paint.Align.LEFT);

            String h = hint();
            p.setTextSize(40 * u);
            float hw = p.measureText(h);
            rrect(c, 30 * u, sh - 150 * u, 30 * u + hw + 60 * u, sh - 70 * u, 40 * u, 0x99000000);
            text(c, h, 60 * u, sh - 97 * u, 40 * u, 0xFFFFFFFF, Paint.Align.LEFT);

            if (joyId != -1) {
                float R = 110 * u;
                circ(c, joyAx, joyAy, R, 0x33FFFFFF);
                circ(c, joyCx, joyCy, 48 * u, 0x88FFFFFF);
            }
            float bx = sw - 110 * u, by = sh - 130 * u;
            circ(c, bx, by, 70 * u, 0xFFFFA726);
            circ(c, bx, by, 58 * u, 0xFFFFB74D);
            text(c, "UP", bx, by + 18 * u, 48 * u, 0xFFFFFFFF, Paint.Align.CENTER);
            for (int i = 0; i < 5; i++)
                if (lv[i] < MAXLV[i] && coins >= cost(i)) { circ(c, bx + 48 * u, by - 48 * u, 14 * u, 0xFFE53935); break; }
        }

        void drawShop(Canvas c) {
            c.drawColor(0xB0000000);
            float pt = (sh - 1140 * u) / 2f;
            rrect(c, 60 * u, pt, 1020 * u, pt + 1140 * u, 40 * u, 0xFFFFF1CF);
            text(c, "UPGRADES", 540 * u, pt + 85 * u, 62 * u, 0xFF4A2E17, Paint.Align.CENTER);
            for (int i = 0; i < 5; i++) {
                float t = pt + 120 * u + i * 170 * u;
                rrect(c, 90 * u, t, 990 * u, t + 150 * u, 28 * u, 0xFFFFFFFF);
                text(c, NAMES[i], 120 * u, t + 62 * u, 48 * u, 0xFF3A2A1A, Paint.Align.LEFT);
                text(c, "Lv " + lv[i] + " / " + MAXLV[i], 120 * u, t + 118 * u, 38 * u, 0xFF8A6D4B, Paint.Align.LEFT);
                boolean max = lv[i] >= MAXLV[i];
                int cs = max ? 0 : cost(i);
                rrect(c, 700 * u, t + 25 * u, 970 * u, t + 125 * u, 24 * u, max ? 0xFFBDBDBD : (coins >= cs ? 0xFF4CAF50 : 0xFFE57373));
                text(c, max ? "MAX" : String.valueOf(cs), 835 * u, t + 90 * u, 46 * u, 0xFFFFFFFF, Paint.Align.CENTER);
            }
            rrect(c, 340 * u, pt + 1000 * u, 740 * u, pt + 1110 * u, 30 * u, 0xFF6D4C41);
            text(c, "CLOSE", 540 * u, pt + 1075 * u, 52 * u, 0xFFFFFFFF, Paint.Align.CENTER);
        }
    }
                  }
