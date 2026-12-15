package com.jancoo.hebrewlearning.asr;

import org.junit.Test;
import static org.junit.Assert.*;

public class PauseEndpointTest {
    @Test public void noStopBeforeSpeech() {
        PauseEndpoint p = new PauseEndpoint();
        for (int i = 0; i < 1000; i++) assertFalse(p.accept(0));
        assertFalse(p.started());
    }

    @Test public void threeSecondsOfSilenceRequired() {
        PauseEndpoint p = new PauseEndpoint();
        for (int i = 0; i < 3; i++) assertFalse(p.accept(120));
        assertTrue(p.started());
        for (int i = 0; i < 149; i++) assertFalse(p.accept(0));
        assertEquals(2980, p.quietMs());
        assertTrue(p.accept(0));
        assertEquals(3000, p.quietMs());
    }

    @Test public void resumedSpeechResetsTimer() {
        PauseEndpoint p = new PauseEndpoint();
        for (int i = 0; i < 3; i++) p.accept(150);
        for (int i = 0; i < 149; i++) assertFalse(p.accept(0));
        assertFalse(p.accept(100));
        assertEquals(0, p.quietMs());
        for (int i = 0; i < 149; i++) assertFalse(p.accept(0));
        assertTrue(p.accept(0));
    }

    @Test public void isolatedSpikeDoesNotStart() {
        PauseEndpoint p = new PauseEndpoint();
        p.accept(1000);
        for (int i = 0; i < 300; i++) assertFalse(p.accept(0));
        assertFalse(p.started());
    }

    @Test public void continuousActivityDoesNotStop() {
        PauseEndpoint p = new PauseEndpoint();
        for (int i = 0; i < 1500; i++) assertFalse(p.accept(150));
        assertTrue(p.started());
    }
}
