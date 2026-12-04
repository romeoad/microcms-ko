package net.pp.app.microcms.service;

import net.pp.app.microcms.exception.PostNotFoundException;
import net.pp.app.microcms.exception.StoreException;
import net.pp.app.microcms.exception.StoreUnavailableException;
import net.pp.app.microcms.model.CreatePost;
import net.pp.app.microcms.model.Post;
import net.pp.app.microcms.store.JsonFileStore;
import net.pp.app.microcms.store.PostImageStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PostServiceTest {

  @TempDir
  Path directory;

  private Path file;
  private JsonFileStore store;
  private PostImageStore imageStore;
  private PostService service;
  private final JsonMapper mapper = new JsonMapper();

  @BeforeEach
  void setup() {
    file = directory.resolve("posts.json");
    store = new JsonFileStore(mapper, file.toString(), 5);
    imageStore = new PostImageStore(
        directory.resolve("images").toString(),
        DataSize.ofKilobytes(4),
        DataSize.ofKilobytes(200)
    );
    imageStore.initialize();
    service = new PostService(store, imageStore);
  }

  @Test
  void rejectIllegalPostFields() throws IOException {
    // given
    Files.writeString(file, "[]");
    //when+then
    assertThrows(IllegalArgumentException.class, () -> service.createPost(new CreatePost(null, "subtitle", "content", null, null, null)));
    assertThrows(IllegalArgumentException.class, () -> service.createPost(new CreatePost("title", null, " ", null, null, null)));
  }

  @Test
  void reportMissingStoreFile() {
    // given (defaults to missing file)
    //when+then
    assertThrows(StoreUnavailableException.class, () -> service.getAllPosts());
  }

  @Test
  void reportInvalidStoreFile() throws IOException {
    // given
    Files.writeString(file, "invalid json");
    //when+then
    assertThrows(StoreException.class, () -> service.getAllPosts());
  }

  @Test
  void deleteExistingPost() throws IOException {
    // given
    Files.writeString(file, """
        [
          {"id":"post-1","version":1,"title":"Example Post","post":"Content"},
          {"id":"post-1","version":2,"title":"Edited Post","post":"Updated content"}
        ]
        """);
    //when
    service.deletePost("post-1");
    //then
    assertTrue(store.loadPosts().isEmpty());
  }

  @Test
  void deleteNonExistingPost() throws IOException {
    // given
    Files.writeString(file, """
        [{"id":"post-1","title":"Example Post","post":"Content"}]
        """);
    //when+then
    assertThrows(PostNotFoundException.class, () -> service.deletePost("non-existing-id"));
  }

  @Test
  void createPostAndPersist() throws IOException {
    // given
    Files.writeString(file, "[]");
    CreatePost request = new CreatePost("post-101", "Subtitle", "Content", null, null, null);
    //when
    service.createPost(request);
    //then
    assertTrue(store.loadPosts().stream()
                   .anyMatch(post -> post.title().equals("post-101") && post.version() == 1));
  }

  @Test
  void updateExistingPostAndPersist() throws IOException {
    //given
    Files.writeString(file, """
        [
          {"id":"post-1","version":1,"title":"Other post","post":"Other content","created_at":"2026-01-01"},
          {"id":"post-2","version":1,"title":"Old title","post":"Old content",
           "created_at":"2026-01-02","updated_at":"2026-01-02"}
        ]
        """);
    // when
    List<Post> originalPosts = store.loadPosts();
    Post otherPost = originalPosts.get(0);
    Post originalPost = originalPosts.get(1);
    Post updated = new Post("post-2", 1, "New title", "New subtitle", "New content", List.of("tag"),
        "Interviewee", "Author", LocalDate.parse("2026-01-02"), LocalDate.parse("2026-01-03"));
    // then
    Post saved = service.updatePost("post-2", updated);
    assertEquals(2, saved.version());
    assertEquals("New title", saved.title());
    assertEquals(LocalDate.parse("2026-01-02"), saved.createdAt());
    assertEquals(List.of(otherPost, originalPost, saved), store.loadPosts());
    assertEquals(List.of(originalPost, saved), service.getPostVersions("post-2"));
    assertEquals(List.of(otherPost, saved), service.getAllPosts());
  }

  @Test
  void updateUsesHighestVersionAndRetainsOnlyFiveNewestVersions() throws IOException {
    Files.writeString(file, """
        [{"id":"post-1","version":1,"title":"Version 1","post":"Content 1",
          "created_at":"2026-01-02","updated_at":"2026-01-02"}]
        """);

    for (int version = 2; version <= 6; version++) {
      Post selectedVersion = store.loadPosts().stream()
          .filter(post -> post.id().equals("post-1"))
          .max((first, second) -> Integer.compare(first.version(), second.version()))
          .orElseThrow();
      Post update = new Post("post-1", selectedVersion.version(), "Version " + version, null,
          "Content " + version, null, null, null, selectedVersion.createdAt(), selectedVersion.updatedAt());
      Post saved = service.updatePost("post-1", update);
      assertEquals(version, saved.version());
    }

    List<Post> versions = service.getPostVersions("post-1");
    assertEquals(List.of(2, 3, 4, 5, 6), versions.stream().map(Post::version).toList());
    assertEquals(6, service.getAllPosts().get(0).version());
    assertEquals(5, store.loadPosts().size());
  }

  @Test
  void updateNonExistingPostLeavesStoreUnchanged() throws IOException {
    // given
    String contents = """
        [{"id":"post-1","title":"Example Post","post":"Content"}]
        """;
    Files.writeString(file, contents);
    Post updated = new Post("missing-id", 1, "New title", null, "New content", null,
        null, null, null, null);
    // when+then
    assertThrows(PostNotFoundException.class, () -> service.updatePost("missing-id", updated));
    assertEquals(contents, Files.readString(file));
  }

  @Test
  void rejectsAnUpdateBasedOnAnOlderSnapshotWhenThePostWasEditedLater() throws IOException {
    String contents = """
        [
          {"id":"post-1","version":1,"title":"First edit","post":"First content",
           "created_at":"2026-01-01","updated_at":"2026-01-10"},
          {"id":"post-1","version":2,"title":"Current edit","post":"Current content",
           "created_at":"2026-01-01","updated_at":"2026-02-10"}
        ]
        """;
    Files.writeString(file, contents);
    Post staleUpdate = new Post("post-1", 1, "Stale title", null, "Stale content",
        null, null, null, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-01-10"));

    assertThrows(IllegalArgumentException.class, () -> service.updatePost("post-1", staleUpdate));
    assertEquals(contents, Files.readString(file));
  }

  @Test
  void acceptsAnUpdateWhoseTimestampMatchesOrFollowsTheLatestEdit() throws IOException {
    Files.writeString(file, """
        [{"id":"post-1","version":1,"title":"Current edit","post":"Current content",
          "created_at":"2026-01-01","updated_at":"2026-02-10"}]
        """);

    Post sameTimestampUpdate = new Post("post-1", 1, "Same-day title", null, "Same-day content",
        null, null, null, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-02-10"));
    Post sameTimestampSaved = service.updatePost("post-1", sameTimestampUpdate);
    assertEquals(2, sameTimestampSaved.version());

    Post newerTimestampUpdate = new Post("post-1", 2, "Newer title", null, "Newer content",
        null, null, null, LocalDate.parse("2026-01-01"), LocalDate.now(ZoneOffset.UTC).plusDays(1));
    Post newerTimestampSaved = service.updatePost("post-1", newerTimestampUpdate);
    assertEquals(3, newerTimestampSaved.version());
  }

  @Test
  void allowsUpdatesFromClientsThatDoNotSendAnUpdatedTimestamp() throws IOException {
    Files.writeString(file, """
        [{"id":"post-1","version":1,"title":"Current edit","post":"Current content",
          "created_at":"2026-01-01","updated_at":"2026-02-10"}]
        """);
    Post updateWithoutTimestamp = new Post("post-1", 1, "Updated title", null, "Updated content",
        null, null, null, LocalDate.parse("2026-01-01"), null);

    Post saved = service.updatePost("post-1", updateWithoutTimestamp);

    assertEquals(2, saved.version());
    assertEquals("Updated title", saved.title());
  }
}
