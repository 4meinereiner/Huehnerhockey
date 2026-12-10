package de.huehnerhockey;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Blocking I/O runs on one worker. Only the host advances the shared match. */
final class Lan implements AutoCloseable {
    static final int PORT = 37541;
    static final int VERSION = 0x48483101;
    static final int TIMEOUT = 3000;
    static final int MOVE = 1, RESTART = 2, IDLE = 0;

    static final class Frame {
        final float[] positions = new float[15];
        final int home, away, winner, event, eventId;
        final float countdown;

        Frame(Match m) {
            copy(m.hens[0], 0);
            copy(m.hens[1], 4);
            copy(m.rooster, 8);
            positions[12] = m.egg.x; positions[13] = m.egg.y;
            positions[14] = m.clock;
            home = m.score[0]; away = m.score[1];
            winner = m.winner; event = m.event; eventId = m.eventId; countdown = m.countdown;
        }

        private void copy(Match.Body b, int i) {
            positions[i] = b.x; positions[i + 1] = b.y;
            positions[i + 2] = b.angle;
            positions[i + 3] = Match.length(b.vx, b.vy);
        }

        Frame(DataInputStream in) throws IOException {
            for (int i = 0; i < positions.length; i++) {
                positions[i] = in.readFloat();
                if (!Float.isFinite(positions[i]) || Math.abs(positions[i]) > 1e7f) throw new IOException("Ungültiges Spielfeld.");
            }
            home = in.readUnsignedByte(); away = in.readUnsignedByte();
            winner = in.readByte(); event = in.readUnsignedByte();
            eventId = in.readInt(); countdown = in.readFloat();
            if (home > Match.WIN || away > Match.WIN || winner < -1 || winner > 1 || event > 5
                    || !Float.isFinite(countdown) || countdown < 0 || countdown > 3) throw new IOException("Ungültiger Spielstand.");
        }

        void write(DataOutputStream out) throws IOException {
            for (float value : positions) out.writeFloat(value);
            out.writeByte(home); out.writeByte(away); out.writeByte(winner);
            out.writeByte(event); out.writeInt(eventId); out.writeFloat(countdown);
        }
    }

    interface Listener {
        void begin();
        void frame(Frame frame);
        void move(float x, float y);
        void restart();
        void ended(String message);
    }

    private static final class Input {
        final float x, y;
        Input(float x, float y) { this.x = x; this.y = y; }
    }

    private final Listener listener;
    private final boolean host;
    private final String address;
    final String code;
    private volatile boolean closed;
    private volatile ServerSocket server;
    private volatile Socket socket;
    volatile Frame frame;
    private volatile Input input;
    private final java.util.concurrent.atomic.AtomicBoolean restart = new java.util.concurrent.atomic.AtomicBoolean();

    private Lan(boolean host, String address, String code, Listener listener) {
        this.host = host; this.address = address; this.code = code; this.listener = listener;
    }

    static Lan host(String address, Listener listener) {
        return new Lan(true, address, String.format(Locale.ROOT, "%06d", new SecureRandom().nextInt(1_000_000)), listener);
    }

    static Lan join(String address, String code, Listener listener) {
        return new Lan(false, address, code, listener);
    }

    void start() { new Thread(this::run, "Huehnerhockey-LAN").start(); }
    void aim(float x, float y) { input = new Input(x, y); }
    void restart() { restart.set(true); }

    private void run() {
        try {
            if (host) serve();
            else connect();
        } catch (IOException e) {
            if (!closed) listener.ended(e instanceof SocketTimeoutException
                    ? "Die Verbindung antwortet nicht mehr." : e.getMessage() == null ? "Verbindung verloren." : e.getMessage());
        } finally {
            close();
        }
    }

    private void serve() throws IOException {
        ServerSocket waiting = new ServerSocket();
        server = waiting;
        if (closed) { waiting.close(); return; }
        waiting.setReuseAddress(true);
        waiting.bind(new InetSocketAddress(InetAddress.getByName(address), PORT), 2);
        while (!closed) {
            Socket peer = waiting.accept();
            socket = peer;
            if (closed) { peer.close(); return; }
            try (Socket connection = peer) {
                prepare(connection);
                DataInputStream in = reader(connection);
                DataOutputStream out = writer(connection);
                boolean allowed;
                try {
                    allowed = in.readInt() == VERSION && in.readInt() == Integer.parseInt(code);
                    out.writeBoolean(allowed);
                    out.flush();
                } catch (IOException invalidVisitor) {
                    continue;
                }
                if (!allowed) {
                    try { Thread.sleep(350); } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); return; }
                    continue;
                }
                waiting.close();
                listener.begin();
                exchange(in, out);
                return;
            }
        }
    }

    private void connect() throws IOException {
        try (Socket peer = new Socket()) {
            socket = peer;
            if (closed) return;
            try {
                peer.connect(new InetSocketAddress(InetAddress.getByName(address), PORT), TIMEOUT);
            } catch (IOException e) {
                throw new IOException("Spiel nicht erreichbar. Prüfe WLAN und Spieladresse.", e);
            }
            prepare(peer);
            DataInputStream in = reader(peer);
            DataOutputStream out = writer(peer);
            out.writeInt(VERSION);
            out.writeInt(Integer.parseInt(code));
            out.flush();
            if (!in.readBoolean()) throw new IOException("Spielcode oder Spielversion stimmt nicht.");
            listener.begin();
            exchange(in, out);
        }
    }

    private void exchange(DataInputStream in, DataOutputStream out) throws IOException {
        while (!closed) {
            long start = System.nanoTime();
            if (host) {
                int command = in.readUnsignedByte();
                if (command == MOVE) {
                    float x = in.readFloat(), y = in.readFloat();
                    if (!Float.isFinite(x) || !Float.isFinite(y)) throw new IOException("Ungültige Spielbewegung.");
                    listener.move(x, y);
                } else if (command == RESTART) listener.restart();
                else if (command != IDLE) throw new IOException("Unbekannter Spielbefehl.");
                Frame current = frame;
                if (current == null) throw new IOException("Spielstart fehlgeschlagen.");
                current.write(out);
                out.flush();
            } else {
                Input current = input;
                int command = restart.getAndSet(false) ? RESTART : current == null ? IDLE : MOVE;
                out.writeByte(command);
                if (command == MOVE) { out.writeFloat(current.x); out.writeFloat(current.y); }
                out.flush();
                listener.frame(new Frame(in));
                long sleep = 17_000_000L - (System.nanoTime() - start);
                if (sleep > 0) {
                    try { TimeUnit.NANOSECONDS.sleep(sleep); }
                    catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
                }
            }
        }
    }

    private static void prepare(Socket peer) throws SocketException {
        peer.setTcpNoDelay(true);
        peer.setSoTimeout(TIMEOUT);
    }

    private static DataInputStream reader(Socket peer) throws IOException {
        return new DataInputStream(new BufferedInputStream(peer.getInputStream()));
    }

    private static DataOutputStream writer(Socket peer) throws IOException {
        return new DataOutputStream(new BufferedOutputStream(peer.getOutputStream()));
    }

    @Override public void close() {
        closed = true;
        try { if (server != null) server.close(); } catch (IOException ignored) { }
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
    }
}
