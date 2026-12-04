package net.pp.app.microcms.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record Post(
    String id,
    String title,
    String subtitle,
    String post,
    List<String> tags,
    String interviewee,
    String author,
    @JsonProperty("created_at") String createdAt,
    @JsonProperty("updated_at") String updatedAt
) {
  public Post {
    tags = tags == null ? List.of() : List.copyOf(tags);
  }
}
