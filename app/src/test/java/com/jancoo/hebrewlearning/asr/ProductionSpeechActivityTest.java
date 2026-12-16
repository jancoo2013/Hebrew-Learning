package com.jancoo.hebrewlearning.asr;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import org.junit.Test;

public class ProductionSpeechActivityTest {
    @Test public void attenuatedHebrewFixturesPassTheGateWithoutChangingDecoderSamples() throws Exception {
        for (String word : new String[]{"tov", "astronaut", "adish"}) {
            for (int attenuation : new int[]{1, 16, 32}) {
                byte[] fixture = Files.readAllBytes(Path.of(System.getProperty("speechFixturesDir"), word + ".pcm"));
                ByteBuffer samples = ByteBuffer.wrap(fixture).order(ByteOrder.LITTLE_ENDIAN);
                SpeechActivity activity = new SpeechActivity();
                PcmMetrics metrics = new PcmMetrics();
                ByteArrayOutputStream expected = new ByteArrayOutputStream();
                RecordingDecoder decoder = new RecordingDecoder();
                SpeechAttempt.Trial capture = new SpeechAttempt.Trial(SpeechAttempt.Mode.ASSESSMENT);
                DecoderInput input = new DecoderInput(decoder, capture.control, true);
                while (samples.hasRemaining()) {
                    int count = Math.min(samples.remaining() / 2, PcmMetrics.FRAME_SAMPLES);
                    short[] frame = new short[count];
                    for (int i = 0; i < count; i++) {
                        frame[i] = (short) (samples.getShort() / attenuation);
                        write(expected, frame[i]);
                    }
                    double rms = metrics.add(frame, count, true);
                    if (count == PcmMetrics.FRAME_SAMPLES) assertFalse(activity.accept(rms));
                    capture.accept(input, frame, count);
                    java.util.Arrays.fill(frame, (short) 0);
                }
                String trial = word + " attenuation=" + attenuation;
                assertTrue(trial, activity.started());
                if ((word.equals("tov") && attenuation >= 16)
                        || (word.equals("astronaut") && attenuation == 32)) {
                    assertEquals(Recognition.Status.INSUFFICIENT_SIGNAL, metrics.signalStatus());
                }
                assertEquals(Recognition.Status.TRANSCRIPT, input.finishProduction(null).status);
                assertArrayEquals(trial, expected.toByteArray(), decoder.pcm.toByteArray());
                capture.recording.start((pcm, count, onEnd) -> {
                    ByteArrayOutputStream played = new ByteArrayOutputStream();
                    for (int i = 0; i < count; i++) write(played, pcm[i]);
                    assertArrayEquals(trial, expected.toByteArray(), played.toByteArray());
                    return () -> {};
                }, () -> {});
                capture.recording.discard();
                capture.recording.append(new short[]{1}, 1); // Late frame after session cancellation.
                assertEquals(0, capture.recording.size());
            }
        }
    }

    @Test public void silenceStationaryNoiseDcAndBriefImpulsesNeverOpenTheGate() throws Exception {
        for (int noise : new int[]{0, 25, 460}) {
            Random random = new Random(42);
            SpeechActivity activity = new SpeechActivity();
            PcmMetrics metrics = new PcmMetrics();
            for (int window = 0; window < 220; window++) {
                short[] frame = new short[PcmMetrics.FRAME_SAMPLES];
                for (int i = 0; i < frame.length; i++) {
                    int dc = 350;
                    int impulse = window == 30 || window == 31 ? (i % 2 == 0 ? 4500 : -4500) : 0;
                    frame[i] = (short) (dc + impulse + random.nextInt(2 * noise + 1) - noise);
                }
                assertFalse(activity.accept(metrics.add(frame, frame.length, true)));
            }
            assertFalse(activity.started());
        }
        RecordingDecoder decoder = new RecordingDecoder();
        DecoderInput input = new DecoderInput(decoder, new Recognition.Control(), true);
        assertEquals(Recognition.Status.NO_SPEECH, input.finishProduction(Recognition.Status.NO_SPEECH).status);
        assertFalse(decoder.finalized);
    }

    @Test public void endpointPreservesQuietTailAndWaitsForThreeSecondsAfterLastActivity() {
        SpeechActivity activity = new SpeechActivity();
        for (int i = 0; i < 5; i++) assertFalse(activity.accept(6));
        for (int i = 0; i < 4; i++) assertFalse(activity.accept(80));
        assertTrue(activity.started());
        for (int i = 0; i < 149; i++) assertFalse(activity.accept(6));
        assertFalse(activity.accept(35)); // Below the onset threshold, above the sustain threshold.
        for (int i = 0; i < 149; i++) assertFalse(activity.accept(6));
        assertTrue(activity.accept(6));
    }

    private static void write(ByteArrayOutputStream bytes, short sample) {
        bytes.write(sample & 0xff);
        bytes.write((sample >> 8) & 0xff);
    }

    private static final class RecordingDecoder implements Recognition.Utterance {
        final ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        boolean finalized;

        @Override public void accept(short[] samples, int count) {
            for (int i = 0; i < count; i++) write(pcm, samples[i]);
        }

        @Override public Recognition.Result finish() {
            finalized = true;
            return new Recognition.Result(Recognition.Status.TRANSCRIPT, "טוב");
        }

        @Override public void close() {}
    }
}
