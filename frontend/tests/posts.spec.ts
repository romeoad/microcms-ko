import { expect, test } from "@playwright/test";
import { readFile, readdir, rm, unlink, writeFile } from "node:fs/promises";
import { join } from "node:path";

const storeFile = process.env.PLAYWRIGHT_STORE_FILE!;
const uploadsDir = process.env.PLAYWRIGHT_UPLOADS_PATH!;
const tinyPng = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+/r9sAAAAASUVORK5CYII=",
  "base64",
);
const minimumPng = Buffer.concat([
  tinyPng,
  Buffer.alloc(Math.max(0, 4096 - tinyPng.length)),
]);
const seed = [
  {
    id: "post-1",
    version: 1,
    title: "First post",
    subtitle: "First subtitle",
    post: "First content\nwith two lines",
    tags: ["spring", "testing"],
    interviewee: "Alex",
    author: "Sam",
    created_at: "2026-01-02",
    updated_at: "2026-01-03",
  },
  {
    id: "post-2",
    version: 1,
    title: "Second post",
    post: "Second content",
    tags: [],
    created_at: "2026-02-02",
    updated_at: "2026-02-02",
  },
];

test.beforeEach(async () => {
  await writeFile(storeFile, JSON.stringify(seed));
  for (const filename of await readdir(uploadsDir)) {
    await unlink(join(uploadsDir, filename));
  }
});

test.afterAll(async () => {
  await unlink(storeFile).catch(() => {});
  await rm(uploadsDir, { recursive: true, force: true });
});

test("lists posts and opens full post details", async ({ page }) => {
  await page.goto("/");

  const entries = page.getByRole("list").getByRole("listitem");
  const firstPost = entries.filter({
    has: page.getByRole("link", { name: "First post" }),
  });
  const title = firstPost.getByRole("link");
  const metadata = firstPost.locator(".post-metadata");
  await expect(page.getByRole("table")).toHaveCount(0);
  await expect(entries).toHaveCount(2);
  await expect(title).toHaveCSS("font-family", /Roboto/);
  await expect(title).toHaveCSS("font-size", "25.6px");
  await expect(title).toHaveCSS("font-weight", "700");
  await expect(title).toHaveCSS("text-decoration-line", "none");
  await expect(metadata).toHaveCSS("font-size", "16px");
  await expect(metadata.locator("span")).toHaveText([
    "by: Sam",
    "created: 2026-01-02",
    "modified: 2026-01-03",
  ]);
  await expect(metadata.locator("strong")).toHaveText([
    "Sam",
    "2026-01-02",
    "2026-01-03",
  ]);
  const [rowWidth, createdWidth, modifiedWidth] = await metadata.evaluate(
    (row) => {
      const [, created, modified] = row.children;
      return [row, created, modified].map(
        (element) => element.getBoundingClientRect().width,
      );
    },
  );
  expect(createdWidth).toBeCloseTo(rowWidth * 0.2, 1);
  expect(modifiedWidth).toBeCloseTo(rowWidth * 0.2, 1);

  await title.click();
  await expect(page).toHaveURL("/posts/post-1");
  await expect(page.getByText("post-1")).toBeVisible();
  await expect(page.getByText("First subtitle")).toBeVisible();
  await expect(page.getByText("First content\nwith two lines")).toBeVisible();
  const tags = page.getByRole("list", { name: "Tags" }).getByRole("listitem");
  await expect(tags).toHaveText(["spring", "testing"]);
  await expect(tags.first()).toHaveCSS("background-color", "rgb(228, 231, 236)");
  await expect(page.getByText("Alex")).toBeVisible();
  const [authorTop, intervieweeTop, createdTop, updatedTop] = await page
    .locator(".details dt")
    .filter({ hasText: /^(Author|Interviewee|Created at|Updated at)$/ })
    .evaluateAll((labels) =>
      labels.map((label) => label.getBoundingClientRect().top),
    );
  expect(authorTop).toBeCloseTo(intervieweeTop);
  expect(createdTop).toBeCloseTo(updatedTop);
  expect(createdTop).toBeGreaterThan(authorTop);

  await page.getByRole("link", { name: /All posts/ }).click();
  await expect(firstPost).toHaveAttribute("aria-current", "true");
  await expect(firstPost).toHaveCSS("background-color", "rgb(234, 241, 255)");
});

test("shows 404 for an unknown post", async ({ page }) => {
  for (const path of ["/posts/missing", "/posts/missing/edit"]) {
    const response = await page.goto(path);
    expect(response?.status()).toBe(404);
    await expect(page.getByRole("heading", { name: /could not be found/i })).toBeVisible();
  }
});

