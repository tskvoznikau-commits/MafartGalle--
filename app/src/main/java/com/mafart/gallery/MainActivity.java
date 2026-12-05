package com.mafart.gallery;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class MainActivity extends Activity {
    static class Item { long id; boolean video; Uri uri; }
    List<Item> all = new ArrayList<>(), shown = new ArrayList<>();
    Set<Long> sel = new LinkedHashSet<>();
    String mode = "all";
    GridView grid; ListView albumList; TextView title; LinearLayout actions;
    SharedPreferences sp;
    ExecutorService ex = Executors.newFixedThreadPool(3);
    LruCache<Long, Bitmap> cache = new LruCache<>(300);
    BaseAdapter adapter;

    static class Sq extends ImageView {
        Sq(Context c) { super(c); setScaleType(ScaleType.CENTER_CROP); }
        @Override protected void onMeasure(int w, int h) { super.onMeasure(w, w); setMeasuredDimension(getMeasuredWidth(), getMeasuredWidth()); }
    }

    String[] perms() {
        return Build.VERSION.SDK_INT >= 33
            ? new String[]{Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO}
            : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }
    boolean hasPerm() { return checkSelfPermission(perms()[0]) == PackageManager.PERMISSION_GRANTED; }
    Set<String> set(String k) { return new HashSet<>(sp.getStringSet(k, new HashSet<>())); }
    Button btn(String t, View.OnClickListener l) {
        Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); return b;
    }

    @Override protected void onCreate(Bundle st) {
        super.onCreate(st);
        sp = getSharedPreferences("m", 0);
        LinearLayout root = new LinearLayout(this); root.setOrientation(1);
        title = new TextView(this); title.setTextSize(22); title.setPadding(32, 40, 32, 16);
        root.addView(title);
        FrameLayout fr = new FrameLayout(this);
        grid = new GridView(this); grid.setNumColumns(3); grid.setHorizontalSpacing(4); grid.setVerticalSpacing(4);
        albumList = new ListView(this);
        fr.addView(grid); fr.addView(albumList);
        root.addView(fr, new LinearLayout.LayoutParams(-1, 0, 1));
        actions = new LinearLayout(this); actions.setVisibility(View.GONE);
        root.addView(actions);
        LinearLayout tabs = new LinearLayout(this);
        String[][] t = {{"Всё", "all"}, {"Фото", "photo"}, {"Видео", "video"}, {"Альбомы", "albums"}, {"Корзина", "trash"}};
        for (String[] x : t) tabs.addView(btn(x[0], v -> { mode = x[1]; sel.clear(); refresh(); }));
        root.addView(tabs);
        setContentView(root);

        adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return shown.get(i).id; }
            public View getView(int i, View cv, ViewGroup p) {
                Item it = shown.get(i);
                FrameLayout f = new FrameLayout(MainActivity.this);
                Sq iv = new Sq(MainActivity.this); f.addView(iv);
                if (it.video) { TextView pl = new TextView(MainActivity.this); pl.setText("▶"); pl.setTextColor(0xffffffff); pl.setTextSize(20); pl.setPadding(12, 4, 0, 0); f.addView(pl); }
                iv.setAlpha(sel.contains(it.id) ? 0.4f : 1f);
                Bitmap b = cache.get(it.id);
                if (b != null) iv.setImageBitmap(b);
                else ex.execute(() -> { try {
                    Bitmap tb = getContentResolver().loadThumbnail(it.uri, new Size(256, 256), null);
                    cache.put(it.id, tb); runOnUiThread(() -> iv.setImageBitmap(tb));
                } catch (Exception e) { } });
                return f;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((a, v, i, id) -> {
            Item it = shown.get(i);
            if (!sel.isEmpty()) { toggle(it.id); return; }
            Intent in = new Intent(this, ViewActivity.class);
            in.putExtra("uri", it.uri.toString()).putExtra("video", it.video).putExtra("id", it.id);
            startActivity(in);
        });
        grid.setOnItemLongClickListener((a, v, i, id) -> { toggle(shown.get(i).id); return true; });
        albumList.setOnItemClickListener((a, v, i, id) -> {
            if (i == 0) newAlbum(n -> refresh());
            else { mode = "album:" + albumNames().get(i - 1); refresh(); }
        });
        albumList.setOnItemLongClickListener((a, v, i, id) -> {
            if (i > 0) { String n = albumNames().get(i - 1);
                new AlertDialog.Builder(this).setMessage("Удалить альбом «" + n + "»? Фото останутся.")
                    .setPositiveButton("Удалить", (d, w) -> { Set<String> s = set("albums"); s.remove(n);
                        sp.edit().putStringSet("albums", s).remove("a_" + n).apply(); refresh(); })
                    .setNegativeButton("Отмена", null).show(); }
            return true;
        });
        if (!sp.getBoolean("imp", false) || !hasPerm()) step1(); else load();
    }

    @Override protected void onResume() { super.onResume(); if (sp.getBoolean("imp", false) && hasPerm()) load(); }

    void step1() {
        new AlertDialog.Builder(this).setCancelable(false).setTitle("Разрешение 1 из 2")
            .setMessage("Разрешить Mafart Gallery доступ к фото и видео на устройстве?")
            .setPositiveButton("Разрешить", (d, w) -> requestPermissions(perms(), 1))
            .setNegativeButton("Нет", (d, w) -> finish()).show();
    }
    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (hasPerm()) new AlertDialog.Builder(this).setCancelable(false).setTitle("Разрешение 2 из 2")
            .setMessage("Перенести все фото и видео из другой галереи в Mafart Gallery?")
            .setPositiveButton("Перенести", (d, w) -> { sp.edit().putBoolean("imp", true).apply(); load(); })
            .setNegativeButton("Нет", (d, w) -> finish()).show();
        else step1();
    }

    void load() {
        ex.execute(() -> {
            List<Item> l = new ArrayList<>();
            try (Cursor c = getContentResolver().query(MediaStore.Files.getContentUri("external"),
                    new String[]{"_id", "media_type"}, "media_type IN (1,3)", null, "date_added DESC")) {
                while (c != null && c.moveToNext()) {
                    Item it = new Item(); it.id = c.getLong(0); it.video = c.getInt(1) == 3;
                    it.uri = android.content.ContentUris.withAppendedId(it.video
                        ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it.id);
                    l.add(it);
                }
            } catch (Exception e) { }
            runOnUiThread(() -> { all = l; refresh(); });
        });
    }

    List<String> albumNames() { List<String> n = new ArrayList<>(set("albums")); Collections.sort(n); return n; }

    void refresh() {
        Set<String> tr = set("trash");
        shown.clear();
        Set<String> al = mode.startsWith("album:") ? set("a_" + mode.substring(6)) : null;
        for (Item it : all) {
            boolean t = tr.contains("" + it.id), ok;
            if (mode.equals("trash")) ok = t;
            else if (t) ok = false;
            else if (mode.equals("photo")) ok = !it.video;
            else if (mode.equals("video")) ok = it.video;
            else if (al != null) ok = al.contains("" + it.id);
            else ok = true;
            if (ok && !mode.equals("albums")) shown.add(it);
        }
        boolean isAlbums = mode.equals("albums");
        grid.setVisibility(isAlbums ? View.GONE : View.VISIBLE);
        albumList.setVisibility(isAlbums ? View.VISIBLE : View.GONE);
        if (isAlbums) {
            List<String> n = new ArrayList<>(); n.add("+ Новый альбом"); n.addAll(albumNames());
            albumList.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, n));
        }
        String[] names = {"all", "Все фото и видео", "photo", "Фото", "video", "Видео", "albums", "Альбомы", "trash", "Корзина"};
        String tt = mode.startsWith("album:") ? "Альбом: " + mode.substring(6) : mode;
        for (int i = 0; i < names.length; i += 2) if (names[i].equals(mode)) tt = names[i + 1];
        title.setText(sel.isEmpty() ? tt : "Выбрано: " + sel.size());
        actions.removeAllViews();
        if (!sel.isEmpty()) {
            if (mode.equals("trash")) {
                actions.addView(btn("Восстановить", v -> { Set<String> s = set("trash"); for (long i : sel) s.remove("" + i);
                    sp.edit().putStringSet("trash", s).apply(); sel.clear(); refresh(); }));
                actions.addView(btn("Удалить навсегда", v -> wipe()));
            } else {
                actions.addView(btn("Копировать", v -> chooseAlbum(false)));
                actions.addView(btn("Переместить", v -> chooseAlbum(true)));
                actions.addView(btn("Удалить", v -> { Set<String> s = set("trash"); for (long i : sel) s.add("" + i);
                    sp.edit().putStringSet("trash", s).apply(); sel.clear(); refresh(); }));
            }
            actions.addView(btn("✕", v -> { sel.clear(); refresh(); }));
            actions.setVisibility(View.VISIBLE);
        } else actions.setVisibility(View.GONE);
        adapter.notifyDataSetChanged();
    }

    void toggle(long id) { if (!sel.remove(id)) sel.add(id); refresh(); }

    void wipe() {
        List<Uri> u = new ArrayList<>();
        for (Item it : all) if (sel.contains(it.id)) u.add(it.uri);
        try {
            startIntentSenderForResult(MediaStore.createDeleteRequest(getContentResolver(), u).getIntentSender(), 7, null, 0, 0, 0);
        } catch (Exception e) { Toast.makeText(this, "Не удалось удалить", Toast.LENGTH_SHORT).show(); }
    }
    @Override protected void onActivityResult(int rq, int rs, Intent d) {
        if (rq == 7 && rs == RESULT_OK) {
            Set<String> s = set("trash"); for (long i : sel) s.remove("" + i);
            sp.edit().putStringSet("trash", s).apply(); sel.clear(); load();
        }
    }

    void newAlbum(Consumer<String> done) {
        EditText e = new EditText(this);
        new AlertDialog.Builder(this).setTitle("Новый альбом").setView(e)
            .setPositiveButton("Создать", (d, w) -> { String n = e.getText().toString().trim();
                if (!n.isEmpty()) { Set<String> s = set("albums"); s.add(n); sp.edit().putStringSet("albums", s).apply(); done.accept(n); } })
            .setNegativeButton("Отмена", null).show();
    }

    void chooseAlbum(boolean move) {
        List<String> n = albumNames(); n.add("+ Новый альбом");
        new AlertDialog.Builder(this).setItems(n.toArray(new String[0]), (d, i) -> {
            if (i == n.size() - 1) newAlbum(x -> put(x, move)); else put(n.get(i), move);
        }).show();
    }

    void put(String name, boolean move) {
        Set<String> s = set("a_" + name);
        for (long i : sel) s.add("" + i);
        SharedPreferences.Editor e = sp.edit().putStringSet("a_" + name, s);
        if (move && mode.startsWith("album:")) { String src = mode.substring(6);
            if (!src.equals(name)) { Set<String> o = set("a_" + src); for (long i : sel) o.remove("" + i); e.putStringSet("a_" + src, o); } }
        e.apply(); sel.clear(); refresh();
        Toast.makeText(this, move ? "Перемещено" : "Скопировано", Toast.LENGTH_SHORT).show();
    }
}
