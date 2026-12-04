package net.pp.app.microcms.service;

import net.pp.app.microcms.model.CreatePost;
import net.pp.app.microcms.model.Post;
import net.pp.app.microcms.store.JsonFileStore;
import net.pp.app.microcms.exception.PostNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PostService {
  private static final Logger log = LoggerFactory.getLogger(PostService.class);
  private static final Comparator<Post> BY_VERSION =
      Comparator.comparingInt(Post::version);

  private final JsonFileStore store;

  public PostService(JsonFileStore store) {
    this.store = store;
  }

  public synchronized List<Post> getAllPosts() {
    Map<String, Post> latestById = new LinkedHashMap<>();
    for (Post post : store.loadPosts()) {
      Post current = latestById.get(post.id());
      if (current == null || post.version() > current.version()) {
        latestById.put(post.id(), post);
      }
    }
    return new ArrayList<>(latestById.values());
  }

  public synchronized List<Post> getPostVersions(String id) {
    return store.loadPosts().stream()
        .filter(post -> post.id().equals(id))
        .sorted(Comparator.comparingInt(Post::version))
        .toList();
  }

  public synchronized Post createPost(CreatePost postRequest) {
    if (!isValidPostRequest(postRequest)) {
      throw new IllegalArgumentException("Post title and content cannot be null or blank");
    }

    List<Post> existingPosts = new ArrayList<>(store.loadPosts());
    LocalDate now = LocalDate.now(ZoneOffset.UTC);

    Post newPost = new Post(
        UUID.randomUUID().toString(),
        1,
        postRequest.title(),
        postRequest.subtitle(),
        postRequest.post(),
        postRequest.tags(),
        postRequest.interviewee(),
        postRequest.author(),
        now,
        now
    );

    existingPosts.add(newPost);
    store.savePosts(existingPosts);

    return newPost;
  }

  public synchronized void deletePost(String id) {
    List<Post> existingPosts = new ArrayList<>(store.loadPosts());
    boolean removed = existingPosts.removeIf(post -> post.id().equals(id));

    if (!removed) {
      throw new PostNotFoundException(id);
    }

    store.savePosts(existingPosts);
  }

  public synchronized Post updatePost(String id, Post updatedPost) {
    if (!isValidPost(updatedPost)) {
      throw new IllegalArgumentException("Post title and content cannot be null or blank");
    }

    List<Post> existingPosts = new ArrayList<>(store.loadPosts());
    Post latest = existingPosts.stream()
        .filter(post -> post.id().equals(id))
        .max(BY_VERSION)
        .orElse(null);
    if (latest == null) {
      log.warn("Attempted to update non-existing post with id: {}", id);
      throw new PostNotFoundException(id);
    }

    int nextVersion = Math.addExact(latest.version(), 1);
    Post newVersion = new Post(
        id,
        nextVersion,
        updatedPost.title(),
        updatedPost.subtitle(),
        updatedPost.post(),
        updatedPost.tags(),
        updatedPost.interviewee(),
        updatedPost.author(),
        latest.createdAt(),
        LocalDate.now(ZoneOffset.UTC)
    );
    existingPosts.add(newVersion);
    store.savePosts(existingPosts);

    return newVersion;
  }

  private boolean isValidPostRequest(CreatePost postRequest) {
    return postRequest != null &&
           postRequest.title() != null && !postRequest.title().isBlank() &&
           postRequest.post() != null && !postRequest.post().isBlank();
  }

  private boolean isValidPost(Post post) {
    return post != null &&
           post.title() != null && !post.title().isBlank() &&
           post.post() != null && !post.post().isBlank();
  }
}
