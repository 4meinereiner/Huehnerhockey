package de.huehnerhockey;

import java.util.Random;

/** Fixed-step simulation. Coordinates use a 600 by 960 portrait court. */
final class Match {
    static final float WIDTH = 600, HEIGHT = 960, CENTER = 480;
    static final float LEFT = 25, RIGHT = 575, TOP = 30, BOTTOM = 930;
    static final float GOAL_LEFT = 181, GOAL_RIGHT = 419;
    static final float EGG = 18, HEN = 40, ROOSTER = 38;
    static final float STEP = 1f / 120;
    static final int WIN = 7;

    static final class Body {
        float x, y, vx, vy, tx, ty, angle;
        final float radius;

        Body(float radius, float x, float y) {
            this.radius = radius;
            reset(x, y);
        }

        void reset(float x, float y) {
            this.x = tx = x;
            this.y = ty = y;
            vx = vy = 0;
        }
    }

    final Body[] hens = {new Body(HEN, 300, 770), new Body(HEN, 300, 190)};
    final Body rooster = new Body(ROOSTER, 300, CENTER);
    final Body egg = new Body(EGG, 300, CENTER);
    final int[] score = new int[2];
    final Random random;
    boolean bot;
    int winner = -1;
    int eventId;
    int event;
    float countdown = 2.4f;
    float clock;
    float kickCooldown;
    float hitCooldown;
    float botDecision;
    int serveDirection = 1;

    Match(long seed, boolean bot) {
        this.bot = bot;
        random = new Random(seed);
        hens[1].angle = 180;
    }

    void aim(int side, float x, float y) {
        Body hen = hens[side];
        if (!Float.isFinite(x) || !Float.isFinite(y)) return;
        hen.tx = clamp(x, LEFT + HEN, RIGHT - HEN);
        hen.ty = side == 0 ? clamp(y, CENTER + HEN + 3, BOTTOM - HEN)
                : clamp(y, TOP + HEN, CENTER - HEN - 3);
    }

    void restart() {
        score[0] = score[1] = 0;
        winner = -1;
        prepare(1);
    }

    private void prepare(int direction) {
        hens[0].reset(300, 770);
        hens[1].reset(300, 190);
        hens[0].angle = 0;
        hens[1].angle = 180;
        rooster.reset(300, CENTER);
        egg.reset(300, CENTER);
        serveDirection = direction;
        countdown = 2.4f;
        hitCooldown = kickCooldown = 0;
    }

    void tick() {
        if (winner >= 0) return;
        clock += STEP;
        hitCooldown = Math.max(0, hitCooldown - STEP);
        kickCooldown = Math.max(0, kickCooldown - STEP);
        if (bot && (botDecision -= STEP) <= 0) {
            botDecision = .11f;
            float lead = egg.x + egg.vx * .26f + (float) Math.sin(clock * 2.1) * 28;
            boolean attack = countdown <= 0 && egg.y < CENTER - 20;
            aim(1, attack ? lead : 300 + (egg.x - 300) * .46f,
                    attack ? clamp(egg.y - 36, 90, 423) : 180);
        }
        move(hens[0], 1350);
        move(hens[1], bot ? 680 : 1350);
        rooster.tx = 300 + 187 * (float) Math.sin(clock * .79);
        rooster.ty = CENTER + 58 * (float) Math.sin(clock * 1.63);
        move(rooster, 245);

        if (countdown > 0) {
            countdown = Math.max(0, countdown - STEP);
            if (countdown == 0) {
                egg.vx = (random.nextFloat() - .5f) * 395;
                egg.vy = 425 * serveDirection;
                signal(5);
            }
            return;
        }

        egg.x += egg.vx * STEP;
        egg.y += egg.vy * STEP;
        collide(hens[0], false);
        collide(hens[1], false);
        collide(rooster, true);
        if (egg.x < LEFT + EGG) {
            egg.x = LEFT + EGG;
            if (egg.vx < 0) { egg.vx *= -.94f; contact(1); }
        } else if (egg.x > RIGHT - EGG) {
            egg.x = RIGHT - EGG;
            if (egg.vx > 0) { egg.vx *= -.94f; contact(1); }
        }

        // Rounded goal posts still collide while the opening itself has no end wall.
        post(GOAL_LEFT, TOP); post(GOAL_RIGHT, TOP);
        post(GOAL_LEFT, BOTTOM); post(GOAL_RIGHT, BOTTOM);
        if (egg.x <= GOAL_LEFT || egg.x >= GOAL_RIGHT) {
            if (egg.y < TOP + EGG && egg.vy < 0) {
                egg.y = TOP + EGG; egg.vy *= -.94f; contact(1);
            }
            if (egg.y > BOTTOM - EGG && egg.vy > 0) {
                egg.y = BOTTOM - EGG; egg.vy *= -.94f; contact(1);
            }
        }
        if (egg.y < TOP - EGG) { goal(0); return; }
        if (egg.y > BOTTOM + EGG) { goal(1); return; }

        egg.vx *= .9984f;
        egg.vy *= .9984f;
        float speed = length(egg.vx, egg.vy);
        if (speed > 1280) {
            egg.vx *= 1280 / speed;
            egg.vy *= 1280 / speed;
        }
    }

