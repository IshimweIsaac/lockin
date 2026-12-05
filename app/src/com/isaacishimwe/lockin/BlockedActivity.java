package com.isaacishimwe.lockin;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The screen you see instead of a locked app. */
public final class BlockedActivity extends Activity {
    public static final String EXTRA_PKG = "pkg";
    public static final String EXTRA_WHY = "why";
    public static final String WHY_APP = "app";
    public static final String WHY_SETTINGS = "settings";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Store store;
    private TextView head, until;
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            show();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = Store.get(this);
        LinearLayout col = Ui.page(this);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.addView(Ui.gap(this, 90));

        android.widget.ImageView icon = new android.widget.ImageView(this);
        icon.setImageResource(R.drawable.lock);
        int s = Ui.dp(this, 72);
        col.addView(icon, new LinearLayout.LayoutParams(s, s));
        col.addView(Ui.gap(this, 18));

        head = Ui.title(this, "");
        Ui.center(head);
        col.addView(head);
        col.addView(Ui.gap(this, 10));

        until = Ui.text(this, "", 17, Ui.MUTED);
        Ui.center(until);
        col.addView(until);
        col.addView(Ui.gap(this, 40));

        col.addView(Ui.button(this, "Go home", true, v -> goHome()));
        if (store.rules.hasPin()) {
            col.addView(Ui.button(this, "Emergency unlock", false, v -> askPin()));
        }
        TextView note = Ui.text(this, "You chose this. It will be over soon.", 14, Ui.MUTED);
        Ui.center(note);
        note.setPadding(0, Ui.dp(this, 28), 0, 0);
        col.addView(note);
        show();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        show();
    }

    private void show() {
        Intent i = getIntent();
        String pkg = i.getStringExtra(EXTRA_PKG);
        boolean settings = WHY_SETTINGS.equals(i.getStringExtra(EXTRA_WHY));
        long now = store.now();
        long end = store.rules.lockedUntil(now, store.zone());
        if (end == 0) {
            head.setText("Unlocked");
            until.setText("Your lock is over. Well done.");
            return;
        }
        head.setText(settings ? "Lock In settings are closed" : Phone.label(this, pkg == null ? "" : pkg) + " is locked");
        until.setText("Until " + Ui.when(end, store.zone()) + "\n" + Ui.left(end - now) + " left");
    }

    private void askPin() {
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        in.setHint("PIN");
        LinearLayout box = new LinearLayout(this);
        int p = Ui.dp(this, 20);
        box.setPadding(p, p / 2, p, 0);
        box.addView(in, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        Ui.dialog(this)
                .setTitle("Emergency unlock")
                .setMessage("Ask the person who set the PIN. This ends the lock that is running now. Your schedules start again next time.")
                .setView(box)
                .setPositiveButton("Unlock", (d, w) -> {
                    String err = store.rules.emergencyUnlock(in.getText().toString(), store.now(), store.zone());
                    store.changed();
                    if (err != null) Ui.toast(this, err);
                    else {
                        Ui.toast(this, "Unlocked.");
                        finish();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(home);
        } catch (RuntimeException ignored) {
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        goHome();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }
}
