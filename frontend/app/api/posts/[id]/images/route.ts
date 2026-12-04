import { postApiUrl } from "@/lib/posts";

export async function GET(
  _request: Request,
  { params }: { params: Promise<{ id: string }> },
) {
  const { id } = await params;
  let upstream: Response;
  try {
    upstream = await fetch(`${postApiUrl(id)}/images`, { cache: "no-store" });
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
