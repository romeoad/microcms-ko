import Link from "next/link";
import { notFound } from "next/navigation";
import { getPostById } from "@/lib/posts";
import { RemovePost } from "./remove-post";

export default async function PostPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  const post = await getPostById(id);
  if (!post) notFound();

  return (
    <main className="container narrow">
      <p>
        <Link href={`/?selected=${encodeURIComponent(post.id)}`}>
          ← All posts
        </Link>
      </p>
      <h1>{post.title}</h1>
      <dl className="details">
        <div className="detail-wide">
          <dt>ID</dt>
          <dd>{post.id}</dd>
        </div>
        <div className="detail-wide">
          <dt>Subtitle</dt>
          <dd>{post.subtitle || "—"}</dd>
        </div>
        <div>
          <dt>Author</dt>
          <dd>{post.author || "—"}</dd>
        </div>
        <div>
          <dt>Interviewee</dt>
          <dd>{post.interviewee || "—"}</dd>
        </div>
        <div className="detail-wide">
          <dt>Tags</dt>
          <dd>
            {post.tags?.length ? (
              <ul className="post-tags" role="list" aria-label="Tags">
                {post.tags.map((tag, index) => (
                  <li key={`${tag}-${index}`}>{tag}</li>
                ))}
              </ul>
            ) : (
              "—"
            )}
          </dd>
        </div>
        <div>
          <dt>Created at</dt>
          <dd>{post.created_at || "—"}</dd>
        </div>
        <div>
          <dt>Updated at</dt>
          <dd>{post.updated_at || "—"}</dd>
        </div>
      </dl>
      <hr/>
      <div className="post-content">{post.post}</div>
      {post.image && (
        <img
          className="post-image"
          src={`/api/posts/${encodeURIComponent(post.id)}/images`}
          alt={`Image attached to ${post.title}`}
        />
      )}
      <div className="post-actions">
        <Link
          className="button"
          href={`/posts/${encodeURIComponent(post.id)}/edit`}
        >
          Update post
        </Link>
        <RemovePost id={post.id} />
      </div>
    </main>
  );
}
