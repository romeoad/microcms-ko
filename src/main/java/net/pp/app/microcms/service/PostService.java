package net.pp.app.microcms.service;

import net.pp.app.microcms.model.CreatePost;
import net.pp.app.microcms.model.Post;
import net.pp.app.microcms.store.JsonFileStore;
import net.pp.app.microcms.store.PostImageStore;
import net.pp.app.microcms.exception.PostNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;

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
  private final PostImageStore imageStore;

  @Autowired
  public PostService(JsonFileStore store, PostImageStore imageStore) {
    this.store = store;
    this.imageStore = imageStore;
  }

  public PostService(JsonFileStore store) {
    this(
        store,
        new PostImageStore("./uploads", DataSize.ofKilobytes(4), DataSize.ofKilobytes(200))
    );
    this.imageStore.initialize();
  }

  public synchronized List<Post> getAllPosts() {
    Map<String, Post> latestById = new LinkedHashMap<>();
    for (Post post : store.loadPosts()) {
      Post current = latestById.get(post.id());
      if (current == null || post.version() > current.version()) {
        latestById.put(post.id(), post);
      }
    }
    return latestById.values().stream()
        .map(this::withResolvedImage)
        .toList();
  }

  public synchronized List<Post> getPostVersions(String id) {
    return store.loadPosts().stream()
        .filter(post -> post.id().equals(id))
        .sorted(Comparator.comparingInt(Post::version))
        .map(this::withResolvedImage)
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
    Post latest = existingPosts.stream()
        .filter(post -> post.id().equals(id))
        .max(BY_VERSION)
        .orElse(null);
    if (latest == null) {
      throw new PostNotFoundException(id);
    }
    String imageFilename = imageStore.findImageFilename(id, latest.image());
    boolean removed = existingPosts.removeIf(post -> post.id().equals(id));

    if (!removed) {
      throw new PostNotFoundException(id);
    }

    store.savePosts(existingPosts);
    imageStore.deleteImage(id, imageFilename);
  }

  public synchronized String uploadImage(String id, byte[] bytes) {
    List<Post> existingPosts = new ArrayList<>(store.loadPosts());
    Post latest = existingPosts.stream()
        .filter(post -> post.id().equals(id))
        .max(BY_VERSION)
        .orElse(null);
    if (latest == null) {
      throw new PostNotFoundException(id);
    }

    String previousFilename = imageStore.findImageFilename(id, latest.image());
    PostImageStore.Replacement replacement =
        imageStore.replaceImage(id, bytes, previousFilename);
    List<Post> updatedPosts = existingPosts.stream()
        .map(post -> post.id().equals(id) ? withImage(post, replacement.filename()) : post)
        .toList();
    try {
      store.savePosts(updatedPosts);
    } catch (RuntimeException exception) {
      imageStore.rollbackReplacement(replacement);
      throw exception;
    }
    imageStore.completeReplacement(replacement);
    return replacement.filename();
  }

  public synchronized PostImageStore.ImageContent getPostImage(String id) {
    Post latest = store.loadPosts().stream()
        .filter(post -> post.id().equals(id))
        .max(BY_VERSION)
        .orElse(null);
    if (latest == null) {
      return null;
    }
    return imageStore.readImage(id, latest.image());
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
        LocalDate.now(ZoneOffset.UTC),
        latest.image()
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

  private Post withResolvedImage(Post post) {
    String filename = imageStore.findImageFilename(post.id(), post.image());
    return filename == null || filename.equals(post.image())
        ? post
        : withImage(post, filename);
  }

  private static Post withImage(Post post, String filename) {
    return new Post(
        post.id(),
        post.version(),
        post.title(),
        post.subtitle(),
        post.post(),
        post.tags(),
        post.interviewee(),
        post.author(),
        post.createdAt(),
        post.updatedAt(),
        filename
    );
  }
}
