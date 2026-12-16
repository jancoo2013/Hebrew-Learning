package com.jancoo.hebrewlearning.asr;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ProductionEndpointTest {
    @Test public void endpointRequiresActivityAndThreeContinuousSecondsOfQuiet() {
        PauseEndpoint endpoint = new PauseEndpoint();
        for (int i = 0; i < 200; i++) assertFalse(endpoint.accept(0));
        for (int i = 0; i < 3; i++) assertFalse(endpoint.accept(PauseEndpoint.ACTIVE_RMS));
        for (int i = 0; i < 149; i++) assertFalse(endpoint.accept(0));
        assertFalse(endpoint.accept(PauseEndpoint.ACTIVE_RMS));
        for (int i = 0; i < 149; i++) assertFalse(endpoint.accept(0));
        assertTrue(endpoint.accept(0));
    }
}
