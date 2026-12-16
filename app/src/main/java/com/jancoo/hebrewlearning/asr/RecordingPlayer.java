package com.jancoo.hebrewlearning.asr;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;

/** Plays the original PCM, using the diagnostic player's static mono AudioTrack approach. */
final class RecordingPlayer implements SpeechAttempt.Player {
    @Override public SpeechAttempt.Playback play(short[] pcm, int count, Runnable onEnd) {
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(Recognition.SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(count * Short.BYTES).build();
        try {
            if (track.write(pcm, 0, count) != count) throw new IllegalStateException("Incomplete PCM write");
            track.setPlaybackPositionUpdateListener(new AudioTrack.OnPlaybackPositionUpdateListener() {
                @Override public void onMarkerReached(AudioTrack ignored) { onEnd.run(); }
                @Override public void onPeriodicNotification(AudioTrack ignored) {}
            }, new Handler(Looper.getMainLooper()));
            if (track.setNotificationMarkerPosition(count) != AudioTrack.SUCCESS) {
                throw new IllegalStateException("Playback marker unavailable");
            }
            track.play();
            return () -> release(track);
        } catch (RuntimeException error) {
            release(track);
            throw error;
        }
    }

    private static void release(AudioTrack track) {
        try {
            track.stop();
        } catch (IllegalStateException ignored) {
            // A track that failed setup may never have started.
        } finally {
            track.release();
        }
    }
}
