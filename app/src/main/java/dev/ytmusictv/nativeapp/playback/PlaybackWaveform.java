package dev.ytmusictv.nativeapp.playback;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.ForwardingAudioSink;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicIntegerArray;

/** A small amplitude envelope for one queue entry. No audio buffers leave the renderer. */
@android.annotation.SuppressLint("UnsafeOptInUsageError")
public final class PlaybackWaveform {
    private static final int BINS = 160;
    private static final class Levels {
        final long durationUs;
        // Zero is unmeasured. Store the highest block RMS plus one so silence is distinct.
        final AtomicIntegerArray peaks = new AtomicIntegerArray(BINS);
        Levels(long durationMs) { durationUs = durationMs * 1000; }
    }

    private Levels current;
    private volatile Levels recording;

    void reset() { recording = current = null; }

    void listen(boolean enabled, long durationMs) {
        if (durationMs > 0 && (current == null || current.durationUs != durationMs * 1000))
            current = new Levels(durationMs);
        recording = enabled && durationMs > 0 ? current : null;
    }

    /** Average measured peaks within a displayed half-wave, or -1 for an unheard region. */
    public float amplitude(int index, int count) {
        if (current == null) return -1;
        int sum = 0, measured = 0;
        for (int i = index * BINS / count; i < (index + 1) * BINS / count; i++) {
            int value = current.peaks.get(i);
            if (value > 0) { sum += value - 1; measured++; }
        }
        return measured == 0 ? -1 : sum / (32768f * measured);
    }

    AudioSink wrap(AudioSink output) {
        return new ForwardingAudioSink(output) {
            private long offsetUs, lastUs = C.TIME_UNSET;
            private boolean pcm;

            @Override public void configure(Format format, int size, int[] channels) throws ConfigurationException {
                super.configure(format, size, channels);
                pcm = MimeTypes.AUDIO_RAW.equals(format.sampleMimeType) && format.pcmEncoding == C.ENCODING_PCM_16BIT;
                lastUs = C.TIME_UNSET;
            }

            @Override public void setOutputStreamOffsetUs(long offset) {
                super.setOutputStreamOffsetUs(offset);
                offsetUs = offset;
                lastUs = C.TIME_UNSET;
            }

            @Override public boolean handleBuffer(ByteBuffer data, long presentationUs, int samples)
                    throws InitializationException, WriteException {
                Levels target = recording;
                // A partially written buffer may come back many times. Never advance its position.
                if (target != null && pcm && presentationUs != lastUs) {
                    lastUs = presentationUs;
                    measure(target, data, presentationUs - offsetUs);
                }
                return super.handleBuffer(data, presentationUs, samples);
            }
        };
    }

    private static void measure(Levels target, ByteBuffer data, long timeUs) {
        if (timeUs < 0 || timeUs >= target.durationUs || data.remaining() < 2) return;
        int index = (int) (timeUs * BINS / target.durationUs);
        // An odd stride samples both stereo channels. Cap the work even on large decoder buffers.
        int stride = 2 * ((data.remaining() / 256) | 1);
        long squares = 0;
        int count = 0;
        for (int i = data.position(); i < data.limit() - 1; i += stride) {
            int sample = data.getShort(i);
            squares += sample * sample;
            count++;
        }
        int level = 1 + (int) Math.sqrt(squares / count);
        if (level > target.peaks.get(index)) target.peaks.set(index, level);
    }
}
