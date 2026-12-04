import Link from "next/link";
import { notFound } from "next/navigation";
import { PostForm } from "@/app/post-form";
import { getPostVersions } from "@/lib/posts";

export default async function EditPostPage({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ imageUploadError?: string | string[] }>;
}) {
  const [{ id }, query] = await Promise.all([params, searchParams]);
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
      <PostForm
        post={post}
        versions={versions}
        imageUploadError={query.imageUploadError === "1"}
      />
    </main>
  );
}
