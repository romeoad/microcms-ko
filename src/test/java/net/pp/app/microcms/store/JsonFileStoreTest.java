package net.pp.app.microcms.store;

import net.pp.app.microcms.config.AppConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonFileStoreTest {
  @TempDir
  Path directory;

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
      .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
      .withUserConfiguration(AppConfiguration.class, JsonFileStore.class);

  @Test
  void sortsExistingFileByCreationDateAtStartup() throws IOException {
    String contents = """
        [
          {"id":"undated"},
          {"id":"recent","created_at":"2026-01-03"},
          {"id":"earlier","created_at":"1000 BC","extra":123456789.123456789},
          {"id":"oldest","created_at":"1200 BC"}
        ]
        """;
    Path file = Files.writeString(directory.resolve("posts.json"), contents);

    runner.withPropertyValues("microcms.store.filepath=" + file).run(context -> {
      var reader = context.getBean(JsonMapper.class).readerFor(JsonNode.class)
          .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
      JsonNode original = reader.readValue(contents);
      JsonNode sorted = reader.readValue(file);
      assertEquals(List.of(original.get(3), original.get(2), original.get(1), original.get(0)),
          sorted.values());
    });
  }

  @Test
  void rejectsInvalidDatesAtStartupWithoutWritingTheFile() throws IOException {
    String contents = """
        [{"id":"invalid","created_at":"invalid date"}]
        """;
    Path file = Files.writeString(directory.resolve("posts.json"), contents);

    runner.withPropertyValues("microcms.store.filepath=" + file).run(context -> {
      assertThat(context).hasFailed();
      assertEquals(contents, Files.readString(file));
    });
  }
}
