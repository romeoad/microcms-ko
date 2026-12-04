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
import java.util.List;
import java.util.UUID;

@Service
public class PostService {
  private static final Logger log = LoggerFactory.getLogger(PostService.class);

  private final JsonFileStore store;

  public PostService(JsonFileStore store) {
    this.store = store;
  }

  public synchronized List<Post> getAllPosts() {
    return store.loadPosts();
  }

  public synchronized Post createPost(CreatePost postRequest) {
    if (!isValidPostRequest(postRequest)) {
      throw new IllegalArgumentException("Post title and content cannot be null or blank");
    }

    List<Post> existingPosts = new ArrayList<>(store.loadPosts());
    LocalDate now = LocalDate.now(ZoneOffset.UTC);

    Post newPost = new Post(
        UUID.randomUUID().toString(),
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
    List<Post> existingPosts = new ArrayList<>(store.loadPosts());
    boolean found = false;

    for (int i = 0; i < existingPosts.size(); i++) {
      if (existingPosts.get(i).id().equals(id)) {
        existingPosts.set(i, updatedPost);
        found = true;
        break;
      }
    }

    if (!found) {
      log.warn("Attempted to update non-existing post with id: {}", id);
      throw new PostNotFoundException(id);
    }

    store.savePosts(existingPosts);

    return updatedPost;
  }

  private boolean isValidPostRequest(CreatePost postRequest) {
    return postRequest != null &&
           postRequest.title() != null && !postRequest.title().isBlank() &&
           postRequest.post() != null && !postRequest.post().isBlank();
  }
}
