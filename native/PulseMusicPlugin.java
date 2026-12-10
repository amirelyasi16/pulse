package com.pulse.player;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.os.Build;
import android.provider.MediaStore;
import android.util.Base64;

import androidx.core.content.ContextCompat;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import com.getcapacitor.PluginMethod;

import java.io.ByteArrayOutputStream;
import java.io.File;

@CapacitorPlugin(name = "PulseMusic", permissions = {
    @Permission(
        strings = {Manifest.permission.READ_MEDIA_AUDIO},
        alias = "audio"
    ),
    @Permission(
        strings = {Manifest.permission.READ_EXTERNAL_STORAGE},
        alias = "storage"
    ),
    @Permission(
        strings = {Manifest.permission.POST_NOTIFICATIONS},
        alias = "notif"
    )
})
public class PulseMusicPlugin extends Plugin {

    static PulseMusicPlugin inst;

    @Override
    public void load() {
        inst = this;
    }

    static void emit(String name, double pos) {
        if (inst == null) return;

        JSObject o = new JSObject();
        o.put("name", name);
        o.put("pos", pos);

        inst.notifyListeners("action", o);
    }

    private String main() {
        return Build.VERSION.SDK_INT >= 33 ? "audio" : "storage";
    }

    /*
     * مرحله اول:
     * درخواست مجوز اعلان
     *
     * بعد از آن:
     * درخواست مجوز موسیقی و صدا
     */
    @PluginMethod
    public void scan(PluginCall c) {

        if (Build.VERSION.SDK_INT >= 33 &&
            getPermissionState("notif") != PermissionState.GRANTED) {

            requestPermissionForAlias(
                "notif",
                c,
                "notifDone"
            );

        } else {

            requestAudioPermissionOrScan(c);
        }
    }

    /*
     * بعد از پاسخ کاربر به مجوز اعلان
     */
    @PermissionCallback
    private void notifDone(PluginCall c) {

        requestAudioPermissionOrScan(c);
    }

    /*
     * درخواست مجوز موسیقی و صدا
     */
    private void requestAudioPermissionOrScan(PluginCall c) {

        if (getPermissionState(main()) != PermissionState.GRANTED) {

            requestPermissionForAlias(
                main(),
                c,
                "audioDone"
            );

        } else {

            doScan(c);
        }
    }

    /*
     * بعد از پاسخ کاربر به مجوز موسیقی
     */
    @PermissionCallback
    private void audioDone(PluginCall c) {

        if (getPermissionState(main()) == PermissionState.GRANTED) {

            doScan(c);

        } else {

            c.reject("denied");
        }
    }

    /*
     * اسکن فایل‌های صوتی
     */
    private void doScan(PluginCall c) {

        getBridge().execute(() -> {

            try {

                JSArray arr = new JSArray();

                String[] p = {
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.DATA,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.SIZE,
                    MediaStore.Audio.Media.YEAR,
                    MediaStore.Audio.Media.TRACK,
                    MediaStore.Audio.Media.DATE_ADDED
                };

                /*
                 * قبلاً IS_MUSIC != 0 هم استفاده می‌شد.
                 * بعضی دستگاه‌ها برای فایل‌های صوتی این مقدار
                 * را درست تنظیم نمی‌کنند.
                 *
                 * بنابراین فقط مدت زمان حداقل ۱ ثانیه را بررسی می‌کنیم.
                 */
                String sel =
                    MediaStore.Audio.Media.DURATION + ">=1000";

                try (
                    Cursor q = getContext()
                        .getContentResolver()
                        .query(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            p,
                            sel,
                            null,
                            null
                        )
                ) {

                    while (q != null && q.moveToNext()) {

                        String path = q.getString(1);

                        if (path == null) continue;

                        File f = new File(path);
                        File par = f.getParentFile();

                        JSObject o = new JSObject();

                        o.put("id", q.getLong(0));
                        o.put("path", path);
                        o.put("name", f.getName());
                        o.put(
                            "folder",
                            par != null ? par.getName() : ""
                        );

                        o.put("title", q.getString(2));
                        o.put("artist", q.getString(3));
                        o.put("album", q.getString(4));

                        o.put(
                            "dur",
                            q.getLong(5) / 1000.0
                        );

                        o.put("size", q.getLong(6));
                        o.put("year", q.getInt(7));

                        o.put(
                            "track",
                            q.getInt(8) % 1000
                        );

                        o.put("added", q.getLong(9));

                        arr.put(o);
                    }
                }

                JSObject r = new JSObject();

                r.put("items", arr);

                c.resolve(r);

            } catch (Exception e) {

                c.reject(
                    String.valueOf(e.getMessage())
                );
            }
        });
    }

    @PluginMethod
    public void art(PluginCall c) {

        String path = c.getString("path", "");

        getBridge().execute(() -> {

            JSObject r = new JSObject();

            Bitmap b = PulseService.artBmp(path, 600);

            if (b != null) {

                ByteArrayOutputStream s =
                    new ByteArrayOutputStream();

                b.compress(
                    Bitmap.CompressFormat.JPEG,
                    86,
                    s
                );

                r.put(
                    "data",
                    Base64.encodeToString(
                        s.toByteArray(),
                        Base64.NO_WRAP
                    )
                );
            }

            c.resolve(r);
        });
    }

    @PluginMethod
    public void update(PluginCall c) {

        boolean pl =
            Boolean.TRUE.equals(
                c.getBoolean("playing", false)
            );

        Intent i =
            new Intent(
                getContext(),
                PulseService.class
            ).setAction("UPDATE");

        i.putExtra(
            "title",
            c.getString("title", "")
        );

        i.putExtra(
            "artist",
            c.getString("artist", "")
        );

        i.putExtra(
            "album",
            c.getString("album", "")
        );

        i.putExtra(
            "path",
            c.getString("path", "")
        );

        i.putExtra(
            "playing",
            pl
        );

        i.putExtra(
            "pos",
            (long) (
                c.getDouble("pos", 0.0) * 1000
            )
        );

        i.putExtra(
            "dur",
            (long) (
                c.getDouble("dur", 0.0) * 1000
            )
        );

        i.putExtra(
            "speed",
            (float) (
                double
            ) c.getDouble("speed", 1.0)
        );

        try {

            if (pl || PulseService.running) {

                ContextCompat.startForegroundService(
                    getContext(),
                    i
                );
            }

        } catch (Exception e) {
        }

        c.resolve();
    }

    @PluginMethod
    public void stop(PluginCall c) {

        getContext().stopService(
            new Intent(
                getContext(),
                PulseService.class
            )
        );

        c.resolve();
    }
}
