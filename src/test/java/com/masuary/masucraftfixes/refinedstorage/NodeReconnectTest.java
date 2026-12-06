package com.masuary.masucraftfixes.refinedstorage;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeReconnectTest {

    @Test
    void nodeThatAlreadyHasANetworkAsksForNothing() {
        assertTrue(NodeReconnect.networksToRebuild(true, "own", List.of("neighbour")).isEmpty());
    }

    @Test
    void nodeNotDiscoverableByGraphAsksForNothing() {
        assertTrue(NodeReconnect.networksToRebuild(false, null, List.of("neighbour")).isEmpty());
    }

    @Test
    void nodeWithoutNeighbourNetworksAsksForNothing() {
        assertTrue(NodeReconnect.networksToRebuild(true, null, Arrays.asList(null, null)).isEmpty());
    }

    @Test
    void eachNeighbourNetworkIsRebuiltOnceInNeighbourOrder() {
        Set<String> networks = NodeReconnect.networksToRebuild(true, null, Arrays.asList("east", null, "west", "east"));

        assertEquals(List.of("east", "west"), List.copyOf(networks));
    }
}
