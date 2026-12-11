import { postApiUrl } from "@/lib/posts";

export async function GET(
  request: Request,
  { params }: { params: Promise<{ id: string }> },
) {
  const { id } = await params;
  const query = new URL(request.url).search;
  let upstream: Response;
  try {
    upstream = await fetch(`${postApiUrl(id)}/images${query}`, { cache: "no-store" });
  } catch {
    return new Response(null, { status: 502 });
  }

  const headers = new Headers({ "Cache-Control": "no-store" });
  const contentType = upstream.headers.get("content-type");
  if (contentType) headers.set("Content-Type", contentType);
  return new Response(upstream.ok ? upstream.body : null, {
    status: upstream.status,
    headers,
  });
}

export async function DELETE(
  request: Request,
  { params }: { params: Promise<{ id: string }> },
) {
  const { id } = await params;
  const query = new URL(request.url).search;
  let upstream: Response;
  try {
    upstream = await fetch(`${postApiUrl(id)}/images${query}`, {
      method: "DELETE",
      cache: "no-store",
    });
  } catch {
    return new Response(null, { status: 502 });
  }

  return new Response(null, { status: upstream.status });
}
