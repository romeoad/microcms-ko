package net.pp.app.microcms.store;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.util.unit.DataSize;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;

class PostImageStoreTest {
  @TempDir
  Path directory;

  @Test
  void logsAndContinuesWhenConfiguredPathIsNotAUsableDirectory() throws Exception {
    Path file = Files.writeString(directory.resolve("not-a-directory"), "content");
    PostImageStore store = new PostImageStore(
        file.toString(),
        DataSize.ofKilobytes(4),
        DataSize.ofKilobytes(200)
    );

    store.initialize();

    assertFalse(store.isAccessible());
  }
}
