package net.pp.app.microcms.model;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;
import java.util.List;

public record Post(
    String id,
    Integer version,
    String title,
    String subtitle,
    String post,
    List<String> tags,
    String interviewee,
    String author,
    @JsonProperty("created_at") LocalDate createdAt,
    @JsonProperty("updated_at") LocalDate updatedAt,
    String image
) {
  public Post {
    tags = tags == null ? List.of() : List.copyOf(tags);
  }

  public Post(
      String id,
      Integer version,
      String title,
      String subtitle,
      String post,
      List<String> tags,
      String interviewee,
      String author,
      LocalDate createdAt,
      LocalDate updatedAt
  ) {
    this(id, version, title, subtitle, post, tags, interviewee, author, createdAt, updatedAt, null);
  }
}
