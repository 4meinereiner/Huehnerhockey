package de.huehnerhockey;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Picture;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

final class Arena extends View {
    private static final int CREAM = 0xfffcf2d6, INK = 0xff132b27;
    private static final int GOLD = 0xffffcf73, AQUA = 0xff80eed0, RED = 0xfff98668;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private final Picture court = new Picture();
    private final Typeface type = Typeface.create("sans-serif-black", Typeface.BOLD);
    private final Match match;
    private final boolean visiting;
    private final Lan lan;
    private final MainActivity owner;
    private final float[] drawing = new float[15];
    private final float[][] trail = new float[14][2];
    private volatile Lan.Frame latest;
    private float scale, left, top, accumulator, effect;
    private long previous;
    private boolean running;
    private boolean seeded;
    private int pointer = -1, lastEvent, sound, winner = -1;
    private float effectX, effectY;
    private int trailHead;
    private final Choreographer.FrameCallback frames = this::frame;

    Arena(Context context, Match match, Lan lan, boolean visiting) {
        super(context);
        this.owner = (MainActivity) context;
        this.match = match;
        this.lan = lan;
        this.visiting = visiting;
        field(court.beginRecording((int) Match.WIDTH, (int) Match.HEIGHT));
        court.endRecording();
        setKeepScreenOn(true);
        setContentDescription("Spielfeld. Ziehe dein Huhn in der unteren Hälfte.");
    }

