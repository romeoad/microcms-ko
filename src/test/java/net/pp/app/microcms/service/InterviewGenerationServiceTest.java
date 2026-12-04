package net.pp.app.microcms.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InterviewGenerationServiceTest {
  private final JsonMapper mapper = new JsonMapper();
  private final AtomicInteger status = new AtomicInteger(200);
  private final AtomicReference<String> response = new AtomicReference<>();
  private final AtomicReference<String> requestBody = new AtomicReference<>();
  private final AtomicReference<String> authorization = new AtomicReference<>();
  private HttpServer server;
  private InterviewGenerationService service;

  @BeforeEach
  void setup() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/chat/completions", exchange -> {
      authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
      requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      byte[] body = response.get().getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(status.get(), body.length);
      try (var output = exchange.getResponseBody()) {
        output.write(body);
      }
    });
    server.start();
    response.set(completion("stop", mapper.writeValueAsString(Map.of(
        "subtitle", "Growing together",
        "tags", List.of("gardens", "community"),
        "exchanges", List.of(
        Map.of("question", "What inspired you?", "answer", "[Add a real answer.]")
    )))));
    service = new InterviewGenerationService(mapper, "test-key", endpoint());
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  @Test
  void requestsAFreeStructuredSampleAndFormatsIt() {
    var interview = service.generate(" Urban gardens ", " Alex ");
    assertEquals("AI-generated sample interview\n\nQuestion: What inspired you?\n"
        + "Sample answer: [Add a real answer.]", interview.post());
    assertEquals("Growing together", interview.subtitle());
    assertEquals("AI-generated", interview.author());
    assertEquals(List.of("gardens", "community"), interview.tags());
    assertEquals("Bearer test-key", authorization.get());
    JsonNode payload = mapper.readTree(requestBody.get());
    assertEquals("openrouter/free", payload.path("model").asString());
    assertTrue(payload.path("provider").path("require_parameters").asBoolean());
    assertEquals("json_schema", payload.path("response_format").path("type").asString());
    JsonNode userInput = mapper.readTree(payload.path("messages").path(1).path("content").asString());
    assertEquals("Urban gardens", userInput.path("title").asString());
    assertEquals("Alex", userInput.path("interviewee").asString());
  }

  @Test
  void rejectsMissingInputsAndMissingKeyWithoutCallingProvider() {
    assertStatus(HttpStatus.BAD_REQUEST, () -> service.generate(" ", "Alex"));
    assertStatus(HttpStatus.BAD_REQUEST, () -> service.generate("Gardens", null));
    assertStatus(HttpStatus.BAD_REQUEST, () -> service.generate("x".repeat(201), "Alex"));
    var unconfigured = new InterviewGenerationService(mapper, "", endpoint());
    assertStatus(HttpStatus.SERVICE_UNAVAILABLE, () -> unconfigured.generate("Gardens", "Alex"));
    assertEquals(null, requestBody.get());
  }

  @Test
  void mapsProviderErrorsAndRejectsInvalidOrTruncatedOutput() {
    for (var entry : Map.of(
        429, HttpStatus.TOO_MANY_REQUESTS,
        401, HttpStatus.SERVICE_UNAVAILABLE,
        408, HttpStatus.GATEWAY_TIMEOUT,
        503, HttpStatus.BAD_GATEWAY
    ).entrySet()) {
      status.set(entry.getKey());
      assertStatus(entry.getValue(), () -> service.generate("Gardens", "Alex"));
    }
    status.set(200);
    response.set(completion("stop", "not-json"));
    assertStatus(HttpStatus.BAD_GATEWAY, () -> service.generate("Gardens", "Alex"));
    response.set(completion("length", "{}"));
    assertStatus(HttpStatus.BAD_GATEWAY, () -> service.generate("Gardens", "Alex"));
    response.set(completion("stop", "{\"exchanges\":[{\"question\":\"Q\"}]}"));
    assertStatus(HttpStatus.BAD_GATEWAY, () -> service.generate("Gardens", "Alex"));
    response.set(completion("stop", "{\"subtitle\":\"Ideas\",\"tags\":[\"bad,tag\"],"
        + "\"exchanges\":[{\"question\":\"Q\",\"answer\":\"A\"}]}"));
    assertStatus(HttpStatus.BAD_GATEWAY, () -> service.generate("Gardens", "Alex"));
    response.set(completion("stop", "{\"subtitle\":\" \",\"tags\":[\"garden\"],"
        + "\"exchanges\":[{\"question\":\"Q\",\"answer\":\"A\"}]}"));
    assertStatus(HttpStatus.BAD_GATEWAY, () -> service.generate("Gardens", "Alex"));
    response.set("x".repeat(70_000));
    assertStatus(HttpStatus.BAD_GATEWAY, () -> service.generate("Gardens", "Alex"));
  }

  private String endpoint() {
    return "http://127.0.0.1:" + server.getAddress().getPort() + "/chat/completions";
  }

  private String completion(String finishReason, String content) {
    return mapper.writeValueAsString(Map.of("choices", List.of(Map.of(
        "finish_reason", finishReason, "message", Map.of("content", content)
    ))));
  }

  private static void assertStatus(HttpStatus status, Runnable call) {
    assertEquals(status, assertThrows(ResponseStatusException.class, call::run).getStatusCode());
  }
}
