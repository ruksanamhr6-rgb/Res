package com.resapp;

import android.app.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Method;
import java.util.regex.*;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final String KEEP = "/data/local/tmp/resapp.keep";
    private static final int SECONDS = 15;
    private TextView status;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 96, 48, 48);
        status = new TextView(this);
        status.setTextSize(18);
        box.addView(status);
        button(box, "Allow Shizuku / Refresh", () -> { if (ready()) show(); });
        for (int w : new int[]{900, 720, 600, 480}) button(box, w + "p", () -> apply(w));
        EditText custom = new EditText(this);
        custom.setHint("Custom width (360-1080)");
        custom.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        box.addView(custom);
        button(box, "Apply custom", () -> {
            try { apply(Integer.parseInt(custom.getText().toString())); }
            catch (NumberFormatException e) { status.setText("Type a width first"); }
        });
        button(box, "Reset to original", () -> { if (ready()) { sh("wm size reset; wm density reset"); show(); } });
        button(box, "Close", this::finish);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        setContentView(scroll);
        if (ready()) show();
    }

    private void button(LinearLayout box, String text, Runnable action) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setOnClickListener(v -> action.run());
        box.addView(btn);
    }

    private boolean ready() {
        if (!Shizuku.pingBinder()) { status.setText("Start Shizuku first, then tap Refresh"); return false; }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            status.setText("Tap Allow, then tap Refresh");
            Shizuku.requestPermission(1);
            return false;
        }
        return true;
    }

    private String sh(String cmd) {
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess", String[].class, String[].class, String.class);
            m.setAccessible(true);
            java.lang.Process p = (java.lang.Process) m.invoke(null, new String[]{"sh", "-c", cmd}, null, null);
            StringBuilder out = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            for (String line; (line = r.readLine()) != null; ) out.append(line).append('\n');
            p.waitFor();
            return out.toString();
        } catch (Exception e) {
            return "Error: " + e;
        }
    }

    private static int[] last(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        int[] found = null;
        while (m.find()) {
            found = new int[m.groupCount()];
            for (int i = 0; i < found.length; i++) found[i] = Integer.parseInt(m.group(i + 1));
        }
        return found;
    }

    private void show() {
        status.setText(sh("wm size; wm density"));
    }

    private void apply(int width) {
        if (!ready()) return;
        String info = sh("wm size; wm density");
        int[] real = last(info, "Physical size: (\\d+)x(\\d+)");
        int[] now = last(info, "size: (\\d+)x(\\d+)");
        int[] dpi = last(info, "density: (\\d+)");
        if (real == null || dpi == null || now == null) { status.setText(info); return; }
        if (width < 360 || width > real[0]) { status.setText("Width must be 360-" + real[0]); return; }
        int height = Math.round(width * (float) real[1] / real[0]);
        int density = Math.round(dpi[0] * (float) width / now[0]);
        String token = String.valueOf(System.currentTimeMillis());

        sh("rm -f " + KEEP + "; setsid sh -c 'sleep " + SECONDS + "; [ \"$(cat " + KEEP + " 2>/dev/null)\" = " + token
                + " ] || { wm size reset; wm density reset; }' </dev/null >/dev/null 2>&1 &");
        sh("wm size " + width + "x" + height + "; wm density " + density);
        show();

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Keep " + width + "x" + height + "?")
                .setMessage("Goes back by itself in " + SECONDS + " seconds.")
                .setCancelable(false)
                .setPositiveButton("Keep", (d, i) -> { sh("echo " + token + " > " + KEEP); show(); })
                .setNegativeButton("Revert", (d, i) -> { sh("wm size reset; wm density reset"); show(); })
                .show();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (dialog.isShowing()) { dialog.dismiss(); show(); }
        }, SECONDS * 1000L + 500);
    }
}
