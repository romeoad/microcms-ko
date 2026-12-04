import Link from "next/link";
import { notFound } from "next/navigation";
import { PostForm } from "@/app/post-form";
import { getPostVersions } from "@/lib/posts";

export default async function EditPostPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  const versions = await getPostVersions(id);
  if (versions.length === 0) notFound();
  const post = versions.reduce((latest, version) =>
    version.version > latest.version ? version : latest,
  );

  return (
    <main className="container narrow">
      <p>
        <Link href={`/posts/${encodeURIComponent(post.id)}`}>← Back to post</Link>
      </p>
      <h1>Edit post</h1>
      <PostForm post={post} versions={versions} />
    </main>
  );
}
