package com.mafart.gallery;

import android.app.Activity;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

public class ViewActivity extends Activity {
    int idx; boolean trash;
    FrameLayout box; TextView info; SharedPreferences sp; GestureDetector gd;

    @Override protected void onCreate(Bundle st) {
        super.onCreate(st);
        sp = getSharedPreferences("m", 0);
        idx = getIntent().getIntExtra("idx", 0);
        trash = getIntent().getBooleanExtra("trash", false);
        LinearLayout r = new LinearLayout(this); r.setOrientation(1); r.setBackgroundColor(0xFF000000);
        info = new TextView(this); info.setTextColor(0xFFFFFFFF); info.setTextSize(16); info.setPadding(32, 60, 32, 16);
        r.addView(info);
        box = new FrameLayout(this);
        r.addView(box, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = new LinearLayout(this);
        if (!trash) bar.addView(btn("✏️ Изменить", x -> {
            MainActivity.Item it = MainActivity.viewList.get(idx);
            if (!it.video) startActivity(new Intent(this, EditActivity.class).putExtra("uri", it.uri.toString()));
        }));
        bar.addView(btn(trash ? "Восстановить" : "🗑 Удалить", x -> removeCurrent()));
        r.addView(bar);
        setContentView(r);
        gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (Math.abs(vx) > Math.abs(vy) && Math.abs(vx) > 400) { go(vx < 0 ? 1 : -1); return true; }
                return false;
            }
        });
        show();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) { gd.onTouchEvent(e); return super.dispatchTouchEvent(e); }

    void show() {
        box.removeAllViews();
        List<MainActivity.Item> l = MainActivity.viewList;
        if (l.isEmpty()) { finish(); return; }
        idx = Math.max(0, Math.min(idx, l.size() - 1));
        MainActivity.Item it = l.get(idx);
        if (it.video) {
            VideoView v = new VideoView(this); v.setVideoURI(it.uri); v.setMediaController(new MediaController(this)); v.start();
            box.addView(v, new FrameLayout.LayoutParams(-1, -1, 17));
        } else {
            ImageView iv = new ImageView(this); iv.setScaleType(ImageView.ScaleType.FIT_CENTER); iv.setImageURI(it.uri);
            box.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        }
        info.setText((idx + 1) + " / " + l.size());
    }

    void go(int d) {
        int n = idx + d;
        if (n < 0 || n >= MainActivity.viewList.size()) return;
        idx = n; show();
    }

    void removeCurrent() {
        List<MainActivity.Item> l = MainActivity.viewList;
        MainActivity.Item it = l.get(idx);
        Set<String> s = new HashSet<>(sp.getStringSet("trash", new HashSet<>()));
        if (trash) s.remove("" + it.id); else s.add("" + it.id);
        sp.edit().putStringSet("trash", s).apply();
        l.remove(idx);
        if (l.isEmpty()) finish(); else show();
    }

    Button btn(String t, View.OnClickListener l) {
        Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); return b;
    }
}
