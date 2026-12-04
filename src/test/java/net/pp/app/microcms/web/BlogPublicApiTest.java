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
import java.nio.file.Files;
import java.nio.file.Path;

import static io.restassured.RestAssured.given;
import static io.restassured.http.ContentType.JSON;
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
  }

  @BeforeEach
  void seedStore() throws IOException {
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
}
