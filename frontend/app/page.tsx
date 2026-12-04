import Link from "next/link";
import { getPosts } from "@/lib/posts";

export default async function Home({
  searchParams,
}: {
  searchParams: Promise<{ [key: string]: string | string[] | undefined }>;
}) {
  const selected = (await searchParams).selected;
  const selectedId = Array.isArray(selected) ? selected[0] : selected;
  const posts = await getPosts();

  return (
    <main className="container">
      <div className="page-heading">
        <h1>Posts</h1>
        <Link className="button" href="/new-post">
          New post
        </Link>
      </div>
      {posts.length === 0 ? (
        <p>No posts yet.</p>
      ) : (
        <ul className="posts-list" role="list">
          {posts.map((post) => (
            <li
              key={post.id}
              aria-current={post.id === selectedId ? "true" : undefined}
            >
              <Link className="post-title" href={`/posts/${post.id}`}>
                {post.title}
              </Link>
              <div className="post-metadata">
                <span>by: <strong>{post.author || "—"}</strong></span>
                <span>created: <strong>{post.created_at || "—"}</strong></span>
                <span>modified: <strong>{post.updated_at || "—"}</strong></span>
              </div>
            </li>
          ))}
        </ul>
      )}
    </main>
  );
}
