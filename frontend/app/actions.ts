"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { postsUrl } from "@/lib/posts";

type FormState = string | null;

export async function createPost(
  _state: FormState,
  formData: FormData,
): Promise<FormState> {
  const title = String(formData.get("title") ?? "").trim();
  const post = String(formData.get("post") ?? "");

  if (!title || !post.trim()) return "Title and post are required.";

  let response: Response;
  try {
    response = await fetch(postsUrl, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        title,
        post,
        subtitle: String(formData.get("subtitle") ?? "").trim() || null,
        author: String(formData.get("author") ?? "").trim() || null,
        interviewee: String(formData.get("interviewee") ?? "").trim() || null,
        tags: String(formData.get("tags") ?? "")
          .split(",")
          .map((tag) => tag.trim())
          .filter(Boolean),
      }),
    });
  } catch {
    return "Could not connect to the blog API.";
  }

  if (!response.ok) return `Could not create post (${response.status}).`;

  const created: { id: string } = await response.json();
  revalidatePath("/");
  redirect(`/posts/${created.id}`);
}

export async function deletePost(
  id: string,
  _state: FormState,
  _formData: FormData,
): Promise<FormState> {
  let response: Response;
  try {
    response = await fetch(`${postsUrl.replace(/\/$/, "")}/${encodeURIComponent(id)}`, {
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
