package com.brsvs.mirage.inbound;

import com.brsvs.mirage.core.*;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.*;
import java.util.*;

public final class MockHttpFilter extends OncePerRequestFilter {
    private final MockEngine engine;
    private final ObjectMapper mapper;
    private final String target;
    private final int maxBodyBytes;
    public MockHttpFilter(MockEngine engine, ObjectMapper mapper, String target, int maxBodyBytes) {
        this.engine = engine; this.mapper = mapper; this.target = target; this.maxBodyBytes = maxBodyBytes;
    }
    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!engine.hasHttpCandidate(Invocation.TargetType.HTTP_IN, target, request.getMethod(), path)) {
            chain.doFilter(request, response); return;
        }
        byte[] bytes = request.getInputStream().readNBytes(maxBodyBytes + 1);
        if (bytes.length > maxBodyBytes) { response.sendError(413); return; }
        JsonNode body;
        try { body = bytes.length == 0 ? mapper.nullNode() : mapper.readTree(bytes); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { response.sendError(400, "Expected JSON request body"); return; }
        ObjectNode input = mapper.createObjectNode(); input.set("body", body);
        Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Collections.list(request.getHeaderNames()).forEach(h -> headers.put(h.toLowerCase(Locale.ROOT), Collections.list(request.getHeaders(h))));
        input.set("headers", mapper.valueToTree(headers)); input.set("query", mapper.valueToTree(request.getParameterMap()));
        MockResult result = engine.execute(new Invocation(Invocation.TargetType.HTTP_IN, target, request.getMethod(), path,
            input, Map.of("traceId", Optional.ofNullable(request.getHeader("X-Trace-Id")).orElse(""))));
        if (!result.mocked()) { chain.doFilter(new ReplayRequest(request, bytes), response); return; }
        response.setStatus(result.status()); response.setContentType("application/json"); response.setCharacterEncoding("UTF-8");
        result.headers().forEach(response::setHeader);
        if (!request.getMethod().equals("HEAD") && result.status() != 204 && result.status() != 304)
            response.getOutputStream().write(mapper.writeValueAsBytes(result.body()));
    }
    private static final class ReplayRequest extends HttpServletRequestWrapper {
        private final byte[] bytes;
        ReplayRequest(HttpServletRequest request, byte[] bytes) { super(request); this.bytes = bytes; }
        @Override public ServletInputStream getInputStream() {
            ByteArrayInputStream stream = new ByteArrayInputStream(bytes);
            return new ServletInputStream() {
                @Override public int read() { return stream.read(); }
                @Override public int read(byte[] b, int off, int len) { return stream.read(b, off, len); }
                @Override public boolean isFinished() { return stream.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { throw new UnsupportedOperationException("Synchronous JSON requests only"); }
            };
        }
        @Override public BufferedReader getReader() { return new BufferedReader(new InputStreamReader(getInputStream(), java.nio.charset.StandardCharsets.UTF_8)); }
    }
}
