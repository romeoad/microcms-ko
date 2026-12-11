"use client";

import { useActionState, useRef, useState, useTransition } from "react";
import {
  createPost,
  generateInterview,
  removePostImage,
  updatePost,
  uploadPostImage,
} from "@/app/actions";
import { postImageUrl, type Post } from "@/lib/posts";

function PostFormFields({ post }: { post?: Post }) {
  const save = post ? updatePost.bind(null, post.id) : createPost;
  const [state, action, pending] = useActionState(save, null);
  const values = state?.values;
  const formRef = useRef<HTMLFormElement>(null);
  const postRef = useRef<HTMLTextAreaElement>(null);
  const subtitleRef = useRef<HTMLInputElement>(null);
  const authorRef = useRef<HTMLInputElement>(null);
  const tagsRef = useRef<HTMLInputElement>(null);
  const [generating, startGeneration] = useTransition();
  const [generationError, setGenerationError] = useState<string | null>(null);
  const submitLabel = post ? "Save changes" : "Create post";
  const pendingLabel = post ? "Saving…" : "Creating…";

  function generate() {
    setGenerationError(null);
    if (!formRef.current || !postRef.current || !subtitleRef.current || !authorRef.current || !tagsRef.current) return;
    const form = new FormData(formRef.current);
    const title = String(form.get("title") ?? "");
    const interviewee = String(form.get("interviewee") ?? "");
    if (!title.trim() || !interviewee.trim() || title.length > 200 || interviewee.length > 200) {
      setGenerationError("Enter a title and interviewee of at most 200 characters each.");
      return;
    }
    if (
      [postRef.current, subtitleRef.current, authorRef.current, tagsRef.current].some((field) => field.value.trim()) &&
      !window.confirm("Replace the current post, subtitle, author, and tags with an AI-generated draft?")
    ) {
      return;
    }
    startGeneration(async () => {
      const result = await generateInterview(title, interviewee);
      if (result.error) {
        setGenerationError(result.error);
      } else if (result.post && result.subtitle && result.author && result.tags &&
          postRef.current && subtitleRef.current && authorRef.current && tagsRef.current) {
        postRef.current.value = result.post;
        subtitleRef.current.value = result.subtitle;
        authorRef.current.value = result.author;
        tagsRef.current.value = result.tags.join(", ");
      }
    });
  }

  return (
    <form ref={formRef} action={action} className="form" aria-busy={generating}>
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
          readOnly={generating}
          required
        />
      </label>
      <label>
        Post
        <textarea
          ref={postRef}
          name="post"
          defaultValue={values?.post ?? post?.post ?? ""}
          readOnly={generating}
          rows={10}
          required
        />
      </label>
      <label>
        Subtitle
        <input ref={subtitleRef} name="subtitle" defaultValue={values?.subtitle ?? post?.subtitle ?? ""} readOnly={generating} />
      </label>
      <label>
        Author
        <input ref={authorRef} name="author" defaultValue={values?.author ?? post?.author ?? ""} readOnly={generating} />
      </label>
      <label>
        Interviewee
        <input
          name="interviewee"
          defaultValue={values?.interviewee ?? post?.interviewee ?? ""}
          readOnly={generating}
        />
      </label>
      {!post && (
        <div className="ai-generation">
          <p className="muted">
            Your title and interviewee are sent to OpenRouter. Generated answers are fictional;
            review and replace them with verified answers before publishing. The author is marked
            as AI-generated and can be edited.
          </p>
          <button type="button" className="button secondary" onClick={generate} disabled={generating || pending}>
            {generating ? "Generating…" : "Generate with AI"}
          </button>
          {generating && <p role="status">Generating a sample interview…</p>}
          {generationError && <p role="alert">{generationError}</p>}
        </div>
      )}
      <label>
        Tags <span className="muted">(comma-separated)</span>
        <input
          ref={tagsRef}
          name="tags"
          defaultValue={values?.tags ?? post?.tags?.join(", ") ?? ""}
          readOnly={generating}
        />
      </label>
      {!post && (
        <label>
          Picture <span className="muted">(optional, JPEG, PNG, or GIF)</span>
          <input name="image" type="file" accept="image/jpeg,image/png,image/gif" />
        </label>
      )}
      {state?.error && <p role="alert">{state.error}</p>}
      <button className="button" disabled={pending || generating}>
        {pending ? pendingLabel : submitLabel}
      </button>
    </form>
  );
}

function PostImageForm({
  post,
  uploadError,
}: {
  post: Post;
  uploadError?: boolean;
}) {
  const upload = uploadPostImage.bind(null, post.id, post.version);
  const [error, action, pending] = useActionState(
    upload,
    uploadError
      ? "The post was created, but its image could not be uploaded. Choose an image to retry."
      : null,
  );
  const remove = removePostImage.bind(null, post.id, post.version);
  const [removeError, removeAction, removing] = useActionState(remove, null);

  return (
    <section className="post-image-editor">
      {post.image && (
        <img
          className="post-image-preview"
          src={postImageUrl(post.id, post.version)}
          alt={`Image attached to ${post.title}`}
        />
      )}
      <form action={action} className="form">
        <label>
          {post.image ? "Replace image" : "Picture"}
          <input
            name="image"
            type="file"
            accept="image/jpeg,image/png,image/gif"
            required
          />
        </label>
        {error && <p role="alert">{error}</p>}
        <button className="button" disabled={pending}>
          {pending ? "Uploading…" : post.image ? "Replace image" : "Upload image"}
        </button>
      </form>
      {post.image && (
        <form action={removeAction} className="form">
          {removeError && <p role="alert">{removeError}</p>}
          <button className="button danger" disabled={removing}>
            {removing ? "Removing…" : "Remove image"}
          </button>
        </form>
      )}
    </section>
  );
}

export function PostForm({
  post,
  versions,
  initialVersion,
  imageUploadError,
}: {
  post?: Post;
  versions?: Post[];
  initialVersion?: number;
  imageUploadError?: boolean;
}) {
  const [selectedVersion, setSelectedVersion] = useState(
    initialVersion ?? post?.version ?? 1,
  );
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
      {selectedPost && (
        <PostImageForm
          key={`image-${selectedPost.version}`}
          post={selectedPost}
          uploadError={imageUploadError}
        />
      )}
    </>
  );
}
