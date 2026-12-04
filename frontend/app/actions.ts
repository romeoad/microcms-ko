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

async function postImage(id: string, image: File) {
  const imageForm = new FormData();
  imageForm.set("image", image, image.name);
  return fetch(`${postApiUrl(id)}/images`, {
    method: "POST",
    body: imageForm,
  });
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
      const uploadResponse = await postImage(created.id, image);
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
  _initialState: string | null,
  formData: FormData,
): Promise<string | null> {
  const image = getImageFile(formData);
  if (!image) return "Choose an image to upload.";

  let response: Response;
  try {
    response = await postImage(id, image);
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
  redirect(`/posts/${encodeURIComponent(id)}`);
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
