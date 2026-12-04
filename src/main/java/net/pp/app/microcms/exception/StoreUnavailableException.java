package net.pp.app.microcms.exception;

import java.nio.file.Path;

public class StoreUnavailableException extends RuntimeException {
  public StoreUnavailableException(Path filePath) {
    super("Store file is unavailable: " + filePath);
  }
}
