package net.pp.app.microcms.store;

import jakarta.annotation.PostConstruct;
import net.pp.app.microcms.exception.StoreException;
import net.pp.app.microcms.exception.StoreUnavailableException;
import net.pp.app.microcms.model.Post;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class JsonFileStore {
  public static final TypeReference<List<Post>> POST_LIST_TYPE = new TypeReference<>() {
  };
  private static final Comparator<Post> BY_CREATED_AT =
      Comparator.comparing(Post::createdAt, Comparator.nullsLast(Comparator.naturalOrder()));
  private static final Logger log = LoggerFactory.getLogger(JsonFileStore.class);

  private final JsonMapper jsonMapper;
  private final Path storeFilePath;
  private final int maxVersions;

  public JsonFileStore(
      JsonMapper jsonMapper,
      @Value("${microcms.store.filepath}") String filePath,
      @Value("${microcms.max.versions:5}") int maxVersions
  ) {
    if (maxVersions < 1) {
      throw new IllegalArgumentException("microcms.max.versions must be at least 1");
    }
    this.jsonMapper = jsonMapper;
    this.storeFilePath = Path.of(filePath);
    this.maxVersions = maxVersions;
    log.info("JsonFileStore initialized with store file path: {}", storeFilePath);
  }

  @PostConstruct
  void validateAndSortStore() {
    if (Files.notExists(storeFilePath)) {
      log.warn("Store file does not exist at startup: {}", storeFilePath);
      return;
    }
    requireStoreFile();

    JsonNode contents;
    List<Post> posts;
    try {
      contents = jsonMapper.readerFor(JsonNode.class)
          .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
          .readValue(storeFilePath);
      if (contents == null || !contents.isArray()) {
        throw new IllegalArgumentException("Expected a JSON array of posts");
      }
      posts = requirePosts(jsonMapper.treeToValue(contents, POST_LIST_TYPE));
    } catch (Exception e) {
      throw loadFailure(e);
    }

    boolean migrated = false;
    for (int index = 0; index < posts.size(); index++) {
      JsonNode node = contents.get(index);
      if (!(node instanceof ObjectNode entry)) {
        throw new IllegalArgumentException("Expected each post to be a JSON object");
      }

      String id = posts.get(index).id();
      if (id == null || id.isBlank()) {
        entry.put("id", UUID.randomUUID().toString());
        migrated = true;
      }
      if (!entry.has("version")) {
        entry.put("version", 1);
        migrated = true;
      } else {
        JsonNode version = entry.get("version");
        if (version == null || !version.isIntegralNumber() || !version.canConvertToInt()
            || version.intValue() < 1) {
          throw new IllegalArgumentException("Post versions must be positive integers");
        }
      }
    }

    try {
      posts = requirePosts(jsonMapper.treeToValue(contents, POST_LIST_TYPE));
    } catch (Exception e) {
      throw loadFailure(e);
    }

    Set<SnapshotKey> snapshotKeys = new HashSet<>();
    for (Post post : posts) {
      if (post.id() == null || post.id().isBlank() || post.version() < 1) {
        throw new IllegalArgumentException("Posts require a non-blank ID and a positive version");
      }
      if (!snapshotKeys.add(new SnapshotKey(post.id(), post.version()))) {
        throw new IllegalArgumentException(
            "Duplicate post snapshot: id=" + post.id() + ", version=" + post.version());
      }
    }

    Map<String, List<IndexedPost>> postsById = new LinkedHashMap<>();
    for (int index = 0; index < posts.size(); index++) {
      Post post = posts.get(index);
      postsById.computeIfAbsent(post.id(), ignored -> new ArrayList<>())
          .add(new IndexedPost(index, post));
    }

    // Keep the newest configured number of versions while preserving each original JSON object.
    List<IndexedPost> retainedPosts = new ArrayList<>();
    for (List<IndexedPost> history : postsById.values()) {
      List<IndexedPost> newestVersions = history.stream()
          .sorted(Comparator.comparingInt((IndexedPost entry) -> entry.post().version()).reversed())
          .limit(maxVersions)
          .sorted(Comparator.comparingInt(entry -> entry.post().version()))
          .toList();
      retainedPosts.addAll(newestVersions);
    }

    // Reorder the original entries to preserve fields and date strings in the file.
    List<JsonNode> sortedEntries = retainedPosts.stream()
        .sorted(Comparator.comparing(IndexedPost::post, BY_CREATED_AT))
        .map(entry -> contents.get(entry.index()))
        .toList();
    if (migrated || !sortedEntries.equals(contents.values())) {
      writeStore(sortedEntries);
    }
  }

  public List<Post> loadPosts() {
    requireStoreFile();
    try {
      List<Post> posts = requirePosts(jsonMapper.readValue(storeFilePath.toFile(), POST_LIST_TYPE));
      posts.sort(BY_CREATED_AT);
      return posts;
    } catch (Exception e) {
      throw loadFailure(e);
    }
  }

  public void savePosts(List<Post> posts) {
    writeStore(retainLatestVersions(posts));
  }

  private List<Post> retainLatestVersions(List<Post> posts) {
    Map<String, List<Post>> postsById = new LinkedHashMap<>();
    Set<SnapshotKey> snapshotKeys = new HashSet<>();
    for (Post post : requirePosts(posts)) {
      if (post.id() == null || post.id().isBlank() || post.version() < 1) {
        throw new IllegalArgumentException("Posts require a non-blank ID and a positive version");
      }
      if (!snapshotKeys.add(new SnapshotKey(post.id(), post.version()))) {
        throw new IllegalArgumentException(
            "Duplicate post snapshot: id=" + post.id() + ", version=" + post.version());
      }
      postsById.computeIfAbsent(post.id(), ignored -> new ArrayList<>()).add(post);
    }

    return postsById.values().stream()
        .flatMap(history -> history.stream()
            .sorted(Comparator.comparingInt(Post::version).reversed())
            .limit(maxVersions)
            .sorted(Comparator.comparingInt(Post::version)))
        .sorted(BY_CREATED_AT)
        .toList();
  }

  private void requireStoreFile() {
    if (!Files.isRegularFile(storeFilePath)) {
      log.error("Store file is unavailable: {}", storeFilePath);
      throw new StoreUnavailableException(storeFilePath);
    }
  }

  private static List<Post> requirePosts(List<Post> posts) {
    if (posts == null || posts.contains(null)) {
      throw new IllegalArgumentException("Expected a JSON array of posts with no null entries");
    }
    return posts;
  }

  private StoreException loadFailure(Exception cause) {
    log.error("Failed to load posts from JSON file: {}", storeFilePath, cause);
    return new StoreException("Failed to load posts from JSON file", cause);
  }

  private void writeStore(List<?> entries) {
    Path absolutePath = storeFilePath.toAbsolutePath();
    Path directoryPath = absolutePath.getParent();
    Path temporaryFilePath = null;

    try {
      Files.createDirectories(directoryPath);
      temporaryFilePath = Files.createTempFile(directoryPath, absolutePath.getFileName().toString(), ".tmp");
      jsonMapper.writerWithDefaultPrettyPrinter().writeValue(temporaryFilePath.toFile(), entries);
      try {
        Files.move(temporaryFilePath, absolutePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      } catch (AtomicMoveNotSupportedException notSupportedException) {
        log.warn("Atomic move not supported, falling back to non-atomic move for file: {} -> {}", temporaryFilePath, absolutePath);
        Files.move(temporaryFilePath, absolutePath, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException | JacksonException e) {
      log.error("Failed to save posts to JSON file: {}", storeFilePath, e);
      throw new StoreException("Failed to save posts to JSON file", e);
    } finally {
      if (temporaryFilePath != null) {
        try {
          Files.deleteIfExists(temporaryFilePath);
        } catch (IOException e) {
          log.error("Failed to delete temporary file: {}", temporaryFilePath, e);
        }
      }
    }
  }

  private record SnapshotKey(String id, int version) {
  }

  private record IndexedPost(int index, Post post) {
  }
}
