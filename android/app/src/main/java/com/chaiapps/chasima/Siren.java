package com.chaiapps.chasima;

import android.content.Context;
import android.media.AudioManager;

/** 🚨 סירנה למתיחה – בעוצמה מלאה גם במצב שקט */
final class Siren {
    private static android.media.MediaPlayer mp;

    static synchronized void start(Context c) {
        try {
            if (mp != null && mp.isPlaying()) return;
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) try { am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0); } catch (Exception ignored) {}
            mp = new android.media.MediaPlayer();
            mp.setAudioAttributes(new android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            android.content.res.AssetFileDescriptor fd = c.getResources().openRawResourceFd(R.raw.siren);
            mp.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            fd.close();
            mp.setLooping(true);
            mp.prepare();
            mp.start();
        } catch (Exception ignored) {}
    }

    static synchronized void volume(float v) { try { if (mp != null) mp.setVolume(v, v); } catch (Exception ignored) {} }

    static synchronized void stop() {
        try { if (mp != null) { mp.stop(); mp.release(); } } catch (Exception ignored) {}
        mp = null;
    }
}
