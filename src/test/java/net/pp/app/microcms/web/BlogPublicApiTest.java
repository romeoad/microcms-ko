package net.pp.app.microcms.web;

import io.restassured.specification.RequestSpecification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import javax.imageio.ImageIO;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

@SpringBootTest(webEnvironment = RANDOM_PORT)
class BlogPublicApiTest {
  private static final String POSTS = "/api/posts/";

  @TempDir
  static Path directory;

  @LocalServerPort
  int port;

  @DynamicPropertySource
  static void storePath(DynamicPropertyRegistry registry) {
    registry.add("microcms.store.filepath", () -> directory.resolve("posts.json").toString());
    registry.add("microcms.uploads", () -> directory.resolve("uploads").toString());
    registry.add("OPENROUTER_API_KEY", () -> "");
  }

  @BeforeEach
  void seedStore() throws IOException {
    Path uploads = directory.resolve("uploads");
    try (var files = Files.list(uploads)) {
      for (Path file : files.toList()) {
        Files.deleteIfExists(file);
      }
    }
    Files.writeString(directory.resolve("posts.json"), """
        [
          {"id":"post-2","version":1,"title":"Second post","post":"Second content"},
          {"id":"post-1","version":1,"title":"First post","post":"First content",
           "created_at":"1000 BC","updated_at":"2026-01-03"}
        ]
        """);
  }

  @Test
  void listsExistingPosts() {
    request().get(POSTS)
        .then().statusCode(200).contentType(JSON)
        .body("id", contains("post-1", "post-2"))
        .body("title", contains("First post", "Second post"))
        .body("[0].created_at", equalTo("-0999-01-01"))
        .body("[0].updated_at", equalTo("2026-01-03"));
  }

  @Test
  void validatesGenerationInputAndAllowsNormalPostingWithoutAnAiKey() {
    request().contentType(JSON).body("{\"title\":\"\",\"interviewee\":\"Alex\"}")
        .post(POSTS + "generate-interview").then().statusCode(400);
    request().contentType(JSON).body("{\"title\":\"Gardens\",\"interviewee\":\"Alex\"}")
        .post(POSTS + "generate-interview").then().statusCode(503);
    request().get(POSTS).then().statusCode(200);
  }

  @Test
  void listsOnlyLatestPostVersionsAndExposesVersionHistory() throws IOException {
    Files.writeString(directory.resolve("posts.json"), """
        [
          {"id":"post-1","version":1,"title":"First post","post":"First content",
           "created_at":"1000 BC"},
          {"id":"post-2","version":1,"title":"Second post","post":"Second content"},
          {"id":"post-1","version":2,"title":"Latest post","post":"Latest content",
           "created_at":"1000 BC"}
        ]
        """);

    request().get(POSTS)
        .then().statusCode(200)
        .body("id", contains("post-1", "post-2"))
        .body("title", contains("Latest post", "Second post"))
        .body("[0].version", equalTo(2));

    request().get(POSTS + "post-1/versions")
        .then().statusCode(200)
        .body("version", contains(1, 2))
        .body("title", contains("First post", "Latest post"));
  }

  @Test
  void savesAnEditAsANewVersion() {
    request().contentType(JSON)
        .body("""
            {
              "id":"post-1","version":1,"title":"Edited post",
              "post":"Edited content","created_at":"1900-01-01"
            }
            """)
        .put(POSTS + "post-1")
        .then().statusCode(201)
        .body("id", equalTo("post-1"))
        .body("version", equalTo(2))
        .body("title", equalTo("Edited post"))
        .body("created_at", equalTo("-0999-01-01"));

    request().get(POSTS + "post-1/versions")
        .then().statusCode(200)
        .body("version", contains(1, 2))
        .body("title", contains("First post", "Edited post"));
  }

