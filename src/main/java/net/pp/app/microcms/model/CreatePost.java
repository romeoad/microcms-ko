package net.pp.app.microcms.model;

import java.util.List;

public record CreatePost(
    String title,
    String subtitle,
    String post,
    List<String> tags,
    String interviewee,
    String author
) {
}
