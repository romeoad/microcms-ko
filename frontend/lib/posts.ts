export type Post = {
  id: string;
  version: number;
  image?: string | null;
  title: string;
  subtitle?: string | null;
  post: string;
  tags?: string[] | null;
  interviewee?: string | null;
  author?: string | null;
  created_at?: string | null;
  updated_at?: string | null;
};

export const postsUrl =
  process.env.BLOG_API_URL ?? "http://localhost:8080/api/posts/";

export function postApiUrl(id: string) {
  return `${postsUrl.replace(/\/$/, "")}/${encodeURIComponent(id)}`;
}

export function postImageUrl(id: string, version: number) {
  return `/api/posts/${encodeURIComponent(id)}/images?version=${version}`;
}

export async function getPosts(): Promise<Post[]> {
  const response = await fetch(postsUrl, { cache: "no-store" });
  if (!response.ok) throw new Error(`Could not load posts (${response.status})`);
  return response.json();
}

export async function getPostById(id: string): Promise<Post | undefined> {
  return (await getPosts()).find((post) => post.id === id);
}

export async function getPostVersions(id: string): Promise<Post[]> {
  const response = await fetch(`${postApiUrl(id)}/versions`, { cache: "no-store" });
  if (!response.ok) {
    throw new Error(`Could not load post versions (${response.status})`);
  }
  return response.json();
}