  @Test
  void uploadsAndReplacesImagesOnlyOnTheSelectedPostVersion() throws IOException {
    Files.writeString(directory.resolve("posts.json"), """
        [
          {"id":"post-1","version":1,"title":"First version","post":"Content"},
          {"id":"post-1","version":2,"title":"Second version","post":"Updated content"}
        ]
        """);
    byte[] jpeg = imageBytes("jpeg", 4096);
    byte[] png = imageBytes("png", 4096);

    request().multiPart("image", "misleading.bin", jpeg, "application/octet-stream")
        .post(POSTS + "post-1/images?version=1")
        .then().statusCode(204);

    Path jpegPath = directory.resolve("uploads/post-1-v1.jpg");
    org.junit.jupiter.api.Assertions.assertTrue(Files.exists(jpegPath));
    request().get(POSTS + "post-1/versions")
        .then().statusCode(200)
        .body("image", contains("post-1-v1.jpg", null));
    request().get(POSTS + "post-1/images")
        .then().statusCode(404);
    var jpegResponse = request().get(POSTS + "post-1/images?version=1")
        .then().statusCode(200).contentType("image/jpeg").extract().asByteArray();
    assertArrayEquals(jpeg, jpegResponse);

    request().multiPart("image", "replacement.png", png, "image/png")
        .post(POSTS + "post-1/images?version=2")
        .then().statusCode(204);

    Path pngPath = directory.resolve("uploads/post-1-v2.png");
    org.junit.jupiter.api.Assertions.assertTrue(Files.exists(pngPath));
    request().get(POSTS + "post-1/versions")
        .then().statusCode(200)
        .body("image", contains("post-1-v1.jpg", "post-1-v2.png"));
    var jpegResponseAfterSecondUpload = request().get(POSTS + "post-1/images?version=1")
        .then().statusCode(200).contentType("image/jpeg").extract().asByteArray();
    assertArrayEquals(jpeg, jpegResponseAfterSecondUpload);
    var pngResponse = request().get(POSTS + "post-1/images")
        .then().statusCode(200).contentType("image/png").extract().asByteArray();
    assertArrayEquals(png, pngResponse);

    request().multiPart("image", "replacement.png", png, "image/png")
        .post(POSTS + "post-1/images?version=1")
        .then().statusCode(204);
    Path versionOnePng = directory.resolve("uploads/post-1-v1.png");
    org.junit.jupiter.api.Assertions.assertTrue(Files.exists(versionOnePng));
    org.junit.jupiter.api.Assertions.assertFalse(Files.exists(jpegPath));
    assertArrayEquals(
        png,
        request().get(POSTS + "post-1/images?version=2")
            .then().statusCode(200).contentType("image/png").extract().asByteArray()
    );

    request().delete(POSTS + "post-1/images?version=1")
        .then().statusCode(204);
    org.junit.jupiter.api.Assertions.assertFalse(Files.exists(versionOnePng));
    request().get(POSTS + "post-1/images?version=1")
        .then().statusCode(404);
    request().get(POSTS + "post-1/images")
        .then().statusCode(200).contentType("image/png");
  }

  @Test
  void enforcesConfiguredInclusiveImageSizeLimits() throws IOException {
    byte[] tooSmall = imageBytes("png", 4095);
    byte[] minimum = imageBytes("png", 4096);
    byte[] maximum = imageBytes("png", 200 * 1024);
    byte[] tooLarge = imageBytes("png", 200 * 1024 + 1);

    request().multiPart("image", "small.png", tooSmall, "image/png")
        .post(POSTS + "post-1/images")
        .then().statusCode(400);
    request().multiPart("image", "minimum.png", minimum, "image/png")
        .post(POSTS + "post-1/images")
        .then().statusCode(204);
    request().multiPart("image", "maximum.png", maximum, "image/png")
        .post(POSTS + "post-1/images")
        .then().statusCode(204);
    request().multiPart("image", "large.png", tooLarge, "image/png")
        .post(POSTS + "post-1/images")
        .then().statusCode(413);
  }

