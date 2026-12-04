"use client";

import { useActionState } from "react";
import { createPost } from "@/app/actions";

export function PostForm() {
  const [error, action, pending] = useActionState(createPost, null);

  return (
    <form action={action} className="form">
      <label>
        Title
        <input name="title" required />
      </label>
      <label>
        Post
        <textarea name="post" rows={10} required />
      </label>
      <label>
        Subtitle
        <input name="subtitle" />
      </label>
      <label>
        Author
        <input name="author" />
      </label>
      <label>
        Interviewee
        <input name="interviewee" />
      </label>
      <label>
        Tags <span className="muted">(comma-separated)</span>
        <input name="tags" />
      </label>
      {error && <p role="alert">{error}</p>}
      <button className="button" disabled={pending}>
        {pending ? "Creating…" : "Create post"}
      </button>
    </form>
  );
}
