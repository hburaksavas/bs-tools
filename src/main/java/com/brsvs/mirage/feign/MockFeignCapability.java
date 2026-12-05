package com.brsvs.mirage.feign;

import com.brsvs.mirage.core.MockEngine;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.Capability;
import feign.Client;

/** Register in the configuration of the selected Feign client, not globally. */
public final class MockFeignCapability implements Capability {
    private final String target;
    private final MockEngine engine;
    private final ObjectMapper mapper;
    public MockFeignCapability(String target, MockEngine engine, ObjectMapper mapper) {
        this.target = target; this.engine = engine; this.mapper = mapper;
    }
    @Override public Client enrich(Client client) { return new MockFeignClient(client, target, engine, mapper); }
}
