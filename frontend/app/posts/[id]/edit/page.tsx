import Link from "next/link";
import { notFound } from "next/navigation";
import { PostForm } from "@/app/post-form";
import { getPostById } from "@/lib/posts";

export default async function EditPostPage({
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
        <Link href={`/posts/${encodeURIComponent(post.id)}`}>← Back to post</Link>
      </p>
      <h1>Edit post</h1>
      <PostForm post={post} />
    </main>
  );
}