    private void move(Body b, float speed) {
        float dx = b.tx - b.x, dy = b.ty - b.y;
        float distance = length(dx, dy);
        float fraction = distance == 0 ? 0 : Math.min(1, speed * STEP / distance);
        b.vx = dx * fraction / STEP;
        b.vy = dy * fraction / STEP;
        b.x += dx * fraction;
        b.y += dy * fraction;
        if (distance > 4) {
            float desired = (float) Math.toDegrees(Math.atan2(b.vx, -b.vy));
            float delta = ((desired - b.angle + 540) % 360 + 360) % 360 - 180;
            b.angle = (b.angle + clamp(delta, -8, 8)) % 360;
        }
    }

    private void post(float x, float y) {
        bounce(x, y, 0, 0, EGG + 6, 1, 0);
    }

    private void collide(Body body, boolean isRooster) {
        float angle = (float) Math.toRadians(body.angle);
        float dx = egg.x - body.x, dy = egg.y - body.y;
        boolean tail = dx * -(float) Math.sin(angle) + dy * (float) Math.cos(angle) > body.radius * .42f;
        int sound = isRooster ? 3 : tail && kickCooldown == 0 ? 2 : 1;
        float impulse = isRooster ? 145 : sound == 2 ? 300 : 75;
        if (bounce(body.x, body.y, body.vx, body.vy, body.radius + EGG, sound, impulse) && sound == 2) {
            kickCooldown = .42f;
        }
    }

    private boolean bounce(float x, float y, float vx, float vy, float radius, int sound, float extra) {
        float dx = egg.x - x, dy = egg.y - y;
        float distance = length(dx, dy);
        if (distance >= radius) return false;
        float nx = distance > .001f ? dx / distance : 0;
        float ny = distance > .001f ? dy / distance : 1;
        egg.x = x + nx * (radius + .1f);
        egg.y = y + ny * (radius + .1f);
        float toward = (egg.vx - vx) * nx + (egg.vy - vy) * ny;
        if (toward >= 0) return false;
        float power = -toward * 1.75f + extra;
        egg.vx += nx * power;
        egg.vy += ny * power;
        contact(sound);
        return true;
    }

    private void goal(int side) {
        score[side]++;
        signal(4);
        if (score[side] >= WIN) {
            winner = side;
            egg.vx = egg.vy = 0;
        } else {
            prepare(side == 0 ? -1 : 1);
        }
    }

    private void contact(int sound) {
        if (hitCooldown > 0) return;
        signal(sound);
        hitCooldown = .075f;
    }

    private void signal(int sound) { event = sound; eventId++; }

    static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    static float length(float x, float y) { return (float) Math.sqrt(x * x + y * y); }
}
