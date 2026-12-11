package net.pp.app.microcms.store;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

@Component
public class PostImageStore {
  private static final Logger log = LoggerFactory.getLogger(PostImageStore.class);
  private static final long MAX_IMAGE_PIXELS = 16_000_000;
  private static final Set<String> EXTENSIONS = Set.of("jpg", "png", "gif");

  private final Path directory;
  private final long minBytes;
  private final long maxBytes;

  public PostImageStore(
      @Value("${microcms.uploads:./uploads}") String uploadsDirectory,
      @Value("${microcms.image.min:4KB}") DataSize minSize,
      @Value("${microcms.image.max:200KB}") DataSize maxSize
  ) {
    this.directory = Path.of(uploadsDirectory).toAbsolutePath().normalize();
    this.minBytes = minSize.toBytes();
    this.maxBytes = maxSize.toBytes();
    if (minBytes < 1 || maxBytes < minBytes) {
      throw new IllegalArgumentException("Image size limits must be positive and max must be at least min");
    }

    log.info("PostImageStore initialized with directory: {}, min size: {} bytes, max size: {} bytes",
        directory, minBytes, maxBytes);
  }

  private static boolean isSafePostId(String postId) {
    return postId != null && !postId.isBlank()
               && !postId.equals(".") && !postId.equals("..")
               && !postId.contains("/") && !postId.contains("\\");
  }

  private static boolean isFilenameForPost(String postId, String filename) {
    if (filename == null) {
      return false;
    }

    String extension;
    String legacyPrefix = postId + ".";
    String versionPrefix = postId + "-v";
    if (filename.startsWith(legacyPrefix)) {
      extension = filename.substring(legacyPrefix.length()).toLowerCase(Locale.ROOT);
    } else if (filename.startsWith(versionPrefix)) {
      int extensionSeparator = filename.lastIndexOf('.');
      if (extensionSeparator <= versionPrefix.length()) {
        return false;
      }
      String version = filename.substring(versionPrefix.length(), extensionSeparator);
      try {
        if (Integer.parseInt(version) < 1) {
          return false;
        }
      } catch (NumberFormatException exception) {
        return false;
      }
      extension = filename.substring(extensionSeparator + 1).toLowerCase(Locale.ROOT);
    } else {
      return false;
    }
    return EXTENSIONS.contains(extension);
  }

  private static boolean isFilenameForPostVersion(String postId, int version, String filename) {
    if (!isFilenameForPost(postId, filename)) {
      return false;
    }

    String versionPrefix = postId + "-v";
    if (!filename.startsWith(versionPrefix)) {
      return true;
    }

    int extensionSeparator = filename.lastIndexOf('.');
    try {
      return Integer.parseInt(filename.substring(versionPrefix.length(), extensionSeparator)) == version;
    } catch (NumberFormatException exception) {
      return false;
    }
  }

