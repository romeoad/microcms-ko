"use server";

import { revalidatePath } from "next/cache";
import { redirect } from "next/navigation";
import { postApiUrl, postsUrl } from "@/lib/posts";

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

function postContents(values: PostFormValues) {
  return {
    title: values.title.trim(),
    post: values.post,
    subtitle: values.subtitle.trim() || null,
    author: values.author.trim() || null,
    interviewee: values.interviewee.trim() || null,
    tags: values.tags.split(",").map((tag) => tag.trim()).filter(Boolean),
  };
}

function getImageFile(formData: FormData): File | undefined {
  const value = formData.get("image");
  return value instanceof File && value.size > 0 ? value : undefined;
}

async function postImage(id: string, version: number, image: File) {
  const imageForm = new FormData();
  imageForm.set("image", image, image.name);
  return fetch(`${postApiUrl(id)}/images?version=${version}`, {
    method: "POST",
    body: imageForm,
  });
}

export async function generateInterview(title: string, interviewee: string) {
  if (!title.trim() || !interviewee.trim() || title.length > 200 || interviewee.length > 200) {
    return { error: "Enter a title and interviewee of at most 200 characters each." };
  }
  try {
    const response = await fetch(`${postsUrl.replace(/\/$/, "")}/generate-interview`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ title, interviewee }),
      cache: "no-store",
      signal: AbortSignal.timeout(65_000),
    });
    if (!response.ok) {
      if (response.status === 429) return { error: "The AI rate limit was reached. Please try again later." };
      if (response.status === 503) return { error: "AI generation is unavailable or not configured." };
      if (response.status === 504) return { error: "AI generation timed out. Please try again." };
      return { error: "Could not generate an interview. Please try again." };
    }
    const result = await response.json();
    if (
      typeof result.post !== "string" || !result.post.trim() ||
      typeof result.subtitle !== "string" || !result.subtitle.trim() ||
      typeof result.author !== "string" || !result.author.trim() ||
      !Array.isArray(result.tags) || result.tags.length === 0 ||
      !result.tags.every((tag: unknown) => typeof tag === "string" && tag.trim() && !tag.includes(","))
    ) {
      return { error: "The AI service returned an invalid interview." };
    }
    return {
      post: result.post as string,
      subtitle: result.subtitle as string,
      author: result.author as string,
      tags: result.tags as string[],
    };
  } catch {
    return { error: "Could not connect to the AI service. Please try again." };
  }
}

export async function createPost(
  _state: PostFormState,
  formData: FormData,
): Promise<PostFormState> {
  const values = readPostForm(formData);
  if (!values.title.trim() || !values.post.trim()) {
    return { error: "Title and post are required.", values };
  }
  const image = getImageFile(formData);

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
  if (image) {
    let uploaded = false;
    try {
      const uploadResponse = await postImage(created.id, 1, image);
      uploaded = uploadResponse.ok;
    } catch {
      uploaded = false;
    }
    if (!uploaded) {
      revalidatePath("/");
      redirect(`/posts/${encodeURIComponent(created.id)}/edit?imageUploadError=1`);
    }
  }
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
  const version = Number(formData.get("version"));
  if (!Number.isInteger(version) || version < 1) {
    return { error: "Select a valid post version.", values };
  }

  let response: Response;
  try {
    response = await fetch(postApiUrl(id), {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        ...postContents(values),
        id,
        version,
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

export async function uploadPostImage(
  id: string,
  version: number,
  _initialState: string | null,
  formData: FormData,
): Promise<string | null> {
  const image = getImageFile(formData);
  if (!image) return "Choose an image to upload.";

  let response: Response;
  try {
    response = await postImage(id, version, image);
  } catch {
    return "Could not connect to the image service.";
  }

  if (!response.ok) {
    if (response.status === 413) {
      return "The selected image is larger than the configured maximum size.";
    }
    if (response.status === 400) {
      return "Choose a valid JPEG, PNG, or GIF image within the configured size range.";
    }
    if (response.status === 503) {
      return "The image store is currently inaccessible.";
    }
    return `Could not upload image (${response.status}).`;
  }

  revalidatePath("/");
  revalidatePath(`/posts/${encodeURIComponent(id)}`);
  redirect(`/posts/${encodeURIComponent(id)}/edit?version=${version}`);
}

export async function removePostImage(
  id: string,
  version: number,
  _initialState: string | null,
  _formData: FormData,
): Promise<string | null> {
  let response: Response;
  try {
    response = await fetch(`${postApiUrl(id)}/images?version=${version}`, {
      method: "DELETE",
    });
  } catch {
    return "Could not connect to the image service.";
  }

  if (!response.ok) {
    return response.status === 404
      ? "This post version has no image to remove."
      : `Could not remove image (${response.status}).`;
  }

  revalidatePath("/");
  revalidatePath(`/posts/${encodeURIComponent(id)}`);
  redirect(`/posts/${encodeURIComponent(id)}/edit?version=${version}`);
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
