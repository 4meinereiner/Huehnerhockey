package de.huehnerhockey;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;

public final class MainActivity extends Activity {
    private static final int CREAM = 0xfffcf2d6, LIGHT = 0xffc7decd, INK = 0xff132b27;
    private static final int AQUA = 0xff80eed0, GOLD = 0xffffcf73, PANEL = 0xff24483b;
    private final int[] effects = new int[6];
    private SoundPool audio;
    private boolean muted;
    private LinearLayout root;
    private Arena arena;
    private Match match;
    private Lan lan;
    private TextView status;
    private Button again;
    private boolean visiting;
    private boolean stopped;
    private boolean atHome;
    private int generation;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        muted = getPreferences(MODE_PRIVATE).getBoolean("muted", false);
        audio = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        String[] clips = {"", "tap", "cluck", "rooster", "goal", "serve"};
        for (int i = 1; i < clips.length; i++) {
            int id = getResources().getIdentifier(clips[i], "raw", getPackageName());
            if (id != 0) effects[i] = audio.load(this, id, 1);
        }
        home("");
    }

    private void home(String message) {
        disconnect();
        if (stopped || isFinishing()) return;
        LinearLayout page = page(true);
        atHome = true;
        TextView tag = label("STALLSPORT", 13, AQUA, true);
        tag.setLetterSpacing(.19f);
        page.addView(tag);
        TextView title = label("Hühner\nhockey", 48, CREAM, true);
        title.setLineSpacing(-dp(4), 1);
        page.addView(title);
        TextView hint = label("Ein Ei. Zwei Hühner. Ein Hahn, der sich einmischt.", 16, LIGHT, false);
        hint.setPadding(0, dp(9), 0, dp(15));
        page.addView(hint);
        TextView illustration = label("◌  •  🐔  🥚  🐓  •  ◌", 29, GOLD, false);
        illustration.setGravity(Gravity.CENTER);
        illustration.setBackground(background(0xff24483b, 19));
        add(page, illustration, 66, 0, 15);

        add(page, button("Gegen den Computer spielen", AQUA, INK, () -> {
            match = new Match(System.nanoTime(), true);
            visiting = false;
            showMatch();
        }), 55, 0, 8);
        add(page, button("WLAN-Spiel eröffnen", GOLD, INK, this::host), 55, 0, 8);
        add(page, button("WLAN-Spiel beitreten", PANEL, CREAM, this::joinForm), 55, 0, 16);

        TextView instructions = label("Zieh dein Huhn mit dem Finger. Dreh dem Ei das Hinterteil zu für einen Popo-Pass. Wer zuerst sieben Tore schießt, gewinnt.", 14, LIGHT, false);
        add(page, instructions, -2, 0, 12);
        Button sound = button(soundLabel(), PANEL, CREAM, () -> {});
        sound.setOnClickListener(v -> { toggleSound(); sound.setText(soundLabel()); });
        add(page, sound, 48, 0, 4);
        if (!message.isEmpty()) add(page, label(message, 15, GOLD, true), -2, 10, 0);
    }

    private void host() {
        String address = wifiAddress();
        if (address == null) {
            home("Verbinde beide Geräte mit demselben WLAN oder nutze einen von einem dritten Gerät bereitgestellten Hotspot.");
            return;
        }
        int attempt = ++generation;
        match = new Match(System.nanoTime(), false);
        visiting = false;
        Lan connection = Lan.host(address, listener(attempt));
        lan = connection;
        connection.frame = new Lan.Frame(match);
        LinearLayout page = page(true);
        page.addView(label("WLAN-Spiel", 34, CREAM, true));
        add(page, label("Öffne auf dem zweiten Gerät „WLAN-Spiel beitreten“ und gib diese Daten ein.", 16, LIGHT, false), -2, 12, 18);
        TextView connectionInfo = label(address + "\nSpielcode " + connection.code, 26, GOLD, true);
        connectionInfo.setGravity(Gravity.CENTER);
        connectionInfo.setBackground(background(PANEL, 18));
        add(page, connectionInfo, 116, 0, 16);
        page.addView(label("Warte auf das zweite Huhn …", 16, AQUA, false));
        add(page, button("Abbrechen", PANEL, CREAM, () -> home("")), 52, 16, 0);
        connection.start();
    }

    private void joinForm() {
        LinearLayout page = page(true);
        page.addView(label("Mitspielen", 34, CREAM, true));
        add(page, label("Beide Geräte brauchen dasselbe WLAN. Die Spieladresse und den Spielcode zeigt das Gerät an, das die Partie eröffnet hat.", 16, LIGHT, false), -2, 12, 16);
        EditText address = field("Spieladresse (z. B. 192.168.1.23)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText code = field("Sechsstelliger Spielcode", InputType.TYPE_CLASS_NUMBER);
        code.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(6)});
        add(page, address, 54, 0, 10);
        add(page, code, 54, 0, 10);
        TextView error = label("", 14, GOLD, false);
        add(page, error, -2, 0, 8);
        add(page, button("Beitreten", AQUA, INK, () -> {
            String ip = address.getText().toString().trim();
            String number = code.getText().toString().trim();
            if (!privateIp(ip) || !number.matches("[0-9]{6}")) {
                error.setText("Gib eine lokale IPv4-Adresse und einen sechsstelligen Spielcode ein.");
                return;
            }
            if (wifiAddress() == null) {
                error.setText("Verbinde dieses Gerät zuerst mit dem WLAN.");
                return;
            }
            ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                    .hideSoftInputFromWindow(code.getWindowToken(), 0);
            int attempt = ++generation;
            match = new Match(0, false);
            visiting = true;
            lan = Lan.join(ip, number, listener(attempt));
            LinearLayout pending = page(true);
            pending.addView(label("Suche das zweite Huhn …", 28, CREAM, true));
            add(pending, button("Abbrechen", PANEL, CREAM, () -> home("")), 52, 16, 0);
            lan.start();
        }), 54, 0, 8);
        add(page, button("Zurück", PANEL, CREAM, () -> home("")), 52, 0, 0);
    }

    private String wifiAddress() {
        ConnectivityManager manager = getSystemService(ConnectivityManager.class);
        if (manager == null) return null;
        for (Network network : manager.getAllNetworks()) {
            NetworkCapabilities capability = manager.getNetworkCapabilities(network);
            if (capability == null || !capability.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
            LinkProperties properties = manager.getLinkProperties(network);
            if (properties == null) continue;
            for (LinkAddress link : properties.getLinkAddresses()) {
                InetAddress address = link.getAddress();
                if (address instanceof Inet4Address && privateIp(address.getHostAddress())) return address.getHostAddress();
            }
        }
        return null;
    }

    static boolean privateIp(String ip) {
        if (ip == null) return false;
        String[] parts = ip.split("\\.", -1);
        if (parts.length != 4) return false;
        int[] values = new int[4];
        for (int i = 0; i < 4; i++) {
            if (!parts[i].matches("0|[1-9][0-9]{0,2}")) return false;
            values[i] = Integer.parseInt(parts[i]);
            if (values[i] > 255) return false;
        }
        return values[0] == 10 || values[0] == 192 && values[1] == 168
                || values[0] == 172 && values[1] >= 16 && values[1] <= 31
                || values[0] == 169 && values[1] == 254;
    }

    private Lan.Listener listener(int attempt) {
        return new Lan.Listener() {
            @Override public void begin() { runOnUiThread(() -> { if (attempt == generation) showMatch(); }); }
            @Override public void frame(Lan.Frame next) {
                // Latest-value delivery keeps the UI queue free of 60 callbacks per second.
                Arena current = publishedArena;
                if (current != null && attempt == publishedGeneration) current.accept(next);
            }
            @Override public void move(float x, float y) {
                pendingMove = new RemoteMove(attempt, x, y);
            }
            @Override public void restart() {
                runOnUiThread(() -> { if (attempt == generation && match.winner >= 0) restartRound(); });
            }
            @Override public void ended(String message) {
                runOnUiThread(() -> { if (attempt == generation) home(message); });
            }
        };
    }

    private static final class RemoteMove {
        final int generation;
        final float x, y;
        RemoteMove(int generation, float x, float y) { this.generation = generation; this.x = x; this.y = y; }
    }

    private volatile Arena publishedArena;
    private volatile int publishedGeneration;
    private volatile RemoteMove pendingMove;

    void applyRemoteMove() {
        RemoteMove move = pendingMove;
        if (move != null && move.generation == generation && !visiting) match.aim(1, move.x, move.y);
    }

    private void showMatch() {
        LinearLayout page = page(false);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.addView(button("Menü", PANEL, CREAM, () -> home("")), new LinearLayout.LayoutParams(dp(75), dp(48)));
        status = label("Bis 7 Tore", 15, CREAM, true);
        status.setGravity(Gravity.CENTER);
        bar.addView(status, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button mute = button(soundLabel(), PANEL, CREAM, () -> {});
        mute.setOnClickListener(v -> { toggleSound(); mute.setText(soundLabel()); });
        bar.addView(mute, new LinearLayout.LayoutParams(dp(88), dp(48)));
        page.addView(bar);
        arena = new Arena(this, match, lan, visiting);
        publishedGeneration = generation;
        publishedArena = arena;
        page.addView(arena, new LinearLayout.LayoutParams(-1, 0, 1));
        again = button("Revanche", GOLD, INK, () -> {
            if (visiting && lan != null) lan.restart();
            else restartRound();
        });
        again.setVisibility(View.GONE);
        add(page, again, 48, 0, 0);
    }

    private void restartRound() {
        pendingMove = null;
        match.restart();
        if (lan != null) lan.frame = new Lan.Frame(match);
        roundFinished(null);
    }

    void roundFinished(Boolean won) {
        if (again == null || status == null) return;
        again.setVisibility(won == null ? View.GONE : View.VISIBLE);
        status.setText(won == null ? "Bis 7 Tore" : won ? "Du hast gewonnen!" : "Das andere Huhn gewinnt!");
    }

    void play(int event) {
        if (audio != null && !muted && event > 0 && event < effects.length && effects[event] != 0) {
            audio.play(effects[event], .84f, .84f, event == 4 ? 2 : 1, 0, 1);
        }
    }

    private void toggleSound() {
        muted = !muted;
        getPreferences(MODE_PRIVATE).edit().putBoolean("muted", muted).apply();
    }

    private String soundLabel() { return muted ? "Ton aus" : "Ton an"; }

    private LinearLayout page(boolean scrollable) {
        atHome = false;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(INK);
        final int side = dp(scrollable ? 24 : 10);
        final int top = dp(scrollable ? 22 : 4);
        final int bottom = dp(scrollable ? 20 : 6);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(side + bars.left, top + bars.top, side + bars.right, bottom + bars.bottom);
            } else {
                view.setPadding(side, top, side, bottom);
            }
            return insets;
        });
        root.setPadding(side, top, side, bottom);
        setContentView(root);
        root.requestApplyInsets();
        if (!scrollable) return root;
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));
        return page;
    }

    private void disconnect() {
        generation++;
        publishedGeneration = generation;
        publishedArena = null;
        pendingMove = null;
        if (lan != null) lan.close();
        lan = null;
        if (arena != null) arena.halt();
        arena = null;
        match = null;
        again = null;
        status = null;
    }

    @Override protected void onStop() {
        super.onStop();
        stopped = true;
        disconnect();
    }

    @Override protected void onStart() {
        super.onStart();
        if (stopped) {
            stopped = false;
            home("Bereit für eine neue Partie.");
        }
    }

    @Override public void onBackPressed() {
        if (!atHome) home("");
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        disconnect();
        if (audio != null) { audio.release(); audio = null; }
        super.onDestroy();
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private TextView label(String words, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(words);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        return view;
    }

    private Button button(String text, int color, int ink, Runnable click) {
        Button view = new Button(this);
        view.setText(text);
        view.setTextColor(ink);
        view.setTextSize(15);
        view.setAllCaps(false);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), background(color, 15), null));
        view.setOnClickListener(v -> click.run());
        return view;
    }

    private EditText field(String hint, int input) {
        EditText view = new EditText(this);
        view.setSingleLine(true);
        view.setHint(hint);
        view.setInputType(input);
        view.setTextColor(CREAM);
        view.setHintTextColor(LIGHT);
        view.setBackground(background(PANEL, 14));
        view.setPadding(dp(13), 0, dp(13), 0);
        return view;
    }

    private void add(LinearLayout parent, View child, int height, int marginTop, int marginBottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, height < 0 ? height : dp(height));
        params.topMargin = dp(marginTop);
        params.bottomMargin = dp(marginBottom);
        parent.addView(child, params);
    }
}
