"use client";

import { useActionState, useState } from "react";
import { deletePost } from "@/app/actions";

export function RemovePost({ id }: { id: string }) {
  const [confirming, setConfirming] = useState(false);
  const [error, action, pending] = useActionState(
    deletePost.bind(null, id),
    null,
  );

  if (!confirming) {
    return (
      <button
        className="button danger"
        onClick={() => setConfirming(true)}
        type="button"
      >
        Remove post
      </button>
    );
  }

  return (
    <form action={action} className="confirmation">
      <p>Remove this post? This cannot be undone.</p>
      {error && <p role="alert">{error}</p>}
      <button className="button danger" disabled={pending}>
        {pending ? "Removing…" : "Confirm removal"}
      </button>
      <button
        className="button secondary"
        disabled={pending}
        onClick={() => setConfirming(false)}
        type="button"
      >
        Cancel
      </button>
    </form>
  );
}