    void accept(Lan.Frame value) { latest = value; }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        Choreographer.getInstance().postFrameCallback(frames);
    }

    void halt() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(frames);
    }

    @Override protected void onDetachedFromWindow() {
        halt();
        super.onDetachedFromWindow();
    }

    private void frame(long now) {
        if (!running) return;
        float dt = previous == 0 ? 0 : Math.min(.055f, (now - previous) / 1e9f);
        previous = now;
        if (!visiting) {
            owner.applyRemoteMove();
            accumulator += dt;
            while (accumulator >= Match.STEP) {
                match.tick();
                accumulator -= Match.STEP;
            }
            latest = new Lan.Frame(match);
            if (lan != null) lan.frame = latest;
        }
        Lan.Frame view = latest;
        if (view != null) {
            boolean snap = !seeded || (view.event == 4 && view.eventId != lastEvent);
            if (snap) {
                System.arraycopy(view.positions, 0, drawing, 0, drawing.length);
                clearTrail();
            } else {
                float mix = visiting ? Math.min(1, dt * 30) : 1;
                for (int i = 0; i < drawing.length; i++) {
                    if (i == 2 || i == 6 || i == 10) {
                        float delta = ((view.positions[i] - drawing[i] + 540) % 360 + 360) % 360 - 180;
                        drawing[i] += delta * mix;
                    } else drawing[i] += (view.positions[i] - drawing[i]) * mix;
                }
            }
            seeded = true;
            if (view.eventId != lastEvent) {
                lastEvent = view.eventId;
                sound = view.event;
                effect = sound == 4 ? .88f : .45f;
                effectX = drawing[12];
                effectY = drawing[13];
                owner.play(sound);
            }
            if (view.countdown > 0) clearTrail();
            else {
                trailHead = (trailHead + 1) % trail.length;
                trail[trailHead][0] = drawing[12];
                trail[trailHead][1] = drawing[13];
            }
            if (winner != view.winner) {
                winner = view.winner;
                owner.roundFinished(winner < 0 ? null : winner == (visiting ? 1 : 0));
            }
        }
        effect = Math.max(0, effect - dt);
        invalidate();
        Choreographer.getInstance().postFrameCallback(frames);
    }

    private void clearTrail() {
        for (float[] point : trail) {
            point[0] = drawing[12];
            point[1] = drawing[13];
        }
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        scale = Math.min((w - 12) / Match.WIDTH, (h - 12) / Match.HEIGHT);
        left = (w - Match.WIDTH * scale) / 2;
        top = (h - Match.HEIGHT * scale) / 2;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) pointer = event.getPointerId(0);
        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP
                || (action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(event.getActionIndex()) == pointer)) {
            pointer = -1;
            return true;
        }
        int index = event.findPointerIndex(pointer);
        if (index >= 0 && scale > 0) {
            float x = (event.getX(index) - left) / scale;
            float y = (event.getY(index) - top) / scale;
            if (visiting) {
                float guestY = Match.clamp(y, Match.CENTER + Match.HEN + 3, Match.BOTTOM - Match.HEN);
                if (lan != null) lan.aim(Match.WIDTH - x, Match.HEIGHT - guestY);
            } else match.aim(0, x, y);
        }
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.drawColor(0xff102822);
        if (scale <= 0) return;
        c.save();
        c.translate(left, top);
        c.scale(scale, scale);
        c.drawPicture(court);
        if (seeded) {
            if (visiting) { c.translate(Match.WIDTH, Match.HEIGHT); c.rotate(180, 0, 0); }
            for (int i = 1; i < trail.length; i += 2) {
                int index = (trailHead + i) % trail.length;
                circle(c, trail[index][0], trail[index][1], i * .62f, Color.argb(i * 5, 255, 213, 122));
            }
            chicken(c, drawing[0], drawing[1], drawing[2], drawing[3], AQUA, false, drawing[14]);
            chicken(c, drawing[4], drawing[5], drawing[6], drawing[7], RED, false, drawing[14]);
            chicken(c, drawing[8], drawing[9], drawing[10], drawing[11], GOLD, true, drawing[14]);
            egg(c, drawing[12], drawing[13], drawing[14]);
            if (effect > 0) particles(c);
        }
        c.restore();

        Lan.Frame f = latest;
        if (f == null) return;
        c.save();
        c.translate(left, top);
        c.scale(scale, scale);
        if (f.countdown > 0 && f.winner < 0) {
            ring(c, 300, 480, 66, 0x6633533b, 10);
            circle(c, 300, 480, 54, INK);
            text(c, Integer.toString((int) Math.ceil(f.countdown)), 300, 498, 55, CREAM);
            text(c, f.home + f.away == 0 ? "EI IN SICHT" : "NÄCHSTES EI", 300, 574, 23, CREAM);
        } else if (effect > .12f && sound >= 2 && sound <= 4) {
            float x = visiting ? Match.WIDTH - effectX : effectX;
            float y = visiting ? Match.HEIGHT - effectY : effectY;
            String words = sound == 4 ? "EI, EI, TOR!" : sound == 3 ? "KIKERIKI!" : "POPO-PASS!";
            y = sound == 4 ? 475 : Match.clamp(y - 87, 130, 830);
            x = sound == 4 ? 300 : Match.clamp(x, 115, 485);
            text(c, words, x + 2, y + 3, sound == 4 ? 43 : 25, INK);
            text(c, words, x, y, sound == 4 ? 43 : 25, GOLD);
        }
        label(c, 114, (visiting ? "MINZE" : match.bot ? "KOMPUTER" : "KORALLE") + "   " + (visiting ? f.home : f.away),
                visiting ? AQUA : RED);
        label(c, 853, "DU   " + (visiting ? f.away : f.home), visiting ? RED : AQUA);
        c.restore();
    }

    private void field(Canvas c) {
        fill(0xff382c23);
        c.drawRoundRect(6, 8, 594, 952, 31, 31, p);
        fill(0xff8a5638);
        c.drawRoundRect(8, 5, 592, 947, 31, 31, p);
        fill(0xff4a3828);
        c.drawRoundRect(19, 20, 581, 938, 23, 23, p);
        p.setShader(new LinearGradient(0, 28, 590, 935, 0xff183c33, 0xff285943, Shader.TileMode.CLAMP));
        c.drawRoundRect(25, 30, 575, 930, 19, 19, p);
        p.setShader(null);

        for (int row = 0; row < 17; row++) {
            for (int col = 0; col < 11; col++) {
                float x = 44 + col * 50 + (row % 2) * 7;
                float y = 55 + row * 53;
                circle(c, x, y, 1 + (row + col) % 3 * .28f, 0x307ee4a7);
            }
        }
        float[] corners = {31, 567};
        for (float x : corners) for (int i = 0; i < 10; i++) {
            circle(c, x, 49 + i * 95, 4, 0xffdfae74);
        }
        ring(c, 300, 480, 116, 0x46c9e6ae, 3);
        ring(c, 300, 480, 92, 0x27e2ecbb, 1.5f);
        for (int x = 44; x < 565; x += 22) {
            line(c, x, 480, x + 10, 480, 0x75acc597, 2);
        }
        float[] ends = {30, 930};
        for (int z = 0; z < ends.length; z++) {
            float y = ends[z];
            float dir = z == 0 ? 1 : -1;
            int color = (z == 0) == visiting ? AQUA : RED;
            rect.set(106, Math.min(y, y + dir * 100), 494, Math.max(y, y + dir * 100));
            p.setColor(color & 0x00ffffff | 0x50000000);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3);
            c.drawRoundRect(rect, 24, 24, p);
            p.setStyle(Paint.Style.FILL);
            fill(INK);
            c.drawRoundRect(181, y - 16, 419, y + 16, 12, 12, p);
            for (int x = 192; x <= 408; x += 12) line(c, x, y - 10, x, y + 10, 0x66599385, 1);
            line(c, 183, y - dir * 12, 417, y - dir * 12, color, 5);
            circle(c, 181, y, 7, CREAM); circle(c, 419, y, 7, CREAM);
        }
    }

    private void label(Canvas c, float y, String name, int tint) {
        fill(0xcc162e28);
        c.drawRoundRect(199, y - 27, 401, y + 9, 18, 18, p);
        text(c, name, 300, y - 2, 20, tint);
    }

    private void chicken(Canvas c, float x, float y, float theta, float speed, int color, boolean rooster, float time) {
        c.save();
        c.translate(x, y);
        circle(c, 2, 8, 41, 0x44132319);
        ring(c, 0, 0, 43, color, rooster ? 3 : 4);
        c.rotate(theta);
        float stride = (float) Math.sin(time * (rooster ? 14 : 19) + x * .02f) * Math.min(1, speed / 230) * 8;
        oval(c, -24, 19 + stride, -11, 42 + stride, 0xffed9b52);
        oval(c, 11, 19 - stride, 24, 42 - stride, 0xffed9b52);
        // Three sweeping tail feathers make the rear of each bird readable at a glance.
        c.save(); c.rotate(-29); oval(c, -21, 13, -5, rooster ? 57 : 48, color); c.restore();
        c.save(); c.rotate(27); oval(c, 5, 13, 21, rooster ? 57 : 48, color); c.restore();
        oval(c, -10, 16, 10, rooster ? 57 : 52, rooster ? 0xff508f78 : 0xffead5a9);
        oval(c, -32, -25, 32, 34, 0xffcfb688);
        oval(c, -31, -29, 31, 28, CREAM);
        oval(c, -27, -6, -6, 26, color);
        oval(c, 6, -6, 27, 26, color);
        oval(c, -22, -9, -10, 11, 0x99ffffff);
        oval(c, 9, -9, 21, 11, 0x99ffffff);
        oval(c, -22, -36, 22, -2, CREAM);
        circle(c, -10, -26, 5, INK); circle(c, 10, -26, 5, INK);
        circle(c, -11, -28, 1.6f, Color.WHITE); circle(c, 9, -28, 1.6f, Color.WHITE);
        path.reset(); path.moveTo(-8, -31); path.lineTo(1, -45); path.lineTo(8, -31); path.close();
        fill(0xfff3a24e); c.drawPath(path, p);
        oval(c, -7, -48, 3, -34, 0xffde6852);
        if (rooster) {
            oval(c, 0, -57, 11, -36, 0xfff47955);
            oval(c, -14, -53, -3, -37, 0xfff47955);
        }
        c.restore();
    }

    private void egg(Canvas c, float x, float y, float time) {
        c.save();
        c.translate(x, y);
        oval(c, -17, -11, 20, 22, 0x66302720);
        c.rotate(time * 180);
        oval(c, -15, -20, 15, 20, 0xffedcc8f);
        oval(c, -13, -20, 13, 15, 0xfffff1cb);
        oval(c, -7, -14, 0, -3, Color.WHITE);
        circle(c, 5, 5, 1.4f, 0xffbc8e54);
        circle(c, -2, 9, 1.6f, 0xffbc8e54);
        c.restore();
    }

    private void particles(Canvas c) {
        float total = sound == 4 ? .88f : .45f;
        float progress = 1 - effect / total;
        float radius = 30 + progress * (sound == 4 ? 185 : 82);
        int color = (int) (200 * effect / total) << 24 | (GOLD & 0xffffff);
        for (int i = 0; i < 12; i++) {
            double theta = i * Math.PI / 6 + progress;
            float x = effectX + radius * (float) Math.cos(theta);
            float y = effectY + radius * (float) Math.sin(theta);
            circle(c, x, y, (1 - progress) * 6 + 1, color);
        }
    }

    private void fill(int color) { p.setStyle(Paint.Style.FILL); p.setColor(color); }

    private void circle(Canvas c, float x, float y, float r, int color) {
        fill(color); c.drawCircle(x, y, r, p);
    }

    private void ring(Canvas c, float x, float y, float r, int color, float width) {
        p.setColor(color); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(width);
        c.drawCircle(x, y, r, p); p.setStyle(Paint.Style.FILL);
    }

    private void oval(Canvas c, float x, float y, float right, float bottom, int color) {
        fill(color); c.drawOval(x, y, right, bottom, p);
    }

    private void line(Canvas c, float x, float y, float right, float bottom, int color, float width) {
        fill(color); p.setStrokeWidth(width); p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x, y, right, bottom, p);
    }

    private void text(Canvas c, String text, float x, float y, float size, int color) {
        fill(color); p.setTypeface(type);
        p.setTextAlign(Paint.Align.CENTER); p.setTextSize(size); c.drawText(text, x, y, p);
    }
}
