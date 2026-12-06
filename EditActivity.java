package com.mafart.gallery;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.OutputStream;

public class EditActivity extends Activity {
    static final String[] EMOJI = ("😀 😎 😍 🥰 😂 🤩 😜 🤔 😴 😇 🥳 😡 😱 🤗 🙈 ❤️ 🧡 💛 💚 💙 💜 🔥 ⭐ 🌈 ☀️ 🌙 ⚡ ❄️ 🌸 🌻 🍀 🐱 🐶 🐼 🦊 🦄 🐸 🐵 🎉 🎈 🎁 👑 💎 🏆 ⚽ 🎮 🎵 🍕 🍔 🚀").split(" ");
    static final int[] COLORS = {0xFFE53935, 0xFFFB8C00, 0xFFFDD835, 0xFF43A047, 0xFF00ACC1, 0xFF1E88E5, 0xFF5E35B1, 0xFFD81B60,
        0xFF000000, 0xFFFFFFFF, 0xFF8D6E63, 0xFF9E9E9E, 0xFF76FF03, 0xFF00E5FF, 0xFFFF4081, 0xFF3E2723};

    class DV extends View {
        Bitmap bm, undo; Canvas c; Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Matrix m = new Matrix(), inv = new Matrix();
        String sticker; int color = Color.RED, brush = 0; float lx, ly;
        DV(Bitmap b) { super(EditActivity.this); bm = b; c = new Canvas(bm); }
        void fit() {
            float s = Math.min((float) getWidth() / bm.getWidth(), (float) getHeight() / bm.getHeight());
            m.reset(); m.postScale(s, s);
            m.postTranslate((getWidth() - bm.getWidth() * s) / 2, (getHeight() - bm.getHeight() * s) / 2);
            m.invert(inv);
        }
        @Override protected void onDraw(Canvas cv) { fit(); cv.drawBitmap(bm, m, null); }
        void saveUndo() { undo = bm.copy(Bitmap.Config.ARGB_8888, false); }
        void back() { if (undo != null) { c.drawBitmap(undo, 0, 0, null); invalidate(); } }
        void setupPaint() {
            float w = bm.getWidth() / 100f;
            p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(color);
            if (brush == 0) { p.setStrokeWidth(w * 1.2f); p.setAlpha(255); p.setMaskFilter(null); }
            else if (brush == 1) { p.setStrokeWidth(w * 2.5f); p.setAlpha(150); p.setMaskFilter(new BlurMaskFilter(w, BlurMaskFilter.Blur.NORMAL)); }
            else { p.setStrokeWidth(w * 0.4f); p.setAlpha(230); p.setMaskFilter(null); }
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float[] pt = {e.getX(), e.getY()}; inv.mapPoints(pt);
            int a = e.getAction();
            if (a == MotionEvent.ACTION_DOWN) {
                saveUndo(); lx = pt[0]; ly = pt[1];
                if (sticker != null) {
                    Paint t = new Paint(Paint.ANTI_ALIAS_FLAG); t.setTextSize(bm.getWidth() / 6f); t.setTextAlign(Paint.Align.CENTER);
                    c.drawText(sticker, pt[0], pt[1] + t.getTextSize() / 3, t);
                } else { setupPaint(); c.drawPoint(pt[0], pt[1], p); }
            } else if (a == MotionEvent.ACTION_MOVE && sticker == null) {
                setupPaint(); c.drawLine(lx, ly, pt[0], pt[1], p); lx = pt[0]; ly = pt[1];
            }
            invalidate(); return true;
        }
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle st) {
        super.onCreate(st);
        Bitmap b;
        try {
            b = ImageDecoder.decodeBitmap(
                ImageDecoder.createSource(getContentResolver(), Uri.parse(getIntent().getStringExtra("uri"))),
                (d, i, src) -> { d.setMutableRequired(true);
                    int mx = Math.max(i.getSize().getWidth(), i.getSize().getHeight());
                    if (mx > 2048) d.setTargetSampleSize(mx / 2048 + 1); });
        } catch (Exception e) { finish(); return; }
        DV dv = new DV(b);
        LinearLayout r = new LinearLayout(this); r.setOrientation(1);
        r.addView(dv, new LinearLayout.LayoutParams(-1, 0, 1));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        LinearLayout bar = new LinearLayout(this); hs.addView(bar); r.addView(hs);
        bar.addView(btn("✏️ Фломастер", x -> { dv.brush = 0; dv.sticker = null; }));
        bar.addView(btn("🖌 Кисточка", x -> { dv.brush = 1; dv.sticker = null; }));
        bar.addView(btn("✎ Карандаш", x -> { dv.brush = 2; dv.sticker = null; }));
        bar.addView(btn("🎨 Цвет", x -> { dv.sticker = null; pickColor(dv); }));
        bar.addView(btn("😀 Смайлик", x -> pickEmoji(dv)));
        bar.addView(btn("↩ Отмена", x -> dv.back()));
        bar.addView(btn("💾 Сохранить", x -> save(dv.bm)));
        setContentView(r);
    }

    void pickColor(DV dv) {
        GridLayout g = new GridLayout(this); g.setColumnCount(4); g.setPadding(dp(12), dp(12), dp(12), dp(12));
        AlertDialog[] dd = new AlertDialog[1];
        for (int col : COLORS) {
            View v = new View(this); v.setBackgroundColor(col);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(); lp.width = dp(56); lp.height = dp(56); lp.setMargins(dp(6), dp(6), dp(6), dp(6));
            v.setLayoutParams(lp);
            v.setOnClickListener(x -> { dv.color = col; dd[0].dismiss(); });
            g.addView(v);
        }
        dd[0] = new AlertDialog.Builder(this).setTitle("Цвет").setView(g).create(); dd[0].show();
    }

    void pickEmoji(DV dv) {
        ScrollView sv = new ScrollView(this);
        GridLayout g = new GridLayout(this); g.setColumnCount(5); g.setPadding(dp(8), dp(8), dp(8), dp(8)); sv.addView(g);
        AlertDialog[] dd = new AlertDialog[1];
        for (String e : EMOJI) {
            TextView t = new TextView(this); t.setText(e); t.setTextSize(28); t.setGravity(17);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(); lp.width = dp(56); lp.height = dp(56);
            t.setLayoutParams(lp);
            t.setOnClickListener(x -> { dv.sticker = e; dd[0].dismiss(); });
            g.addView(t);
        }
        dd[0] = new AlertDialog.Builder(this).setTitle("Смайлик — нажми на фото").setView(sv).create(); dd[0].show();
    }

    Button btn(String t, View.OnClickListener l) {
        Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setOnClickListener(l); return b;
    }

    void save(Bitmap b) {
        try {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, "Mafart_" + System.currentTimeMillis() + ".jpg");
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MafartGallery");
            Uri o = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            try (OutputStream os = getContentResolver().openOutputStream(o)) { b.compress(Bitmap.CompressFormat.JPEG, 95, os); }
            Toast.makeText(this, "Сохранено как новое фото", Toast.LENGTH_SHORT).show(); finish();
        } catch (Exception e) { Toast.makeText(this, "Ошибка сохранения", Toast.LENGTH_SHORT).show(); }
    }
}
