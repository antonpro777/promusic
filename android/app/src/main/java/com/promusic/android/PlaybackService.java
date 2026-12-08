package com.promusic.android;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.media.session.MediaButtonReceiver;
import android.support.v4.media.MediaMetadataCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.support.v4.media.session.PlaybackStateCompat;

public class PlaybackService extends Service {
    public static final String ACTION_UPDATE = "com.promusic.android.UPDATE";
    public static final String ACTION_COMMAND = "com.promusic.android.COMMAND";
    public static final String ACTION_STOP = "com.promusic.android.STOP";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_ARTIST = "artist";
    public static final String EXTRA_PLAYING = "playing";
    public static final String EXTRA_COMMAND = "command";
    private static final String CHANNEL_ID = "promusic_playback";
    private static final int NOTIFICATION_ID = 501;

    private MediaSessionCompat mediaSession;
    private String title = "ProMusic";
    private String artist = "Музыкальный плеер";
    private boolean playing = false;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        mediaSession = new MediaSessionCompat(this, "ProMusic");
        mediaSession.setCallback(new MediaSessionCompat.Callback() {
            @Override public void onPlay() { MainActivity.dispatchPlaybackCommand("play"); }
            @Override public void onPause() { MainActivity.dispatchPlaybackCommand("pause"); }
            @Override public void onSkipToNext() { MainActivity.dispatchPlaybackCommand("next"); }
            @Override public void onSkipToPrevious() { MainActivity.dispatchPlaybackCommand("previous"); }
        });
        mediaSession.setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS | MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS);
        mediaSession.setActive(true);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_STOP.equals(action)) {
                stopForeground(true);
                stopSelf();
                return START_NOT_STICKY;
            }
            if (ACTION_COMMAND.equals(action)) {
                handleCommand(intent.getStringExtra(EXTRA_COMMAND));
                return START_STICKY;
            }
            if (intent.hasExtra(EXTRA_TITLE)) title = safe(intent.getStringExtra(EXTRA_TITLE), "ProMusic");
            if (intent.hasExtra(EXTRA_ARTIST)) artist = safe(intent.getStringExtra(EXTRA_ARTIST), "Музыкальный плеер");
            if (intent.hasExtra(EXTRA_PLAYING)) playing = intent.getBooleanExtra(EXTRA_PLAYING, false);
        }
        updateSession();
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 26) startForeground(NOTIFICATION_ID, notification);
        else startForeground(NOTIFICATION_ID, notification);
        return START_STICKY;
    }

    private void handleCommand(String command) {
        if (command == null) return;
        switch (command) {
            case "play": MainActivity.dispatchPlaybackCommand("play"); break;
            case "pause": MainActivity.dispatchPlaybackCommand("pause"); break;
            case "next": MainActivity.dispatchPlaybackCommand("next"); break;
            case "previous": MainActivity.dispatchPlaybackCommand("previous"); break;
        }
    }

    private void updateSession() {
        if (mediaSession == null) return;
        mediaSession.setMetadata(new MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, 0L)
            .build());
        long state = playing ? PlaybackStateCompat.STATE_PLAYING : PlaybackStateCompat.STATE_PAUSED;
        mediaSession.setPlaybackState(new PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_PLAY | PlaybackStateCompat.ACTION_PAUSE |
                PlaybackStateCompat.ACTION_PLAY_PAUSE | PlaybackStateCompat.ACTION_SKIP_TO_NEXT |
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS)
            .setState(state, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, playing ? 1f : 0f)
            .build());
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 1, open,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_note)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(content)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .setShowWhen(false)
            .addAction(R.drawable.ic_previous, "Назад", commandIntent("previous", 2))
            .addAction(playing ? R.drawable.ic_pause : R.drawable.ic_play,
                playing ? "Пауза" : "Продолжить", commandIntent(playing ? "pause" : "play", 3))
            .addAction(R.drawable.ic_next, "Далее", commandIntent("next", 4));

        builder.setStyle(new androidx.media.app.NotificationCompat.MediaStyle()
            .setMediaSession(mediaSession.getSessionToken())
            .setShowActionsInCompactView(0, 1, 2));
        return builder.build();
    }

    private PendingIntent commandIntent(String command, int requestCode) {
        Intent intent = new Intent(this, PlaybackService.class);
        intent.setAction(ACTION_COMMAND);
        intent.putExtra(EXTRA_COMMAND, command);
        return PendingIntent.getService(this, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "ProMusic — воспроизведение",
                NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Управление музыкой при воспроизведении в фоне");
            channel.setShowBadge(false);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private String safe(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        if (mediaSession != null) {
            mediaSession.setActive(false);
            mediaSession.release();
            mediaSession = null;
        }
        super.onDestroy();
    }
}