test("shows an empty state when there are no posts", async ({ page }) => {
  await writeFile(storeFile, "[]");
  await page.goto("/");
  await expect(page.getByText("No posts yet.")).toBeVisible();
});

test("creates a post and returns it in the list", async ({ page }) => {
  await page.goto("/new-post");
  await page.getByLabel("Title", { exact: true }).fill("Created from UI");
  await page.getByLabel("Post", { exact: true }).fill("Post body");
  await page.getByLabel(/Subtitle/).fill("New subtitle");
  await page.getByLabel("Author").fill("Taylor");
  await page.getByLabel(/Tags/).fill("nextjs, tests");
  await page.getByRole("button", { name: "Create post" }).click();

  await expect(page).toHaveURL(/\/posts\/.+/);
  await expect(page.getByRole("heading", { name: "Created from UI" })).toBeVisible();
  await expect(
    page.getByRole("list", { name: "Tags" }).getByRole("listitem"),
  ).toHaveText(["nextjs", "tests"]);

  await page.goto("/");
  await expect(page.getByRole("link", { name: "Created from UI" })).toBeVisible();
});

test("generates an editable sample interview and saves only when requested", async ({ page, request }) => {
  await request.post("http://127.0.0.1:8082/control", { data: { mode: "success" } });
  await page.goto("/");
  await page.getByRole("link", { name: "New post" }).click();
  await page.getByLabel("Title", { exact: true }).fill("Urban gardens");
  await page.getByLabel("Interviewee").fill("Alex");
  await page.getByRole("button", { name: "Generate with AI" }).click();
  const body = page.getByRole("textbox", { name: "Post", exact: true });
  await expect(body).toHaveValue(
    "AI-generated sample interview\n\nQuestion: What inspired your interest?\n" +
    "Sample answer: [Insert the interviewee's answer.]\n\nQuestion: What comes next?\n" +
    "Sample answer: [Insert a verified answer.]",
  );
  await expect(page.getByLabel("Title", { exact: true })).toHaveValue("Urban gardens");
  await expect(page.getByLabel("Interviewee")).toHaveValue("Alex");
  await expect(page.getByLabel("Subtitle")).toHaveValue("Growing together");
  await expect(page.getByLabel("Author")).toHaveValue("AI-generated");
  await expect(page.getByLabel(/Tags/)).toHaveValue("gardens, community");
  expect(JSON.parse(await readFile(storeFile, "utf8"))).toEqual(seed);

  const calls = await (await request.get("http://127.0.0.1:8082/calls")).json();
  expect(calls).toHaveLength(1);
  expect(calls[0].authorization).toBe("Bearer test-key");
  expect(calls[0].body.model).toBe("openrouter/free");
  expect(JSON.parse(calls[0].body.messages[1].content)).toEqual({
    title: "Urban gardens", interviewee: "Alex",
  });
  await body.fill("Reviewed interview");
  await page.getByLabel("Author").fill("Sam");
  await page.getByRole("button", { name: "Create post" }).click();
  await expect(page.getByRole("heading", { name: "Urban gardens" })).toBeVisible();
  const saved = JSON.parse(await readFile(storeFile, "utf8")).find(
    (entry: { title: string }) => entry.title === "Urban gardens",
  );
  expect(saved).toMatchObject({
    title: "Urban gardens", post: "Reviewed interview", interviewee: "Alex", author: "Sam",
    subtitle: "Growing together", tags: ["gardens", "community"],
  });
});