  private static ImageFormat inspectImage(byte[] bytes) {
    try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      if (input == null) {
        throw new IllegalArgumentException("The uploaded file is not a supported image");
      }
      Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) {
        throw new IllegalArgumentException("The uploaded file is not a supported image");
      }
      ImageReader reader = readers.next();
      try {
        reader.setInput(input, true, true);
        String formatName = reader.getFormatName().toLowerCase(Locale.ROOT);
        ImageFormat format = switch (formatName) {
          case "jpg", "jpeg" -> new ImageFormat("jpg", MediaType.IMAGE_JPEG);
          case "png" -> new ImageFormat("png", MediaType.IMAGE_PNG);
          case "gif" -> new ImageFormat("gif", MediaType.IMAGE_GIF);
          default -> throw new IllegalArgumentException("Only JPEG, PNG, and GIF images are supported");
        };
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width < 1 || height < 1 || (long) width * height > MAX_IMAGE_PIXELS) {
          throw new IllegalArgumentException("Image dimensions are too large");
        }
        if (reader.read(0) == null) {
          throw new IllegalArgumentException("The uploaded file is not a valid image");
        }
        return format;
      } finally {
        reader.dispose();
      }
    } catch (IOException exception) {
      throw new IllegalArgumentException("The uploaded file is not a valid image", exception);
    }
  }

  private static void moveReplacing(Path source, Path target) throws IOException {
    try {
      Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } catch (AtomicMoveNotSupportedException exception) {
      Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  private static void deleteQuietly(Path path) {
    if (path == null) {
      return;
    }
    try {
      Files.deleteIfExists(path);
    } catch (IOException exception) {
      log.warn("Could not delete temporary image file {}: {}", path, exception.getMessage());
    }
  }

  @PostConstruct
  public void initialize() {
    try {
      Files.createDirectories(directory);
    } catch (IOException | SecurityException exception) {
      log.warn("Image store is inaccessible at {}: {}", directory, exception.getMessage());
      return;
    }
    if (!isAccessible()) {
      log.warn("Image store is inaccessible at {}", directory);
    }
  }

  public boolean isAccessible() {
    return Files.isDirectory(directory) && Files.isReadable(directory) && Files.isWritable(directory);
  }

  public String findImageFilename(String postId, int version, String preferredFilename) {
    if (!isSafePostId(postId) || !isFilenameForPostVersion(postId, version, preferredFilename)) {
      return null;
    }
    if (!isAccessible()) {
      return preferredFilename;
    }

    try {
      Path preferred = imagePath(postId, preferredFilename);
      if (preferred != null && Files.isRegularFile(preferred)) {
        return preferredFilename;
      }
    } catch (SecurityException exception) {
      return preferredFilename;
    }
    return null;
  }

  public Replacement replaceImage(
      String postId,
      int version,
      byte[] bytes
  ) {
    if (bytes == null || bytes.length < minBytes) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "Image must be at least " + minBytes + " bytes");
    }
    if (bytes.length > maxBytes) {
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
          "Image must be no larger than " + maxBytes + " bytes");
    }
    if (!isSafePostId(postId) || version < 1) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid post ID for image filename");
    }
    requireAccessible();

    ImageFormat format;
    try {
      format = inspectImage(bytes);
    } catch (IllegalArgumentException exception) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
    }

    String filename = postId + "-v" + version + "." + format.extension();
    Path target = imagePath(postId, filename);
    Path temporary = null;
    Path backup = null;
    try {
      temporary = Files.createTempFile(directory, "microcms-image-", ".tmp");
      Files.write(temporary, bytes);
      if (Files.exists(target)) {
        backup = Files.createTempFile(directory, "microcms-backup-", ".tmp");
        Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
      }
      moveReplacing(temporary, target);
      return new Replacement(postId, filename, target, backup);
    } catch (IOException exception) {
      deleteQuietly(temporary);
      deleteQuietly(backup);
      log.error("Failed to save image for post {} in {}", postId, directory, exception);
      throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
          "Could not save uploaded image", exception);
    }
  }

  public ImageContent readImage(String postId, int version, String preferredFilename) {
    requireAccessible();
    String filename = findImageFilename(postId, version, preferredFilename);
    if (filename == null) {
      return null;
    }

    try {
      Path path = imagePath(postId, filename);
      if (path == null || Files.size(path) > maxBytes) {
        return null;
      }
      byte[] bytes = Files.readAllBytes(path);
      ImageFormat format = inspectImage(bytes);
      return new ImageContent(bytes, format.mediaType(), filename);
    } catch (IOException | IllegalArgumentException exception) {
      log.warn("Ignoring unreadable image {} for post {}: {}", filename, postId, exception.getMessage());
      return null;
    }
  }

  public void completeReplacement(Replacement replacement) {
    deleteQuietly(replacement.backup());
  }

  public void rollbackReplacement(Replacement replacement) {
    try {
      if (replacement.backup() == null) {
        Files.deleteIfExists(replacement.target());
      } else {
        moveReplacing(replacement.backup(), replacement.target());
      }
    } catch (IOException exception) {
      log.error("Could not roll back image replacement for post {}", replacement.postId(), exception);
    } finally {
      deleteQuietly(replacement.backup());
    }
  }

  public void deleteImage(String postId, String filename) {
    Path image = imagePath(postId, filename);
    if (image == null || !isAccessible()) {
      return;
    }
    try {
      Files.deleteIfExists(image);
    } catch (IOException exception) {
      log.warn("Could not delete image {}: {}", image, exception.getMessage());
    }
  }

  private void requireAccessible() {
    if (!isAccessible()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image store is inaccessible");
    }
  }

  private Path imagePath(String postId, String filename) {
    if (!isSafePostId(postId) || !isFilenameForPost(postId, filename)) {
      return null;
    }
    Path path = directory.resolve(filename).normalize();
    return directory.equals(path.getParent()) ? path : null;
  }

  private record ImageFormat(String extension, MediaType mediaType) {
  }

  public record ImageContent(byte[] bytes, MediaType mediaType, String filename) {
  }

  public record Replacement(
      String postId,
      String filename,
      Path target,
      Path backup
  ) {
  }
}
