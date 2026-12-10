package de.huehnerhockey;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class GameTest {
    private static void require(boolean value, String test) {
        if (!value) throw new AssertionError(test);
    }

    private static void simulation() {
        Match m = new Match(5, false);
        m.aim(0, -100, -100);
        for (int i = 0; i < 50; i++) m.tick();
        require(m.hens[0].x == Match.LEFT + Match.HEN, "Left wall clamps player");
        require(m.hens[0].y == Match.CENTER + Match.HEN + 3, "Player stays in own half");
        m.aim(1, 2000, 2000);
        for (int i = 0; i < 300; i++) m.tick();
        require(m.hens[1].y == Match.CENTER - Match.HEN - 3, "Other player stays in own half");
        require(m.rooster.x != 300, "Rooster moves independently");

        m = new Match(5, false);
        m.countdown = 0;
        m.egg.reset(50, Match.TOP + Match.EGG + 1);
        m.egg.vy = -640;
        m.tick();
        require(m.egg.vy > 0 && m.score[0] == 0, "End wall bounces outside goal");

        m = new Match(5, false);
        m.countdown = 0;
        m.egg.reset(300, 813);
        m.egg.vy = -200;
        m.tick();
        require(m.event == 2 && m.egg.vy > 400, "Tail contact produces strong popo pass");

        m = new Match(5, false);
        m.countdown = 0;
        m.egg.reset(300, 535);
        m.egg.vy = -270;
        m.tick();
        require(m.event == 3 && m.egg.vy > 0, "Rooster deflects egg");

        for (int goal = 0; goal < Match.WIN; goal++) {
            m.countdown = 0;
            m.egg.reset(300, Match.TOP - Match.EGG + 1);
            m.egg.vy = -640;
            m.tick();
            require(m.score[0] == goal + 1, "Goal counted once");
        }
        require(m.winner == 0, "Seventh goal ends the match");
        m.restart();
        require(m.winner == -1 && m.score[0] == 0 && m.countdown > 0, "Rematch resets state");
        m.countdown = 0;
        m.egg.reset(300, Match.BOTTOM + Match.EGG - 1);
        m.egg.vy = 640;
        m.tick();
        require(m.score[1] == 1, "Other goal scores in reverse direction");

        m = new Match(42, true);
        boolean botMoved = false, goal = false;
        for (int step = 0; step < 120 * 180; step++) {
            m.aim(0, 300 + 210 * (float) Math.sin(step * .038), 700 + 140 * (float) Math.sin(step * .021));
            m.tick();
            botMoved |= Math.abs(m.hens[1].x - 300) > 20;
            goal |= m.score[0] + m.score[1] > 0;
            require(Float.isFinite(m.egg.x) && m.egg.x >= Match.LEFT && m.egg.x <= Match.RIGHT, "Soak test: safe egg coordinates");
            require(Match.length(m.egg.vx, m.egg.vy) <= 1280.1f, "Soak test: egg speed bounded");
        }
        require(botMoved && goal, "Solo play moves both birds and scores");
    }

    private static void codec() throws IOException {
        Match m = new Match(7, false);
        m.score[1] = 3;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new Lan.Frame(m).write(new DataOutputStream(bytes));
        Lan.Frame same = new Lan.Frame(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        require(same.away == 3 && same.positions[12] == 300, "Wire preserves match coordinates and score");

        byte[] invalid = bytes.toByteArray();
        invalid[0] = 127;
        invalid[1] = (byte) 192;
        try {
            new Lan.Frame(new DataInputStream(new ByteArrayInputStream(invalid)));
            throw new AssertionError("Non-finite snapshot accepted");
        } catch (IOException expected) { }
    }

    private static class Listener implements Lan.Listener {
        final CountDownLatch began = new CountDownLatch(1);
        final CountDownLatch ended = new CountDownLatch(1);
        final CountDownLatch updates = new CountDownLatch(1);
        final CountDownLatch rematch = new CountDownLatch(1);
        final AtomicReference<Lan.Frame> state = new AtomicReference<>();
        volatile float y;
        volatile String error;

        public void begin() { began.countDown(); }
        public void frame(Lan.Frame value) { state.set(value); updates.countDown(); }
        public void move(float x, float y) { this.y = y; updates.countDown(); }
        public void restart() { rematch.countDown(); }
        public void ended(String message) { error = message; ended.countDown(); }
    }

    private static void network() throws Exception {
        Listener home = new Listener();
        Listener visitor = new Listener();
        Listener wrong = new Listener();
        try (Lan host = Lan.host("127.0.0.1", home)) {
            host.frame = new Lan.Frame(new Match(8, false));
            host.start();
            Thread.sleep(150);
            String invalidCode = host.code.equals("000000") ? "000001" : "000000";
            try (Lan impostor = Lan.join("127.0.0.1", invalidCode, wrong)) {
                impostor.start();
                require(wrong.ended.await(4, TimeUnit.SECONDS) && wrong.error.contains("Spielcode"), "Wrong code rejected");
                require(home.began.getCount() == 1, "Wrong code does not start game");
            }
            try (Lan guest = Lan.join("127.0.0.1", host.code, visitor)) {
                guest.aim(200, 150);
                guest.start();
                require(home.began.await(4, TimeUnit.SECONDS), "Host accepts valid room");
                require(visitor.began.await(4, TimeUnit.SECONDS), "Guest enters valid room");
                require(home.updates.await(4, TimeUnit.SECONDS) && home.y == 150, "Guest aim reaches host");
                require(visitor.updates.await(4, TimeUnit.SECONDS) && visitor.state.get().home == 0, "Host state reaches guest");
                guest.restart();
                require(home.rematch.await(4, TimeUnit.SECONDS), "Guest rematch request reaches host");
            }
            require(home.ended.await(4, TimeUnit.SECONDS), "Closing guest notifies host");
        }
    }

    public static void main(String[] args) throws Exception {
        simulation();
        codec();
        network();
        System.out.println("PASS: physics, solo soak, goals, rematch, wire validation and two TCP peers");
    }
}
