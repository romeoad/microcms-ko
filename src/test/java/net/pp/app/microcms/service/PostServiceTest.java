package net.pp.app.microcms.service;

import net.pp.app.microcms.model.CreatePost;
import net.pp.app.microcms.model.Post;
import net.pp.app.microcms.store.JsonFileStore;
import net.pp.app.microcms.exception.PostNotFoundException;
import net.pp.app.microcms.exception.StoreException;
import net.pp.app.microcms.exception.StoreUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class PostServiceTest {

  @TempDir
  Path directory;

  private Path file;
  private JsonFileStore store;
  private PostService service;
  private final JsonMapper mapper = new JsonMapper();

  @BeforeEach
  void setup() {
    file = directory.resolve("posts.json");
    store = new JsonFileStore(mapper, file.toString());
    service = new PostService(store);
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
        [{"id":"post-1","title":"Example Post","post":"Content"}]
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
    assertTrue(store.loadPosts().stream().anyMatch(post -> post.title().equals("post-101")));
  }

  @Test
  void updateExistingPostAndPersist() throws IOException {
    //given
    Files.writeString(file, """
        [
          {"id":"post-1","title":"Other post","post":"Other content","created_at":"2026-01-01"},
          {"id":"post-2","title":"Old title","post":"Old content","created_at":"2026-01-02"}
        ]
        """);
    // when
    Post otherPost = store.loadPosts().get(0);
    Post updated = new Post("post-2", "New title", "New subtitle", "New content", List.of("tag"),
        "Interviewee", "Author", LocalDate.parse("2026-01-02"), LocalDate.parse("2026-01-03"));
    // then
    assertEquals(updated, service.updatePost("post-2", updated));
    assertEquals(List.of(otherPost, updated), store.loadPosts());
  }

  @Test
  void updateNonExistingPostLeavesStoreUnchanged() throws IOException {
    // given
    String contents = """
        [{"id":"post-1","title":"Example Post","post":"Content"}]
        """;
    Files.writeString(file, contents);
    Post updated = new Post("missing-id", "New title", null, "New content", null, null, null, null, null);
    // when+then
    assertThrows(PostNotFoundException.class, () -> service.updatePost("missing-id", updated));
    assertEquals(contents, Files.readString(file));
  }
}
