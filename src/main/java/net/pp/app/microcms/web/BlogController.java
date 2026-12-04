package net.pp.app.microcms.web;

import net.pp.app.microcms.model.CreatePost;
import net.pp.app.microcms.model.Post;
import net.pp.app.microcms.service.PostService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/posts")
public class BlogController {
  private final PostService postService;

  public BlogController(PostService postService) {
    this.postService = postService;
  }

  @GetMapping("/")
  public List<Post> getAllPosts() {
    return postService.getAllPosts();
  }

  @GetMapping("/{id}/versions")
  public List<Post> getPostVersions(@PathVariable String id) {
    return postService.getPostVersions(id);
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
