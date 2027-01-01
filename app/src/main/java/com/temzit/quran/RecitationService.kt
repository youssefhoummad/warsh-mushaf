package com.temzit.quran

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder

// The recitation in the system (her request: مشغل يبان حتى في النظام): a media notification with pause/resume
// and stop in the shade and on the lock screen, and playback that goes on with the screen off. The MediaPlayer
// itself stays in the activity; this foreground service only carries the MediaSession and the notification, and
// relays its buttons back through PlayerBridge. Everything is framework API and local: no network, no library.
internal object PlayerBridge {
    var onToggle: (() -> Unit)? = null
    var onStop: (() -> Unit)? = null
}

class RecitationService : Service() {
    private var session: MediaSession? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> { PlayerBridge.onToggle?.invoke(); return START_NOT_STICKY }
            ACTION_STOP -> { PlayerBridge.onStop?.invoke(); stopSelf(); return START_NOT_STICKY }
        }
        // A restart by the system after the process died arrives with no intent: the player is gone with the process,
        // so there is nothing to show. Without this the service would post a "playing" notification with no player.
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        // Otherwise this is a state update from the activity: refresh the session and the notification.
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: ""
        val artist = intent?.getStringExtra(EXTRA_ARTIST) ?: ""
        val playing = intent?.getBooleanExtra(EXTRA_PLAYING, true) ?: true
        // المقترح 7: الموضع الحقيقي، باش شاشة القفل تعرض شحال مشى من السورة.
        val positionMs = intent?.getIntExtra(EXTRA_POSITION, 0) ?: 0
        val durationMs = intent?.getIntExtra(EXTRA_DURATION, 0) ?: 0
        // التكرار كيبان ف ميديا النظام حدا اسم القارئ: «تكرار: دائما» ولا «تكرار: 2 من 3».
        val repeat = intent?.getStringExtra(EXTRA_REPEAT) ?: ""
        val sub = if (repeat.isBlank()) artist else "$artist · $repeat"
        val s = session ?: MediaSession(this, "recitation").also { created ->
            created.setCallback(object : MediaSession.Callback() {
                // Headset and lock-screen buttons act on the same player as the pill in the bar.
                override fun onPlay() { PlayerBridge.onToggle?.invoke() }
                override fun onPause() { PlayerBridge.onToggle?.invoke() }
                override fun onStop() { PlayerBridge.onStop?.invoke(); stopSelf() }
            })
            created.isActive = true
            session = created
        }
        s.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, sub)
            .build())
        s.setPlaybackState(PlaybackState.Builder()
            .setState(
                if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                positionMs.toLong(),
                if (playing) 1f else 0f,
            )
            .setActions(PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_STOP)
            .build())
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "التلاوة", NotificationManager.IMPORTANCE_LOW))
        }
        val toggle = PendingIntent.getService(this, 1,
            Intent(this, RecitationService::class.java).setAction(ACTION_TOGGLE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 2,
            Intent(this, RecitationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val open = PendingIntent.getActivity(this, 3,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(this, CHANNEL)
            .setContentTitle(title)
            .setContentText(sub)
            .setContentIntent(open)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .addAction(Notification.Action.Builder(
                if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "إيقاف مؤقت" else "متابعة", toggle).build())
            .addAction(Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stop).build())
            .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(0, 1))
            .setOngoing(playing)
            .build()
        startForeground(ID, notification)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        session?.isActive = false
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE = "toggle"
        const val ACTION_STOP = "stop"
        const val EXTRA_TITLE = "title"
        const val EXTRA_ARTIST = "artist"
        const val EXTRA_PLAYING = "playing"
        const val EXTRA_POSITION = "position"
        const val EXTRA_DURATION = "duration"
        const val EXTRA_REPEAT = "repeat"
        const val CHANNEL = "recitation"
        const val ID = 42
    }
}