  @Test
  void doesNotAssociateAnImageFileWithAVersionUnlessItsPostSnapshotReferencesIt() throws IOException {
    byte[] png = imageBytes("png", 4096);
    Files.write(directory.resolve("uploads/post-2.png"), png);

    request().get(POSTS)
        .then().statusCode(200).body("[1].image", org.hamcrest.Matchers.nullValue());
    request().get(POSTS + "post-2/images")
        .then().statusCode(404);
    request().get(POSTS + "post-2/images?version=1")
        .then().statusCode(404);
  }

  @Test
  void rejectsAnImageFilenameBoundToADifferentVersion() throws IOException {
    Files.writeString(directory.resolve("posts.json"), """
        [{"id":"post-1","version":1,"title":"First version","post":"Content",
          "image":"post-1-v2.png"}]
        """);
    Files.write(directory.resolve("uploads/post-1-v2.png"), imageBytes("png", 4096));

    request().get(POSTS + "post-1/versions")
        .then().statusCode(200).body("[0].image", org.hamcrest.Matchers.nullValue());
    request().get(POSTS + "post-1/images?version=1")
        .then().statusCode(404);
  }

  @Test
  void readsAnExplicitlyReferencedLegacyImage() throws IOException {
    byte[] png = imageBytes("png", 4096);
    Files.write(directory.resolve("uploads/post-2.png"), png);
    Files.writeString(directory.resolve("posts.json"), """
        [{"id":"post-2","version":1,"title":"Second post","post":"Content",
          "image":"post-2.png"}]
        """);

    assertArrayEquals(
        png,
        request().get(POSTS + "post-2/images?version=1")
            .then().statusCode(200).contentType("image/png").extract().asByteArray()
    );
  }

  @Test
  void newPostVersionsDoNotInheritThePreviousVersionsImage() throws IOException {
    Files.writeString(directory.resolve("posts.json"), """
        [{"id":"post-1","version":1,"title":"First version","post":"Content"}]
        """);
    byte[] png = imageBytes("png", 4096);
    request().multiPart("image", "attached.png", png, "image/png")
        .post(POSTS + "post-1/images?version=1")
        .then().statusCode(204);

    request().contentType(JSON)
        .body("""
            {"id":"post-1","version":1,"title":"Second version","post":"Updated content"}
            """)
        .put(POSTS + "post-1")
        .then().statusCode(201).body("version", equalTo(2)).body("image", org.hamcrest.Matchers.nullValue());

    request().get(POSTS + "post-1/images")
        .then().statusCode(404);
    assertArrayEquals(
        png,
        request().get(POSTS + "post-1/images?version=1")
            .then().statusCode(200).contentType("image/png").extract().asByteArray()
    );
  }

  @Test
  void createsPostAndListsIt() {
    String id = request().contentType(JSON)
        .body("""
            {"title":"New post","post":"New content","tags":["java"]}
            """)
        .post(POSTS)
        .then().statusCode(201).contentType(JSON)
        .body("id", not(blankOrNullString()))
        .body("title", equalTo("New post"))
        .body("post", equalTo("New content"))
        .body("version", equalTo(1))
        .body("tags", contains("java"))
        .header("Location", response -> equalTo(POSTS + response.path("id")))
        .extract().path("id");

    request().get(POSTS)
        .then().statusCode(200).body("id", contains("post-1", id, "post-2"));
  }

  @Test
  void deletesPostById() {
    request().delete(POSTS + "post-1")
        .then().statusCode(204).body(emptyString());

    request().get(POSTS)
        .then().statusCode(200).body("id", contains("post-2"));
  }

  @Test
  void unavailableStore() throws Exception {
    Files.deleteIfExists(directory.resolve("posts.json"));

    request().get(POSTS)
        .then().statusCode(500);
  }

  private RequestSpecification request() {
    return given().baseUri("http://localhost").port(port);
  }

  private static byte[] imageBytes(String format, int size) throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
    if (!ImageIO.write(image, format, output)) {
      throw new IllegalArgumentException("Unsupported test image format: " + format);
    }
    byte[] encoded = output.toByteArray();
    if (encoded.length > size) {
      throw new IllegalArgumentException("Test image is larger than requested size");
    }
    return Arrays.copyOf(encoded, size);
  }
}