test("requires title and interviewee and confirms replacement of existing text", async ({ page, request }) => {
  await request.post("http://127.0.0.1:8082/control", { data: { mode: "success" } });
  await page.goto("/new-post");
  await page.getByLabel("Title", { exact: true }).fill("Urban gardens");
  await page.getByRole("button", { name: "Generate with AI" }).click();
  await expect(page.locator(".ai-generation").getByRole("alert"))
    .toHaveText("Enter a title and interviewee of at most 200 characters each.");
  await page.getByLabel("Interviewee").fill("Alex");
  const body = page.getByRole("textbox", { name: "Post", exact: true });
  await page.getByLabel("Subtitle").fill("My subtitle");
  await page.getByLabel("Author").fill("My author");
  await page.getByLabel(/Tags/).fill("my tag");
  page.once("dialog", (dialog) => dialog.dismiss());
  await page.getByRole("button", { name: "Generate with AI" }).click();
  await expect(body).toHaveValue("");
  await expect(page.getByLabel("Subtitle")).toHaveValue("My subtitle");
  await expect(page.getByLabel("Author")).toHaveValue("My author");
  await expect(page.getByLabel(/Tags/)).toHaveValue("my tag");
  expect(await (await request.get("http://127.0.0.1:8082/calls")).json()).toEqual([]);
  page.once("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "Generate with AI" }).click();
  await expect(body).toHaveValue(/AI-generated sample interview/);
  await expect(page.getByLabel("Subtitle")).toHaveValue("Growing together");
  await expect(page.getByLabel("Author")).toHaveValue("AI-generated");
  await expect(page.getByLabel(/Tags/)).toHaveValue("gardens, community");
});

test("preserves the form on AI errors and during generation", async ({ page, request }) => {
  await page.goto("/new-post");
  await page.getByLabel("Title", { exact: true }).fill("Urban gardens");
  await page.getByLabel("Interviewee").fill("Alex");
  const body = page.getByRole("textbox", { name: "Post", exact: true });
  await body.fill("My existing text");
  await page.getByLabel("Subtitle").fill("My subtitle");
  await page.getByLabel("Author").fill("My author");
  await page.getByLabel(/Tags/).fill("my tag");
  for (const [mode, message] of [
    ["quota", "The AI rate limit was reached. Please try again later."],
    ["timeout", "AI generation timed out. Please try again."],
    ["invalid", "Could not generate an interview. Please try again."],
  ]) {
    await request.post("http://127.0.0.1:8082/control", { data: { mode } });
    page.once("dialog", (dialog) => dialog.accept());
    await page.getByRole("button", { name: "Generate with AI" }).click();
    await expect(page.locator(".ai-generation").getByRole("alert")).toHaveText(message);
    await expect(body).toHaveValue("My existing text");
    await expect(page.getByLabel("Subtitle")).toHaveValue("My subtitle");
    await expect(page.getByLabel("Author")).toHaveValue("My author");
    await expect(page.getByLabel(/Tags/)).toHaveValue("my tag");
  }
  await request.post("http://127.0.0.1:8082/control", { data: { mode: "slow" } });
  page.once("dialog", (dialog) => dialog.accept());
  await page.getByRole("button", { name: "Generate with AI" }).click();
  await expect(page.getByRole("status")).toHaveText("Generating a sample interview…");
  await expect(body).toHaveAttribute("readonly", "");
  await expect(page.getByLabel("Author")).toHaveAttribute("readonly", "");
  await expect(page.getByRole("button", { name: "Create post" })).toBeDisabled();
  await expect(body).toHaveValue(/AI-generated sample interview/);
  expect(JSON.parse(await readFile(storeFile, "utf8"))).toEqual(seed);
});

test("creates a post with an image and displays it after the post text", async ({
  page,
}) => {
  await page.goto("/new-post");
  await page.getByLabel("Title", { exact: true }).fill("Post with image");
  await page.getByLabel("Post", { exact: true }).fill("Image post body");
  await page.getByLabel(/Picture/).setInputFiles({
    name: "cover.png",
    mimeType: "image/png",
    buffer: minimumPng,
  });
  await page.getByRole("button", { name: "Create post" }).click();

  await expect(page).toHaveURL(/\/posts\/.+/);
  const image = page.locator(".post-image");
  await expect(image).toBeVisible();
  await expect(image).toHaveJSProperty("naturalWidth", 1);
  await expect(page.locator(".post-content")).toHaveText("Image post body");
  expect(
    await image.evaluate((element) => element.previousElementSibling?.className),
  ).toBe("post-content");

  const postId = new URL(page.url()).pathname.split("/").at(-1)!;
  const posts = JSON.parse(await readFile(storeFile, "utf8"));
  expect(posts.find((post: { id: string }) => post.id === postId).image).toBe(
    `${postId}-v1.png`,
  );
});

test("uploads and removes an image only for the selected post version", async ({
  page,
}) => {
  await writeFile(
    storeFile,
    JSON.stringify([
      seed[0],
      { ...seed[0], version: 2, title: "Latest first post" },
      seed[1],
    ]),
  );
  await page.goto("/posts/post-1/edit");
  const version = page.getByRole("combobox", { name: "Version", exact: true });
  await version.selectOption("1");
  await page.getByLabel("Picture", { exact: true }).setInputFiles({
    name: "attached.png",
    mimeType: "image/png",
    buffer: minimumPng,
  });
  await page.getByRole("button", { name: "Upload image" }).click();

  await expect(page).toHaveURL("/posts/post-1/edit?version=1");
  await expect(page.locator(".post-image-preview")).toHaveJSProperty(
    "naturalWidth",
    1,
  );
  const posts = JSON.parse(await readFile(storeFile, "utf8"));
  expect(posts.filter((post: { id: string }) => post.id === "post-1")
    .map((post: { image?: string }) => post.image ?? null)).toEqual([
    "post-1-v1.png",
    null,
  ]);

  await page.goto("/posts/post-1");
  await expect(page.locator(".post-image")).toHaveCount(0);

  await page.goto("/posts/post-1/edit?version=1");
  await expect(page.locator(".post-image-preview")).toBeVisible();
  await page.getByRole("button", { name: "Remove image" }).click();
  await expect(page).toHaveURL("/posts/post-1/edit?version=1");
  await expect(page.locator(".post-image-preview")).toHaveCount(0);
  expect(JSON.parse(await readFile(storeFile, "utf8"))
    .filter((post: { id: string }) => post.id === "post-1")
    .map((post: { image?: string }) => post.image ?? null)).toEqual([null, null]);
  await expect(readdir(uploadsDir)).resolves.toEqual([]);
});

test("edits a post without changing its ID or creation date", async ({ page }) => {
  await writeFile(
    storeFile,
    JSON.stringify([
      seed[0],
      { ...seed[0], version: 2, title: "Second snapshot", post: "Second content" },
      seed[1],
    ]),
  );
  await page.goto("/posts/post-1");
  await expect(page.getByRole("heading", { name: "Second snapshot" })).toBeVisible();
  await page.getByRole("link", { name: "Update post" }).click();
  await expect(page).toHaveURL("/posts/post-1/edit");

  const id = page.getByLabel("ID", { exact: true });
  const title = page.getByLabel("Title", { exact: true });
  const body = page.getByRole("textbox", { name: "Post", exact: true });
  const save = page.getByRole("button", { name: "Save changes" });
  await expect(id).toHaveValue("post-1");
  await expect(id).not.toBeEditable();
  const version = page.getByRole("combobox", { name: "Version", exact: true });
  await expect(version).toHaveValue("2");
  await expect(title).toHaveValue("Second snapshot");
  await expect(body).toHaveValue("Second content");
  await version.selectOption("1");
  await expect(title).toHaveValue(seed[0].title);
  await expect(body).toHaveValue(seed[0].post);

  await title.fill(" ");
  await body.fill("Updated content");
  await save.click();
  await expect(page.getByText("Title and post are required.")).toBeVisible();
  await expect(body).toHaveValue("Updated content");

  await title.fill("Updated from UI");
  const todayBeforeSave = new Date().toISOString().slice(0, 10);
  await save.click();
  await expect(page).toHaveURL("/posts/post-1");
  await expect(page.getByRole("heading", { name: "Updated from UI" })).toBeVisible();

  const posts = JSON.parse(await readFile(storeFile, "utf8"));
  expect(posts).toHaveLength(4);
  const postVersions = posts.filter((entry: { id: string }) => entry.id === "post-1");
  expect(postVersions.map((entry: { version: number }) => entry.version)).toEqual([
    1, 2, 3,
  ]);
  expect(postVersions[2]).toMatchObject({
    ...seed[0],
    version: 3,
    title: "Updated from UI",
    post: "Updated content",
    updated_at: expect.any(String),
  });
  expect([todayBeforeSave, new Date().toISOString().slice(0, 10)]).toContain(
    postVersions[2].updated_at,
  );
  await page.getByRole("link", { name: /All posts/ }).click();
  await expect(page.getByRole("link", { name: "Updated from UI" })).toBeVisible();
});

test("requires a title and body before creating", async ({ page }) => {
  await page.goto("/new-post");
  const title = page.getByLabel("Title", { exact: true });
  const body = page.getByLabel("Post", { exact: true });

  await title.fill("Only a title");
  await page.getByRole("button", { name: "Create post" }).click();
  await expect(body).toHaveJSProperty("validity.valid", false);
  await expect(page).toHaveURL("/new-post");
});

test("only removes from details and cancellation preserves the post", async ({
  page,
}) => {
  await page.goto("/");
  await expect(page.getByRole("button", { name: "Remove post" })).toHaveCount(0);

  await page.goto("/posts/post-1");
  await page.getByRole("button", { name: "Remove post" }).click();
  await page.getByRole("button", { name: "Cancel" }).click();
  await expect(page.getByText("First content\nwith two lines")).toBeVisible();
  await expect(readFile(storeFile, "utf8")).resolves.toContain('"post-1"');
});

test("confirms deletion, keeps other posts, and returns to the list", async ({
  page,
}) => {
  await page.goto("/posts/post-1");
  await page.getByRole("button", { name: "Remove post" }).click();
  await page.getByRole("button", { name: "Confirm removal" }).click();

  await expect(page).toHaveURL("/");
  await expect(page.getByRole("link", { name: "First post" })).toHaveCount(0);
  await expect(page.getByRole("link", { name: "Second post" })).toBeVisible();
  await expect(readFile(storeFile, "utf8")).resolves.not.toContain('"post-1"');

  const response = await page.goto("/posts/post-1");
  expect(response?.status()).toBe(404);
});
