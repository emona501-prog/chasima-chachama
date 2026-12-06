package com.chaiapps.chasima.parent;

import android.app.Activity;
import android.net.Uri;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;

import java.io.File;
import java.util.Collections;

/**
 * 🎥 ממיר כל סרטון ל-H.264 ‏720p (~2.5Mbps) לפני השליחה.
 * מצלמות חדשות מסריטות HEVC / 4K – נגנים פשוטים מנגנים מזה רק את הקול. אחרי ההמרה זה עובד בכל מכשיר, וגם קטן פי כמה.
 */
final class VideoShrink {
    private VideoShrink() {}
    interface Done { void done(File out); }   // null = נכשל → שולחים את המקורי

    static void run(Activity a, Uri in, Done cb) {
        try {
            File dir = a.getExternalCacheDir() != null ? a.getExternalCacheDir() : a.getCacheDir();
            final File out = new File(dir, "vid_" + System.currentTimeMillis() + ".mp4");
            Transformer t = new Transformer.Builder(a)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(new DefaultEncoderFactory.Builder(a)
                            .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder().setBitrate(2_500_000).build())
                            .build())
                    .addListener(new Transformer.Listener() {
                        @Override public void onCompleted(Composition c, ExportResult r) { cb.done(out.length() > 0 ? out : null); }
                        @Override public void onError(Composition c, ExportResult r, ExportException e) { cb.done(null); }
                    })
                    .build();
            EditedMediaItem item = new EditedMediaItem.Builder(MediaItem.fromUri(in))
                    .setEffects(new Effects(Collections.emptyList(), Collections.singletonList(Presentation.createForWidthAndHeight(1280, 1280, Presentation.LAYOUT_SCALE_TO_FIT))))
                    .build();
            t.start(item, out.getAbsolutePath());
        } catch (Throwable e) {
            cb.done(null);
        }
    }
}
