package net.pp.app.microcms.store;

import net.pp.app.microcms.exception.StoreException;
import net.pp.app.microcms.exception.StoreUnavailableException;
import net.pp.app.microcms.model.Post;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

@Component
public class JsonFileStore {
  public static final TypeReference<List<Post>> POST_LIST_TYPE = new TypeReference<>() {
  };
  private static final Logger log = LoggerFactory.getLogger(JsonFileStore.class);

  private final JsonMapper jsonMapper;
  private final Path storeFilePath;

  public JsonFileStore(JsonMapper jsonMapper, @Value("${microcms.store.filepath}") String filePath) {
    this.jsonMapper = jsonMapper;
    this.storeFilePath = Path.of(filePath);
    log.info("JsonFileStore initialized with store file path: {}", storeFilePath);
  }

  public List<Post> loadPosts() {
    if (!Files.isRegularFile(storeFilePath)) {
      log.error("Store file is unavailable: {}", storeFilePath);
      throw new StoreUnavailableException(storeFilePath);
    }

    try {
      return jsonMapper.readValue(storeFilePath.toFile(), POST_LIST_TYPE);
    } catch (Exception e) {
      log.error("Failed to load posts from JSON file: {}", storeFilePath, e);
      throw new StoreException("Failed to load posts from JSON file", e);
    }
  }

  public void savePosts(List<Post> posts) {
    Path absolutePath = storeFilePath.toAbsolutePath();
    Path directoryPath = absolutePath.getParent();
    Path temporaryFilePath = null;

    try {
      Files.createDirectories(directoryPath);
      temporaryFilePath = Files.createTempFile(directoryPath, absolutePath.getFileName().toString(), ".tmp");
      jsonMapper.writerWithDefaultPrettyPrinter().writeValue(temporaryFilePath.toFile(), posts);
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
}
