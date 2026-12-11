package net.pp.app.microcms.web;

import net.pp.app.microcms.model.CreatePost;
import net.pp.app.microcms.model.Post;
import net.pp.app.microcms.service.PostService;
import net.pp.app.microcms.service.InterviewGenerationService;
import net.pp.app.microcms.store.PostImageStore;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/posts")
public class BlogController {
  private final PostService postService;
  private final InterviewGenerationService interviewGenerationService;

  public BlogController(PostService postService, InterviewGenerationService interviewGenerationService) {
    this.postService = postService;
    this.interviewGenerationService = interviewGenerationService;
  }

  public record GenerateInterviewRequest(String title, String interviewee) {}
  @PostMapping("/generate-interview")
  public InterviewGenerationService.GeneratedInterview generateInterview(@RequestBody GenerateInterviewRequest request) {
    return interviewGenerationService.generate(request.title(), request.interviewee());
  }

  @GetMapping("/")
  public List<Post> getAllPosts() {
    return postService.getAllPosts();
  }

  @GetMapping("/{id}/versions")
  public List<Post> getPostVersions(@PathVariable String id) {
    return postService.getPostVersions(id);
  }

  @PostMapping(path = "/{id}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<Void> uploadPostImage(
      @PathVariable String id,
      @RequestParam(required = false) Integer version,
      @RequestPart("image") MultipartFile image
  ) throws IOException {
    if (image.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An image file is required");
    }
    postService.uploadImage(id, version, image.getBytes());
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/{id}/images")
  public ResponseEntity<byte[]> getPostImage(
      @PathVariable String id,
      @RequestParam(required = false) Integer version
  ) {
    PostImageStore.ImageContent image = postService.getPostImage(id, version);
    if (image == null) {
      return ResponseEntity.notFound().build();
    }
    return ResponseEntity.ok()
        .contentType(image.mediaType())
        .cacheControl(CacheControl.noStore())
        .body(image.bytes());
  }

  @DeleteMapping("/{id}/images")
  public ResponseEntity<Void> deletePostImage(
      @PathVariable String id,
      @RequestParam(required = false) Integer version
  ) {
    postService.deletePostImage(id, version);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/")
  public ResponseEntity<Post> createPost(@RequestBody CreatePost request) {
    Post created = postService.createPost(request);
    return ResponseEntity.created(URI.create("/api/posts/" + created.id())).body(created);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Void> deletePost(@PathVariable String id) {
    postService.deletePost(id);
    return ResponseEntity.noContent().build();
  }

  @PutMapping("/{id}")
  public ResponseEntity<Post> updatePost(@PathVariable String id, @RequestBody Post request) {
    Post updated = postService.updatePost(id, request);
    return ResponseEntity.created(URI.create("/api/posts/" + updated.id())).body(updated);
  }
}
