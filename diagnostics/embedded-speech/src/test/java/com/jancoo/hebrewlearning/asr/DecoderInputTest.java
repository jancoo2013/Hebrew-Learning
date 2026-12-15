package com.jancoo.hebrewlearning.asr;

import static org.junit.Assert.*;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class DecoderInputTest {
    private static final class FakeUtterance implements Recognition.Utterance {
        int samples;
        int finishes;
        short last;
        Recognition.Result result = new Recognition.Result(Recognition.Status.TRANSCRIPT, "טוב");

        @Override public void accept(short[] pcm, int count) {
            samples += count;
            last = pcm[count - 1];
        }
        @Override public Recognition.Result finish() { finishes++; return result; }
        @Override public void close() {}
    }

    private final FakeUtterance utterance = new FakeUtterance();
    private final Recognition.Control control = new Recognition.Control();
    private final DecoderInput decoder = new DecoderInput(utterance, control, true);
    private final PcmMetrics metrics = new PcmMetrics();

    @Test public void quietZipformerAudioFinalizesAndPreservesTranscriptButCannotGrade() throws Exception {
        short[] quiet = new short[PcmMetrics.FRAME_SAMPLES];
        Arrays.fill(quiet, (short) 100);
        for (int i = 0; i < 4; i++) {
            metrics.add(quiet, quiet.length);
            decoder.accept(quiet, quiet.length);
        }
        Recognition.Result result = decoder.finish(metrics);
        assertEquals(4 * quiet.length, utterance.samples);
        assertEquals(1, utterance.finishes);
        assertEquals(Recognition.Status.INSUFFICIENT_SIGNAL, result.status);
        assertEquals("טוב", result.text);
        assertEquals(AnswerAssessment.Outcome.RETRY, AnswerAssessment.assess(result,
                Collections.singleton("טוב"), AnswerAssessment.Evidence.VALIDATED, Collections.emptyList()));
    }

    @Test public void silenceAndEmptyDecoderOutputAreDistinct() throws Exception {
        utterance.result = Recognition.Result.failure(Recognition.Status.EMPTY_DECODER_OUTPUT);
        short[] pcm = new short[PcmMetrics.FRAME_SAMPLES];
        metrics.add(pcm, pcm.length);
        assertEquals(Recognition.Status.MICROPHONE_SILENCE, decoder.finish(metrics).status);

        FakeUtterance next = new FakeUtterance();
        next.result = utterance.result;
        Arrays.fill(pcm, (short) 300);
        for (int i = 0; i < 4; i++) metrics.add(pcm, pcm.length);
        assertEquals(Recognition.Status.EMPTY_DECODER_OUTPUT,
                new DecoderInput(next, control, true).finish(metrics).status);
    }

    @Test public void engineFailureTakesPriorityOverSilence() throws Exception {
        utterance.result = Recognition.Result.failure(Recognition.Status.ENGINE_ERROR);
        assertEquals(Recognition.Status.ENGINE_ERROR, decoder.finish(metrics).status);
    }

    @Test public void cancellationDoesNotFeedOrFinalize() throws Exception {
        control.cancel();
        decoder.accept(new short[1], 1);
        assertEquals(Recognition.Status.CANCELLED, decoder.finish(metrics).status);
        assertEquals(0, utterance.samples);
        assertEquals(0, utterance.finishes);
    }

    @Test public void pcmFixtureFeedsPartialFrameAndPreservesSign() throws Exception {
        byte[] bytes = new byte[2 * (PcmMetrics.FRAME_SAMPLES + 1)];
        bytes[bytes.length - 1] = (byte) 0x80;
        OfflineSpeechFixture.decode(new ByteArrayInputStream(bytes), decoder, metrics, control);
        assertEquals(PcmMetrics.FRAME_SAMPLES + 1, utterance.samples);
        assertEquals(Short.MIN_VALUE, utterance.last);
        assertEquals(1, utterance.finishes);
        assertTrue(metrics.describe(16000).contains("peak_pcm16=32768"));
    }

    @Test(expected = EOFException.class)
    public void truncatedPcmIsRejected() throws Exception {
        OfflineSpeechFixture.decode(new ByteArrayInputStream(new byte[1]), decoder, metrics, control);
    }
}
