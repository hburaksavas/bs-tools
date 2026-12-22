package com.brsvs.mirage.feign;

import com.brsvs.mirage.core.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import feign.*;
import java.io.IOException;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class MockFeignClient implements Client {
    private final Client delegate;
    private final String target;
    private final MockEngine engine;
    private final ObjectMapper mapper;
    public MockFeignClient(Client delegate, String target, MockEngine engine, ObjectMapper mapper) {
        this.delegate = delegate; this.target = target; this.engine = engine; this.mapper = mapper;
    }
    @Override public Response execute(Request request, Request.Options options) throws IOException {
        URI uri = URI.create(request.url());
        if (!engine.hasHttpCandidate(Invocation.TargetType.FEIGN, target, request.httpMethod().name(), uri.getPath()))
            return delegate.execute(request, options);
        ObjectNode input = mapper.createObjectNode();
        input.set("body", request.body() == null || request.body().length == 0 ? mapper.nullNode() : mapper.readTree(request.body()));
        Map<String, Collection<String>> headers = new TreeMap<>();
        request.headers().forEach((k, v) -> headers.put(k.toLowerCase(Locale.ROOT), v));
        input.set("headers", mapper.valueToTree(headers));
        Map<String, List<String>> query = new LinkedHashMap<>();
        if (uri.getRawQuery() != null) for (String item : uri.getRawQuery().split("&")) {
            String[] pair = item.split("=", 2);
            query.computeIfAbsent(URLDecoder.decode(pair[0], StandardCharsets.UTF_8), ignored -> new ArrayList<>())
                .add(pair.length == 1 ? "" : URLDecoder.decode(pair[1], StandardCharsets.UTF_8));
        }
        input.set("query", mapper.valueToTree(query));
        MockResult result = engine.execute(new Invocation(Invocation.TargetType.FEIGN, target, request.httpMethod().name(), uri.getPath(), input, Map.of()));
        if (!result.mocked()) return delegate.execute(request, options);
        Map<String, Collection<String>> responseHeaders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        responseHeaders.put("Content-Type", List.of("application/json; charset=UTF-8"));
        result.headers().forEach((k, v) -> responseHeaders.put(k, List.of(v)));
        byte[] body = request.httpMethod() == Request.HttpMethod.HEAD || result.status() == 204 || result.status() == 304
            ? new byte[0] : mapper.writeValueAsBytes(result.body());
        return Response.builder().request(request).status(result.status()).reason("Mirage").headers(responseHeaders).body(body).build();
    }
}
