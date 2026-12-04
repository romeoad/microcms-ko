import Link from "next/link";
import { PostForm } from "@/app/post-form";

export default function NewPostPage() {
  return (
    <main className="container narrow">
      <p>
        <Link href="/">← All posts</Link>
      </p>
      <h1>New post</h1>
      <PostForm />
    </main>
  );
}
