"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { getPostById, postsUrl, type Post } from "@/lib/posts";

function readPostForm(formData: FormData) {
  function text(name: string) {
    const value = formData.get(name);
    return typeof value === "string" ? value : "";
  }

  return {
    title: text("title"),
    post: text("post"),
    subtitle: text("subtitle"),
    author: text("author"),
    interviewee: text("interviewee"),
    tags: text("tags"),
  };
}

type PostFormValues = ReturnType<typeof readPostForm>;
type PostFormState = { error: string; values: PostFormValues } | null;

function postContents(values: PostFormValues, existing?: Post) {
  function optionalText(field: "subtitle" | "author" | "interviewee") {
    const value = values[field];
    return value === existing?.[field] ? value : value.trim() || null;
  }

  return {
    title: values.title === existing?.title ? values.title : values.title.trim(),
    post: values.post,
    subtitle: optionalText("subtitle"),
    author: optionalText("author"),
    interviewee: optionalText("interviewee"),
    tags: existing && values.tags === (existing.tags ?? []).join(", ")
      ? existing.tags
      : values.tags.split(",").map((tag) => tag.trim()).filter(Boolean),
  };
}

function postApiUrl(id: string) {
  return `${postsUrl.replace(/\/$/, "")}/${encodeURIComponent(id)}`;
}

export async function createPost(
  _state: PostFormState,
  formData: FormData,
): Promise<PostFormState> {
  const values = readPostForm(formData);
  if (!values.title.trim() || !values.post.trim()) {
    return { error: "Title and post are required.", values };
  }

  let response: Response;
  try {
    response = await fetch(postsUrl, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(postContents(values)),
    });
  } catch {
    return { error: "Could not connect to the blog API.", values };
  }

  if (!response.ok) {
    return { error: `Could not create post (${response.status}).`, values };
  }

  const created: { id: string } = await response.json();
  revalidatePath("/");
  redirect(`/posts/${created.id}`);
}

export async function updatePost(
  id: string,
  _state: PostFormState,
  formData: FormData,
): Promise<PostFormState> {
  const values = readPostForm(formData);
  if (!values.title.trim() || !values.post.trim()) {
    return { error: "Title and post are required.", values };
  }

  let response: Response;
  try {
    const existing = await getPostById(id);
    if (!existing) return { error: "This post no longer exists.", values };

    response = await fetch(postApiUrl(existing.id), {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        ...postContents(values, existing),
        id: existing.id,
        created_at: existing.created_at,
        updated_at: new Date().toISOString().slice(0, 10),
      }),
    });
  } catch {
    return { error: "Could not update post. Please try again.", values };
  }

  if (!response.ok) {
    return { error: `Could not update post (${response.status}).`, values };
  }

  const detailPath = `/posts/${encodeURIComponent(id)}`;
  revalidatePath("/");
  revalidatePath(detailPath);
  redirect(detailPath);
}

export async function deletePost(
  id: string,
  _state: string | null,
  _formData: FormData,
): Promise<string | null> {
  let response: Response;
  try {
    response = await fetch(postApiUrl(id), {
      method: "DELETE",
    });
  } catch {
    return "Could not connect to the blog API.";
  }

  if (!response.ok) return `Could not remove post (${response.status}).`;

  revalidatePath("/");
  revalidatePath(`/posts/${id}`);
  redirect("/");
}
