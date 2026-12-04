package net.pp.app.microcms.store;

import net.pp.app.microcms.config.AppConfiguration;
import net.pp.app.microcms.model.Post;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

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
          {"id":"undated","version":1},
          {"id":"recent","version":1,"created_at":"2026-01-03"},
          {"id":"earlier","version":1,"created_at":"1000 BC","extra":123456789.123456789},
          {"id":"oldest","version":1,"created_at":"1200 BC"}
        ]
        """;
    Path file = Files.writeString(directory.resolve("posts.json"), contents);

    runner.withPropertyValues("microcms.store.filepath=" + file).run(context -> {
      ObjectReader reader = context.getBean(JsonMapper.class).readerFor(JsonNode.class)
          .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
      JsonNode original = reader.readValue(contents);
      JsonNode sorted = reader.readValue(file);
      assertEquals(List.of(original.get(3), original.get(2), original.get(1), original.get(0)),
          sorted.values());
    });
  }

  @Test
  void assignsMissingIdsOnceAtStartup() throws IOException {
    Path file = Files.writeString(directory.resolve("posts.json"), """
        [
          {"id":"existing-id","title":"Existing"},
          {"title":"Missing ID","extra":"preserved"},
          {"id":null,"title":"Null ID"},
          {"id":"  ","title":"Blank ID"}
        ]
        """);
    ApplicationContextRunner contextRunner = runner.withPropertyValues("microcms.store.filepath=" + file);

    contextRunner.run(context -> {
      List<Post> posts = context.getBean(JsonFileStore.class).loadPosts();
      assertEquals("existing-id", posts.get(0).id());
      List<UUID> generatedIds = posts.stream()
          .skip(1)
          .map(post -> UUID.fromString(post.id()))
          .toList();
      assertThat(generatedIds).hasSize(3).doesNotHaveDuplicates()
          .allMatch(id -> id.version() == 4);
      JsonNode saved = context.getBean(JsonMapper.class).readTree(file);
      assertEquals("preserved", saved.get(1).get("extra").asString());
      for (JsonNode entry : saved) {
        assertEquals(1, entry.get("version").asInt());
      }
    });

    String saved = Files.readString(file);
    contextRunner.run(context -> {
      assertThat(context).hasNotFailed();
      assertEquals(saved, Files.readString(file));
    });
  }

  @Test
  void retainsOnlyNewestConfiguredVersionsAtStartup() throws IOException {
    Path file = Files.writeString(directory.resolve("posts.json"), """
        [
          {"id":"post-1","version":1,"title":"Version 1"},
          {"id":"post-1","version":6,"title":"Version 6"},
          {"id":"post-1","version":3,"title":"Version 3"},
          {"id":"other","version":1,"title":"Other"},
          {"id":"post-1","version":5,"title":"Version 5"},
          {"id":"post-1","version":4,"title":"Version 4"},
          {"id":"post-1","version":2,"title":"Version 2"}
        ]
        """);

    runner.withPropertyValues(
        "microcms.store.filepath=" + file,
        "microcms.max.versions=5"
    ).run(context -> {
      List<Post> posts = context.getBean(JsonFileStore.class).loadPosts();
      assertThat(posts).filteredOn(post -> post.id().equals("post-1"))
          .extracting(Post::version).containsExactly(2, 3, 4, 5, 6);
      assertThat(posts).filteredOn(post -> post.id().equals("other")).hasSize(1);
    });

    JsonNode saved = new JsonMapper().readTree(file);
    assertEquals(6, saved.size());
    for (JsonNode entry : saved) {
      assertThat(entry.get("version").asInt() == 1
          && entry.get("id").asString().equals("post-1")).isFalse();
    }
  }

  @Test
  void rejectsDuplicateSnapshotsWithoutWritingTheFile() throws IOException {
    String contents = """
        [
          {"id":"post-1","version":1,"title":"First"},
          {"id":"post-1","version":1,"title":"Duplicate"}
        ]
        """;
    Path file = Files.writeString(directory.resolve("posts.json"), contents);

    runner.withPropertyValues("microcms.store.filepath=" + file).run(context -> {
      assertThat(context).hasFailed();
      assertEquals(contents, Files.readString(file));
    });
  }

  @Test
  void rejectsInvalidDatesAtStartupWithoutWritingTheFile() throws IOException {
    String contents = """
        [{"title":"Missing ID"},{"id":"invalid","created_at":"invalid date"}]
        """;
    Path file = Files.writeString(directory.resolve("posts.json"), contents);

    runner.withPropertyValues("microcms.store.filepath=" + file).run(context -> {
      assertThat(context).hasFailed();
      assertEquals(contents, Files.readString(file));
    });
  }
}
