"use client";

import { useActionState, useState } from "react";
import { createPost, updatePost } from "@/app/actions";
import type { Post } from "@/lib/posts";

function PostFormFields({ post }: { post?: Post }) {
  const save = post ? updatePost.bind(null, post.id) : createPost;
  const [state, action, pending] = useActionState(save, null);
  const values = state?.values;
  const submitLabel = post ? "Save changes" : "Create post";
  const pendingLabel = post ? "Saving…" : "Creating…";

  return (
    <form action={action} className="form">
      {post && (
        <label>
          ID
          <input value={post.id} readOnly />
          <input type="hidden" name="version" value={post.version} />
        </label>
      )}
      <label>
        Title
        <input
          name="title"
          defaultValue={values?.title ?? post?.title ?? ""}
          required
        />
      </label>
      <label>
        Post
        <textarea
          name="post"
          defaultValue={values?.post ?? post?.post ?? ""}
          rows={10}
          required
        />
      </label>
      <label>
        Subtitle
        <input name="subtitle" defaultValue={values?.subtitle ?? post?.subtitle ?? ""} />
      </label>
      <label>
        Author
        <input name="author" defaultValue={values?.author ?? post?.author ?? ""} />
      </label>
      <label>
        Interviewee
        <input
          name="interviewee"
          defaultValue={values?.interviewee ?? post?.interviewee ?? ""}
        />
      </label>
      <label>
        Tags <span className="muted">(comma-separated)</span>
        <input
          name="tags"
          defaultValue={values?.tags ?? post?.tags?.join(", ") ?? ""}
        />
      </label>
      {state?.error && <p role="alert">{state.error}</p>}
      <button className="button" disabled={pending}>
        {pending ? pendingLabel : submitLabel}
      </button>
    </form>
  );
}

export function PostForm({
  post,
  versions,
}: {
  post?: Post;
  versions?: Post[];
}) {
  const [selectedVersion, setSelectedVersion] = useState(post?.version ?? 1);
  const selectedPost = post
    ? versions?.find((version) => version.version === selectedVersion) ?? post
    : undefined;

  return (
    <>
      {post && versions && (
        <label className="version-selector">
          Version
          <select
            value={selectedPost?.version ?? post.version}
            onChange={(event) => setSelectedVersion(Number(event.target.value))}
          >
            {versions.map((version) => (
              <option key={version.version} value={version.version}>
                Version {version.version}
                {version.version === post.version ? " (latest)" : ""}
              </option>
            ))}
          </select>
        </label>
      )}
      <PostFormFields key={selectedPost?.version ?? "new"} post={selectedPost} />
    </>
  );
}
