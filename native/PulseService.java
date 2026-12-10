package com.pulse.player;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

public class PulseService extends Service {
    static boolean running;
    private MediaSessionCompat ses;
    private PowerManager.WakeLock wl;
    private Bitmap art;
    private String title = "", artist = "", album = "", lastPath = "";
    private boolean playing;

    private final BroadcastReceiver noisy = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { PulseMusicPlugin.emit("pause", 0); }
    };

    static Bitmap artBmp(String path, int max) {
        if (path == null || path.isEmpty()) return null;
        MediaMetadataRetriever m = new MediaMetadataRetriever();
        try {
            m.setDataSource(path);
            byte[] b = m.getEmbeddedPicture();
            if (b == null) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(b, 0, b.length, o);
            o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / max);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(b, 0, b.length, o);
        } catch (Exception e) {
            return null;
        } finally {
            try { m.release(); } catch (Exception e) { }
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        running = true;
        if (Build.VERSION.SDK_INT >= 26) {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
                new NotificationChannel("pulse", "پخش موسیقی", NotificationManager.IMPORTANCE_LOW));
        }
        wl = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pulse:play");
        ses = new MediaSessionCompat(this, "Pulse");
        ses.setCallback(new MediaSessionCompat.Callback() {
            @Override public void onPlay() { PulseMusicPlugin.emit("play", 0); }
            @Override public void onPause() { PulseMusicPlugin.emit("pause", 0); }
            @Override public void onSkipToNext() { PulseMusicPlugin.emit("next", 0); }
            @Override public void onSkipToPrevious() { PulseMusicPlugin.emit("prev", 0); }
            @Override public void onStop() { PulseMusicPlugin.emit("stop", 0); }
            @Override public void onSeekTo(long p) { PulseMusicPlugin.emit("seek", p / 1000.0); }
        });
        ses.setActive(true);
        registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    }

    private PendingIntent act(String a) {
        return PendingIntent.getService(this, a.hashCode(), new Intent(this, PulseService.class).setAction(a),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification build() {
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, "pulse")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title).setContentText(artist).setSubText(album).setLargeIcon(art)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(playing)
            .addAction(android.R.drawable.ic_media_previous, "قبلی", act("A_PREV"))
            .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                playing ? "توقف" : "پخش", act(playing ? "A_PAUSE" : "A_PLAY"))
            .addAction(android.R.drawable.ic_media_next, "بعدی", act("A_NEXT"))
            .setStyle(new androidx.media.app.NotificationCompat.MediaStyle()
                .setMediaSession(ses.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
        return b.build();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        if (a != null && a.startsWith("A_")) {
            PulseMusicPlugin.emit(a.substring(2).toLowerCase(), 0);
        } else if ("UPDATE".equals(a)) {
            title = i.getStringExtra("title");
            artist = i.getStringExtra("artist");
            album = i.getStringExtra("album");
            playing = i.getBooleanExtra("playing", false);
            String path = i.getStringExtra("path");
            if (path != null && !path.equals(lastPath)) { lastPath = path; art = artBmp(path, 512); }
            long dur = i.getLongExtra("dur", 0), pos = i.getLongExtra("pos", 0);
            float speed = i.getFloatExtra("speed", 1f);
            MediaMetadataCompat.Builder md = new MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, album)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, dur);
            if (art != null) md.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art);
            ses.setMetadata(md.build());
            ses.setPlaybackState(new PlaybackStateCompat.Builder()
                .setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE | PlaybackStateCompat.ACTION_PLAY_PAUSE
                    | PlaybackStateCompat.ACTION_SKIP_TO_NEXT | PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS
                    | PlaybackStateCompat.ACTION_SEEK_TO | PlaybackStateCompat.ACTION_STOP)
                .setState(playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED, pos, playing ? speed : 0f)
                .build());
            if (playing && !wl.isHeld()) wl.acquire(12 * 60 * 60 * 1000L);
            else if (!playing && wl.isHeld()) wl.release();
            ServiceCompat.startForeground(this, 1, build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        }
        return START_NOT_STICKY;
    }

    @Override public void onTaskRemoved(Intent root) {
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() {
        running = false;
        try { unregisterReceiver(noisy); } catch (Exception e) { }
        if (wl != null && wl.isHeld()) wl.release();
        ses.setActive(false);
        ses.release();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
