package com.isaacishimwe.lockin;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Every app on the phone, with a tick box. Tick to lock it. */
public final class AppsActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private Store store;
    private List<Phone.App> all = new ArrayList<>();
    private final List<Phone.App> shown = new ArrayList<>();
    private Adapter adapter;
    private TextView count;
    private final LruCache<String, Drawable> icons = new LruCache<>(120);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = Store.get(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        Ui.insets(root);
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 20);
        head.setPadding(p, p, p, Ui.dp(this, 8));
        head.addView(Ui.title(this, "Apps to lock"));
        count = Ui.text(this, "", 15, Ui.MUTED);
        head.addView(count);

        EditText search = new EditText(this);
        search.setHint("Search apps");
        search.setSingleLine(true);
        search.setTextColor(Ui.TEXT);
        search.setHintTextColor(Ui.MUTED);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                filter(s.toString());
            }
        });
        head.addView(search);
        root.addView(head);

        ListView list = new ListView(this);
        list.setDivider(null);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, v, pos, id) -> toggle(shown.get(pos)));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.VERTICAL);
        foot.setPadding(p, 0, p, Ui.dp(this, 12));
        foot.addView(Ui.button(this, "Done", true, v -> finish()));
        root.addView(foot);
        setContentView(root);

        count.setText("Loading your apps...");
        new Thread(() -> {
            List<Phone.App> apps = Phone.launchableApps(this);
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                all = apps;
                filter(search.getText().toString());
            });
        }, "load-apps").start();
    }

    private void filter(String q) {
        String needle = q.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Phone.App a : all) {
            if (needle.isEmpty() || a.label.toLowerCase(Locale.ROOT).contains(needle)) shown.add(a);
        }
        adapter.notifyDataSetChanged();
        updateCount();
    }

    private void updateCount() {
        int n = store.rules.blocked.size();
        String s = n == 0 ? "Tick the apps you want to lock." : n + (n == 1 ? " app chosen." : " apps chosen.");
        if (store.locked()) s += " A lock is running: you can add apps but not remove them.";
        count.setText(s);
    }

    private void toggle(Phone.App a) {
        if (a.alwaysOpen != null) {
            Ui.toast(this, a.alwaysOpen.equals("This app") ? "Lock In can't lock itself." : a.label + " always stays open so calls, messages, alarms and settings keep working.");
            return;
        }
        if (store.rules.blocked.contains(a.pkg)) {
            String err = store.rules.removeApp(a.pkg, store.now(), store.zone());
            if (err != null) {
                Ui.toast(this, err);
                return;
            }
        } else {
            store.rules.addApp(a.pkg);
        }
        store.changed();
        adapter.notifyDataSetChanged();
        updateCount();
    }

    private Drawable icon(String pkg) {
        Drawable d = icons.get(pkg);
        if (d == null) {
            try {
                d = getPackageManager().getApplicationIcon(pkg);
            } catch (PackageManager.NameNotFoundException e) {
                d = getPackageManager().getDefaultActivityIcon();
            }
            icons.put(pkg, d);
        }
        return d;
    }

    private final class Adapter extends BaseAdapter {
        public int getCount() { return shown.size(); }
        public Object getItem(int i) { return shown.get(i); }
        public long getItemId(int i) { return i; }

        public View getView(int i, View v, ViewGroup parent) {
            Row row = v instanceof Row ? (Row) v : new Row();
            row.bind(shown.get(i));
            return row;
        }
    }

    private final class Row extends LinearLayout {
        final ImageView img = new ImageView(AppsActivity.this);
        final TextView name = Ui.text(AppsActivity.this, "", 16, Ui.TEXT);
        final TextView note = Ui.text(AppsActivity.this, "", 12, Ui.MUTED);
        final CheckBox box = new CheckBox(AppsActivity.this);

        Row() {
            super(AppsActivity.this);
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            int p = Ui.dp(getContext(), 20);
            setPadding(p, Ui.dp(getContext(), 10), Ui.dp(getContext(), 12), Ui.dp(getContext(), 10));
            setMinimumHeight(Ui.dp(getContext(), 64));
            int s = Ui.dp(getContext(), 40);
            addView(img, new LayoutParams(s, s));
            LinearLayout text = new LinearLayout(getContext());
            text.setOrientation(VERTICAL);
            text.setPadding(Ui.dp(getContext(), 14), 0, Ui.dp(getContext(), 8), 0);
            text.addView(name);
            text.addView(note);
            addView(text, new LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            box.setClickable(false);
            box.setFocusable(false);
            addView(box);
        }

        void bind(Phone.App a) {
            img.setImageDrawable(icon(a.pkg));
            name.setText(a.label);
            boolean fixed = a.alwaysOpen != null;
            note.setText(fixed ? a.alwaysOpen : "");
            note.setVisibility(fixed ? VISIBLE : GONE);
            setAlpha(fixed ? 0.45f : 1f);
            box.setEnabled(!fixed);
            box.setChecked(!fixed && store.rules.blocked.contains(a.pkg));
        }
    }
}
